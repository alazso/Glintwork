package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;

class StoredEnchantTest {

    private static EnchantmentDefinition definition(String id, boolean enabled) {
        return new EnchantmentDefinition(id, enabled, 3, Set.of("sword"), Set.of(), Set.of(), Set.of(), List.of(), List.of(),
            null);
    }

    @Test
    void aMissingOrDisabledDefinitionLeavesTheEnchantmentStoredAndInactive() {
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(definition("viper", true),
            definition("cactus", false)));
        ItemState state = ItemState.EMPTY.with("viper", 2).with("cactus", 1).with("gone", 4);

        List<StoredEnchant> stored = StoredEnchant.of(state, registry);

        assertThat(stored).extracting(StoredEnchant::id).containsExactly("viper", "cactus", "gone");
        assertThat(stored).extracting(StoredEnchant::level).containsExactly(2, 1, 4);
        assertThat(stored).extracting(StoredEnchant::inactive)
            .containsExactly(null, StoredEnchant.Inactive.DISABLED, StoredEnchant.Inactive.MISSING);
        assertThat(stored).extracting(StoredEnchant::active).containsExactly(true, false, false);
        assertThat(stored.get(0).activeDefinition()).contains(definition("viper", true));
        assertThat(stored.get(1).activeDefinition()).isEmpty();
        assertThat(stored.get(1).definition()).isNotNull();
        assertThat(stored.get(2).activeDefinition()).isEmpty();
    }
}
