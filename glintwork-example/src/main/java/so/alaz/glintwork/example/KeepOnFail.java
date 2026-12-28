package so.alaz.glintwork.example;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import so.alaz.glintwork.api.event.EnchantmentDestroyEvent;

/**
 * A failed book never destroys, strips, unprotects or takes a place of the limit of the item of a player with
 * disenchanter.keep.
 */
final class KeepOnFail implements Listener {

    @EventHandler(ignoreCancelled = true)
    public void onDestroy(EnchantmentDestroyEvent event) {
        Player player = event.getPlayer();
        if (player != null && player.hasPermission("disenchanter.keep")) {
            event.setCancelled(true);
        }
    }
}
