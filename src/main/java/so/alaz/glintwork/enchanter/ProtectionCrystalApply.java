package so.alaz.glintwork.enchanter;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.ProtectionCrystalSettings;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Goods;
import so.alaz.glintwork.hook.SlotGoods;
import so.alaz.glintwork.hook.Slots;
import so.alaz.glintwork.item.ItemState;

/**
 * Uses the protection crystal on the cursor of a player on the item the player clicked: decides what the click
 * does, runs the exchange that takes one crystal and puts the protected item in its slot, and tells the player how
 * it ended. A player has one exchange in flight at a time.
 *
 * @param <I> the type of an item stack
 */
public final class ProtectionCrystalApply<I> {

    /** The name of the exchange in the log. */
    public static final String KIND = "protection-crystal";

    private final Supplier<ProtectionCrystalSettings> settings;
    private final RandomGenerator random;
    private final BiFunction<I, ItemState, @Nullable I> change;
    private final InPlaceExchange<ProtectionCrystalNotice> exchange;

    /** What a click with a protection crystal on the cursor does. */
    public enum Outcome {
        /** The crystal does not concern the item, and the click stays an ordinary click. */
        PASS,
        /** The crystal does not go on the item. The player is told, and the click stays an ordinary click. */
        MISSED,
        /** The crystal is not used on the item. Nothing changes and nothing is used up. */
        REFUSED,
        /** One crystal is used up and the item stays as it was: the success chance failed. */
        FAILED,
        /** One crystal is used up and the item is protected. */
        APPLIED
    }

    /**
     * The clicked item.
     *
     * @param book whether the item is an enchantment book
     * @param token whether the item is a dust, lost book, scroll, crystal or other token that is no book
     * @param amount the size of the stack
     * @param own whether the item is in the inventory of the player who clicked
     * @param enchantable whether the item is of a type an item group holds
     * @param state what Glintwork keeps on the item, or {@code null} when the item holds data of a newer schema
     */
    public record Target(boolean book, boolean token, int amount, boolean own, boolean enchantable,
                         @Nullable ItemState state) {
    }

    /**
     * The decision.
     *
     * @param outcome what happens
     * @param next the state of the item afterwards, for {@link Outcome#APPLIED}, else {@code null}
     * @param message the key of the message for the player, or {@code null} for {@link Outcome#PASS},
     *     {@link Outcome#FAILED} and {@link Outcome#APPLIED}
     */
    public record Plan(Outcome outcome, @Nullable ItemState next, @Nullable String message) {

        /** Whether the plan uses up one crystal. */
        public boolean uses() {
            return outcome == Outcome.APPLIED || outcome == Outcome.FAILED;
        }

        /**
         * Whether the click is cancelled. A refusal in the creative inventory is not: the server answers a
         * cancelled creative click by emptying the cursor of the client, which holds the only copy of the crystal.
         *
         * @param creativeClick whether the click was made in the creative inventory
         */
        public boolean cancels(boolean creativeClick) {
            return uses() || outcome == Outcome.REFUSED && !creativeClick;
        }
    }

    /**
     * @param settings gives the protection crystal settings in effect
     * @param random draws whether a crystal succeeds
     * @param change gives a copy of the item a plan applies to with the state the plan leaves, or {@code null}
     *     when the item cannot be changed
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the exchange in flight of each player
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     */
    public ProtectionCrystalApply(Supplier<ProtectionCrystalSettings> settings, RandomGenerator random,
                                  BiFunction<I, ItemState, @Nullable I> change,
                                  Function<Exchange, CompletableFuture<ExchangeResult>> exchanges,
                                  PurchaseGuard guard,
                                  BiFunction<UUID, ProtectionCrystalNotice, CompletableFuture<?>> tell,
                                  BiConsumer<String, Throwable> errors) {
        this.settings = settings;
        this.random = random;
        this.change = change;
        this.exchange = new InPlaceExchange<>(KIND, exchanges, guard, tell, errors, ProtectionCrystalNotice::error);
    }

    /**
     * Whether the item on the cursor is used as a protection crystal. An item that is a crystal and also a book, a
     * dust, a scroll or a scrambler is not: it is used as that.
     *
     * @param crystal whether the item on the cursor is a protection crystal
     * @param other whether the item on the cursor is also a book, a dust, a scroll or a scrambler
     */
    public static boolean uses(boolean crystal, boolean other) {
        return crystal && !other;
    }

