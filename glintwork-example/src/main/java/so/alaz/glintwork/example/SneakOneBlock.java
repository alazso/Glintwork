package so.alaz.glintwork.example;

import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import so.alaz.glintwork.api.event.EnchantmentMassBreakEvent;

/** A sneaking player breaks one block at a time: Blast, VeinMiner, TreeFeller and Harvester take no more. */
final class SneakOneBlock implements Listener {

    @EventHandler(ignoreCancelled = true)
    public void onMassBreak(EnchantmentMassBreakEvent event) {
        if (event.getPlayer().isSneaking()) {
            event.setCancelled(true);
        }
    }
}
