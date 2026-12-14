package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;

class WornPlanTest {

    private final TypeRegistry<Passive> passives = new TypeRegistry<>("a passive");

    WornPlanTest() {
        BuiltInPassives.register(passives, () -> List.of("night_vision", "speed"),
            () -> List.of("max_health", "movement_speed"));
    }

    private static TypeUse potion(String type, Scaled level) {
        return new TypeUse("potion", new Options(level == null ? Map.of("potion", type)
            : Map.of("potion", type, "level", level)));
    }

    private static TypeUse attribute(String attribute, Scaled amount, String operation) {
        return new TypeUse("attribute", new Options(operation == null ? Map.of("attribute", attribute, "amount", amount)
            : Map.of("attribute", attribute, "amount", amount, "operation", operation)));
    }

    private static EnchantmentDefinition definition(String id, boolean enabled, TypeUse... passives) {
        return new EnchantmentDefinition(id, enabled, 5, Set.of("armor"), Set.of(), Set.of(), Set.of(), List.of(),
            List.of(passives), null);
    }

    private WornEffects plan(EnchantmentRegistry registry, ItemState... items) {
        List<Held> held = java.util.Arrays.stream(items)
            .map(state -> new Held(Slot.CHEST, StoredEnchant.of(state, registry))).toList();
        return WornPlan.of(held, passives);
    }

    @Test
    void aPotionHasTheLevelOfTheEnchantmentUnlessItsLevelIsSet() {
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(
            definition("swift", true, potion("speed", null)),
            definition("glowing", true, potion("night_vision", Scaled.constant(1))),
            definition("capped", true, potion("speed", new Scaled(1, 1, 1, 2)))));

        assertThat(plan(registry, ItemState.EMPTY.with("swift", 3).with("glowing", 4)).potions())
            .containsExactly(Map.entry("night_vision", 0), Map.entry("speed", 2));
        assertThat(plan(registry, ItemState.EMPTY.with("capped", 5)).potions()).containsExactly(Map.entry("speed", 1));
    }

    @Test
    void twoPiecesThatGiveTheSameThingResolveToTheStronger() {
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(
            definition("overload", true, attribute("max_health", new Scaled(4, 4, 0, 40), null)),
            definition("swift", true, potion("speed", null))));

        WornEffects effects = plan(registry, ItemState.EMPTY.with("overload", 1).with("swift", 1),
            ItemState.EMPTY.with("overload", 5).with("swift", 3), ItemState.EMPTY.with("overload", 2));

        assertThat(effects.attributes()).containsExactly(Map.entry(new WornEffects.Modifier("max_health", "add"), 20.0));
        assertThat(effects.potions()).containsExactly(Map.entry("speed", 2));
    }

    @Test
    void attributeChangesOfDifferentOperationsAreKeptApartAndAPenaltyWinsByItsSize() {
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(
            definition("heavy", true, attribute("movement_speed", new Scaled(-0.1, -0.1, -1, 0), "multiply_total")),
            definition("quick", true, attribute("movement_speed", Scaled.constant(0.02), "add"))));

        WornEffects effects = plan(registry, ItemState.EMPTY.with("heavy", 1).with("quick", 1),
            ItemState.EMPTY.with("heavy", 3));

        assertThat(effects.attributes().get(new WornEffects.Modifier("movement_speed", "multiply_total")))
            .isCloseTo(-0.3, org.assertj.core.data.Offset.offset(1e-9));
        assertThat(effects.attributes()).containsEntry(new WornEffects.Modifier("movement_speed", "add"), 0.02)
            .hasSize(2);
    }

    @Test
    void aDisabledOrMissingEnchantmentGivesNothing() {
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(
            definition("asleep", false, potion("speed", null))));

        WornEffects effects = plan(registry, ItemState.EMPTY.with("asleep", 2).with("gone", 1));

        assertThat(effects.isEmpty()).isTrue();
        assertThat(plan(registry).isEmpty()).isTrue();
    }

    @Test
    void theBuiltInPassivesDescribeTheirOptions() {
        assertThat(passives.ids()).containsExactly("attribute", "potion");
        assertThat(passives.find("potion").orElseThrow().options().names()).containsExactly("potion", "level");
        assertThat(passives.find("attribute").orElseThrow().options().names())
            .containsExactly("attribute", "amount", "operation");
        assertThat(passives.find("potion").orElseThrow().description()).isNotBlank();
    }
}
