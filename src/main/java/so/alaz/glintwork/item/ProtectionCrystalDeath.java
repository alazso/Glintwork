package so.alaz.glintwork.item;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.ProtectionCrystalSettings;

/**
 * What a death does to the items a protection crystal protects. The protection lives only on the item: a death
 * moves each protected drop to the list of items the server keeps for the player, and nothing is held anywhere
 * else. A death uses up a protection only once its outcome is final, in {@link #settle}. Stateless.
 */
public final class ProtectionCrystalDeath {

    private ProtectionCrystalDeath() {
    }

    /**
     * The drops one death keeps.
     *
     * @param kept the indices of the drops that the server keeps, in ascending order
     */
    public record Plan(List<Integer> kept) {

        /**
         * Copies the indices.
         *
         * @throws IllegalArgumentException when an index is negative or the indices are not in strictly ascending
         *     order
         */
        public Plan {
            kept = List.copyOf(kept);
            for (int index = 0; index < kept.size(); index++) {
                if (kept.get(index) < 0 || index > 0 && kept.get(index) <= kept.get(index - 1)) {
                    throw new IllegalArgumentException("the indices " + kept + " are not strictly ascending from 0");
                }
            }
        }
    }

    /**
     * Which drops a death keeps. With keepInventory in effect the server keeps the whole inventory and drops
     * nothing of it, so no drop moves. Otherwise every protected drop is kept. A plan changes no protection.
     *
     * @param protectedDrops for each drop, in order, whether a protection crystal protects it
     * @param keepInventory whether the death keeps the inventory
     */
    public static Plan plan(List<Boolean> protectedDrops, boolean keepInventory) {
        List<Integer> kept = new ArrayList<>();
        if (!keepInventory) {
            for (int index = 0; index < protectedDrops.size(); index++) {
                if (protectedDrops.get(index)) {
                    kept.add(index);
                }
            }
        }
        return new Plan(kept);
    }

    /**
     * Carries out {@code plan}: each drop it names leaves {@code drops} and is added to the end of {@code kept},
     * in the order of the drops and unchanged. Nothing is copied: a drop is in one of the two lists afterwards,
     * never in both.
     *
     * @param <I> the type of an item stack
     * @return the number of drops moved
     * @throws IndexOutOfBoundsException when the plan names an index outside {@code drops}
     */
    public static <I> int move(Plan plan, List<I> drops, List<I> kept) {
        List<I> moved = new ArrayList<>(plan.kept().size());
        for (int index : plan.kept()) {
            moved.add(drops.get(index));
        }
        for (int index = plan.kept().size() - 1; index >= 0; index--) {
            drops.remove((int) plan.kept().get(index));
        }
        kept.addAll(moved);
        return moved.size();
    }

    /**
     * The first step of a death, while its outcome is still open: plans with {@link #plan} which drops are kept
     * and moves them with {@link #move}. No protection changes.
     *
     * @param drops the drops of the death
     * @param kept the items the server keeps for the player
     * @param keepInventory whether the death keeps the inventory at this point
     * @param isProtected whether a protection crystal protects an item
     * @param <I> the type of an item stack
     * @return the number of drops moved
     */
    public static <I> int keep(List<I> drops, List<I> kept, boolean keepInventory,
                               Predicate<? super I> isProtected) {
        return move(plan(drops.stream().map(isProtected::test).toList(), keepInventory), drops, kept);
    }

    /**
     * What {@link #settle} does with the protected items that are no drops.
     *
     * @param kept the indices in the loose items of those added to the kept items, in ascending order
     * @param dropped the indices in the loose items of those left to drop, in ascending order
     */
    public record Settled(List<Integer> kept, List<Integer> dropped) {

        /** Copies the indices. */
        public Settled {
            kept = List.copyOf(kept);
            dropped = List.copyOf(dropped);
        }
    }

    /**
     * How many more items the server can place in free storage slots after a death that keeps {@code kept}. The
     * server goes through the storage slots and then the equipment slots, keeps each slot whose item equals a kept
     * entry not matched yet, taking that entry, and empties every other slot; each kept entry left over is then
     * added to the inventory. The room is the number of storage slots the server empties, less one for each left
     * over entry, and never below zero. An entry that would stack onto a kept item still counts as taking a slot.
     *
     * @param storage the items of the storage slots, in slot order, {@code null} for a slot the server empties
     *     whatever is kept
     * @param equipment the items of the armor and off hand slots, {@code null} for a slot the server empties
     *     whatever is kept
     * @param kept the items the server keeps for the player, compared to a slot item with the {@code equals} of the
     *     slot item
     * @param <I> the type of an item stack
     */
    public static <I> int room(List<? extends @Nullable I> storage, List<? extends @Nullable I> equipment,
                               List<? extends I> kept) {
        List<I> left = new ArrayList<>(kept);
        int emptied = 0;
        for (I slot : storage) {
            if (!take(slot, left)) {
                emptied++;
            }
        }
        for (I slot : equipment) {
            take(slot, left);
        }
        return Math.max(0, emptied - left.size());
    }

    private static <I> boolean take(@Nullable I slot, List<I> left) {
        if (slot == null) {
            return false;
        }
        for (int index = 0; index < left.size(); index++) {
            if (slot.equals(left.get(index))) {
                left.remove(index);
                return true;
            }
        }
        return false;
    }

    /**
     * The last step of a death whose outcome is final. With keepInventory in effect nothing changes. Otherwise,
     * when {@code settings} has protection lost on death, each protected item of {@code kept} is replaced by what
     * {@code clear} gives for it. Then {@code room} is asked once, and the protected items of {@code loose}, the
     * items the death loses that are no drops, are added in order to the end of {@code kept} up to that number, as
     * {@code clear} gives them when protection is lost on death and unchanged otherwise. The protected loose items
     * past that number are left to drop, unchanged. {@code loose} itself is not changed: the caller takes each item
     * at a returned index out of its place.
     *
     * @param kept the items the server keeps for the player
     * @param loose the items the death loses that are no drops, {@code null} for an empty place
     * @param room the number of loose items the server can still place in the inventory, as {@link #room} gives it
     *     for the kept items after they lose their protection
     * @param keepInventory whether the death keeps the inventory
     * @param settings the protection crystal settings in effect
     * @param isProtected whether a protection crystal protects an item
     * @param clear gives an item without its protection
     * @param <I> the type of an item stack
     * @return the indices in {@code loose} of the protected items kept and of those left to drop
     */
    public static <I> Settled settle(List<I> kept, List<? extends @Nullable I> loose, IntSupplier room,
                                     boolean keepInventory, ProtectionCrystalSettings settings,
                                     Predicate<? super I> isProtected, UnaryOperator<I> clear) {
        if (keepInventory) {
            return new Settled(List.of(), List.of());
        }
        boolean loseOnDeath = settings.loseOnDeath();
        if (loseOnDeath) {
            for (int index = 0; index < kept.size(); index++) {
                I item = kept.get(index);
                if (isProtected.test(item)) {
                    kept.set(index, clear.apply(item));
                }
            }
        }
        int free = room.getAsInt();
        List<Integer> taken = new ArrayList<>();
        List<Integer> dropped = new ArrayList<>();
        for (int index = 0; index < loose.size(); index++) {
            I item = loose.get(index);
            if (item == null || !isProtected.test(item)) {
                continue;
            }
            if (taken.size() < free) {
                kept.add(loseOnDeath ? clear.apply(item) : item);
                taken.add(index);
            } else {
                dropped.add(index);
            }
        }
        return new Settled(taken, dropped);
    }
}
