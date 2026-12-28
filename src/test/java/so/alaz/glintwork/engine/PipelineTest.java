package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.random.RandomGenerator;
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
    private final Set<String> tags = new HashSet<>();
    private final long[] clock = {0};
    private final LivingEntity alex = Fakes.living("alex");
    private final LivingEntity steve = Fakes.living("steve");
    private int targets = 8;
    private final ProjectileStats projectiles = new ProjectileStats();
    private final Pipeline pipeline = new Pipeline(() -> EnchantmentRegistry.of(definitions.values()), types,
        new Random(7), (actor, id) -> denied.contains(actor.getName() + ":" + id), () -> new Budget(targets, 4),
        (source, error) -> errors.add(source + ": " + error.getMessage()), projectiles);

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
        types.effects().register(Types.eventEffect("shape", "Changes the event.", OptionSchema.NONE, Set.of(),
            (activation, options) -> ran.add("shape")));
        types.effects().register(Types.eventEffect("dodge", "Cancels the event.", OptionSchema.NONE, Set.of(),
            (activation, options) -> activation.claimCancel()));
        types.effects().register(Types.effect("tag", "Tags the actor.", OptionSchema.NONE,
            (activation, options) -> tags.add(activation.actor().getName())));
        types.effects().register(Types.effect("mend", "Heals the actor.", OptionSchema.NONE,
            (activation, options) -> ran.add("mend " + activation.actor().getName())));
        types.conditions().register(Types.condition("tagged", "The actor is tagged.", OptionSchema.NONE,
            (a, o) -> tags.contains(a.actor().getName())));
        types.effects().register(Types.effect("where", "Records the level and the slot it ran with.",
            OptionSchema.NONE, (activation, options) -> ran.add(activation.enchantment() + " " + activation.level()
                + " " + activation.slot().map(Slot::id).orElse("none"))));
    }

    private static TypeUse use(String type) {
        return new TypeUse(type, Options.NONE);
    }

    private TriggerBinding binding(String trigger, Scaled chance, Duration cooldown, boolean onGenerated,
                                   List<String> conditions, String... effects) {
        return new TriggerBinding(trigger, chance, cooldown, onGenerated, false, Options.NONE,
            conditions.stream().map(PipelineTest::use).toList(), List.of(effects).stream().map(PipelineTest::use).toList());
    }

    /**
     * A damage_taken binding that defends the wearer, as the parser marks one whose every effect changes the hit or
     * heals the wearer.
     */
    private TriggerBinding defence(String... effects) {
        return new TriggerBinding("damage_taken", Scaled.constant(100), Duration.ZERO, false, true, Options.NONE,
            List.of(), List.of(effects).stream().map(PipelineTest::use).toList());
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

    /** Fires damage_taken for {@code victim} into {@code pending}, as a trigger that holds effects does. */
    private Pending hold(Pending pending, LivingEntity attacker, LivingEntity victim) {
        pipeline.fire("damage_taken", victim, held(victim), pending, activation -> activation.set(Keys.ATTACKER,
            attacker));
        return pending;
    }

    private Pending hold(LivingEntity attacker, LivingEntity victim) {
        return hold(pipeline.pending("hit"), attacker, victim);
    }

    private Attempt lastOf(LivingEntity entity) {
        return pipeline.trace().of(entity.getUniqueId()).getLast();
    }

    /** The value of the diagnostics line {@code label} of the projectile counts. */
    private String counted(String label) {
        return ProjectileLines.value(projectiles, label);
    }

    private List<StoredEnchant> stored(String... ids) {
        ItemState state = ItemState.EMPTY;
        for (String id : ids) {
            state = state.with(id, 2);
        }
        return StoredEnchant.of(state, EnchantmentRegistry.of(definitions.values()));
    }

    @Test
    void answersIsFalseForAnInactiveOrDeniedEnchantment() {
        TriggerBinding friend = binding("projectile_friend", Scaled.constant(100), Duration.ZERO, false, List.of(),
            "mend");
        define("doctor", true, friend);
        define("resting", false, friend);
        define("venom", true, binding("projectile_hit", Scaled.constant(100), Duration.ZERO, false, List.of(),
            "mark"));

        assertThat(pipeline.answers(alex, stored("doctor"), "projectile_friend")).isTrue();
        assertThat(pipeline.answers(alex, stored("venom", "doctor"), "projectile_friend")).isTrue();
        assertThat(pipeline.answers(alex, stored("resting"), "projectile_friend")).isFalse();
        assertThat(pipeline.answers(alex, stored("venom"), "projectile_friend")).isFalse();
        assertThat(pipeline.answers(alex, stored("unknown"), "projectile_friend")).isFalse();
        assertThat(pipeline.answers(alex, List.of(), "projectile_friend")).isFalse();
        denied.add("alex:doctor");
        assertThat(pipeline.answers(alex, stored("doctor"), "projectile_friend")).isFalse();
        assertThat(pipeline.answers(steve, stored("doctor"), "projectile_friend")).isTrue();
        assertThat(ran).isEmpty();
        assertThat(pipeline.trace().of(alex.getUniqueId())).isEmpty();
    }

    @Test
    void unstartedTracesAndCountsAnAttempt() {
        define("doctor", true, binding("projectile_friend", Scaled.constant(100), Duration.ZERO, false, List.of(),
            "mend"));
        StoredEnchant doctor = stored("doctor").getFirst();

        pipeline.unstarted(alex, "projectile_friend", doctor, 0, Attempt.Outcome.CONDITION,
            "the player has no friends: the player is on no scoreboard team");

        assertThat(pipeline.trace().of(alex.getUniqueId())).singleElement().satisfies(attempt -> {
            assertThat(attempt.trigger()).isEqualTo("projectile_friend");
            assertThat(attempt.enchantment()).isEqualTo("doctor");
            assertThat(attempt.level()).isEqualTo(2);
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.CONDITION);
            assertThat(attempt.detail()).isEqualTo("the player has no friends: the player is on no scoreboard team");
            assertThat(attempt.notes()).isEmpty();
        });
        assertThat(pipeline.stats().totals().get("projectile_friend")).isEqualTo(new EngineStats.Totals(1, 0, 0, 0,
            0));
        assertThat(ran).isEmpty();

        Execution.run(new Execution.Frame("boom", 0, new Budget(8, 8)), () -> {
            pipeline.unstarted(steve, "projectile_friend", doctor, 0, Attempt.Outcome.CONDITION, "first");
            pipeline.unstarted(steve, "projectile_friend", doctor, 0, Attempt.Outcome.CONDITION, "again");
            pipeline.unstarted(steve, "projectile_friend", doctor, 1, Attempt.Outcome.CONDITION, "another binding");
        });

        assertThat(pipeline.trace().of(steve.getUniqueId())).extracting(Attempt::detail)
            .containsExactly("first", "another binding");
        assertThat(pipeline.stats().totals().get("projectile_friend").attempts()).isEqualTo(4);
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
    void aGeneratedDamageTakenRunsABindingOfOnlyEventEffects() {
        simple("thorns_a", "reflect");
        define("savior", true, defence("shape"));
        worn.put(alex, ItemState.EMPTY.with("thorns_a", 1));
        worn.put(steve, ItemState.EMPTY.with("savior", 1));
        boolean[] wanted = new boolean[1];

        hit(steve, alex);
        Execution.run(new Execution.Frame("thorns_a", 0, new Budget(1, 1)),
            () -> wanted[0] = pipeline.wants("damage_taken"));

        assertThat(ran).containsExactly("alex:thorns_a", "shape");
        assertThat(outcomes(steve)).containsExactly(Attempt.Outcome.FIRED);
        assertThat(wanted[0]).isTrue();
        assertThat(pipeline.passedOver()).isZero();
        assertThat(counted("Generated damage answered")).isEqualTo("1");
    }

    @Test
    void aGeneratedDamageTakenRunsAHealOfSelfAndACancel() {
        define("reboot", true, defence("mend", "dodge"));
        worn.put(steve, ItemState.EMPTY.with("reboot", 1));
        List<String> before = new ArrayList<>();

        Execution.run(new Execution.Frame("thorns_a", 0, new Budget(8, 8)), () -> {
            Pending pending = hold(alex, steve);
            before.addAll(ran);
            pending.settle(true);
        });

        assertThat(before).isEmpty();
        assertThat(ran).containsExactly("mend steve");
        assertThat(outcomes(steve)).containsExactly(Attempt.Outcome.FIRED);
        assertThat(Execution.current()).isNull();
    }

    @Test
    void aGeneratedDamageTakenRefusesAnOutcomeEffect() {
        simple("thorns_a", "reflect");
        simple("cactus", "reflect");
        simple("insomnia", "mark");
        define("savior", true, defence("shape"));
        worn.put(alex, ItemState.EMPTY.with("thorns_a", 1));
        worn.put(steve, ItemState.EMPTY.with("cactus", 1).with("insomnia", 1).with("savior", 1));

        hit(steve, alex);

        String refused = "the event was caused by thorns_a and on-generated is not set";
        assertThat(ran).containsExactly("alex:thorns_a", "shape");
        assertThat(pipeline.trace().of(steve.getUniqueId())).extracting(Attempt::enchantment, Attempt::outcome,
            Attempt::detail).containsExactly(tuple("cactus", Attempt.Outcome.GENERATED, refused),
            tuple("insomnia", Attempt.Outcome.GENERATED, refused), tuple("savior", Attempt.Outcome.FIRED, ""));
        assertThat(counted("Generated damage answered")).isEqualTo("1");
    }

    @Test
    void onlyADefenceThatFiresOnDamageAnEnchantmentCausedCountsAsAnswered() {
        define("savior", true, defence("shape"));
        define("lucky", true, new TriggerBinding("damage_taken", Scaled.constant(0), Duration.ZERO, false, true,
            Options.NONE, List.of(), List.of(use("shape"))));
        define("answering", true, binding("damage_taken", Scaled.constant(100), Duration.ZERO, true, List.of(),
            "mark"));
        worn.put(alex, ItemState.EMPTY.with("savior", 1).with("lucky", 1).with("answering", 1));

        hit(steve, alex);
        assertThat(counted("Generated damage answered")).isEqualTo("0");
        Execution.run(new Execution.Frame("boom", 0, new Budget(8, 8)), () -> hit(steve, alex));

        assertThat(ran).containsExactlyInAnyOrder("shape", "alex:answering", "shape", "alex:answering");
        assertThat(outcomes(alex)).filteredOn(Attempt.Outcome.CHANCE::equals).hasSize(2);
        assertThat(counted("Generated damage answered")).isEqualTo("1");
    }

    @Test
    void onlyTheDefendingBindingOfAnEnchantmentRunsOnGeneratedDamage() {
        define("rocket", true, binding("damage_taken", Scaled.constant(100), Duration.ZERO, false, List.of(), "mark"),
            defence("dodge"));
        worn.put(alex, ItemState.EMPTY.with("rocket", 1));

        Execution.run(new Execution.Frame("boom", 0, new Budget(8, 8)), () -> hold(steve, alex).settle(true));

        assertThat(ran).isEmpty();
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.GENERATED, Attempt.Outcome.FIRED);
    }

    @Test
    void aGeneratedMeleeHitStillRefusesEveryBinding() {
        define("sword", true, binding("melee_hit", Scaled.constant(100), Duration.ZERO, false, List.of(), "shape"));
        define("savior", true, defence("shape"));
        worn.put(steve, ItemState.EMPTY.with("sword", 1));
        worn.put(alex, ItemState.EMPTY.with("savior", 1));
        boolean[] wanted = new boolean[2];

        Execution.run(new Execution.Frame("boom", 0, new Budget(8, 8)), () -> {
            wanted[0] = pipeline.wants("melee_hit");
            wanted[1] = pipeline.wants("damage_taken");
            Pending pending = pipeline.pending("hit");
            pipeline.fire("melee_hit", steve, held(steve), pending, activation -> activation.set(Keys.VICTIM, alex));
            hold(pending, steve, alex).settle(false);
        });

        assertThat(wanted).containsExactly(false, true);
        assertThat(ran).containsExactly("shape");
        assertThat(outcomes(steve)).containsExactly(Attempt.Outcome.GENERATED);
        assertThat(lastOf(steve).detail()).isEqualTo("the event was caused by boom and on-generated is not set");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.FIRED);
    }

    @Test
    void theDepthCapStillHoldsForADefence() {
        define("savior", true, defence("shape"));
        worn.put(alex, ItemState.EMPTY.with("savior", 1));

        Execution.run(new Execution.Frame("chain", Pipeline.MAX_DEPTH - 1, new Budget(8, 8)), () -> hit(steve, alex));
        Execution.run(new Execution.Frame("chain", Pipeline.MAX_DEPTH, new Budget(8, 8)), () -> hit(steve, alex));

        assertThat(ran).containsExactly("shape");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.GENERATED);
        assertThat(lastOf(alex).detail()).isEqualTo("the event was caused by chain at the deepest level a chain may"
            + " reach");
        assertThat(counted("Generated damage answered")).isEqualTo("1");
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

    /** The items of {@code items} in slot order, as the equipment reader gives them. */
    private List<Held> heldOn(Map<Slot, ItemState> items) {
        EnchantmentRegistry registry = EnchantmentRegistry.of(definitions.values());
        List<Held> held = new ArrayList<>();
        for (Slot slot : Slot.values()) {
            if (items.containsKey(slot)) {
                held.add(new Held(slot, StoredEnchant.of(items.get(slot), registry)));
            }
        }
        return held;
    }

    /** One item in each slot of {@code levels}, in slot order, each holding {@code id} at its level. */
    private List<Held> heldOn(String id, Map<Slot, Integer> levels) {
        Map<Slot, ItemState> items = new HashMap<>();
        levels.forEach((slot, level) -> items.put(slot, ItemState.EMPTY.with(id, level)));
        return heldOn(items);
    }

    /** Fires damage_taken for alex wearing {@code held}, hit by steve. */
    private void hitWearing(List<Held> held) {
        pipeline.fire("damage_taken", alex, held, activation -> activation.set(Keys.ATTACKER, steve));
    }

    @Test
    void heldIsSeededOnEveryActivation() {
        List<List<Held>> seen = new ArrayList<>();
        types.conditions().register(Types.condition("sees_held", "Records the items of the trigger.",
            OptionSchema.NONE, (activation, options) -> seen.add(activation.get(Keys.HELD).orElseThrow())));
        TriggerBinding seeing = binding("damage_taken", Scaled.constant(100), Duration.ZERO, false,
            List.of("sees_held"), "mark");
        define("guard", true, seeing);
        define("thorns", true, seeing, seeing);
        List<Held> held = heldOn(Map.of(Slot.HEAD, ItemState.EMPTY.with("guard", 1),
            Slot.CHEST, ItemState.EMPTY.with("guard", 2).with("thorns", 1)));

        hitWearing(held);
        Pending pending = pipeline.pending("hit");
        pipeline.fire("damage_taken", alex, held, pending, activation -> activation.set(Keys.ATTACKER, steve));
        pending.settle(false);

        assertThat(seen).hasSize(6).allSatisfy(items -> assertThat(items).isEqualTo(held));
        assertThat(ran).hasSize(6);
    }

    @Test
    void anEnchantmentOnSeveralItemsMakesOneAttemptAtItsHighestLevel() {
        simple("guard", "where");

        hitWearing(heldOn("guard", Map.of(Slot.HEAD, 2, Slot.CHEST, 5, Slot.FEET, 3)));

        assertThat(ran).containsExactly("guard 5 chest");
        assertThat(pipeline.trace().of(alex.getUniqueId())).extracting(Attempt::outcome, Attempt::level)
            .containsExactly(tuple(Attempt.Outcome.FIRED, 5));
        assertThat(pipeline.stats().totals().get("damage_taken").attempts()).isEqualTo(1);
    }

    @Test
    void itemsOfEqualLevelCountOnceForTheFirstSlot() {
        simple("guard", "where");

        hitWearing(heldOn("guard", Map.of(Slot.LEGS, 3, Slot.HEAD, 3)));
        hitWearing(heldOn("guard", Map.of(Slot.OFF_HAND, 3, Slot.FEET, 3, Slot.MAIN_HAND, 3)));

        assertThat(ran).containsExactly("guard 3 head", "guard 3 feet");
    }

    @Test
    void theChanceIsRolledOnceForAnEnchantmentOnSeveralItems() {
        define("guard", true, binding("damage_taken", Scaled.constant(50), Duration.ZERO, false, List.of(), "mark"));
        int[] draws = {0};
        RandomGenerator counting = () -> {
            draws[0]++;
            return 0L;
        };
        Pipeline counted = new Pipeline(() -> EnchantmentRegistry.of(definitions.values()), types, counting,
            (actor, id) -> false, () -> new Budget(8, 4), (source, error) -> errors.add(source), projectiles);

        counted.fire("damage_taken", alex, heldOn("guard", Map.of(Slot.HEAD, 1, Slot.CHEST, 1, Slot.LEGS, 1,
            Slot.FEET, 1)), activation -> activation.set(Keys.ATTACKER, steve));

        assertThat(draws[0]).isEqualTo(1);
        assertThat(ran).containsExactly("alex:guard");
    }

    @Test
    void differentEnchantmentsOnSeveralItemsEachMakeTheirAttempt() {
        simple("guard", "where");
        simple("thorns", "where");
        simple("lone", "where");

        hitWearing(heldOn(Map.of(Slot.HEAD, ItemState.EMPTY.with("guard", 1).with("thorns", 2),
            Slot.CHEST, ItemState.EMPTY.with("guard", 2).with("lone", 1),
            Slot.FEET, ItemState.EMPTY.with("thorns", 1))));

        assertThat(ran).containsExactly("thorns 2 head", "guard 2 chest", "lone 1 chest");
    }

    @Test
    void theAttemptNotesTheOtherItems() {
        simple("guard", "mark");
        simple("lone", "mark");

        hitWearing(heldOn(Map.of(Slot.HEAD, ItemState.EMPTY.with("guard", 2),
            Slot.CHEST, ItemState.EMPTY.with("guard", 5),
            Slot.FEET, ItemState.EMPTY.with("guard", 3).with("lone", 1))));

        assertThat(pipeline.trace().of(alex.getUniqueId())).extracting(Attempt::enchantment, Attempt::notes)
            .containsExactly(tuple("guard", List.of("On 3 items; it counts once, at its highest level, 5.")),
                tuple("lone", List.of()));
    }

    @Test
    void aDisabledEnchantmentOnSeveralItemsIsTracedOnce() {
        define("asleep", false, binding("damage_taken", Scaled.constant(100), Duration.ZERO, false, List.of(), "mark"));
        simple("awake", "mark");

        hitWearing(heldOn("asleep", Map.of(Slot.HEAD, 1, Slot.CHEST, 2, Slot.LEGS, 2)));

        assertThat(ran).isEmpty();
        assertThat(pipeline.trace().of(alex.getUniqueId())).extracting(Attempt::outcome, Attempt::level)
            .containsExactly(tuple(Attempt.Outcome.INACTIVE, 2));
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

    @Test
    void aHeldEffectWaitsForTheSettleAndRunsWhenTheEventStands() {
        simple("both", "mark", "shape");
        worn.put(alex, ItemState.EMPTY.with("both", 1));

        Pending pending = hold(steve, alex);

        assertThat(ran).containsExactly("shape");
        assertThat(outcomes(alex)).isEmpty();
        assertThat(pipeline.stats().totals()).isEmpty();
        assertThat(pending.isEmpty()).isFalse();

        pending.settle(false);

        assertThat(ran).containsExactly("shape", "alex:both");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.FIRED);
        assertThat(lastOf(alex).notes()).isEmpty();
        assertThat(pipeline.stats().totals().get("damage_taken")).satisfies(totals -> {
            assertThat(totals.attempts()).isEqualTo(1);
            assertThat(totals.fired()).isEqualTo(1);
            assertThat(totals.cancelled()).isZero();
        });
        assertThat(Execution.generated()).isFalse();
    }

    @Test
    void anEventNoEnchantmentAnsweredLeavesItsPendingEmpty() {
        simple("both", "mark", "shape");

        assertThat(hold(steve, alex).isEmpty()).isTrue();
    }

    @Test
    void aCancelledEventRunsNoHeldEffect() {
        simple("both", "shape", "mark");
        worn.put(alex, ItemState.EMPTY.with("both", 1));

        hold(steve, alex).settle(true);

        assertThat(ran).containsExactly("shape");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.CANCELLED);
        assertThat(lastOf(alex).detail()).isEqualTo("the hit was cancelled");
        assertThat(lastOf(alex).notes()).isEmpty();
        EngineStats.Totals totals = pipeline.stats().totals().get("damage_taken");
        assertThat(totals.attempts()).isEqualTo(1);
        assertThat(totals.fired()).isZero();
        assertThat(totals.cancelled()).isEqualTo(1);
    }

    private void dodgerAndStriker() {
        define("dodger", true, binding("damage_taken", Scaled.constant(100), Duration.ZERO, false, List.of(), "dodge",
            "mark"));
        define("striker", true, binding("melee_hit", Scaled.constant(100), Duration.ZERO, false, List.of(), "mark"));
        worn.put(alex, ItemState.EMPTY.with("dodger", 1));
        worn.put(steve, ItemState.EMPTY.with("striker", 1));
    }

    private Pending strike() {
        Pending pending = pipeline.pending("hit");
        pipeline.fire("melee_hit", steve, held(steve), pending, activation -> activation.set(Keys.VICTIM, alex));
        return hold(pending, steve, alex);
    }

    @Test
    void anActivationThatClaimedTheCancelRunsItsHeldEffectsAndNamesItself() {
        dodgerAndStriker();

        strike().settle(true);

        assertThat(ran).containsExactly("alex:dodger");
        assertThat(outcomes(steve)).containsExactly(Attempt.Outcome.CANCELLED);
        assertThat(lastOf(steve).detail()).isEqualTo("the hit was cancelled by dodger");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.FIRED);
    }

    @Test
    void anEventAnotherPluginUncancelsRunsEveryHeldEffect() {
        dodgerAndStriker();

        strike().settle(false);

        assertThat(ran).containsExactly("steve:striker", "alex:dodger");
        assertThat(outcomes(steve)).containsExactly(Attempt.Outcome.FIRED);
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.FIRED);
    }

    private void burst(String... effects) {
        define("burst", true, binding("damage_taken", Scaled.constant(100), Duration.ofSeconds(10), false, List.of(),
            effects));
        worn.put(alex, ItemState.EMPTY.with("burst", 1));
    }

    @Test
    void aCancelledEventGivesTheCooldownBack() {
        burst("mark");

        hold(steve, alex).settle(true);
        assertThat(lastOf(alex).notes()).containsExactly("The cooldown was given back.");
        hold(steve, alex).settle(false);
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.CANCELLED, Attempt.Outcome.FIRED);
        assertThat(lastOf(alex).notes()).isEmpty();
        hold(steve, alex).settle(false);

        assertThat(ran).containsExactly("alex:burst");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.CANCELLED, Attempt.Outcome.FIRED,
            Attempt.Outcome.COOLDOWN);
    }

    @Test
    void anActivationWithOnlyEventEffectsOnACancelledEventGivesItsCooldownBack() {
        burst("shape");

        hold(steve, alex).settle(true);
        hold(steve, alex).settle(false);

        assertThat(ran).containsExactly("shape", "shape");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.CANCELLED, Attempt.Outcome.FIRED);
    }

    @Test
    void theAttemptsOfAHeldEventAreTracedInFiringOrderAtSettle() {
        define("rare", true, binding("damage_taken", Scaled.constant(0), Duration.ZERO, false, List.of(), "mark"));
        simple("sure", "mark");
        define("picky", true, binding("damage_taken", Scaled.constant(100), Duration.ZERO, false, List.of("never"),
            "mark"));
        worn.put(alex, ItemState.EMPTY.with("rare", 1).with("sure", 1).with("picky", 1));

        Pending pending = hold(steve, alex);
        assertThat(outcomes(alex)).isEmpty();
        pending.settle(false);

        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.CHANCE, Attempt.Outcome.FIRED,
            Attempt.Outcome.CONDITION);
        assertThat(pipeline.stats().totals().get("damage_taken").attempts()).isEqualTo(3);
    }

    @Test
    void aSecondSettleOrAnAbandonAfterASettleDoesNothing() {
        simple("both", "mark");
        worn.put(alex, ItemState.EMPTY.with("both", 1));

        Pending pending = hold(steve, alex);
        pending.settle(false);
        pending.settle(true);
        pending.abandon();

        assertThat(ran).containsExactly("alex:both");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.FIRED);
        assertThat(pipeline.abandoned()).isZero();
    }

    @Test
    void abandonRunsNothingGivesTheCooldownBackAndCounts() {
        define("rare", true, binding("damage_taken", Scaled.constant(0), Duration.ZERO, false, List.of(), "mark"));
        burst("mark");
        worn.put(alex, ItemState.EMPTY.with("rare", 1).with("burst", 1));

        Pending pending = hold(pipeline.pending("hit", () -> clock[0]), steve, alex);
        clock[0] += Duration.ofSeconds(1).toNanos();
        pending.abandon();

        assertThat(ran).isEmpty();
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.CHANCE, Attempt.Outcome.CANCELLED);
        assertThat(lastOf(alex).detail()).isEqualTo("the outcome of the hit was never reported");
        assertThat(lastOf(alex).notes()).containsExactly("The cooldown was given back.");
        assertThat(pipeline.abandoned()).isEqualTo(1);
        assertThat(pipeline.stats().totals().get("damage_taken").cancelled()).isEqualTo(1);

        hit(steve, alex);
        assertThat(ran).containsExactly("alex:burst");
        assertThat(outcomes(alex).getLast()).isEqualTo(Attempt.Outcome.FIRED);
    }

    @Test
    void abandonAfterTheCooldownRanOutGivesNothingBack() {
        burst("mark");

        Pending pending = hold(pipeline.pending("hit", () -> clock[0]), steve, alex);
        clock[0] += Duration.ofSeconds(11).toNanos();
        pending.abandon();

        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.CANCELLED);
        assertThat(lastOf(alex).notes()).isEmpty();
        hit(steve, alex);
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.CANCELLED, Attempt.Outcome.COOLDOWN);
    }

    @Test
    void aRefundAfterForgetTouchesNoNewCooldown() {
        burst("mark");

        Pending pending = hold(pipeline.pending("hit", () -> clock[0]), steve, alex);
        pipeline.forget(alex.getUniqueId());
        hit(steve, alex);
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.FIRED);
        clock[0] += Duration.ofSeconds(1).toNanos();
        pending.abandon();
        hit(steve, alex);

        assertThat(ran).containsExactly("alex:burst");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.CANCELLED,
            Attempt.Outcome.COOLDOWN);
    }

    /** Registers idle, which reports that it changed nothing, and fizzle, which reports it and then throws. */
    private void idle() {
        types.effects().register(Types.effect("idle", "Changes nothing.", OptionSchema.NONE, (activation, options) -> {
            ran.add("idle");
            activation.unchanged("Nothing to change.");
        }));
        types.effects().register(Types.effect("fizzle", "Changes nothing, then throws.", OptionSchema.NONE,
            (activation, options) -> {
                activation.unchanged("Nothing to change.");
                throw new IllegalStateException("fizzled");
            }));
    }

    @Test
    void anAttemptWhoseEffectsAllChangedNothingGivesItsCooldownBack() {
        idle();
        burst("idle", "idle");

        hit(steve, alex);
        hit(steve, alex);

        assertThat(ran).containsExactly("idle", "idle", "idle", "idle");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.UNCHANGED, Attempt.Outcome.UNCHANGED);
        assertThat(lastOf(alex).detail()).isEmpty();
        assertThat(lastOf(alex).notes()).containsExactly("Nothing to change.", "Nothing to change.",
            "The cooldown was given back.");
    }

    @Test
    void oneEffectThatChangedSomethingKeepsTheCooldown() {
        idle();
        burst("idle", "mark");

        hit(steve, alex);
        hit(steve, alex);

        assertThat(ran).containsExactly("idle", "alex:burst");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.COOLDOWN);
        assertThat(pipeline.trace().of(alex.getUniqueId()).getFirst().notes()).containsExactly("Nothing to change.");
    }

    @Test
    void anAttemptThatRanNoEffectKeepsTheCooldown() {
        burst("gone");

        hit(steve, alex);
        hit(steve, alex);

        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.COOLDOWN);
        assertThat(pipeline.trace().of(alex.getUniqueId()).getFirst().notes())
            .containsExactly("The effect gone is no longer registered.");
    }

    @Test
    void aThrownEffectCountsAsAChange() {
        idle();
        burst("idle", "fizzle");

        hit(steve, alex);
        hit(steve, alex);

        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.COOLDOWN);
        assertThat(errors).containsExactly("enchantment burst, fizzle: fizzled");
    }

    @Test
    void aHeldStepThatThrowsCountsAsAChange() {
        types.effects().register(new Effect() {
            @Override
            public String id() {
                return "brittle";
            }

            @Override
            public String description() {
                return "Throws while the trigger fires, then changes nothing.";
            }

            @Override
            public OptionSchema options() {
                return OptionSchema.NONE;
            }

            @Override
            public void prepare(Activation activation, Options options) {
                throw new IllegalStateException("cracked");
            }

            @Override
            public void apply(Activation activation, Options options) {
                activation.unchanged("Nothing to change.");
            }
        });
        burst("brittle");

        hold(steve, alex).settle(false);
        hold(steve, alex).settle(false);

        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.COOLDOWN);
        assertThat(errors).containsExactly("enchantment burst, brittle: cracked");
    }

    @Test
    void aHeldAttemptWhoseHeldEffectsChangedNothingEndsUnchangedAndRefunds() {
        idle();
        burst("idle");

        hold(steve, alex).settle(false);
        hold(steve, alex).settle(false);

        assertThat(ran).containsExactly("idle", "idle");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.UNCHANGED, Attempt.Outcome.UNCHANGED);
        assertThat(lastOf(alex).notes()).containsExactly("Nothing to change.", "The cooldown was given back.");

        burst("shape", "idle");
        hold(steve, alex).settle(false);
        hold(steve, alex).settle(false);

        assertThat(ran).containsExactly("idle", "idle", "shape", "idle");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.UNCHANGED, Attempt.Outcome.UNCHANGED,
            Attempt.Outcome.FIRED, Attempt.Outcome.COOLDOWN);
    }

    @Test
    void unchangedIsTracedAndCountedApartFromFired() {
        idle();
        simple("calm", "idle");
        worn.put(alex, ItemState.EMPTY.with("calm", 1));

        hit(steve, alex);

        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.UNCHANGED);
        assertThat(lastOf(alex).notes()).containsExactly("Nothing to change.");
        EngineStats.Totals totals = pipeline.stats().totals().get("damage_taken");
        assertThat(totals.attempts()).isEqualTo(1);
        assertThat(totals.fired()).isZero();
        assertThat(totals.unchanged()).isEqualTo(1);
        assertThat(totals.cancelled()).isZero();
    }

    @Test
    void intervalAttemptsAreKeptAsTheLatestCheckOfTheirBinding() {
        define("nursery", true, binding(BuiltInTriggers.INTERVAL, Scaled.constant(100), Duration.ZERO, false,
            List.of(), "mark"));
        simple("calm", "mark");
        worn.put(alex, ItemState.EMPTY.with("nursery", 1).with("calm", 1));

        hit(steve, alex);
        for (int second = 0; second < 100; second++) {
            pipeline.fire(BuiltInTriggers.INTERVAL, alex, held(alex), activation -> { });
        }

        assertThat(pipeline.trace().of(alex.getUniqueId())).extracting(Attempt::trigger)
            .containsExactly("damage_taken");
        assertThat(pipeline.trace().checks(alex.getUniqueId())).singleElement().satisfies(check -> {
            assertThat(check.key()).isEqualTo("nursery#0#interval");
            assertThat(check.latest().outcome()).isEqualTo(Attempt.Outcome.FIRED);
            assertThat(check.lastFired()).isSameAs(check.latest());
        });
        assertThat(pipeline.stats().totals().get(BuiltInTriggers.INTERVAL).attempts()).isEqualTo(100);
    }

    @Test
    void anActorWithOnlyIntervalChecksIsTrackedUntilForgotten() {
        define("nursery", true, binding(BuiltInTriggers.INTERVAL, Scaled.constant(100), Duration.ZERO, false,
            List.of(), "mark"));
        worn.put(alex, ItemState.EMPTY.with("nursery", 1));

        pipeline.fire(BuiltInTriggers.INTERVAL, alex, held(alex), activation -> { });

        assertThat(pipeline.trace().of(alex.getUniqueId())).isEmpty();
        assertThat(pipeline.tracked()).isEqualTo(1);
        pipeline.forget(alex.getUniqueId());
        assertThat(pipeline.trace().checks(alex.getUniqueId())).isEmpty();
        assertThat(pipeline.tracked()).isZero();
    }

    @Test
    void aHeldEffectRunsInsideItsFrameSoWhatItCausesIsGenerated() {
        simple("thorns_a", "reflect");
        simple("plain_b", "mark");
        worn.put(alex, ItemState.EMPTY.with("thorns_a", 1));
        worn.put(steve, ItemState.EMPTY.with("plain_b", 1));

        Pending pending = hold(steve, alex);
        assertThat(ran).isEmpty();
        pending.settle(false);

        assertThat(ran).containsExactly("alex:thorns_a");
        assertThat(outcomes(steve)).containsExactly(Attempt.Outcome.GENERATED);
        assertThat(lastOf(steve).detail()).isEqualTo("the event was caused by thorns_a and on-generated is not set");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.FIRED);
        assertThat(Execution.current()).isNull();
    }

    @Test
    void anOnGeneratedBindingUnderAHeldEffectStopsAtTheDeepestLevel() {
        define("thorns_a", true, binding("damage_taken", Scaled.constant(100), Duration.ZERO, true, List.of(),
            "reflect"));
        define("thorns_b", true, binding("damage_taken", Scaled.constant(100), Duration.ZERO, true, List.of(),
            "reflect"));
        worn.put(alex, ItemState.EMPTY.with("thorns_a", 1));
        worn.put(steve, ItemState.EMPTY.with("thorns_b", 1));

        hold(steve, alex).settle(false);

        assertThat(ran).containsExactly("alex:thorns_a", "steve:thorns_b");
        assertThat(outcomes(steve)).containsExactly(Attempt.Outcome.FIRED);
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.GENERATED, Attempt.Outcome.FIRED);
        assertThat(pipeline.trace().of(alex.getUniqueId()).getFirst().detail()).contains("deepest level");
    }

    @Test
    void aHeldEffectSpendsTheBudgetOfItsActivation() {
        targets = 3;
        simple("quake", "sweep", "mark");
        worn.put(alex, ItemState.EMPTY.with("quake", 1));

        Pending pending = hold(steve, alex);
        assertThat(ran).isEmpty();
        pending.settle(false);

        assertThat(ran).containsExactly("target", "target", "target", "alex:quake");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.FIRED);
        assertThat(lastOf(alex).notes())
            .containsExactly("The budget of targets or blocks ran out, so the effect stopped early.");
    }

    @Test
    void conditionsOfOneEventAreTestedBeforeAnyHeldEffectActs() {
        define("tagger", true,
            binding("damage_taken", Scaled.constant(100), Duration.ZERO, false, List.of(), "tag"),
            binding("damage_taken", Scaled.constant(100), Duration.ZERO, false, List.of("tagged"), "mark"));
        worn.put(alex, ItemState.EMPTY.with("tagger", 1));

        hold(steve, alex).settle(false);

        assertThat(tags).containsExactly("alex");
        assertThat(ran).isEmpty();
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.CONDITION);

        hold(steve, alex).settle(false);

        assertThat(ran).containsExactly("alex:tagger");
    }

    @Test
    void addingToASettledPendingIsRefused() {
        simple("both", "mark");
        worn.put(alex, ItemState.EMPTY.with("both", 1));
        Pending pending = pipeline.pending("hit");
        pending.settle(false);

        assertThatThrownBy(() -> hold(pending, steve, alex)).isInstanceOf(IllegalStateException.class)
            .hasMessage("the hit is settled");
    }

    private static final UUID LEAD = UUID.nameUUIDFromBytes("lead".getBytes(StandardCharsets.UTF_8));
    private static final UUID LEFT = UUID.nameUUIDFromBytes("left".getBytes(StandardCharsets.UTF_8));
    private static final UUID RIGHT = UUID.nameUUIDFromBytes("right".getBytes(StandardCharsets.UTF_8));

    /** A projectile_hit binding of {@code per} that marks, as the per option of a definition file sets it. */
    private TriggerBinding projectile(String per, Scaled chance, Duration cooldown, List<String> conditions) {
        return new TriggerBinding(BuiltInTriggers.PROJECTILE_HIT, chance, cooldown, false, false,
            new Options(Map.of("per", per)), conditions.stream().map(PipelineTest::use).toList(),
            List.of(use("mark")));
    }

    /** Puts the enchantment {@code id} with {@code binding} on the bow of alex. */
    private void bow(String id, TriggerBinding binding) {
        define(id, true, binding);
        worn.put(alex, ItemState.EMPTY.with(id, 1));
    }

    /** The seed of a hit of {@code projectile} of the shot {@link #LEAD}, whose turns {@code turns} keeps. */
    private static Consumer<Activation> struck(UUID projectile, ProjectileTurns turns) {
        return activation -> activation.set(Keys.SHOT, new Shot(LEAD, projectile, !projectile.equals(LEAD), false,
            "minecraft:crossbow")).set(Keys.TURNS, turns);
    }

    /** Fires projectile_hit for alex now, as an immediate trigger does. */
    private void shoot(UUID projectile, ProjectileTurns turns) {
        pipeline.fire(BuiltInTriggers.PROJECTILE_HIT, alex, held(alex), struck(projectile, turns));
    }

    /** Fires projectile_hit for alex into a new pending of a hit, as a held trigger does. */
    private Pending shootHeld(UUID projectile, ProjectileTurns turns) {
        Pending pending = pipeline.pending("hit", () -> clock[0]);
        pipeline.fire(BuiltInTriggers.PROJECTILE_HIT, alex, held(alex), pending, struck(projectile, turns));
        return pending;
    }

    @Test
    void theTurnIsTakenAfterTheConditionsAndBeforeTheCooldown() {
        bow("boom", projectile("shot", Scaled.constant(100), Duration.ofHours(1), List.of("tagged")));
        FakeTurns lead = new FakeTurns();

        shoot(LEAD, lead);
        assertThat(lead.taken).isEmpty();
        tags.add("alex");
        shoot(LEAD, lead);
        assertThat(lead.taken).containsExactly("shot:boom#0#projectile_hit");

        bow("venom", projectile("projectile", Scaled.constant(100), Duration.ofHours(1), List.of()));
        FakeTurns left = new FakeTurns();
        FakeTurns right = new FakeTurns();
        shoot(LEFT, left);
        shoot(RIGHT, right);
        shoot(RIGHT, right);

        assertThat(right.taken).containsExactly("projectile:venom#0#projectile_hit");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.CONDITION, Attempt.Outcome.FIRED,
            Attempt.Outcome.FIRED, Attempt.Outcome.COOLDOWN, Attempt.Outcome.ONCE);

        bow("rare", projectile("projectile", Scaled.constant(0), Duration.ZERO, List.of()));
        FakeTurns unlucky = new FakeTurns();
        shoot(LEFT, unlucky);
        shoot(LEFT, unlucky);

        assertThat(unlucky.taken).containsExactly("projectile:rare#0#projectile_hit");
        assertThat(outcomes(alex).subList(5, 7)).containsExactly(Attempt.Outcome.CHANCE, Attempt.Outcome.ONCE);
        assertThat(ran).containsExactly("alex:boom", "alex:venom");
    }

    @Test
    void aRefusedTurnEndsAsOnceWithItsDetail() {
        bow("boom", projectile("shot", Scaled.constant(100), Duration.ZERO, List.of()));
        FakeTurns lead = new FakeTurns();

        shoot(LEFT, new FakeTurns());
        shoot(LEAD, lead);
        shoot(LEAD, lead);
        bow("venom", projectile("projectile", Scaled.constant(100), Duration.ZERO, List.of()));
        FakeTurns side = new FakeTurns();
        shoot(LEFT, side);
        shoot(LEFT, side);

        assertThat(pipeline.trace().of(alex.getUniqueId())).extracting(Attempt::outcome, Attempt::detail)
            .containsExactly(
                tuple(Attempt.Outcome.ONCE, "once per shot: only the projectile the shot began with may start it"),
                tuple(Attempt.Outcome.FIRED, ""),
                tuple(Attempt.Outcome.ONCE, "once per shot: the projectile the shot began with had the turn"),
                tuple(Attempt.Outcome.FIRED, ""),
                tuple(Attempt.Outcome.ONCE, "once per projectile: an earlier hit of this projectile had the turn"));
        assertThat(ran).containsExactly("alex:boom", "alex:venom");
        EngineStats.Totals totals = pipeline.stats().totals().get(BuiltInTriggers.PROJECTILE_HIT);
        assertThat(totals.attempts()).isEqualTo(5);
        assertThat(totals.fired()).isEqualTo(2);
        assertThat(counted("Turns")).isEqualTo("2 taken, 3 refused as once, 0 given back");
    }

    /** Fires projectile_hit for alex now for {@code projectile}, and tells what {@link Pipeline#fire} returned. */
    private boolean allowed(UUID projectile, ProjectileTurns turns) {
        return pipeline.fire(BuiltInTriggers.PROJECTILE_HIT, alex, held(alex), struck(projectile, turns));
    }

    @Test
    void fireTellsWhetherAnAttemptGotPastThePerOptionOfItsBinding() {
        bow("boom", projectile("shot", Scaled.constant(0), Duration.ZERO, List.of("tagged")));
        FakeTurns lead = new FakeTurns();

        assertThat(allowed(LEAD, lead)).isTrue();
        tags.add("alex");
        assertThat(allowed(LEFT, new FakeTurns())).isFalse();
        assertThat(allowed(LEAD, lead)).isTrue();
        assertThat(allowed(LEAD, lead)).isFalse();
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.CONDITION, Attempt.Outcome.ONCE,
            Attempt.Outcome.CHANCE, Attempt.Outcome.ONCE);

        define("venom", true, projectile("hit", Scaled.constant(100), Duration.ZERO, List.of()));
        worn.put(alex, ItemState.EMPTY.with("boom", 1).with("venom", 1));
        assertThat(allowed(LEFT, new FakeTurns())).isTrue();
        worn.put(alex, ItemState.EMPTY);
        assertThat(allowed(LEFT, new FakeTurns())).isFalse();
    }

    @Test
    void aMultishotVolleyPerShotLetsOnlyTheLeadRoll() {
        bow("boom", projectile("shot", Scaled.constant(100), Duration.ZERO, List.of()));
        define("venom", true, projectile("hit", Scaled.constant(100), Duration.ZERO, List.of()));
        worn.put(alex, ItemState.EMPTY.with("boom", 1).with("venom", 1));
        FakeTurns lead = new FakeTurns();
        FakeTurns left = new FakeTurns();
        FakeTurns right = new FakeTurns();

        shootHeld(LEFT, left).settle(false);
        shootHeld(LEAD, lead).settle(false);
        shootHeld(RIGHT, right).settle(false);

        assertThat(ran).filteredOn("alex:boom"::equals).hasSize(1);
        assertThat(ran).filteredOn("alex:venom"::equals).hasSize(3);
        assertThat(lead.taken).containsExactly("shot:boom#0#projectile_hit");
        assertThat(left.taken).isEmpty();
        assertThat(right.taken).isEmpty();
        assertThat(pipeline.trace().of(alex.getUniqueId())).filteredOn(attempt -> attempt.enchantment().equals("boom"))
            .extracting(Attempt::outcome).containsExactly(Attempt.Outcome.ONCE, Attempt.Outcome.FIRED,
                Attempt.Outcome.ONCE);
    }

    @Test
    void aCancelledHeldEventGivesTheTurnBack() {
        bow("boom", projectile("shot", Scaled.constant(100), Duration.ofSeconds(10), List.of()));
        FakeTurns lead = new FakeTurns();

        shootHeld(LEAD, lead).settle(true);

        assertThat(lead.taken).isEmpty();
        assertThat(ran).isEmpty();
        assertThat(lastOf(alex).outcome()).isEqualTo(Attempt.Outcome.CANCELLED);
        assertThat(lastOf(alex).notes()).containsExactly("The cooldown was given back.",
            "The turn of the shot was given back.");

        shootHeld(LEAD, lead).settle(false);

        assertThat(ran).containsExactly("alex:boom");
        assertThat(lead.taken).containsExactly("shot:boom#0#projectile_hit");

        bow("rare", projectile("projectile", Scaled.constant(0), Duration.ZERO, List.of()));
        FakeTurns side = new FakeTurns();
        shootHeld(LEFT, side).settle(true);

        assertThat(side.taken).isEmpty();
        assertThat(lastOf(alex).outcome()).isEqualTo(Attempt.Outcome.CHANCE);
        assertThat(lastOf(alex).detail()).isEqualTo("chance 0");
        assertThat(lastOf(alex).notes()).containsExactly("The turn of the projectile was given back.");
        assertThat(counted("Turns")).isEqualTo("3 taken, 0 refused as once, 2 given back");
    }

    @Test
    void aSettledEventThatStandsKeepsEveryTurn() {
        bow("boom", projectile("shot", Scaled.constant(100), Duration.ZERO, List.of()));
        define("rare", true, projectile("projectile", Scaled.constant(0), Duration.ZERO, List.of()));
        worn.put(alex, ItemState.EMPTY.with("boom", 1).with("rare", 1));
        FakeTurns lead = new FakeTurns();

        shootHeld(LEAD, lead).settle(false);

        assertThat(lead.taken).containsExactlyInAnyOrder("shot:boom#0#projectile_hit",
            "projectile:rare#0#projectile_hit");
        assertThat(pipeline.trace().of(alex.getUniqueId())).allSatisfy(attempt ->
            assertThat(attempt.notes()).isEmpty());
    }

    @Test
    void anActivationThatClaimedTheCancelKeepsItsTurn() {
        types.effects().register(Types.eventEffect("parry", "Cancels the event.", OptionSchema.NONE, Set.of(),
            (activation, options) -> activation.claimCancel()));
        define("guard", true, new TriggerBinding(BuiltInTriggers.PROJECTILE_HIT, Scaled.constant(100), Duration.ZERO,
            false, false, new Options(Map.of("per", "shot")), List.of(), List.of(use("parry"), use("mark"))));
        worn.put(alex, ItemState.EMPTY.with("guard", 1));
        FakeTurns lead = new FakeTurns();

        shootHeld(LEAD, lead).settle(true);

        assertThat(ran).containsExactly("alex:guard");
        assertThat(lead.taken).containsExactly("shot:guard#0#projectile_hit");
        assertThat(lastOf(alex).outcome()).isEqualTo(Attempt.Outcome.FIRED);
    }

    @Test
    void anAbandonedEventGivesTheTurnBack() {
        bow("boom", projectile("shot", Scaled.constant(100), Duration.ZERO, List.of()));
        define("rare", true, projectile("projectile", Scaled.constant(0), Duration.ZERO, List.of()));
        worn.put(alex, ItemState.EMPTY.with("boom", 1).with("rare", 1));
        FakeTurns lead = new FakeTurns();

        shootHeld(LEAD, lead).abandon();

        assertThat(lead.taken).isEmpty();
        assertThat(ran).isEmpty();
        assertThat(pipeline.trace().of(alex.getUniqueId())).extracting(Attempt::outcome, Attempt::notes)
            .containsExactlyInAnyOrder(
                tuple(Attempt.Outcome.CANCELLED, List.of("The turn of the shot was given back.")),
                tuple(Attempt.Outcome.CHANCE, List.of("The turn of the projectile was given back.")));
        assertThat(pipeline.abandoned()).isEqualTo(1);
        assertThat(counted("Turns")).isEqualTo("2 taken, 0 refused as once, 2 given back");
    }

    @Test
    void anAbandonOnAThreadThatNoLongerOwnsTheProjectileKeepsTheTurn() {
        bow("boom", projectile("shot", Scaled.constant(100), Duration.ZERO, List.of()));
        define("rare", true, projectile("projectile", Scaled.constant(0), Duration.ZERO, List.of()));
        worn.put(alex, ItemState.EMPTY.with("boom", 1).with("rare", 1));
        FakeTurns lead = new FakeTurns();

        Pending pending = shootHeld(LEAD, lead);
        lead.owned = false;
        pending.abandon();

        assertThat(lead.taken).containsExactlyInAnyOrder("shot:boom#0#projectile_hit",
            "projectile:rare#0#projectile_hit");
        assertThat(pipeline.trace().of(alex.getUniqueId())).allSatisfy(attempt ->
            assertThat(attempt.notes()).isEmpty());
        assertThat(counted("Turns")).isEqualTo("2 taken, 0 refused as once, 0 given back");
    }

    @Test
    void anImmediateTriggerKeepsItsTurn() {
        bow("boom", projectile("shot", Scaled.constant(100), Duration.ZERO, List.of()));
        define("rare", true, projectile("projectile", Scaled.constant(0), Duration.ZERO, List.of()));
        worn.put(alex, ItemState.EMPTY.with("boom", 1).with("rare", 1));
        FakeTurns lead = new FakeTurns();

        shoot(LEAD, lead);

        assertThat(ran).containsExactly("alex:boom");
        assertThat(lead.taken).containsExactlyInAnyOrder("shot:boom#0#projectile_hit",
            "projectile:rare#0#projectile_hit");
    }

    @Test
    void anAttemptEndedBeforeTheTurnTakesNone() {
        bow("boom", projectile("shot", Scaled.constant(100), Duration.ZERO, List.of()));
        FakeTurns lead = new FakeTurns();
        denied.add("alex:boom");

        shootHeld(LEAD, lead).settle(true);
        denied.clear();
        define("boom", false, projectile("shot", Scaled.constant(100), Duration.ZERO, List.of()));
        define("venom", true, projectile("hit", Scaled.constant(100), Duration.ZERO, List.of()));
        worn.put(alex, ItemState.EMPTY.with("boom", 1).with("venom", 1));
        shootHeld(LEAD, lead).settle(true);

        assertThat(lead.taken).isEmpty();
        assertThat(pipeline.trace().of(alex.getUniqueId())).extracting(Attempt::outcome, Attempt::notes)
            .containsExactly(tuple(Attempt.Outcome.DENIED, List.of()), tuple(Attempt.Outcome.INACTIVE, List.of()),
                tuple(Attempt.Outcome.CANCELLED, List.of()));
        assertThat(counted("Turns")).isEqualTo("0 taken, 0 refused as once, 0 given back");
    }

    @Test
    void everyPipelineCountsItsTurnsInTheProjectileStatsItIsGiven() {
        assertThat(Pipeline.class.getConstructors()).isNotEmpty().allSatisfy(constructor ->
            assertThat(constructor.getParameterTypes()).contains(ProjectileStats.class));
    }

    /** The questions the gate of {@link #guard} was asked, as {@code actor:enchantment}, marked when generated. */
    private final List<String> asked = new ArrayList<>();
    /** The enchantments the gate of {@link #guard} refuses. */
    private final Set<String> stopped = new HashSet<>();

    /** Puts on the pipeline a gate that records each question and refuses the enchantments of {@link #stopped}. */
    private void guard() {
        pipeline.gate((activation, generated) -> {
            asked.add(activation.actor().getName() + ":" + activation.enchantment() + (generated ? " generated" : ""));
            return !stopped.contains(activation.enchantment());
        });
    }

    @Test
    void theGateIsAskedOnceTheRollPassedAndBeforeTheCooldownStarts() {
        guard();
        define("rare", true, binding("damage_taken", Scaled.constant(0), Duration.ZERO, false, List.of(), "mark"));
        define("picky", true, binding("damage_taken", Scaled.constant(100), Duration.ZERO, false, List.of("never"),
            "mark"));
        define("burst", true, binding("damage_taken", Scaled.constant(100), Duration.ofHours(1), false, List.of(),
            "mark"));
        worn.put(alex, ItemState.EMPTY.with("rare", 1).with("picky", 1).with("burst", 1));
        stopped.add("burst");

        hit(steve, alex);

        assertThat(asked).containsExactly("alex:burst");
        assertThat(ran).isEmpty();

        stopped.clear();
        hit(steve, alex);
        hit(steve, alex);

        assertThat(asked).containsExactly("alex:burst", "alex:burst");
        assertThat(ran).containsExactly("alex:burst");
        List<Attempt> attempts = pipeline.trace().of(alex.getUniqueId());
        assertThat(attempts).filteredOn(attempt -> attempt.enchantment().equals("burst")).extracting(Attempt::outcome)
            .containsExactly(Attempt.Outcome.CANCELLED, Attempt.Outcome.FIRED, Attempt.Outcome.COOLDOWN);
        assertThat(attempts).filteredOn(attempt -> !attempt.enchantment().equals("burst")).extracting(Attempt::outcome)
            .containsOnly(Attempt.Outcome.CHANCE, Attempt.Outcome.CONDITION);
    }

    @Test
    void aCancelledActivationRunsNoEffectAndIsTracedAndCountedCancelled() {
        guard();
        simple("thorns", "shape", "mark");
        worn.put(alex, ItemState.EMPTY.with("thorns", 1));
        stopped.add("thorns");

        hit(steve, alex);
        hold(steve, alex).settle(false);
        hold(steve, alex).settle(true);

        assertThat(ran).isEmpty();
        assertThat(asked).hasSize(3);
        assertThat(pipeline.trace().of(alex.getUniqueId())).hasSize(3).allSatisfy(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.CANCELLED);
            assertThat(attempt.detail()).isEqualTo("a plugin cancelled the activation");
            assertThat(attempt.notes()).isEmpty();
        });
        EngineStats.Totals totals = pipeline.stats().totals().get("damage_taken");
        assertThat(List.of(totals.attempts(), totals.fired(), totals.unchanged(), totals.cancelled()))
            .containsExactly(3L, 0L, 0L, 3L);
    }

    @Test
    void aCancelledActivationGivesBackTheTurnOfItsProjectile() {
        guard();
        bow("boom", projectile("shot", Scaled.constant(100), Duration.ofSeconds(10), List.of()));
        stopped.add("boom");
        FakeTurns lead = new FakeTurns();

        assertThat(allowed(LEAD, lead)).isTrue();
        assertThat(lead.taken).isEmpty();
        assertThat(lastOf(alex).outcome()).isEqualTo(Attempt.Outcome.CANCELLED);
        assertThat(lastOf(alex).notes()).containsExactly("The turn of the shot was given back.");
        assertThat(counted("Turns")).isEqualTo("1 taken, 0 refused as once, 1 given back");

        shootHeld(LEAD, lead).settle(true);

        assertThat(lead.taken).isEmpty();
        assertThat(lastOf(alex).notes()).containsExactly("The turn of the shot was given back.");
        assertThat(counted("Turns")).isEqualTo("2 taken, 0 refused as once, 2 given back");

        lead.owned = false;
        shoot(LEAD, lead);

        assertThat(lead.taken).containsExactly("shot:boom#0#projectile_hit");
        assertThat(lastOf(alex).outcome()).isEqualTo(Attempt.Outcome.CANCELLED);
        assertThat(lastOf(alex).notes()).isEmpty();
        assertThat(counted("Turns")).isEqualTo("3 taken, 0 refused as once, 2 given back");
        assertThat(ran).isEmpty();
    }

    @Test
    void theGateSeesWhetherTheActivationIsGenerated() {
        guard();
        define("thorns_a", true, binding("damage_taken", Scaled.constant(100), Duration.ZERO, true, List.of(),
            "reflect"));
        define("thorns_b", true, binding("damage_taken", Scaled.constant(100), Duration.ZERO, true, List.of(),
            "reflect"));
        worn.put(alex, ItemState.EMPTY.with("thorns_a", 1));
        worn.put(steve, ItemState.EMPTY.with("thorns_b", 1));

        hit(steve, alex);

        assertThat(asked).containsExactly("alex:thorns_a", "steve:thorns_b generated");
        assertThat(ran).containsExactly("alex:thorns_a", "steve:thorns_b");
    }

    @Test
    void anActivationTheGateSetsOffFindsTheBindingCoolingDown() {
        define("burst", true, binding("damage_taken", Scaled.constant(100), Duration.ofHours(1), true, List.of(),
            "mark"));
        worn.put(alex, ItemState.EMPTY.with("burst", 1));
        List<Attempt.Outcome> nested = new ArrayList<>();
        pipeline.gate((activation, generated) -> {
            if (!generated) {
                Execution.run(new Execution.Frame(activation.enchantment(), 0, new Budget(0, 0)), () -> {
                    hit(steve, alex);
                    nested.add(lastOf(alex).outcome());
                });
            }
            return true;
        });

        hit(steve, alex);

        assertThat(nested).containsExactly(Attempt.Outcome.COOLDOWN);
        assertThat(ran).containsExactly("alex:burst");
        assertThat(outcomes(alex)).containsExactly(Attempt.Outcome.COOLDOWN, Attempt.Outcome.FIRED);
    }

    /** A pipeline as {@link #pipeline} is, with a random of the same seed and counts of its own. */
    private Pipeline fresh() {
        return new Pipeline(() -> EnchantmentRegistry.of(definitions.values()), types, new Random(7),
            (actor, id) -> denied.contains(actor.getName() + ":" + id), () -> new Budget(targets, 4),
            (source, error) -> errors.add(source + ": " + error.getMessage()), new ProjectileStats());
    }

    /**
     * Runs the same hits, held events, generated hit and shots on {@code target}, and answers the trace of alex,
     * the totals without time, the effects that ran and the turns taken.
     */
    private List<Object> scripted(Pipeline target) {
        ran.clear();
        FakeTurns lead = new FakeTurns();
        Consumer<Activation> struck = activation -> activation.set(Keys.ATTACKER, steve);
        for (int round = 0; round < 4; round++) {
            target.fire("damage_taken", alex, held(alex), struck);
        }
        Pending stands = target.pending("hit");
        target.fire("damage_taken", alex, held(alex), stands, struck);
        stands.settle(false);
        Pending cancelled = target.pending("hit");
        target.fire("damage_taken", alex, held(alex), cancelled, struck);
        cancelled.settle(true);
        Execution.run(new Execution.Frame("aura", 0, new Budget(8, 8)),
            () -> target.fire("damage_taken", alex, held(alex), struck));
        for (int shot = 0; shot < 3; shot++) {
            target.fire(BuiltInTriggers.PROJECTILE_HIT, alex, held(alex), struck(LEAD, lead));
        }
        List<Object> seen = new ArrayList<>();
        target.trace().of(alex.getUniqueId()).forEach(attempt -> seen.add(List.of(attempt.trigger(),
            attempt.enchantment(), attempt.level(), attempt.outcome(), attempt.detail(), attempt.notes())));
        target.stats().totals().forEach((trigger, totals) -> seen.add(List.of(trigger, totals.attempts(),
            totals.fired(), totals.unchanged(), totals.cancelled())));
        seen.add(List.copyOf(ran));
        seen.add(List.copyOf(lead.taken));
        return seen;
    }

    @Test
    void theOpenGateLeavesEveryAttemptAsBefore() {
        idle();
        define("venom", true, binding("damage_taken", Scaled.constant(50), Duration.ZERO, false, List.of(), "mark"));
        define("burst", true, binding("damage_taken", Scaled.constant(100), Duration.ofHours(1), false, List.of(),
            "mark"));
        define("picky", true, binding("damage_taken", Scaled.constant(100), Duration.ZERO, false, List.of("never"),
            "mark"));
        define("lull", true, binding("damage_taken", Scaled.constant(100), Duration.ofHours(1), false, List.of(),
            "idle"));
        define("thorns", true, binding("damage_taken", Scaled.constant(100), Duration.ZERO, true, List.of(), "mark"));
        define("shaper", true, binding("damage_taken", Scaled.constant(100), Duration.ZERO, false, List.of(), "shape",
            "mark"));
        define("boom", true, projectile("shot", Scaled.constant(100), Duration.ZERO, List.of()));
        worn.put(alex, ItemState.EMPTY.with("venom", 1).with("burst", 1).with("picky", 1).with("lull", 1)
            .with("thorns", 1).with("shaper", 1).with("boom", 1));
        Pipeline open = fresh();
        open.gate(ActivationGate.OPEN);
        List<String> questions = new ArrayList<>();
        Pipeline watched = fresh();
        watched.gate((activation, generated) -> questions.add(activation.enchantment()));

        List<Object> before = scripted(fresh());

        assertThat(scripted(open)).isEqualTo(before);
        assertThat(scripted(watched)).isEqualTo(before);
        assertThat(open.trace().of(alex.getUniqueId())).extracting(Attempt::outcome).contains(Attempt.Outcome.FIRED,
            Attempt.Outcome.UNCHANGED, Attempt.Outcome.CHANCE, Attempt.Outcome.CONDITION, Attempt.Outcome.COOLDOWN,
            Attempt.Outcome.CANCELLED, Attempt.Outcome.GENERATED, Attempt.Outcome.ONCE);
        long passed = watched.stats().totals().values().stream()
            .mapToLong(totals -> totals.fired() + totals.unchanged() + totals.cancelled()).sum();
        assertThat(questions).hasSize((int) passed).contains("venom", "burst", "lull", "thorns", "shaper", "boom")
            .doesNotContain("picky");
    }
}
