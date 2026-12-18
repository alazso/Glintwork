package so.alaz.glintwork.mechanic.bukkit;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerItemDamageEvent;
import so.alaz.glintwork.mechanic.Spared;

/**
 * Cancels the damage to the main-hand tool of a player while a mining effect breaks a block with
 * {@code durability: once}. The event names no slot, so the damaged item is compared with the main hand.
 */
public final class WearGuard implements Listener {

    /** Cancels the damage when the player is covered and the item is the one in the main hand. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(PlayerItemDamageEvent event) {
        if (Spared.covers(event.getPlayer().getUniqueId())
            && event.getItem().equals(event.getPlayer().getInventory().getItemInMainHand())) {
            event.setCancelled(true);
        }
    }
}
