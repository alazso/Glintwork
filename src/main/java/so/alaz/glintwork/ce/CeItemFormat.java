package so.alaz.glintwork.ce;

import java.util.List;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import so.alaz.glintwork.item.ForeignFormat;

/** The data CrazyEnchantments keeps on an enchanted item. */
public final class CeItemFormat implements ForeignFormat {

    /** The namespace of every CrazyEnchantments key. */
    public static final String NAMESPACE = "crazyenchantments";

    static final NamespacedKey ENCHANTS = new NamespacedKey(NAMESPACE, "crazyenchants");
    static final NamespacedKey SLOTS = new NamespacedKey(NAMESPACE, "limit_reducer");
    static final NamespacedKey WHITE_SCROLL = new NamespacedKey(NAMESPACE, "white_scroll_protection");
    static final NamespacedKey CRYSTAL = new NamespacedKey(NAMESPACE, "isprotected");
    private static final List<NamespacedKey> STATE_KEYS = List.of(ENCHANTS, SLOTS, WHITE_SCROLL, CRYSTAL);

    @Override
    public void clear(PersistentDataContainer data) {
        STATE_KEYS.forEach(data::remove);
    }
}
