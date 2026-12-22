package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;

class IntervalPlanTest {

    private static TriggerBinding binding(String trigger) {
        return new TriggerBinding(trigger, Scaled.constant(100), Duration.ZERO, false, false, Options.NONE, List.of(),
            List.of(new TypeUse("heal", Options.NONE)));
    }

    private static EnchantmentDefinition triggered(String id, boolean enabled, String... triggers) {
        return new EnchantmentDefinition(id, enabled, 5, Set.of("armor"), Set.of(), Set.of(), Set.of(),
            Arrays.stream(triggers).map(IntervalPlanTest::binding).toList(), List.of(), null);
    }

    private static EnchantmentDefinition passive(String id) {
        return new EnchantmentDefinition(id, true, 5, Set.of("armor"), Set.of(), Set.of(), Set.of(), List.of(),
            List.of(new TypeUse("potion", new Options(Map.of("potion", "speed")))), null);
    }

    private static final EnchantmentRegistry REGISTRY = EnchantmentRegistry.of(List.of(
        triggered("nursery", true, BuiltInTriggers.INTERVAL),
        triggered("commander", true, BuiltInTriggers.MELEE_HIT, BuiltInTriggers.INTERVAL),
        triggered("venom", true, BuiltInTriggers.MELEE_HIT),
        passive("swift"),
        triggered("asleep", false, BuiltInTriggers.INTERVAL)));

    private static List<Held> held(ItemState... items) {
        return Arrays.stream(items).map(state -> new Held(Slot.CHEST, StoredEnchant.of(state, REGISTRY))).toList();
    }

    @Test
    void onlyActiveNotWithheldIntervalIdsCount() {
        List<String> asked = new ArrayList<>();
        IntervalPlan plan = IntervalPlan.of(held(
            ItemState.EMPTY.with("venom", 1).with("swift", 2).with("nursery", 3),
            ItemState.EMPTY.with("commander", 1).with("asleep", 2).with("gone", 1),
            ItemState.EMPTY.with("nursery", 5).with("angel", 2)), id -> {
                asked.add(id);
                return id.equals("nursery");
            });

        assertThat(plan.ids()).containsExactly("commander");
        assertThat(plan.wanted()).isTrue();
        assertThat(asked).containsOnly("nursery", "commander");
    }

    @Test
    void aDisabledDefinitionMakesThePlanEmpty() {
        IntervalPlan plan = IntervalPlan.of(held(ItemState.EMPTY.with("asleep", 2).with("venom", 1).with("swift", 1)),
            id -> false);

        assertThat(plan.ids()).isEmpty();
        assertThat(plan.wanted()).isFalse();
        assertThat(IntervalPlan.of(List.of(), id -> false).wanted()).isFalse();
    }

    @Test
    void eachIdCountsOnceAndTheIdsAreSorted() {
        IntervalPlan plan = IntervalPlan.of(held(ItemState.EMPTY.with("nursery", 1),
            ItemState.EMPTY.with("commander", 4).with("nursery", 2)), id -> false);

        assertThat(plan.ids()).containsExactly("commander", "nursery");
        assertThat(plan).isEqualTo(new IntervalPlan(new TreeSet<>(List.of("nursery", "commander"))));
    }
}
