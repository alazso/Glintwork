package so.alaz.glintwork.gui;

import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.Action;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EquipmentSlot;
import so.alaz.glintwork.config.ShopSettings;
import so.alaz.glintwork.enchanter.PurchaseGuard;

/** Opens the shop in place of an enchanting table, and ends the hold of a player who leaves. */
public final class ShopTableListener implements Listener {

    private final Supplier<ShopSettings> settings;
    private final BooleanSupplier standby;
    private final ShopOpener opener;
    private final PurchaseGuard guard;

    /**
     * @param settings the shop settings in effect, read at each click
     * @param standby whether Glintwork stands by
     * @param opener opens the shop
     * @param guard holds the purchase in flight of each player
     */
    public ShopTableListener(Supplier<ShopSettings> settings, BooleanSupplier standby, ShopOpener opener,
                             PurchaseGuard guard) {
        this.settings = settings;
        this.standby = standby;
        this.opener = opener;
        this.guard = guard;
    }

    /**
     * Cancels a right click of the main hand on an enchanting table and opens the shop, when the setting is on,
     * the player does not sneak and has the permission, and Glintwork does not stand by. Any other click is left
     * as it is.
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        Block block = event.getClickedBlock();
        Player player = event.getPlayer();
        if (!settings.get().enchantingTable() || event.getAction() != Action.RIGHT_CLICK_BLOCK
            || event.getHand() != EquipmentSlot.HAND || block == null
            || block.getType() != Material.ENCHANTING_TABLE || event.useInteractedBlock() == Event.Result.DENY
            || player.isSneaking() || standby.getAsBoolean() || !player.hasPermission(ShopOpener.PERMISSION)) {
            return;
        }
        event.setCancelled(true);
        opener.open(player);
    }

    /** Ends the hold of the player who left. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        guard.forget(event.getPlayer().getUniqueId());
    }
}
