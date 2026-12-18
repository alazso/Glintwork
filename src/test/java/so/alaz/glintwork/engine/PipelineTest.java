package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;

class PipelineTest {

    private final EngineTypes types = EngineTypes.empty();
    private final Map<String, EnchantmentDefinition> definitions = new HashMap<>();
    private final Map<LivingEntity, ItemState> worn = new HashMap<>();
    private final Set<String> denied = new HashSet<>();
    private final List<String> errors = new ArrayList<>();
    private final List<String> ran = new ArrayList<>();
    private final LivingEntity alex = Fakes.living("alex");
    private final LivingEntity steve = Fakes.living("steve");
    private int targets = 8;
    private final Pipeline pipeline = new Pipeline(() -> EnchantmentRegistry.of(definitions.values()), types,
        new Random(7), (actor, id) -> denied.contains(actor.getName() + ":" + id), () -> new Budget(targets, 4),
        (source, error) -> errors.add(source + ": " + error.getMessage()));

    PipelineTest() {
        types.effects().register(Types.effect("mark", "Records that it ran.", OptionSchema.NONE,
            (activation, options) -> ran.add(activation.actor().getName() + ":" + activation.enchantment())));
        types.effects().register(Types.effect("explode", "Throws.", OptionSchema.NONE, (activation, options) -> {
            throw new IllegalStateException("boom");
        }));
        types.effects().register(Types.effect("reflect", "Hits the attacker back.", OptionSchema.NONE,
            (activation, options) -> {
                ran.add(activation.actor().getName() + ":" + activation.enchantment());
                hit(activation.actor(), activation.get(Keys.ATTACKER).orElseThrow());
            }));
        types.effects().register(Types.effect("sweep", "Takes targets until none is left.", OptionSchema.NONE,
            (activation, options) -> {
                while (activation.budget().takeTarget()) {
                    ran.add("target");
                }
            }));
        types.effects().register(Types.effect("volley", "Hits the attacker back three times.", OptionSchema.NONE,
            (activation, options) -> {
                for (int shot = 0; shot < 3; shot++) {
                    hit(activation.actor(), activation.get(Keys.ATTACKER).orElseThrow());
                }
            }));
        types.conditions().register(Types.condition("never", "Never holds.", OptionSchema.NONE, (a, o) -> false));
        types.conditions().register(Types.condition("always", "Always holds.", OptionSchema.NONE, (a, o) -> true));
        types.conditions().register(Types.condition("broken", "Throws.", OptionSchema.NONE, (a, o) -> {
            throw new IllegalArgumentException("bad");
        }));
        types.conditions().register(Types.condition("has_attacker", "The trigger named an attacker.",
            OptionSchema.NONE, (a, o) -> a.get(Keys.ATTACKER).isPresent()));
    }

    private static TypeUse use(String type) {
        return new TypeUse(type, Options.NONE);
    }

    private TriggerBinding binding(String trigger, Scaled chance, Duration cooldown, boolean onGenerated,
                                   List<String> conditions, String... effects) {
        return new TriggerBinding(trigger, chance, cooldown, onGenerated, Options.NONE,
            conditions.stream().map(PipelineTest::use).toList(), List.of(effects).stream().map(PipelineTest::use).toList());
    }

    private void define(String id, boolean enabled, TriggerBinding... bindings) {
        definitions.put(id, new EnchantmentDefinition(id, enabled, 10, Set.of("armor"), Set.of(), Set.of(), Set.of(),
            List.of(bindings), List.of(), null));
    }

    private void simple(String id, String... effects) {
        define(id, true, binding("damage_taken", Scaled.constant(100), Duration.ZERO, false, List.of(), effects));
    }

    private List<Held> held(LivingEntity entity) {
        ItemState state = worn.getOrDefault(entity, ItemState.EMPTY);
        return List.of(new Held(Slot.CHEST, StoredEnchant.of(state, EnchantmentRegistry.of(definitions.values()))));
    }

    private void hit(LivingEntity attacker, LivingEntity victim) {
        pipeline.fire("damage_taken", victim, held(victim), activation -> activation.set(Keys.ATTACKER, attacker));
    }

