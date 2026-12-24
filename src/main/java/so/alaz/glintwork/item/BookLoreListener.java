package so.alaz.glintwork.item;

import java.util.UUID;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Keeps the lore of the enchantment books a player sees in line with {@code books.chances}: the books in the
 * inventory and the ender chest of the player at a join, when a menu or a container opens, when an inventory
 * closes and after the player picks up or selects a book, and the books of a container the player opens. Changes
 * no event.
 */
public final class BookLoreListener implements Listener {

    private final UnaryOperator<@Nullable ItemStack> refreshed;
    private final BooleanSupplier standby;
    private final Predicate<UUID> busy;
    private final Predicate<Inventory> container;
    private final BiConsumer<Player, Runnable> later;

    /**
     * @param refreshed gives a copy of a book item with the lore in effect, or {@code null} for an item that is
     *     left as it is
     * @param standby whether Glintwork stands by
     * @param busy whether a player has an exchange in flight, during which no item of the player is changed
     * @param container whether the books of an inventory a player opened are looked at
     * @param later runs a task on the thread of a player, after the event
     */
    public BookLoreListener(UnaryOperator<@Nullable ItemStack> refreshed, BooleanSupplier standby,
                            Predicate<UUID> busy, Predicate<Inventory> container,
                            BiConsumer<Player, Runnable> later) {
        this.refreshed = refreshed;
        this.standby = standby;
        this.busy = busy;
        this.container = container;
        this.later = later;
    }

    /** Looks at the inventory and the ender chest of {@code player}. Call it on the thread of the player. */
    public void own(Player player) {
        if (idle(player)) {
            return;
        }
        look(player.getInventory());
        look(player.getEnderChest());
    }

    private boolean idle(Player player) {
        return standby.getAsBoolean() || busy.test(player.getUniqueId());
    }

    private void look(Inventory inventory) {
        for (int slot = 0; slot < inventory.getSize(); slot++) {
            ItemStack changed = refreshed.apply(inventory.getItem(slot));
            if (changed != null) {
                inventory.setItem(slot, changed);
            }
        }
    }

    /** Looks at the books of the player who joined. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        own(event.getPlayer());
    }

    /** Looks at the books of the player and of the container the player opened. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (!(event.getPlayer() instanceof Player player) || idle(player)) {
            return;
        }
        own(player);
        Inventory top = event.getInventory();
        if (container.test(top)) {
            look(top);
        }
    }

    /** Looks at the books of the player who closed an inventory. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        if (event.getPlayer() instanceof Player player) {
            own(player);
        }
    }

    /** Looks at the books of a player after the player picked up a book whose lore is to change. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player && !standby.getAsBoolean()
            && refreshed.apply(event.getItem().getItemStack()) != null) {
            later.accept(player, () -> own(player));
        }
    }

    /** Looks at the books of a player who selects a book whose lore is to change. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        Player player = event.getPlayer();
        if (!idle(player) && refreshed.apply(player.getInventory().getItem(event.getNewSlot())) != null) {
            own(player);
        }
    }
}
