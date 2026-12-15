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
import so.alaz.glintwork.enchanter.ScramblerApply;

/**
 * Uses a scrambler held on the cursor on the book it is clicked on. The click is the one that applies a book: see
 * {@link BookListener#swaps}. An item on the cursor that is also a book, a dust or a scroll is left to their
 * listeners. Does nothing on standby, and for a click another plugin cancelled before
 * {@link EventPriority#HIGHEST}.
 */
public final class ScramblerListener implements Listener {

    private final ScramblerItems scramblers;
    private final BookItems books;
    private final DustItems dusts;
    private final ScrollItems scrolls;
    private final Predicate<@Nullable ItemStack> token;
    private final BooleanSupplier standby;
    private final Planner planner;
    private final Applying applying;
    private final Consumer<Player> busy;

    /** Decides what a click with a scrambler does. */
    @FunctionalInterface
    public interface Planner {

        /**
         * What a click with a scrambler on the cursor does to {@code target}.
         *
         * @param creativeClick whether the click was made in the creative inventory
         */
        ScramblerApply.Plan plan(ScramblerApply.Target target, boolean creativeClick);
    }

    /** Carries out what a click with a scrambler does. */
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
        boolean apply(Player player, int slot, ItemStack clicked, ItemStack cursor, ScramblerApply.Plan plan);
    }

    /**
     * @param scramblers reads whether an item is a scrambler and whether the clicked item is enchanted
     * @param books reads the book an item is
     * @param dusts reads the dust an item is
     * @param scrolls reads the scroll an item is
     * @param token whether an item is a book, dust, lost book, scroll, scrambler or other token
     * @param standby whether Glintwork stands by
     * @param planner decides what a click does
     * @param applying carries out a plan
     * @param busy tells a player that a scrambler was not used because an exchange of theirs is in flight
     */
    public ScramblerListener(ScramblerItems scramblers, BookItems books, DustItems dusts, ScrollItems scrolls,
                             Predicate<@Nullable ItemStack> token, BooleanSupplier standby, Planner planner,
                             Applying applying, Consumer<Player> busy) {
        this.scramblers = Objects.requireNonNull(scramblers, "scramblers");
        this.books = Objects.requireNonNull(books, "books");
        this.dusts = Objects.requireNonNull(dusts, "dusts");
        this.scrolls = Objects.requireNonNull(scrolls, "scrolls");
        this.token = Objects.requireNonNull(token, "token");
        this.standby = Objects.requireNonNull(standby, "standby");
        this.planner = Objects.requireNonNull(planner, "planner");
        this.applying = Objects.requireNonNull(applying, "applying");
        this.busy = Objects.requireNonNull(busy, "busy");
    }

    /**
     * Uses the scrambler on the cursor on the clicked book, and cancels the click of a use or a refusal. The
     * player is told to try again when such a click finds an exchange of theirs in flight.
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
        if (clicked == null || clicked.isEmpty() || !ScramblerApply.uses(scramblers.is(cursor),
            books.read(cursor).isPresent() || dusts.read(cursor).isPresent() || scrolls.read(cursor).isPresent())) {
            return;
        }
        Book book = books.read(clicked).orElse(null);
        ScramblerApply.Target target = new ScramblerApply.Target(book, book == null && token.test(clicked),
            clicked.getAmount(), inventory.equals(player.getInventory()), scramblers.marked(clicked));
        boolean creative = click == ClickType.CREATIVE;
        ScramblerApply.Plan plan = planner.plan(target, creative);
        if (plan.cancels(creative)) {
            event.setCancelled(true);
        }
        boolean applied = applying.apply(player, event.getSlot(), clicked.clone(), cursor.clone(), plan);
        if (ScramblerApply.busy(plan, creative, applied)) {
            busy.accept(player);
        }
    }
}