    private List<Attempt.Outcome> outcomes(LivingEntity entity) {
        return pipeline.trace().of(entity.getUniqueId()).stream().map(Attempt::outcome).toList();
    }

    @Test
    void onStandbyNothingRunsAndNothingIsTraced() {
        simple("always", "mark");
        worn.put(alex, ItemState.EMPTY.with("always", 1));
        boolean[] standby = {true};
        pipeline.standDown(() -> standby[0]);

        hit(steve, alex);

        assertThat(pipeline.standingBy()).isTrue();
        assertThat(ran).isEmpty();
        assertThat(outcomes(alex)).isEmpty();

        standby[0] = false;
        hit(steve, alex);

        assertThat(pipeline.standingBy()).isFalse();

        assertThat(ran).containsExactly("alex:always");
    }

    @Test
    void aChanceOfZeroNeverFiresAndOfAHundredAlwaysDoes() {
        define("never", true, binding("damage_taken", Scaled.constant(0), Duration.ZERO, false, List.of(), "mark"));
        define("always", true, binding("damage_taken", Scaled.constant(100), Duration.ZERO, false, List.of(), "mark"));
        worn.put(alex, ItemState.EMPTY.with("never", 1).with("always", 1));

        for (int roll = 0; roll < 10_000; roll++) {
            hit(steve, alex);
        }

        assertThat(ran).hasSize(10_000).containsOnly("alex:always");
    }

    @Test
    void theRateOverTenThousandRollsIsBasePlusPerLevelUpToTheCap() {
        define("venom", true, binding("damage_taken", new Scaled(10, 5, 0, 30), Duration.ZERO, false, List.of(),
            "mark"));
        worn.put(alex, ItemState.EMPTY.with("venom", 3));
        for (int roll = 0; roll < 10_000; roll++) {
            hit(steve, alex);
        }
        assertThat(ran.size()).isBetween(1_850, 2_150);

        ran.clear();
        worn.put(alex, ItemState.EMPTY.with("venom", 9));
        for (int roll = 0; roll < 10_000; roll++) {
            hit(steve, alex);
        }
        assertThat(ran.size()).isBetween(2_850, 3_150);
    }

