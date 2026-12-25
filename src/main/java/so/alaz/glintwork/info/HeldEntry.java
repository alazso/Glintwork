package so.alaz.glintwork.info;

import java.util.Objects;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.EnchantmentDefinition;

/**
 * One enchantment of the list of the held item.
 *
 * @param id the id of the enchantment
 * @param definition the definition in effect, or {@code null} when no file has the id
 * @param mark what the enchantment is to the item
 * @param level the level the item holds it at, or 0 when the item does not hold it
 * @param other the id of the enchantment on the item in its way, for {@link HeldMark#STUCK_CONFLICT} and
 *     {@link HeldMark#CONFLICT}, else {@code null}
 */
public record HeldEntry(String id, @Nullable EnchantmentDefinition definition, HeldMark mark, int level,
                        @Nullable String other) {

    /** Checks the id and the mark. */
    public HeldEntry {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(mark, "mark");
    }
}
