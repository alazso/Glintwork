package so.alaz.glintwork.ce;

import java.util.function.BooleanSupplier;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;

/**
 * Starts the sweep of a player after the finalize: at a join, when a container opens, when an inventory closes,
 * and when the player picks up, selects or uses an item that is still to be converted. Changes no event.
 */
public final class CeFinalizeListener implements Listener {

    private final CeSweeps sweeps;
    private final CeConversion conversion;
    private final BooleanSupplier finalized;

    /**
     * @param sweeps converts the items of a player
     * @param conversion says whether an item is still to be converted
     * @param finalized whether the import is finalized, asked at each event
     */
    public CeFinalizeListener(CeSweeps sweeps, CeConversion conversion, BooleanSupplier finalized) {
        this.sweeps = sweeps;
        this.conversion = conversion;
        this.finalized = finalized;
    }

    /** Sweeps the player who joined. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onJoin(PlayerJoinEvent event) {
        if (finalized.getAsBoolean()) {
            sweeps.own(event.getPlayer());
        }
    }

    /** Sweeps a container a player opened, or the player when the player's own ender chest opened. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOpen(InventoryOpenEvent event) {
        if (!finalized.getAsBoolean() || !(event.getPlayer() instanceof Player player)) {
            return;
        }
        Inventory top = event.getInventory();
        if (top.equals(player.getEnderChest())) {
            sweeps.own(player);
        } else {
            sweeps.opened(player, top);
        }
    }

    /** Ends the sweep of the container that closed and sweeps the player. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onClose(InventoryCloseEvent event) {
        if (finalized.getAsBoolean() && event.getPlayer() instanceof Player player) {
            sweeps.closed(player);
        }
    }

    /** Sweeps a player who picks up an item that is still to be converted. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (finalized.getAsBoolean() && event.getEntity() instanceof Player player
            && conversion.pending(event.getItem().getItemStack())) {
            sweeps.own(player);
        }
    }

    /** Sweeps a player who selects an item that is still to be converted. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHeld(PlayerItemHeldEvent event) {
        if (finalized.getAsBoolean()
            && conversion.pending(event.getPlayer().getInventory().getItem(event.getNewSlot()))) {
            sweeps.own(event.getPlayer());
        }
    }

    /** Sweeps a player who clicks with an item that is still to be converted, also when the click is cancelled. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onInteract(PlayerInteractEvent event) {
        if (finalized.getAsBoolean() && conversion.pending(event.getItem())) {
            sweeps.own(event.getPlayer());
        }
    }

    /** Ends the sweep of a player who left. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        if (finalized.getAsBoolean()) {
            sweeps.left(event.getPlayer());
        }
    }
}
