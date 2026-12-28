package so.alaz.glintwork.api;

import java.util.List;
import org.bukkit.inventory.EquipmentSlot;

/** The Glintwork enchantments of one entity's hands and armor, read at one moment. Implemented by Glintwork. */
public interface ActiveEnchantments {

    /**
     * Every enchantment of the six slots, active or not: slot by slot in the order HEAD, CHEST, LEGS, FEET, HAND,
     * OFF_HAND, and within a slot in the order the item holds them.
     */
    List<SlotEnchantment> all();

    /** The entries of {@link #all()} that act. */
    List<SlotEnchantment> active();

    /** The entries of {@link #all()} in {@code slot}; empty for a slot other than the six. */
    List<SlotEnchantment> slot(EquipmentSlot slot);

    /**
     * The level {@code id} acts at for this entity: the highest level among the active entries of {@code id}, or 0
     * when none acts. The engine runs an enchantment once, at that level, however many items hold it.
     */
    int level(String id);
}