    @Test
    void twoDifferentReflectingEnchantmentsEndAfterOneExchange() {
        simple("thorns_a", "reflect");
        simple("thorns_b", "reflect");
        worn.put(alex, ItemState.EMPTY.with("thorns_a", 1));
        worn.put(steve, ItemState.EMPTY.with("thorns_b", 1));

        hit(steve, alex);

        assertThat(ran).containsExactly("alex:thorns_a");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.FIRED);
        assertThat(outcomes(steve)).containsExactly(Attempt.Outcome.GENERATED);
        assertThat(pipeline.trace().of(steve.getUniqueId()).getFirst().detail())
            .isEqualTo("the event was caused by thorns_a and on-generated is not set");
        assertThat(Execution.generated()).isFalse();
    }

    @Test
    void aTriggerThatAcceptsGeneratedEventsRunsOnceMoreAndNoFurther() {
        define("thorns_a", true, binding("damage_taken", Scaled.constant(100), Duration.ZERO, true, List.of(),
            "reflect"));
        define("thorns_b", true, binding("damage_taken", Scaled.constant(100), Duration.ZERO, true, List.of(),
            "reflect"));
        worn.put(alex, ItemState.EMPTY.with("thorns_a", 1));
        worn.put(steve, ItemState.EMPTY.with("thorns_b", 1));

        hit(steve, alex);

        assertThat(ran).containsExactly("alex:thorns_a", "steve:thorns_b");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.GENERATED, Attempt.Outcome.FIRED);
        assertThat(pipeline.trace().of(alex.getUniqueId()).getFirst().detail()).contains("deepest level");
    }

    @Test
    void aGeneratedEventIsWantedOnlyWhenATriggerAnswersItWithOnGenerated() {
        assertThat(pipeline.wants("damage_taken")).isFalse();
        simple("plain", "mark");
        assertThat(pipeline.wants("damage_taken")).isTrue();
        assertThat(pipeline.wants("melee_hit")).isFalse();
        boolean[] inside = new boolean[2];
        Execution.run(new Execution.Frame("plain", 0, new Budget(1, 1)), () -> inside[0] = pipeline.wants(
            "damage_taken"));
        assertThat(inside[0]).isFalse();
        assertThat(pipeline.passedOver()).isEqualTo(1);

        define("answering", true, binding("damage_taken", Scaled.constant(100), Duration.ZERO, true, List.of(),
            "mark"));
        Execution.run(new Execution.Frame("plain", 0, new Budget(1, 1)), () -> inside[1] = pipeline.wants(
            "damage_taken"));
        assertThat(inside[1]).isTrue();
        define("answering", false, binding("damage_taken", Scaled.constant(100), Duration.ZERO, true, List.of(),
            "mark"));
        pipeline.standDown(() -> true);
        assertThat(pipeline.wants("damage_taken")).isFalse();
        assertThat(pipeline.passedOver()).isEqualTo(1);
    }

    @Test
    void anActivationTracesEachGeneratedAttemptOnceAndCountsEvery() {
        simple("volley_a", "volley");
        simple("thorns_b", "reflect");
        worn.put(alex, ItemState.EMPTY.with("volley_a", 1));
        worn.put(steve, ItemState.EMPTY.with("thorns_b", 1));

        hit(steve, alex);
        hit(steve, alex);

        assertThat(outcomes(steve)).containsExactly(Attempt.Outcome.GENERATED, Attempt.Outcome.GENERATED);
        assertThat(pipeline.stats().totals().get("damage_taken").attempts()).isEqualTo(8);
    }

    @Test
    void insideOneFrameEachOutcomeOfABindingIsTracedOnceAndEveryAttemptCounted() {
        define("drops", true, binding("damage_taken", Scaled.constant(100), Duration.ZERO, true,
            List.of("has_attacker"), "mark"));
        worn.put(alex, ItemState.EMPTY.with("drops", 1));

        Execution.run(new Execution.Frame("blast", 0, new Budget(8, 8)), () -> {
            hit(steve, alex);
            hit(steve, alex);
            pipeline.fire("damage_taken", alex, held(alex), activation -> { });
            hit(steve, alex);
        });

        assertThat(ran).hasSize(3);
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.CONDITION);
        assertThat(pipeline.stats().totals().get("damage_taken").attempts()).isEqualTo(4);
        assertThat(pipeline.stats().totals().get("damage_taken").fired()).isEqualTo(3);
    }

    @Test
    void outsideAFrameEveryAttemptIsTraced() {
        simple("plain", "mark");
        worn.put(alex, ItemState.EMPTY.with("plain", 1));

        hit(steve, alex);
        hit(steve, alex);
        hit(steve, alex);

        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.FIRED,
            Attempt.Outcome.FIRED);
    }

    @Test
    void anEffectThatExhaustsItsBudgetStopsAndTheTraceSaysSo() {
        targets = 3;
        simple("quake", "sweep", "mark");
        worn.put(alex, ItemState.EMPTY.with("quake", 1));

        hit(steve, alex);

        assertThat(ran).containsExactly("target", "target", "target", "alex:quake");
        assertThat(pipeline.trace().of(alex.getUniqueId()).getFirst().notes())
            .containsExactly("The budget of targets or blocks ran out, so the effect stopped early.");
    }

    @Test
    void aThrowingEffectLeavesTheNextOneRunningAndIsReportedOnce() {
        simple("faulty", "explode", "mark");
        worn.put(alex, ItemState.EMPTY.with("faulty", 1));

        hit(steve, alex);
        hit(steve, alex);

        assertThat(ran).containsExactly("alex:faulty", "alex:faulty");
        assertThat(errors).containsExactly("enchantment faulty, explode: boom");
        assertThat(pipeline.trace().of(alex.getUniqueId()).getFirst().notes())
            .containsExactly("explode threw IllegalStateException.");
        assertThat(Execution.generated()).isFalse();
    }

    @Test
    void aDisabledOrMissingDefinitionRunsNothing() {
        define("asleep", false, binding("damage_taken", Scaled.constant(100), Duration.ZERO, false, List.of(), "mark"));
        simple("awake", "mark");
        worn.put(alex, ItemState.EMPTY.with("asleep", 1).with("gone", 1).with("awake", 2));

        hit(steve, alex);

        assertThat(ran).containsExactly("alex:awake");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.INACTIVE, Attempt.Outcome.FIRED);
    }

    @Test
    void theDenyPermissionStopsOneEnchantmentForOneActor() {
        simple("thorns", "mark");
        worn.put(alex, ItemState.EMPTY.with("thorns", 1));
        worn.put(steve, ItemState.EMPTY.with("thorns", 1));
        denied.add("alex:thorns");

        hit(steve, alex);
        hit(alex, steve);

        assertThat(ran).containsExactly("steve:thorns");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.DENIED);
    }

    @Test
    void everyConditionMustHold() {
        define("picky", true,
            binding("damage_taken", Scaled.constant(100), Duration.ZERO, false, List.of("always", "never"), "mark"),
            binding("damage_taken", Scaled.constant(100), Duration.ZERO, false, List.of("always", "has_attacker"),
                "mark"),
            binding("damage_taken", Scaled.constant(100), Duration.ZERO, false, List.of("broken"), "mark"),
            binding("kill", Scaled.constant(100), Duration.ZERO, false, List.of(), "mark"));
        worn.put(alex, ItemState.EMPTY.with("picky", 1));

        hit(steve, alex);

        assertThat(ran).containsExactly("alex:picky");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.CONDITION, Attempt.Outcome.FIRED,
            Attempt.Outcome.CONDITION);
        assertThat(pipeline.trace().of(alex.getUniqueId()).getFirst().detail()).isEqualTo("never");
        assertThat(errors).containsExactly("enchantment picky, broken: bad");
    }

    @Test
    void aCooldownBelongsToOneActorAndIsGoneAfterTheActorLeaves() {
        define("burst", true, binding("damage_taken", Scaled.constant(100), Duration.ofHours(1), false, List.of(),
            "mark"));
        worn.put(alex, ItemState.EMPTY.with("burst", 1));
        worn.put(steve, ItemState.EMPTY.with("burst", 1));

        hit(steve, alex);
        hit(steve, alex);
        hit(alex, steve);

        assertThat(ran).containsExactly("alex:burst", "steve:burst");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.COOLDOWN);
        assertThat(pipeline.tracked()).isEqualTo(2);

        pipeline.forget(alex.getUniqueId());
        pipeline.forget(steve.getUniqueId());
        assertThat(pipeline.tracked()).isZero();
        assertThat(pipeline.trace().of(alex.getUniqueId())).isEmpty();

        hit(steve, alex);
        assertThat(ran).hasSize(3);
    }

    @Test
    void aFailedChanceRollDoesNotStartTheCooldown() {
        define("rare", true, binding("damage_taken", Scaled.constant(50), Duration.ofHours(1), false, List.of(),
            "mark"));
        worn.put(alex, ItemState.EMPTY.with("rare", 1));

        for (int roll = 0; roll < 40; roll++) {
            hit(steve, alex);
        }

        assertThat(ran).hasSize(1);
        List<Attempt.Outcome> outcomes = outcomes(alex);
        int fired = outcomes.indexOf(Attempt.Outcome.FIRED);
        assertThat(outcomes.subList(0, fired)).containsOnly(Attempt.Outcome.CHANCE);
        assertThat(outcomes.subList(fired + 1, outcomes.size())).containsOnly(Attempt.Outcome.COOLDOWN);
    }

    @Test
    void aTriggerNoEnchantmentAnswersCostsNothing() {
        simple("thorns", "mark");
        worn.put(alex, ItemState.EMPTY.with("thorns", 1));

        pipeline.fire("fish", alex, held(alex), activation -> { });
        pipeline.fire("damage_taken", alex, List.of(), activation -> { });

        assertThat(pipeline.listens("fish")).isFalse();
        assertThat(pipeline.listens("damage_taken")).isTrue();
        assertThat(ran).isEmpty();
        assertThat(pipeline.trace().of(alex.getUniqueId())).isEmpty();
        assertThat(pipeline.stats().totals()).isEmpty();
    }

    @Test
    void attemptsAndActivationsAreCountedForEachTrigger() {
        define("venom", true, binding("damage_taken", Scaled.constant(0), Duration.ZERO, false, List.of(), "mark"));
        simple("thorns", "mark");
        worn.put(alex, ItemState.EMPTY.with("venom", 1).with("thorns", 1));

        hit(steve, alex);
        hit(steve, alex);

        EngineStats.Totals totals = pipeline.stats().totals().get("damage_taken");
        assertThat(totals.attempts()).isEqualTo(4);
        assertThat(totals.fired()).isEqualTo(2);
        assertThat(totals.nanos()).isPositive();
    }

    @Test
    void aDelayedTaskCarriesItsActivation() {
        List<Runnable> later = new ArrayList<>();
        List<Boolean> seen = new ArrayList<>();
        types.effects().register(Types.effect("delay", "Acts later.", OptionSchema.NONE, (activation, options) -> {
            later.add(Execution.carry(() -> seen.add(Execution.current().enchantment().equals("slow"))));
            later.add(() -> seen.add(Execution.generated()));
        }));
        simple("slow", "delay");
        worn.put(alex, ItemState.EMPTY.with("slow", 1));

        hit(steve, alex);
        later.forEach(Runnable::run);

        assertThat(seen).containsExactly(true, false);
        Runnable plain = () -> { };
        assertThat(Execution.carry(plain)).isSameAs(plain);
    }

    @Test
    void theTraceKeepsTheLatestAttemptsOfAnActor() {
        simple("thorns", "mark");
        worn.put(alex, ItemState.EMPTY.with("thorns", 1));

        for (int count = 0; count < TraceLog.KEPT + 10; count++) {
            hit(steve, alex);
        }

        assertThat(pipeline.trace().of(alex.getUniqueId())).hasSize(TraceLog.KEPT);
        assertThat(pipeline.trace().actors()).isEqualTo(1);
    }

    @Test
    void anActivationCarriesTypedValues() {
        Activation activation = new Activation("damage_taken", alex, "thorns", 2, null);
        activation.set(Keys.CAUSE, "fall").set(Keys.DAMAGE, new DamageBox(4));

        assertThat(activation.get(Keys.CAUSE)).contains("fall");
        assertThat(activation.get(Keys.VICTIM)).isEmpty();
        assertThat(activation.slot()).isEmpty();
        assertThat(activation.trigger()).isEqualTo("damage_taken");
        assertThat(Keys.CAUSE).hasToString("cause");
        assertThat(Keys.CAUSE.name()).isEqualTo("cause");
        assertThatThrownBy(activation::budget).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void damageIsMultipliedThenAddedThenReduced() {
        DamageBox damage = new DamageBox(10);
        assertThat(damage.changed()).isFalse();
        assertThat(damage.result()).isEqualTo(10);

        damage.multiply(2);
        damage.add(1);
        damage.reduce(0.5);

        assertThat(damage.result()).isEqualTo(10.5);
        assertThat(damage.original()).isEqualTo(10);
        assertThat(damage.changed()).isTrue();
        assertThat(damage.cancelled()).isFalse();

        damage.add(-100);
        assertThat(damage.result()).isZero();
        damage.cancel();
        assertThat(damage.cancelled()).isTrue();

        DamageBox clamped = new DamageBox(8);
        clamped.reduce(4);
        clamped.multiply(-3);
        assertThat(clamped.result()).isZero();
    }

    @Test
    void aBudgetRefusesWhatItNoLongerHas() {
        Budget budget = new Budget(1, 1);

        assertThat(budget.takeTarget()).isTrue();
        assertThat(budget.takeBlock()).isTrue();
        assertThat(budget.exhausted()).isFalse();
        assertThat(budget.takeBlock()).isFalse();
        assertThat(budget.takeTarget()).isFalse();
        assertThat(budget.exhausted()).isTrue();
    }
}
