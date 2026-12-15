package so.alaz.glintwork.engine.bukkit;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Projectile;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.item.ItemData;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;

/**
 * The enchantments of the item that launched a projectile, kept on the projectile under {@code glintwork:shot}
 * so that they still apply when the shooter has switched items.
 */
final class ShotData {

    private static final NamespacedKey SHOT = new NamespacedKey(ItemData.NAMESPACE, "shot");

    private ShotData() {
    }

    static void write(Projectile projectile, List<StoredEnchant> enchants) {
        if (enchants.isEmpty()) {
            return;
        }
        PersistentDataContainer data = projectile.getPersistentDataContainer();
        PersistentDataContainer shot = data.getAdapterContext().newPersistentDataContainer();
        enchants.forEach(stored -> shot.set(new NamespacedKey(ItemData.NAMESPACE, stored.id()),
            PersistentDataType.INTEGER, stored.level()));
        data.set(SHOT, PersistentDataType.TAG_CONTAINER, shot);
    }

    static List<StoredEnchant> read(Projectile projectile, EnchantmentRegistry registry) {
        PersistentDataContainer shot = projectile.getPersistentDataContainer().get(SHOT, PersistentDataType.TAG_CONTAINER);
        if (shot == null) {
            return List.of();
        }
        Map<String, Integer> levels = new TreeMap<>();
        for (NamespacedKey key : shot.getKeys()) {
            Integer level = shot.get(key, PersistentDataType.INTEGER);
            if (level != null && level >= 1) {
                levels.put(key.getKey(), level);
            }
        }
        return StoredEnchant.of(new ItemState(levels, 0, false, false), registry);
    }
}
