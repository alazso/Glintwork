package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.atomic.LongAdder;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;

/**
 * The cost of one activation of each built-in trigger with 0, 5 and 20 enchantments worn, in a catalog that holds
 * 20 enchantments for every trigger. A cost is measured as a multiple of a fixed amount of map work timed in the same
 * run, so the baseline in {@code performance/activation-cost.properties} holds on a slower or faster machine.
 */
class ActivationCostTest {

    private static final List<Integer> WORN = List.of(0, 5, 20);
    private static final int MOST_WORN = 20;
    private static final int BATCH = 2_000;
    private static final int BATCHES = 7;
    private static final int TRIES = 3;
    private static final double TOLERANCE = 4.0;
    private static final String BASELINE = "/performance/activation-cost.properties";

    private final EngineTypes types = EngineTypes.empty();
    private final LongAdder ran = new LongAdder();
    private final List<String> errors = new ArrayList<>();
    private final LivingEntity alex = Fakes.living("alex");
    private final EnchantmentRegistry registry;
    private final Pipeline pipeline;
    private int sink;

    ActivationCostTest() {
        BuiltInTriggers.register(types.triggers());
        types.effects().register(Types.effect("count", "Counts that it ran.", OptionSchema.NONE,
            (activation, options) -> ran.increment()));
        types.conditions().register(Types.condition("always", "Always holds.", OptionSchema.NONE,
            (activation, options) -> true));
        List<EnchantmentDefinition> definitions = new ArrayList<>();
        for (String trigger : types.triggers().ids()) {
            for (int number = 0; number < MOST_WORN; number++) {
                String id = trigger + "_" + number;
                definitions.add(new EnchantmentDefinition(id, true, 10, Set.of("armor"), Set.of(), Set.of(), Set.of(),
                    List.of(new TriggerBinding(trigger, Scaled.constant(100), Duration.ZERO, false, false,
                        Options.NONE, List.of(new TypeUse("always", Options.NONE)),
                        List.of(new TypeUse("count", Options.NONE)))), List.of(), null));
            }
        }
        registry = EnchantmentRegistry.of(definitions);
        pipeline = new Pipeline(() -> registry, types, new Random(7), (actor, id) -> false, () -> new Budget(8, 64),
            (source, error) -> errors.add(source + ": " + error), new ProjectileStats());
    }

    /** The first {@code worn} enchantments of {@code trigger} on one chestplate. */
    private List<Held> held(String trigger, int worn) {
        ItemState state = ItemState.EMPTY;
        for (int number = 0; number < worn; number++) {
            state = state.with(trigger + "_" + number, 1);
        }
        return List.of(new Held(Slot.CHEST, StoredEnchant.of(state, registry)));
    }

    private long attempts(String trigger) {
        EngineStats.Totals totals = pipeline.stats().totals().get(trigger);
        return totals == null ? 0 : totals.attempts();
    }

    @Test
    void anActivationTriesOnlyTheEnchantmentsWornWhateverTheCatalogHolds() {
        assertThat(registry.size()).isEqualTo(types.triggers().ids().size() * MOST_WORN);
        for (String trigger : types.triggers().ids()) {
            for (int worn : WORN) {
                long tried = attempts(trigger);
                long counted = ran.sum();

                pipeline.fire(trigger, alex, held(trigger, worn), activation -> { });

                assertThat(attempts(trigger) - tried).as("%s with %d worn", trigger, worn).isEqualTo(worn);
                assertThat(ran.sum() - counted).as("%s with %d worn", trigger, worn).isEqualTo(worn);
            }
        }
        assertThat(errors).isEmpty();
    }

    @Test
    void anActivationCostsNoMoreThanItsBaselineAllows() throws IOException {
        Properties baseline = new Properties();
        try (InputStream in = ActivationCostTest.class.getResourceAsStream(BASELINE)) {
            assertThat(in).as(BASELINE).isNotNull();
            baseline.load(in);
        }
        StringBuilder table = new StringBuilder("trigger, worn, cost, allowed\n");
        List<String> over = new ArrayList<>();
        for (String trigger : types.triggers().ids()) {
            for (int worn : WORN) {
                double allowed = Double.parseDouble(baseline.getProperty("worn." + worn)) * TOLERANCE;
                double cost = Double.MAX_VALUE;
                for (int attempt = 0; attempt < TRIES && cost > allowed; attempt++) {
                    cost = Math.min(cost, cost(trigger, worn));
                }
                table.append(String.format(Locale.ROOT, "%s, %d, %.1f, %.1f%n", trigger, worn, cost, allowed));
                if (cost > allowed) {
                    over.add(trigger + " with " + worn + " worn");
                }
            }
        }
        System.out.print(table);

        assertThat(over).as(table.toString()).isEmpty();
        assertThat(errors).isEmpty();
    }

    /** The cost of one activation as a multiple of the reference work, the lowest of {@link #BATCHES} batches. */
    private double cost(String trigger, int worn) {
        List<Held> held = held(trigger, worn);
        long fires = Long.MAX_VALUE;
        long reference = Long.MAX_VALUE;
        for (int batch = 0; batch < BATCHES; batch++) {
            reference = Math.min(reference, reference());
            long start = System.nanoTime();
            for (int fire = 0; fire < BATCH; fire++) {
                pipeline.fire(trigger, alex, held, activation -> { });
            }
            fires = Math.min(fires, System.nanoTime() - start);
        }
        return (double) fires / reference;
    }

    /** The time of {@link #BATCH} merges into a map of 64 keys. */
    private long reference() {
        Map<Integer, Integer> map = new HashMap<>();
        long start = System.nanoTime();
        for (int step = 0; step < BATCH; step++) {
            map.merge(step & 63, step, Integer::sum);
        }
        long time = System.nanoTime() - start;
        sink += map.size();
        return Math.max(1, time);
    }
}
