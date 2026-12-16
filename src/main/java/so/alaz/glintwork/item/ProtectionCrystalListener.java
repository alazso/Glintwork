package so.alaz.glintwork.item;

import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.enchanter.ProtectionCrystalApply;

/**
 * Uses a protection crystal held on the cursor on the item it is clicked on. The click is the one that applies a
 * book: see {@link BookListener#swaps}. An item on the cursor that is also a book, a dust, a scroll or a scrambler
 * is left to their listeners. Does nothing on standby, and for a click another plugin cancelled before
 * {@link EventPriority#HIGHEST}.
 */
public final class ProtectionCrystalListener implements Listener {

    private final ProtectionCrystalItems crystals;
    private final Predicate<@Nullable ItemStack> books;
    private final Predicate<@Nullable ItemStack> other;
    private final Predicate<@Nullable ItemStack> token;
    private final Predicate<ItemStack> enchantable;
    private final BooleanSupplier standby;
    private final Planner planner;
    private final Applying applying;
    private final Consumer<Player> busy;

    /** Decides what a click with a protection crystal does. */
    @FunctionalInterface
    public interface Planner {

        /**
         * What a click with a protection crystal on the cursor does to {@code target}.
         *
         * @param creativeClick whether the click was made in the creative inventory
         */
        ProtectionCrystalApply.Plan plan(ProtectionCrystalApply.Target target, boolean creativeClick);
    }

    /** Carries out what a click with a protection crystal does. */
    @FunctionalInterface
    public interface Applying {

        /**
         * Carries out {@code plan}. Called on the thread of the player, inside the click event.
         *
         * @param slot the index of the clicked stack in its inventory
         * @param clicked a copy of the clicked stack
         * @param cursor a copy of the stack on the cursor
         * @return {@code false} when nothing was done: the plan passes or the player has an exchange in flight
         */
        boolean apply(Player player, int slot, ItemStack clicked, ItemStack cursor, ProtectionCrystalApply.Plan plan);
    }

    /**
     * @param crystals reads whether an item is a protection crystal and the state of the clicked item
     * @param books whether an item is an enchantment book
     * @param other whether an item is a book, a dust, a scroll or a scrambler, which a crystal on the cursor is not
     *     used as
     * @param token whether an item is a book, dust, lost book, scroll, crystal or other token
     * @param enchantable whether an item is of a type an item group holds
     * @param standby whether Glintwork stands by
     * @param planner decides what a click does
     * @param applying carries out a plan
     * @param busy tells a player that a crystal was not used because an exchange of theirs is in flight
     */
    public ProtectionCrystalListener(ProtectionCrystalItems crystals, Predicate<@Nullable ItemStack> books,
                                     Predicate<@Nullable ItemStack> other, Predicate<@Nullable ItemStack> token,
                                     Predicate<ItemStack> enchantable, BooleanSupplier standby, Planner planner,
                                     Applying applying, Consumer<Player> busy) {
        this.crystals = Objects.requireNonNull(crystals, "crystals");
        this.books = Objects.requireNonNull(books, "books");
        this.other = Objects.requireNonNull(other, "other");
        this.token = Objects.requireNonNull(token, "token");
        this.enchantable = Objects.requireNonNull(enchantable, "enchantable");
        this.standby = Objects.requireNonNull(standby, "standby");
        this.planner = Objects.requireNonNull(planner, "planner");
        this.applying = Objects.requireNonNull(applying, "applying");
        this.busy = Objects.requireNonNull(busy, "busy");
    }

    /**
     * Uses the protection crystal on the cursor on the clicked item, and cancels the click of a use or a refusal.
     * The player is told to try again when such a click finds an exchange of theirs in flight.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onClick(InventoryClickEvent event) {
        ClickType click = event.getClick();
        Inventory inventory = event.getClickedInventory();
        if (standby.getAsBoolean() || !(event.getWhoClicked() instanceof Player player) || inventory == null
            || event.getSlotType() == InventoryType.SlotType.RESULT || !BookListener.swaps(click, event.getAction())) {
            return;
        }
        ItemStack cursor = event.getCursor();
        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.isEmpty()
            || !ProtectionCrystalApply.uses(crystals.is(cursor), other.test(cursor))) {
            return;
        }
        boolean isBook = books.test(clicked);
        ProtectionCrystalApply.Target target = new ProtectionCrystalApply.Target(isBook,
            !isBook && token.test(clicked), clicked.getAmount(), inventory.equals(player.getInventory()),
            enchantable.test(clicked), crystals.state(clicked));
        boolean creative = click == ClickType.CREATIVE;
        ProtectionCrystalApply.Plan plan = planner.plan(target, creative);
        if (plan.cancels(creative)) {
            event.setCancelled(true);
        }
        boolean applied = applying.apply(player, event.getSlot(), clicked.clone(), cursor.clone(), plan);
        if (ProtectionCrystalApply.busy(plan, creative, applied)) {
            busy.accept(player);
        }
    }
}
