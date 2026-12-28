package so.alaz.glintwork.api;

import org.bukkit.inventory.EquipmentSlot;
import org.jspecify.annotations.Nullable;

/** One enchantment an item in one slot of an entity stores, with whether it acts there. Implemented by Glintwork. */
public interface SlotEnchantment extends StoredEnchantment {

    /** The slot of the item: HAND, OFF_HAND, HEAD, CHEST, LEGS or FEET. */
    EquipmentSlot slot();

    /** Why the enchantment does not act there, or {@code null} when it acts. */
    @Nullable InactiveReason inactiveReason();

    /** Whether the enchantment acts there: {@link #inactiveReason()} is {@code null}. */
    default boolean isActive() {
        return inactiveReason() == null;
    }
}
