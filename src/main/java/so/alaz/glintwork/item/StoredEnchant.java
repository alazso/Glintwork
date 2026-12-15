package so.alaz.glintwork.item;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;

/**
 * One enchantment an item holds, with the definition in effect for it.
 *
 * @param id the stored id
 * @param level the stored level
 * @param definition the definition, or {@code null} when no file defines the id
 * @param inactive why the enchantment does nothing, or {@code null} when it is active
 */
public record StoredEnchant(String id, int level, @Nullable EnchantmentDefinition definition,
                            @Nullable Inactive inactive) {

    /** Why a stored enchantment does nothing. */
    public enum Inactive {
        /** No definition file has the id. */
        MISSING,
        /** The definition has {@code enabled: false}. */
        DISABLED
    }

    /** Whether the enchantment takes part in anything. */
    public boolean active() {
        return inactive == null;
    }

    /** The definition of an active enchantment. */
    public Optional<EnchantmentDefinition> activeDefinition() {
        return active() ? Optional.ofNullable(definition) : Optional.empty();
    }

    /** Every enchantment of {@code state}, in its order, matched against {@code registry}. */
    public static List<StoredEnchant> of(ItemState state, EnchantmentRegistry registry) {
        List<StoredEnchant> stored = new ArrayList<>();
        state.enchants().forEach((id, level) -> {
            EnchantmentDefinition definition = registry.find(id).orElse(null);
            Inactive inactive = definition == null ? Inactive.MISSING
                : definition.enabled() ? null : Inactive.DISABLED;
            stored.add(new StoredEnchant(id, level, definition, inactive));
        });
        return stored;
    }
}
