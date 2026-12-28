package so.alaz.glintwork.example;

import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import so.alaz.glintwork.api.event.EnchantmentActivateEvent;

/** The enchantments each player switched off with /disenchant toggle; they do not act for that player. */
final class Switches implements Listener {

    private final Map<UUID, Set<String>> off = new ConcurrentHashMap<>();

    /** Switches {@code id} off for {@code player}, or on when it is off, and answers whether it is off now. */
    boolean toggle(UUID player, String id) {
        Set<String> ids = off.computeIfAbsent(player, key -> ConcurrentHashMap.newKeySet());
        if (ids.remove(id)) {
            return false;
        }
        ids.add(id);
        return true;
    }

    @EventHandler(ignoreCancelled = true)
    public void onActivate(EnchantmentActivateEvent event) {
        Set<String> ids = off.get(event.getActor().getUniqueId());
        if (ids != null && ids.contains(event.getEnchantment())) {
            event.setCancelled(true);
        }
    }
}