    /**
     * Whether the player is told to try again: the click {@code plan} decided is cancelled, and {@link #apply}
     * did nothing with it because the player has an exchange in flight.
     *
     * @param creativeClick whether the click was made in the creative inventory
     * @param applied what {@link #apply} gave for the plan
     */
    public static boolean busy(Plan plan, boolean creativeClick, boolean applied) {
        return !applied && plan.cancels(creativeClick);
    }

    /** {@link #plan(Target, boolean, ProtectionCrystalSettings, RandomGenerator)} with the settings in effect. */
    public Plan plan(Target target, boolean creativeClick) {
        return plan(target, creativeClick, settings.get(), random);
    }

    /**
     * What a click with a protection crystal on the cursor does to {@code target}.
     *
     * <p>A crystal clicked on a token that is no book passes. Outside the inventory of the player, a click that is
     * not in the creative inventory misses when the item has a Glintwork enchantment or a protection, and passes
     * otherwise. A crystal clicked on a book misses, and so does a crystal on an item of a type no item group holds
     * and without a Glintwork enchantment. Every other click is refused in the creative inventory, on a stack, on
     * an item with data of a newer schema and on an item a crystal protects already.
     *
     * <p>Any other click uses up one crystal. Below a success percent of 100 one draw decides: a draw under the
     * percent protects the item, and any other leaves it as it was.
     *
     * @param creativeClick whether the click was made in the creative inventory
     * @param random draws a number from 0 to 99; asked only for a click that uses up a crystal while the success
     *     percent is below 100
     */
    public static Plan plan(Target target, boolean creativeClick, ProtectionCrystalSettings settings,
                            RandomGenerator random) {
        ItemState state = target.state();
        if (target.token() && !target.book()) {
            return pass();
        }
        boolean enchanted = state != null && !state.enchants().isEmpty();
        if (!target.own() && !creativeClick) {
            return enchanted || state != null && (state.whiteScroll() || state.crystal())
                ? missed("protection-crystal.refused.other-inventory") : pass();
        }
        if (target.book()) {
            return missed("protection-crystal.refused.book");
        }
        if (!target.enchantable() && !enchanted) {
            return missed("protection-crystal.refused.not-enchantable");
        }
        if (creativeClick) {
            return refused("protection-crystal.refused.creative");
        }
        if (target.amount() != 1) {
            return refused("protection-crystal.refused.stacked-item");
        }
        if (state == null) {
            return refused("protection-crystal.refused.newer");
        }
        if (state.crystal()) {
            return refused("protection-crystal.refused.protected");
        }
        if (settings.success() < 100 && random.nextInt(100) >= settings.success()) {
            return new Plan(Outcome.FAILED, null, null);
        }
        return new Plan(Outcome.APPLIED, state.withCrystal(true), null);
    }

    private static Plan pass() {
        return new Plan(Outcome.PASS, null, null);
    }

    private static Plan missed(String message) {
        return new Plan(Outcome.MISSED, null, message);
    }

    private static Plan refused(String message) {
        return new Plan(Outcome.REFUSED, null, message);
    }

    /**
     * Carries out {@code plan} for {@code holder}. Call it on the thread of the player, in the click. A plan that
     * applies takes one crystal from the cursor and puts the protected item in {@code slot}, and a plan that fails
     * takes one crystal and leaves the item in its slot, each as one exchange: nothing changes unless the cursor
     * holds {@code cursor} and the slot holds {@code clicked}. A plan that misses or refuses tells the player why
     * and changes nothing, and a plan that passes does nothing. The hold of the player ends when the notice is
     * delivered, or when it cannot be handed over. Never throws.
     *
     * @param slot the slot of the item, as {@link Slots} counts it
     * @param clicked the stack the slot holds
     * @param cursor the stack on the cursor
     * @param plan what {@link #plan} decided for them
     * @return {@code false} when the plan passes or the player has an exchange in flight, so that nothing was done
     */
    public boolean apply(LostBookOpen.Holder<I> holder, int slot, I clicked, I cursor, Plan plan) {
        if (plan.outcome() == Outcome.PASS) {
            return false;
        }
        return exchange.run(holder.id(), holder.name(), () -> {
            if (!plan.uses()) {
                return InPlaceExchange.Step.stop(ProtectionCrystalNotice.refused(plan));
            }
            ItemState next = plan.next();
            I result = next == null ? clicked : change.apply(clicked, next);
            if (result == null) {
                return InPlaceExchange.Step.stop(ProtectionCrystalNotice.unchanged());
            }
            Goods goods = SlotGoods.of(holder.slots()).take(Slots.CURSOR, cursor, 1).replace(slot, clicked, result)
                .build();
            return InPlaceExchange.Step.exchange(goods, ended -> ProtectionCrystalNotice.applied(ended, plan));
        });
    }
}
