package so.alaz.glintwork.item;

import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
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
import so.alaz.glintwork.enchanter.DustApply;

/**
 * Uses a dust held on the cursor on the book it is clicked on. The click is the one that applies a book: see
 * {@link BookListener#swaps}. An item on the cursor that is also a book is left to {@link BookListener}. Does
 * nothing on standby, and for a click another plugin cancelled before {@link EventPriority#HIGHEST}.
 */
public final class DustListener implements Listener {

    private final DustItems dusts;
    private final BookItems books;
    private final BooleanSupplier standby;
    private final Applying applying;

    /** Carries out what a click with a dust does. */
    @FunctionalInterface
    public interface Applying {

        /**
         * Carries out {@code plan}. Called on the thread of the player, inside the click event.
         *
         * @param slot the index of the clicked stack in its inventory
         * @param clicked a copy of the clicked stack
         * @param cursor a copy of the stack on the cursor
         * @param dust the dust the cursor holds
         * @param book the book the clicked stack is, or {@code null}
         */
        void apply(Player player, int slot, ItemStack clicked, ItemStack cursor, Dust dust, @Nullable Book book,
                   DustApply.Plan plan);
    }

    /**
     * @param dusts reads the dust an item is
     * @param books reads the book an item is
     * @param standby whether Glintwork stands by
     * @param applying carries out a plan
     */
    public DustListener(DustItems dusts, BookItems books, BooleanSupplier standby, Applying applying) {
        this.dusts = Objects.requireNonNull(dusts, "dusts");
        this.books = Objects.requireNonNull(books, "books");
        this.standby = Objects.requireNonNull(standby, "standby");
        this.applying = Objects.requireNonNull(applying, "applying");
    }

    /** Uses the dust on the cursor on the clicked book, and cancels the click of a use or a refusal. */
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
        Optional<Dust> dust = dusts.read(cursor);
        if (clicked == null || clicked.isEmpty()
            || !DustApply.uses(dust.isPresent(), books.read(cursor).isPresent())) {
            return;
        }
        Book book = books.read(clicked).orElse(null);
        DustApply.Plan plan = DustApply.plan(dust.get(), new DustApply.Target(book, clicked.getAmount(),
            dusts.read(clicked).isPresent(), inventory.equals(player.getInventory())), click == ClickType.CREATIVE,
            !books.sure());
        if (plan.cancels(click == ClickType.CREATIVE)) {
            event.setCancelled(true);
        }
        applying.apply(player, event.getSlot(), clicked.clone(), cursor.clone(), dust.get(), book, plan);
    }
}
