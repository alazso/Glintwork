package so.alaz.glintwork.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.Options;

class EnchantmentRegistryTest {

    private static EnchantmentDefinition definition(String id, String... conflicts) {
        return new EnchantmentDefinition(id, true, 1, Set.of("sword"), Set.of(), Set.of(), Set.of(conflicts), List.of(), List.of(),
            new TypeUse("test_mechanic", Options.NONE));
    }

    @Test
    void listsItsEnchantmentsInTheOrderOfTheirIds() {
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(definition("b"), definition("a")));

        assertThat(registry.ids()).containsExactly("a", "b");
        assertThat(registry.all()).extracting(EnchantmentDefinition::id).containsExactly("a", "b");
        assertThat(registry.size()).isEqualTo(2);
        assertThat(registry.find("a")).isPresent();
        assertThat(registry.find("c")).isEmpty();
    }

    @Test
    void appliesAConflictInBothDirections() {
        EnchantmentRegistry registry =
            EnchantmentRegistry.of(List.of(definition("a", "b", "c"), definition("b"), definition("c")));

        assertThat(registry.conflictsOf("a")).containsExactly("b", "c");
        assertThat(registry.conflictsOf("b")).containsExactly("a");
        assertThat(registry.conflict("c", "a")).isTrue();
        assertThat(registry.conflict("b", "c")).isFalse();
        assertThat(registry.conflictsOf("unknown")).isEmpty();
    }

    @Test
    void refusesAConflictOutsideTheSnapshot() {
        assertThatIllegalArgumentException()
            .isThrownBy(() -> EnchantmentRegistry.of(List.of(definition("a", "missing"))))
            .withMessageContaining("a conflicts with missing");
    }

    @Test
    void hasAnEmptySnapshot() {
        assertThat(EnchantmentRegistry.EMPTY.size()).isZero();
        assertThat(EnchantmentRegistry.EMPTY.all()).isEmpty();
    }

    @Test
    void namesEverySlot() {
        assertThat(Slot.ids()).containsExactly("head", "chest", "legs", "feet", "main_hand", "off_hand");
        assertThat(Slot.find("main_hand")).contains(Slot.MAIN_HAND);
        assertThat(Slot.find("MAIN_HAND")).isEmpty();
    }
}
