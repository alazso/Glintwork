package so.alaz.glintwork.engine;

import java.util.List;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.item.StoredEnchant;

/**
 * The enchantments of one item that take part in a trigger.
 *
 * @param slot the slot the item is in, or {@code null} when it is not worn, as for a projectile
 * @param enchants the enchantments, inactive ones included
 */
public record Held(@Nullable Slot slot, List<StoredEnchant> enchants) {

    /** Copies the list. */
    public Held {
        enchants = List.copyOf(enchants);
    }
}
