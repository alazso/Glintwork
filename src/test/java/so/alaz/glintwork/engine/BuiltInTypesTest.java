package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;
import static org.mockito.Mockito.mock;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.block.Block;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.config.ProtectionSettings;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.hook.ProbeCache;
import so.alaz.glintwork.hook.ProtectionCheck;
import so.alaz.glintwork.hook.RegionSource;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;

class BuiltInTypesTest {

    private final RecordingHost host = new RecordingHost();
    private final RecordingProtection protection = new RecordingProtection(host.calls);
    private final EngineTypes types = EngineTypes.empty();
    private final List<String> errors = new ArrayList<>();
    private final LivingEntity self = Fakes.living("self");
    private final LivingEntity victim = Fakes.living("victim");
    private final LivingEntity attacker = Fakes.living("attacker");
    private final Map<String, Relations.Relation> relationOf = new HashMap<>();
    private final List<String> relationAsked = new ArrayList<>();
    private final Relations relations = (actor, other) -> {
        relationAsked.add(other.getName());
        return relationOf.getOrDefault(other.getName(), Relations.Relation.NEUTRAL);
    };
    private final DefinitionParser parser;
    private int targets = 8;
    private Attempt last;

    BuiltInTypesTest() {
        Names names = new Names(() -> List.of("poison", "speed", "wither", "instant_health"),
            () -> List.of("zombie", "player", "husk"), () -> List.of("entity.generic.explode", "block.anvil.land"),
            () -> List.of("flame", "heart"),
            () -> List.of("fall", "entity_attack", "fire"), () -> List.of("armor", "sword", "axe", "bow", "crossbow"),
            () -> List.of("ores", "logs"), () -> List.of("nether_mobs", "end_mobs", "allure_spared"), List::of);
        BuiltInTriggers.register(types.triggers());
        BuiltInTargets.register(types.targets());
        BuiltInEffects.register(types, host, names, protection, relations, new ProjectileStats());
        BuiltInConditions.register(types, host, names, relations);
        parser = new DefinitionParser(types,
            () -> new Vocabulary(Set.of("armor", "sword", "axe"), Set.of(), Set.of("common")));
    }

    private static String file(String conditions, String effects) {
        return file("melee_hit", conditions, effects);
    }

    private static String file(String trigger, String conditions, String effects) {
        return "config-version: 1\nmax-level: 10\ngroups: [armor]\ntriggers:\n  - trigger: " + trigger + "\n"
            + (conditions.isEmpty() ? "" : "    conditions: [" + conditions + "]\n")
            + "    effects: [" + effects + "]\n";
    }

    private static YamlConfiguration yaml(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml;
    }

    private List<ConfigProblem> problems(String conditions, String effects) throws Exception {
        return problems("melee_hit", conditions, effects);
    }

    private List<ConfigProblem> problems(String trigger, String conditions, String effects) throws Exception {
        YamlConfiguration yaml = yaml(file(trigger, conditions, effects));
        ConfigLoadException failure =
            catchThrowableOfType(ConfigLoadException.class, () -> parser.parse("sample", "sample.yml", yaml));
        assertThat(failure).as("the file should fail").isNotNull();
        return failure.problems();
    }

    private Attempt.Outcome run(int level, String conditions, String effects, Consumer<Activation> seed)
        throws Exception {
        return run("melee_hit", level, conditions, effects, seed);
    }

    private Attempt.Outcome run(String trigger, int level, String conditions, String effects,
                                Consumer<Activation> seed) throws Exception {
        return run(trigger, level, conditions, effects, seed, null);
    }

    /**
     * Fires {@code effects} on {@code trigger}, into a pending event that {@code settle} settles, or at once when it
     * is {@code null}, and returns how the attempt ended.
     */
    private Attempt.Outcome run(String trigger, int level, String conditions, String effects,
                                Consumer<Activation> seed, @Nullable Consumer<Pending> settle) throws Exception {
        EnchantmentDefinition definition =
            parser.parse("sample", "sample.yml", yaml(file(trigger, conditions, effects))).entry();
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(definition));
        Pipeline pipeline = new Pipeline(() -> registry, types, new Random(7), (actor, id) -> false,
            () -> new Budget(targets, 4), (source, error) -> errors.add(source + ": " + error), new ProjectileStats());
        Held held = new Held(Slot.CHEST, StoredEnchant.of(ItemState.EMPTY.with("sample", level), registry));
        host.calls.clear();
        protection.asked.clear();
        if (settle == null) {
            pipeline.fire(trigger, self, List.of(held), seed);
        } else {
            Pending pending = pipeline.pending("hit");
            pipeline.fire(trigger, self, List.of(held), pending, seed);
            settle.accept(pending);
        }
        assertThat(errors).isEmpty();
        last = BuiltInTriggers.INTERVAL.equals(trigger)
            ? pipeline.trace().checks(self.getUniqueId()).getLast().latest()
            : pipeline.trace().of(self.getUniqueId()).getLast();
        return last.outcome();
    }

    private List<String> effect(int level, String effects) throws Exception {
        run(level, "", effects, activation -> activation.set(Keys.VICTIM, victim));
        return List.copyOf(host.calls);
    }

    private DamageBox damage(int level, String effects) throws Exception {
        DamageBox box = new DamageBox(10);
        run(level, "", effects, activation -> activation.set(Keys.VICTIM, victim).set(Keys.DAMAGE, box));
        return box;
    }

    @Test
    void healGrowsWithTheLevelUpToItsCap() throws Exception {
        String heal = "{type: heal, amount: {base: 2, per-level: 1, max: 4}}";

        assertThat(effect(1, heal)).containsExactly("heal self 2.0");
        assertThat(effect(2, heal)).containsExactly("heal self 3.0");
        assertThat(effect(9, heal)).containsExactly("heal self 4.0");
        assertThat(effect(3, "{type: heal, target: victim, amount: 1.5}")).containsExactly("heal victim 1.5");
    }

    @Test
    void aPotionHasTheLevelOfTheEnchantmentUnlessItsLevelIsSetAndLastsItsDuration() throws Exception {
        assertThat(effect(1, "{type: potion, potion: poison, duration: 5s}"))
            .containsExactly("potion victim poison 0 100");
        assertThat(effect(4, "{type: potion, potion: poison, duration: 5s}"))
            .containsExactly("potion victim poison 3 100");
        assertThat(effect(9, "{type: potion, target: self, potion: speed, duration: 1m,"
            + " level: {base: 1, per-level: 1, max: 3}}")).containsExactly("potion self speed 2 1200");
    }

    @Test
    void aDurationGrowsWithTheLevelUpToTheLongest() throws Exception {
        String potion = "{type: potion, potion: poison, level: 1, duration: 1250ms, duration-per-level: 1s}";
        assertThat(effect(1, potion)).containsExactly("potion victim poison 0 25");
        assertThat(effect(4, potion)).containsExactly("potion victim poison 0 85");
        assertThat(effect(10, "{type: potion, potion: poison, level: 1, duration: 30m, duration-per-level: 10m}"))
            .containsExactly("potion victim poison 0 72000");

        String fire = "{type: ignite, duration: 2s, duration-per-level: 2s}";
        assertThat(effect(1, fire)).containsExactly("ignite victim 40");
        assertThat(effect(5, fire)).containsExactly("ignite victim 200");
        assertThat(effect(10, "{type: ignite, duration: 1m, duration-per-level: 1m}"))
            .containsExactly("ignite victim 6000");
    }

    @Test
    void healAndDamageMayTakeAShareOfTheHit() throws Exception {
        damage(1, "{type: heal, hit-percent: 50}");
        assertThat(host.calls).containsExactly("heal self 5.0");
        damage(3, "{type: damage, target: victim, amount: {base: 1, per-level: 1}, hit-percent: 100}");
        assertThat(host.calls).containsExactly("damage victim 13.0 by self");
        damage(1, "{type: damage_multiply, factor: 2}, {type: heal, amount: 1, hit-percent: 50}");
        assertThat(host.calls).containsExactly("heal self 11.0");
        assertThat(effect(1, "{type: heal, amount: 2, hit-percent: 50}")).containsExactly("heal self 2.0");
    }

    @Test
    void lethalHoldsWhenTheHitWouldTakeTheLastHealth() throws Exception {
        host.points.put("self", 6.0);

        assertThat(condition("{type: lethal}", activation -> activation.set(Keys.DAMAGE, new DamageBox(6))))
            .isEqualTo(Attempt.Outcome.FIRED);
        assertThat(condition("{type: lethal}", activation -> activation.set(Keys.DAMAGE, new DamageBox(5.5))))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(condition("{type: lethal}", activation -> activation.set(Keys.DAMAGE, new DamageBox(10))
            .set(Keys.FINAL_SHARE, 0.5))).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(condition("{type: lethal}", activation -> activation.set(Keys.DAMAGE, new DamageBox(12))
            .set(Keys.FINAL_SHARE, 0.5))).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(condition("{type: lethal}", activation -> { })).isEqualTo(Attempt.Outcome.CONDITION);
    }

    @Test
    void cleanseRemovesTheListedEffects() throws Exception {
        assertThat(effect(1, "{type: cleanse, potions: [poison, wither]}"))
            .containsExactly("cleanse self [poison, wither]");
        assertThat(effect(1, "{type: cleanse, target: victim, potions: speed}"))
            .containsExactly("cleanse victim [speed]");
    }

    @Test
    void feedGivesFoodAndSaturationUpToTheirCaps() throws Exception {
        String feed = "{type: feed, food: {base: 2, per-level: 2, max: 6}, saturation: {base: 1, per-level: 1, max: 2}}";

        assertThat(effect(1, feed)).containsExactly("feed self 2 1.0");
        assertThat(effect(8, feed)).containsExactly("feed self 6 2.0");
        assertThat(effect(1, "{type: feed, food: 3}")).containsExactly("feed self 3 0.0");
    }

    @Test
    void healAtFullHealthIsUnchanged() throws Exception {
        host.full.add("self");

        assertThat(run(1, "", "{type: heal, amount: 2}", activation -> { })).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(host.calls).containsExactly("heal self 2.0");
        assertThat(last.notes()).containsExactly("The heal effect restored no health: the target is dead or at full"
            + " health, the amount is 0, or a plugin cancelled the healing.");
    }

    @Test
    void healThatRestoresHealthFires() throws Exception {
        host.full.add("victim");

        assertThat(run(1, "", "{type: heal, amount: 2}", activation -> { })).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(last.notes()).isEmpty();
        assertThat(run(1, "", "{type: heal, target: victim, amount: 2}, {type: heal, amount: 1}",
            activation -> activation.set(Keys.VICTIM, victim))).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(host.calls).containsExactly("heal victim 2.0", "heal self 1.0");
    }

    @Test
    void anEffectWhoseTargetTheTriggerLacksChangesNothing() throws Exception {
        assertThat(run(1, "", "{type: heal, target: attacker, amount: 2}", activation -> { }))
            .isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(host.calls).isEmpty();
        assertThat(last.notes()).containsExactly("The trigger melee_hit has no attacker, so nothing happened to it.");

        assertThat(run(1, "", "{type: push, from: attacker, power: 1}",
            activation -> activation.set(Keys.VICTIM, victim))).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(host.calls).isEmpty();
        assertThat(last.notes()).containsExactly("The trigger melee_hit has no attacker, so nothing happened to it.");

        assertThat(run(1, "", "{type: heal, target: attacker, amount: 2}, {type: heal, amount: 1}",
            activation -> { })).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(host.calls).containsExactly("heal self 1.0");
    }

    @Test
    void feedOnAFullBarIsUnchanged() throws Exception {
        host.fed.add("self");

        assertThat(run(1, "", "{type: feed, food: 2}", activation -> { })).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(host.calls).containsExactly("feed self 2 0.0");
        assertThat(last.notes()).containsExactly("The feed effect restored nothing: the target has no hunger, or its"
            + " food and saturation are already as high as the effect takes them.");
        host.fed.clear();
        assertThat(run(1, "", "{type: feed, food: 2}", activation -> { })).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(last.notes()).isEmpty();
    }

    @Test
    void damageIsDealtInTheNameOfTheWearer() throws Exception {
        String damage = "{type: damage, amount: {base: 1, per-level: 0.5, max: 3}}";

        assertThat(effect(1, damage)).containsExactly("damage victim 1.0 by self");
        assertThat(effect(3, damage)).containsExactly("damage victim 2.0 by self");
        assertThat(effect(10, damage)).containsExactly("damage victim 3.0 by self");
    }

    @Test
    void theDamageOfTheHitIsMultipliedAddedToReducedAndCancelled() throws Exception {
        String multiply = "{type: damage_multiply, factor: {base: 1.5, per-level: 0.5, max: 2.5}}";
        assertThat(damage(1, multiply).result()).isEqualTo(15);
        assertThat(damage(2, multiply).result()).isEqualTo(20);
        assertThat(damage(9, multiply).result()).isEqualTo(25);

        String add = "{type: damage_add, amount: {base: 1, per-level: 1, max: 4}}";
        assertThat(damage(1, add).result()).isEqualTo(11);
        assertThat(damage(9, add).result()).isEqualTo(14);

        String reduce = "{type: damage_reduce, percent: {base: 10, per-level: 10, max: 50}}";
        assertThat(damage(1, reduce).result()).isEqualTo(9);
        assertThat(damage(9, reduce).result()).isEqualTo(5);

        DamageBox cancelled = damage(1, "{type: damage_cancel}");
        assertThat(cancelled.cancelled()).isTrue();
        assertThat(host.calls).isEmpty();
    }

    @Test
    void aTriggerWithoutDamageLeavesADamageEffectWithNothingToDo() throws Exception {
        assertThat(effect(1, "{type: damage_multiply, factor: 2}, {type: heal, amount: 1}"))
            .containsExactly("heal self 1.0");
    }

    @Test
    void fireLastsItsDurationAndIsPutOut() throws Exception {
        assertThat(effect(1, "{type: ignite, duration: 3s}")).containsExactly("ignite victim 60");
        assertThat(effect(1, "{type: ignite, target: self, duration: 50ms}")).containsExactly("ignite self 1");
        assertThat(effect(1, "{type: extinguish}")).containsExactly("extinguish self");
    }

    @Test
    void launchPushAndPullScaleUpToTheirCaps() throws Exception {
        String power = "power: {base: 0.5, per-level: 0.25, max: 1}";

        assertThat(effect(1, "{type: launch, " + power + "}")).containsExactly("knock self from nobody 0.0 0.5");
        assertThat(effect(9, "{type: launch, " + power + "}")).containsExactly("knock self from nobody 0.0 1.0");
        assertThat(effect(2, "{type: push, " + power + "}")).containsExactly("knock victim from self 0.75 0.0");
        assertThat(effect(9, "{type: push, " + power + ", lift: 0.4}")).containsExactly("knock victim from self 1.0 0.4");
        assertThat(effect(2, "{type: pull, " + power + "}")).containsExactly("knock victim from self -0.75 0.0");
        assertThat(effect(9, "{type: pull, " + power + "}")).containsExactly("knock victim from self -1.0 0.0");
        assertThat(effect(1, "{type: push, target: self, from: victim, power: 1, lift: 1}"))
            .containsExactly("knock self from victim 1.0 1.0");
        assertThat(effect(1, "{type: push, target: self, from: attacker, power: 1}")).isEmpty();
    }

    @Test
    void lightningHarmsNothingUnlessItHasDamage() throws Exception {
        assertThat(effect(1, "{type: lightning}")).containsExactly("lightning victim");
        assertThat(effect(3, "{type: lightning, damage: {base: 2, per-level: 1, max: 3}}"))
            .containsExactly("lightning victim", "damage victim 3.0 by self");
    }

    @Test
    void lightningWithARadiusDamagesTheEntitiesAroundTheTargetWithinTheBudget() throws Exception {
        host.nearby.addAll(List.of(victim, self, Fakes.living("near1"), Fakes.living("near2"), Fakes.living("near3")));
        targets = 2;

        assertThat(effect(1, "{type: lightning, damage: 4, radius: 3}")).containsExactly("lightning victim",
            "damage victim 4.0 by self", "near victim 3.0", "damage near1 4.0 by self", "damage near2 4.0 by self");
    }

    @Test
    void messageSoundAndParticleReachTheirTarget() throws Exception {
        assertThat(effect(3, "{type: message, text: '<red>Level <level>', where: action_bar}")).containsExactly(
            "message self action_bar <red>Level <level> {enchantment=sample, level=3, player=self, target=self}");
        assertThat(effect(1, "{type: message, target: victim, text: Ouch}")).containsExactly(
            "message victim chat Ouch {enchantment=sample, level=1, player=self, target=victim}");
        assertThat(effect(1, "{type: sound, sound: block.anvil.land}"))
            .containsExactly("sound self block.anvil.land 1.0 1.0");
        assertThat(effect(1, "{type: sound, target: victim, sound: block.anvil.land, volume: 2, pitch: 0.5}"))
            .containsExactly("sound victim block.anvil.land 2.0 0.5");
        assertThat(effect(1, "{type: particle, particle: flame}")).containsExactly("particle self flame 10");
        assertThat(effect(1, "{type: particle, target: victim, particle: heart, count: 3}"))
            .containsExactly("particle victim heart 3");
    }

    @Test
    void anEffectOnATargetTheTriggerDoesNotHaveDoesNothing() throws Exception {
        assertThat(effect(1, "{type: heal, target: attacker, amount: 2}, {type: extinguish}"))
            .containsExactly("extinguish self");
    }

    @Test
    void anEffectOnATargetAnotherThreadOwnsDoesNothingAndSaysSo() throws Exception {
        host.foreign.add("victim");

        assertThat(effect(1, "{type: ignite, target: victim, duration: 5s}, {type: push, power: 1, from: victim},"
            + " {type: extinguish}")).containsExactly("extinguish self");
        assertThat(last.notes()).hasSize(2).allSatisfy(note -> assertThat(note).contains("victim", "another thread"));
    }

    @Test
    void aConditionOnATargetAnotherThreadOwnsDoesNotHold() throws Exception {
        host.foreign.add("victim");
        host.sneaking.add("victim");

        assertThat(run(1, "{type: sneaking, target: victim}", "{type: extinguish}",
            activation -> activation.set(Keys.VICTIM, victim))).isEqualTo(Attempt.Outcome.CONDITION);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "{type: heal, amount: 2000} | triggers[0].effects[0].amount",
        "{type: heal, amount: -1} | triggers[0].effects[0].amount",
        "{type: heal, amount: .nan} | triggers[0].effects[0].amount",
        "{type: heal, amount: {base: 1, per-level: 1, max: 5000}} | triggers[0].effects[0].amount.max",
        "{type: heal, target: nobody, amount: 1} | triggers[0].effects[0].target",
        "{type: potion, potion: poisn, duration: 5s} | triggers[0].effects[0].potion",
        "{type: potion, potion: poison, duration: 2h} | triggers[0].effects[0].duration",
        "{type: potion, potion: poison, duration: 5s, level: 300} | triggers[0].effects[0].level",
        "{type: potion, potion: poison} | triggers[0].effects[0].duration",
        "{type: cleanse, potions: []} | triggers[0].effects[0].potions",
        "{type: cleanse, potions: [poison, withr]} | triggers[0].effects[0].potions[1]",
        "{type: feed, food: 21} | triggers[0].effects[0].food",
        "{type: damage, amount: 1025} | triggers[0].effects[0].amount",
        "{type: damage_multiply, factor: 101} | triggers[0].effects[0].factor",
        "{type: damage_reduce, percent: 150} | triggers[0].effects[0].percent",
        "{type: ignite, duration: 6m} | triggers[0].effects[0].duration",
        "{type: launch, power: 11} | triggers[0].effects[0].power",
        "{type: push, power: 1, lift: 11} | triggers[0].effects[0].lift",
        "{type: lightning, radius: 17} | triggers[0].effects[0].radius",
        "{type: lightning, damage: 2000} | triggers[0].effects[0].damage",
        "{type: message, text: hi, where: title} | triggers[0].effects[0].where",
        "{type: sound, sound: block.anvil.lnd} | triggers[0].effects[0].sound",
        "{type: sound, sound: block.anvil.land, pitch: 3} | triggers[0].effects[0].pitch",
        "{type: particle, particle: flame, count: 101} | triggers[0].effects[0].count",
        "{type: particle, particle: dust} | triggers[0].effects[0].particle",
        "{type: heal, amount: 1, radius: 3} | triggers[0].effects[0].radius",
        "{type: heal, hit-percent: 1001} | triggers[0].effects[0].hit-percent",
        "{type: potion, potion: poison, duration: 5s, duration-per-level: 2h} | triggers[0].effects[0].duration-per-level",
    })
    void aValueOutOfRangeIsALoadError(String effect, String path) throws Exception {
        assertThat(problems("", effect)).extracting(ConfigProblem::path).containsExactly(path);
    }

    @Test
    void aLoadErrorNamesTheRangeAndTheNearestName() throws Exception {
        assertThat(problems("", "{type: heal, amount: 2000}")).singleElement().extracting(ConfigProblem::message)
            .isEqualTo("triggers[0].effects[0].amount is 2000, which is not a number from 0 to 1024, or base,"
                + " per-level and max beneath it; set it to a number from 0 to 1024, or base, per-level and max"
                + " beneath it.");
        assertThat(problems("", "{type: potion, potion: poisn, duration: 5s}")).singleElement()
            .extracting(ConfigProblem::message)
            .isEqualTo("triggers[0].effects[0].potion is \"poisn\", which is not a potion effect; use poison.");
        assertThat(problems("{type: damage_cause, causes: [fal]}", "{type: extinguish}")).singleElement()
            .extracting(ConfigProblem::message)
            .isEqualTo("triggers[0].conditions[0].causes[0] is \"fal\", which is not a damage cause; use fall.");
    }

    private Attempt.Outcome condition(String conditions, Consumer<Activation> seed) throws Exception {
        return run(1, conditions, "{type: extinguish}", seed);
    }

    @Test
    void damageCauseHoldsForAListedCause() throws Exception {
        String cause = "{type: damage_cause, causes: [fall, fire]}";

        assertThat(condition(cause, activation -> activation.set(Keys.CAUSE, "fall")))
            .isEqualTo(Attempt.Outcome.FIRED);
        assertThat(condition(cause, activation -> activation.set(Keys.CAUSE, "entity_attack")))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(condition(cause, activation -> { })).isEqualTo(Attempt.Outcome.CONDITION);
    }

    @Test
    void healthBelowComparesWithTheShareOfTheMaximum() throws Exception {
        host.health.put("self", 30.0);
        host.health.put("victim", 80.0);

        assertThat(condition("{type: health_below, percent: 40}", activation -> { }))
            .isEqualTo(Attempt.Outcome.FIRED);
        assertThat(condition("{type: health_below, percent: 30}", activation -> { }))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(condition("{type: health_below, target: victim, percent: 90}",
            activation -> activation.set(Keys.VICTIM, victim))).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(condition("{type: health_below, target: victim, percent: 90}", activation -> { }))
            .isEqualTo(Attempt.Outcome.CONDITION);

        host.points.put("self", 8.0);
        assertThat(condition("{type: health_at_most, health: 8}", activation -> { })).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(condition("{type: health_at_most, health: 7.5}", activation -> { }))
            .isEqualTo(Attempt.Outcome.CONDITION);
    }

    @Test
    void fallenHoldsFromTheNumberOfBlocksTheTargetFell() throws Exception {
        assertThat(condition("{type: fallen, blocks: 3}", activation -> { })).isEqualTo(Attempt.Outcome.CONDITION);

        host.falls.put("self", 2.99);
        assertThat(condition("{type: fallen, blocks: 3}", activation -> { })).isEqualTo(Attempt.Outcome.CONDITION);
        host.falls.put("self", 3.0);
        assertThat(condition("{type: fallen, blocks: 3}", activation -> { })).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(condition("{type: fallen, blocks: 0.1}", activation -> { })).isEqualTo(Attempt.Outcome.FIRED);
        host.falls.put("self", 40.0);
        assertThat(condition("{type: fallen, blocks: 3}", activation -> { })).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(condition("{type: fallen, blocks: 40.5}", activation -> { })).isEqualTo(Attempt.Outcome.CONDITION);
    }

    @Test
    void fallenReadsTheNamedTargetAndFailsWithoutOne() throws Exception {
        host.falls.put("self", 10.0);
        host.falls.put("victim", 5.0);
        String victimFell = "{type: fallen, target: victim, blocks: 4}";

        assertThat(condition(victimFell, activation -> activation.set(Keys.VICTIM, victim)))
            .isEqualTo(Attempt.Outcome.FIRED);
        assertThat(condition("{type: fallen, target: victim, blocks: 6}",
            activation -> activation.set(Keys.VICTIM, victim))).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(condition(victimFell, activation -> { })).isEqualTo(Attempt.Outcome.CONDITION);
    }

    @Test
    void foodBelowHoldsUnderTheNumber() throws Exception {
        host.food.put("self", 12);

        assertThat(condition("{type: food_below, food: 13}", activation -> { })).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(condition("{type: food_below, food: 12}", activation -> { }))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.detail()).isEqualTo("food_below");

        host.food.put("self", 20);
        assertThat(condition("{type: food_below, food: 20}", activation -> { }))
            .isEqualTo(Attempt.Outcome.CONDITION);
        host.food.put("self", 0);
        assertThat(condition("{type: food_below, food: 1}", activation -> { })).isEqualTo(Attempt.Outcome.FIRED);
    }

    @Test
    void foodBelowNeverHoldsForAMob() throws Exception {
        assertThat(host.food(self)).isEqualTo(-1);
        assertThat(condition("{type: food_below, food: 20}", activation -> { }))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(condition("{type: food_below, food: 1}", activation -> { }))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(host.food(Fakes.player("alex"))).isEqualTo(20);
    }

    @Test
    void sneakingTargetTypeWorldAndItemGroupReadTheHost() throws Exception {
        Consumer<Activation> hit = activation -> activation.set(Keys.VICTIM, victim).set(Keys.ATTACKER, attacker);

        assertThat(condition("{type: sneaking}", hit)).isEqualTo(Attempt.Outcome.CONDITION);
        host.sneaking.add("self");
        assertThat(condition("{type: sneaking}", hit)).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(condition("{type: sneaking, target: attacker}", hit)).isEqualTo(Attempt.Outcome.CONDITION);

        host.types.put("victim", "player");
        assertThat(condition("{type: target_type, types: [player]}", hit)).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(condition("{type: target_type, types: [husk, zombie]}", hit)).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(condition("{type: target_type, target: attacker, types: zombie}", hit))
            .isEqualTo(Attempt.Outcome.FIRED);

        assertThat(condition("{type: world, worlds: [world, world_nether]}", hit)).isEqualTo(Attempt.Outcome.FIRED);
        host.world = "arena";
        assertThat(condition("{type: world, worlds: [world, world_nether]}", hit))
            .isEqualTo(Attempt.Outcome.CONDITION);

        assertThat(condition("{type: item_group, groups: [axe]}", hit)).isEqualTo(Attempt.Outcome.CONDITION);
        host.heldGroups.add("axe");
        assertThat(condition("{type: item_group, groups: [sword, axe]}", hit)).isEqualTo(Attempt.Outcome.FIRED);
    }

    @Test
    void hasPotionReadsTheEffectsOfItsTarget() throws Exception {
        Consumer<Activation> hit = activation -> activation.set(Keys.VICTIM, victim);
        host.active.put("self poison", new RecordingHost.Active(0, 100));

        assertThat(condition("{type: has_potion, potions: [poison]}", hit)).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(condition("{type: has_potion, potions: [wither]}", hit)).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.detail()).isEqualTo("has_potion");
        assertThat(last.notes()).isEmpty();
        assertThat(condition("{type: has_potion, potions: [wither, poison]}", hit)).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(condition("{type: has_potion, target: victim, potions: [poison]}", hit))
            .isEqualTo(Attempt.Outcome.CONDITION);

        host.active.put("victim wither", new RecordingHost.Active(1, Integer.MAX_VALUE));
        assertThat(condition("{type: has_potion, target: victim, potions: [wither]}", hit))
            .isEqualTo(Attempt.Outcome.FIRED);
        host.active.put("self poison", new RecordingHost.Active(0, 0));
        assertThat(condition("{type: has_potion, potions: [poison]}", hit)).isEqualTo(Attempt.Outcome.CONDITION);
    }

    @Test
    void hasPotionOnATargetAnotherThreadOwnsIsFalseWithTheNote() throws Exception {
        host.foreign.add("victim");
        host.active.put("victim poison", new RecordingHost.Active(0, 100));

        assertThat(condition("{type: has_potion, target: victim, potions: [poison]}",
            activation -> activation.set(Keys.VICTIM, victim))).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.detail()).isEqualTo("has_potion");
        assertThat(last.notes()).containsExactly(
            "The victim is in a part of the world another thread runs, so nothing happened to it.");
    }

    @Test
    void outOfFireHoldsWhenTheTargetTouchesNoFire() throws Exception {
        Consumer<Activation> hit = activation -> activation.set(Keys.VICTIM, victim);

        assertThat(condition("{type: out_of_fire}", hit)).isEqualTo(Attempt.Outcome.FIRED);
        host.inFire.add("self");
        assertThat(condition("{type: out_of_fire}", hit)).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.detail()).isEqualTo("out_of_fire");
        assertThat(last.notes()).isEmpty();
        assertThat(condition("{type: out_of_fire, target: victim}", hit)).isEqualTo(Attempt.Outcome.FIRED);
        host.inFire.add("victim");
        assertThat(condition("{type: out_of_fire, target: victim}", hit)).isEqualTo(Attempt.Outcome.CONDITION);

        host.inFire.remove("victim");
        host.foreign.add("victim");
        assertThat(condition("{type: out_of_fire, target: victim}", hit)).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.notes()).containsExactly(
            "The victim is in a part of the world another thread runs, so nothing happened to it.");
    }

    @Test
    void targetTypeReadsTheCarriedTypeOfAForeignVictim() throws Exception {
        host.foreign.add("victim");
        host.types.put("victim", "husk");
        Consumer<Activation> carried = activation -> activation.set(Keys.VICTIM, victim)
            .set(Keys.VICTIM_TYPE, "player");

        assertThat(condition("{type: target_type, types: [player]}", carried)).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(last.notes()).isEmpty();
        assertThat(condition("{type: target_type, types: [husk, zombie]}", carried))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(condition("{type: target_type, types: [husk]}", activation -> activation.set(Keys.VICTIM, victim)))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.notes()).singleElement().asString().contains("victim", "another thread");
    }

    @Test
    void targetTypeReadsTheCarriedTypeOfAnAttackerThatIsNotSet() throws Exception {
        Consumer<Activation> carried = activation -> activation.set(Keys.ATTACKER_TYPE, "player");

        assertThat(condition("{type: target_type, target: attacker, types: [player]}", carried))
            .isEqualTo(Attempt.Outcome.FIRED);
        assertThat(condition("{type: target_type, target: attacker, types: [zombie]}", carried))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(condition("{type: target_type, types: [player]}", carried)).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.notes()).containsExactly("The trigger melee_hit has no victim, so nothing happened to it.");
    }

    @Test
    void targetTypeStillResolvesWhenNothingIsCarried() throws Exception {
        host.types.put("victim", "husk");
        host.types.put("self", "player");
        Consumer<Activation> hit = activation -> activation.set(Keys.VICTIM, victim).set(Keys.ATTACKER_TYPE, "zombie")
            .set(Keys.VICTIM_TYPE, "zombie");

        assertThat(condition("{type: target_type, types: [husk]}", activation -> activation.set(Keys.VICTIM, victim)))
            .isEqualTo(Attempt.Outcome.FIRED);
        assertThat(condition("{type: target_type, target: self, types: [player]}", hit))
            .isEqualTo(Attempt.Outcome.FIRED);
        assertThat(types.targets().find("self").orElseThrow().type(new Activation("kill", self, "sample", 1, null)
            .set(Keys.VICTIM_TYPE, "zombie").set(Keys.ATTACKER_TYPE, "zombie"))).isNull();
    }

    private static Shot shotFrom(@Nullable String launcher) {
        UUID arrow = UUID.nameUUIDFromBytes("arrow".getBytes(StandardCharsets.UTF_8));
        return new Shot(arrow, arrow, false, false, launcher);
    }

    @Test
    void itemGroupUnderProjectileHitTestsTheLauncherOfTheProjectile() throws Exception {
        host.itemGroups.put("minecraft:bow", Set.of("bow"));
        host.itemGroups.put("minecraft:crossbow", Set.of("crossbow"));
        host.heldGroups.add("crossbow");

        assertThat(run("projectile_hit", 1, "{type: item_group, groups: [bow]}", "{type: extinguish}",
            activation -> activation.set(Keys.SHOT, shotFrom("minecraft:bow")))).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(host.calls).contains("itemIn minecraft:bow [bow]");
        assertThat(run("projectile_hit", 1, "{type: item_group, groups: [bow]}", "{type: extinguish}",
            activation -> activation.set(Keys.SHOT, shotFrom("minecraft:crossbow"))))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(run("projectile_hit", 1, "{type: item_group, groups: [crossbow]}", "{type: extinguish}",
            activation -> activation.set(Keys.SHOT, shotFrom(null)))).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(host.calls).noneMatch(call -> call.startsWith("itemIn"));
        assertThat(run("projectile_launch", 1, "{type: item_group, groups: [bow, crossbow]}", "{type: extinguish}",
            activation -> activation.set(Keys.SHOT, shotFrom("minecraft:crossbow"))))
            .isEqualTo(Attempt.Outcome.FIRED);
    }

    @Test
    void itemGroupUnderMeleeHitStillTestsTheItemInTheSlot() throws Exception {
        host.itemGroups.put("minecraft:bow", Set.of("bow"));
        Consumer<Activation> hit = activation -> activation.set(Keys.VICTIM, victim);

        assertThat(condition("{type: item_group, groups: [bow]}", hit)).isEqualTo(Attempt.Outcome.CONDITION);
        host.heldGroups.add("bow");
        assertThat(condition("{type: item_group, groups: [bow]}", hit)).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(host.calls).noneMatch(call -> call.startsWith("itemIn"));
    }

    @Test
    void blockGroupHoldsForTheBlockOfTheTriggerInAListedGroup() throws Exception {
        String ores = "{type: block_group, groups: [ores, logs]}";
        Consumer<Activation> mined = activation -> activation.set(Keys.BLOCK, mock(Block.class));

        assertThat(condition(ores, activation -> { })).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(condition(ores, mined)).isEqualTo(Attempt.Outcome.CONDITION);
        host.blockGroups.add("logs");
        assertThat(condition(ores, mined)).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(host.calls).contains("blockIn [ores, logs]");
    }

    @Test
    void blockGroupTestsTheTypeABrokenBlockHadBeforeItBroke() throws Exception {
        String ores = "{type: block_group, groups: [ores, logs]}";
        Consumer<Activation> dropped = activation -> activation.set(Keys.BROKEN, "iron_ore")
            .set(Keys.BLOCK, mock(Block.class));

        assertThat(condition(ores, dropped)).isEqualTo(Attempt.Outcome.CONDITION);
        host.typeGroups.put("iron_ore", Set.of("ores"));
        assertThat(condition(ores, dropped)).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(host.calls).contains("typeIn iron_ore [ores, logs]").noneMatch(call -> call.startsWith("blockIn"));
    }

    @Test
    void entityGroupHoldsForATargetOfAListedGroup() throws Exception {
        String nether = "{type: entity_group, groups: [nether_mobs]}";
        Consumer<Activation> hit = activation -> activation.set(Keys.VICTIM, victim).set(Keys.ATTACKER, attacker);
        host.entityGroups.put("blaze", Set.of("nether_mobs"));
        host.types.put("victim", "blaze");

        assertThat(condition(nether, hit)).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(host.calls).contains("entityIn blaze [nether_mobs]");
        assertThat(condition("{type: entity_group, groups: [end_mobs, allure_spared]}", hit))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.detail()).isEqualTo("entity_group");
        assertThat(host.calls).contains("entityIn blaze [end_mobs, allure_spared]");

        host.types.put("victim", "zombie");
        assertThat(condition(nether, hit)).isEqualTo(Attempt.Outcome.CONDITION);
        host.types.put("attacker", "blaze");
        assertThat(condition("{type: entity_group, target: attacker, groups: [nether_mobs]}", hit))
            .isEqualTo(Attempt.Outcome.FIRED);
    }

    @Test
    void entityGroupWithOutsideHoldsForATargetInNoneOfTheGroups() throws Exception {
        String spared = "{type: entity_group, groups: [allure_spared], outside: true}";
        Consumer<Activation> hit = activation -> activation.set(Keys.VICTIM, victim);
        host.entityGroups.put("player", Set.of("allure_spared"));

        host.types.put("victim", "zombie");
        assertThat(condition(spared, hit)).isEqualTo(Attempt.Outcome.FIRED);
        host.types.put("victim", "player");
        assertThat(condition(spared, hit)).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(host.calls).containsExactly("entityIn player [allure_spared]");
        assertThat(condition("{type: entity_group, groups: [allure_spared], outside: false}", hit))
            .isEqualTo(Attempt.Outcome.FIRED);
    }

    @Test
    void entityGroupReadsTheCarriedTypeOfAForeignVictim() throws Exception {
        host.foreign.add("victim");
        host.types.put("victim", "zombie");
        host.entityGroups.put("blaze", Set.of("nether_mobs"));
        Consumer<Activation> carried = activation -> activation.set(Keys.VICTIM, victim)
            .set(Keys.VICTIM_TYPE, "blaze");

        assertThat(condition("{type: entity_group, groups: [nether_mobs]}", carried))
            .isEqualTo(Attempt.Outcome.FIRED);
        assertThat(last.notes()).isEmpty();
        assertThat(host.calls).contains("entityIn blaze [nether_mobs]");
        assertThat(condition("{type: entity_group, groups: [nether_mobs], outside: true}", carried))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(condition("{type: entity_group, groups: [end_mobs]}", carried))
            .isEqualTo(Attempt.Outcome.CONDITION);
    }

    @Test
    void entityGroupReadsTheCarriedTypeOfAnAttackerThatIsNotSet() throws Exception {
        host.entityGroups.put("blaze", Set.of("nether_mobs"));
        Consumer<Activation> carried = activation -> activation.set(Keys.ATTACKER_TYPE, "blaze");

        assertThat(condition("{type: entity_group, target: attacker, groups: [nether_mobs]}", carried))
            .isEqualTo(Attempt.Outcome.FIRED);
        assertThat(condition("{type: entity_group, target: attacker, groups: [end_mobs]}", carried))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(condition("{type: entity_group, target: attacker, groups: [end_mobs], outside: true}", carried))
            .isEqualTo(Attempt.Outcome.FIRED);
    }

    @ParameterizedTest(name = "outside: {0}")
    @CsvSource({"false", "true"})
    void entityGroupNeverHoldsWithoutATargetOrForAVictimAnotherThreadRuns(boolean outside) throws Exception {
        String nether = "{type: entity_group, groups: [nether_mobs], outside: " + outside + "}";

        assertThat(condition(nether, activation -> activation.set(Keys.ATTACKER_TYPE, "blaze")))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.notes()).containsExactly("The trigger melee_hit has no victim, so nothing happened to it.");
        assertThat(host.calls).noneMatch(call -> call.startsWith("entityIn"));

        host.foreign.add("victim");
        assertThat(condition(nether, activation -> activation.set(Keys.VICTIM, victim)))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.notes()).singleElement().asString().contains("victim", "another thread");
        assertThat(host.calls).noneMatch(call -> call.startsWith("entityIn"));
    }

    @Test
    void entityGroupWithRidersCountsATargetThatAnEntityOfTheGroupsRides() throws Exception {
        String spared = "{type: entity_group, groups: [allure_spared], outside: true, riders: true}";
        Consumer<Activation> hit = activation -> activation.set(Keys.VICTIM, victim);
        host.entityGroups.put("player", Set.of("allure_spared"));
        host.types.put("victim", "horse");
        host.riders.put("victim", List.of("player"));

        assertThat(condition(spared, hit)).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(host.calls).containsExactly("entityIn horse [allure_spared]", "riders victim",
            "entityIn player [allure_spared]");
        assertThat(condition("{type: entity_group, groups: [allure_spared], riders: true}", hit))
            .isEqualTo(Attempt.Outcome.FIRED);

        assertThat(condition("{type: entity_group, groups: [allure_spared], outside: true}", hit))
            .isEqualTo(Attempt.Outcome.FIRED);
        assertThat(host.calls).noneMatch(call -> call.startsWith("riders"));

        host.riders.put("victim", List.of("zombie", "armor_stand"));
        assertThat(condition(spared, hit)).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(host.calls).contains("entityIn zombie [allure_spared]", "entityIn armor_stand [allure_spared]");

        host.types.put("victim", "player");
        host.riders.put("victim", List.of("zombie"));
        assertThat(condition(spared, hit)).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(host.calls).noneMatch(call -> call.startsWith("riders"));
    }

    @Test
    void entityGroupWithRidersAndACarriedTypeReadsNoRidersAndSaysSo() throws Exception {
        String spared = "{type: entity_group, groups: [allure_spared], outside: true, riders: true}";
        host.entityGroups.put("player", Set.of("allure_spared"));
        host.types.put("victim", "horse");
        host.riders.put("victim", List.of("player"));

        assertThat(run("kill", 1, spared, "{type: extinguish}",
            activation -> activation.set(Keys.VICTIM, victim).set(Keys.VICTIM_TYPE, "horse")))
            .isEqualTo(Attempt.Outcome.FIRED);
        assertThat(host.calls).contains("entityIn horse [allure_spared]")
            .noneMatch(call -> call.startsWith("riders"));
        assertThat(last.notes())
            .containsExactly("The kill trigger carries only the type of the victim, so its riders were not read.");

        assertThat(run("kill", 1, spared, "{type: extinguish}",
            activation -> activation.set(Keys.VICTIM, victim).set(Keys.VICTIM_TYPE, "player")))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.notes()).isEmpty();
    }

    @Test
    void entityGroupDescribesWhenItNeverHolds() throws Exception {
        assertThat(types.conditions().find("entity_group")).get().extracting(EngineType::description)
            .isEqualTo("Holds when the target is of an entity type in one of the listed entity groups of groups.yml,"
                + " or in none of them when outside is true. A mob counts by its type, wherever it is. With riders"
                + " true, a target that an entity of the groups rides, such as a horse with a player on it, counts as"
                + " in them too. It never holds when the trigger has no such target, or when the target is run by"
                + " another thread and the trigger does not carry its type.");

        host.foreign.add("victim");
        host.entityGroups.put("ghast", Set.of("nether_mobs"));
        assertThat(condition("{type: entity_group, groups: [nether_mobs]}",
            activation -> activation.set(Keys.VICTIM, victim).set(Keys.VICTIM_TYPE, "ghast")))
            .isEqualTo(Attempt.Outcome.FIRED);
    }

    @Test
    void anEntityGroupThatIsNotOneIsALoadErrorWithAFix() throws Exception {
        assertThat(problems("{type: entity_group, groups: [nether_mob]}", "{type: extinguish}")).singleElement()
            .satisfies(problem -> assertThat(problem.path()).isEqualTo("triggers[0].conditions[0].groups[0]"))
            .extracting(ConfigProblem::message).asString()
            .contains("is \"nether_mob\", which is not an entity group; use nether_mobs.");
    }

    /** A check of the interval trigger after the wearer walked {@code distance} blocks, steering. */
    private static MotionCheck walked(double distance, Duration sinceTurn) {
        return new MotionCheck(false, false, distance, null, true, sinceTurn);
    }

    /** Fires {@code condition} on the interval trigger with {@code motion} and returns how the check ended. */
    private Attempt.Outcome moving(String condition, @Nullable MotionCheck motion) throws Exception {
        return run(BuiltInTriggers.INTERVAL, 1, condition, "{type: extinguish}", activation -> {
            if (motion != null) {
                activation.set(Keys.MOTION, motion);
            }
        });
    }

    @Test
    void movingReadsItsOptions() throws Exception {
        assertThat(moving("{type: moving}", walked(1, Duration.ofSeconds(60)))).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(moving("{type: moving}", walked(0.9, Duration.ZERO))).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.detail()).isEqualTo("moving");
        assertThat(last.notes()).containsExactly("The wearer moved 0.9 blocks since the last check, less than 1.");
        assertThat(moving("{type: moving}", walked(5, Duration.ofSeconds(61)))).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.notes()).containsExactly("The wearer has not turned the view for more than 1m.");

        assertThat(moving("{type: moving, blocks: 2}", walked(1.5, Duration.ZERO)))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.notes()).containsExactly("The wearer moved 1.5 blocks since the last check, less than 2.");
        assertThat(moving("{type: moving, blocks: 2}", walked(2.5, Duration.ZERO))).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(moving("{type: moving, turned-within: 10s}", walked(5, Duration.ofSeconds(11))))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.notes()).containsExactly("The wearer has not turned the view for more than 10s.");
        assertThat(moving("{type: moving, turned-within: 10m}", walked(5, Duration.ofMinutes(9))))
            .isEqualTo(Attempt.Outcome.FIRED);
        assertThat(moving("{type: moving}", new MotionCheck(false, false, 5, "minecart", true, Duration.ZERO)))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.notes()).containsExactly("The wearer rides a minecart, which does not count as moving.");
    }

    @Test
    void movingWithoutAMotionIsFalseWithANote() throws Exception {
        assertThat(moving("{type: moving}", null)).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.detail()).isEqualTo("moving");
        assertThat(last.notes()).containsExactly("The trigger interval carries no check of how the wearer moved.");
    }

    @Test
    void movingUnderMeleeHitIsAnError() throws Exception {
        assertThat(problems("{type: moving}", "{type: extinguish}")).singleElement().extracting(ConfigProblem::message)
            .isEqualTo("triggers[0].conditions[0].type is moving, which holds only under the trigger interval;"
                + " move it under trigger: interval.");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "{type: moving, blocks: 0.05} | triggers[0].conditions[0].blocks",
        "{type: moving, blocks: 17} | triggers[0].conditions[0].blocks",
        "{type: moving, turned-within: 0s} | triggers[0].conditions[0].turned-within",
        "{type: moving, turned-within: 11m} | triggers[0].conditions[0].turned-within",
    })
    void aMovingOptionOutsideItsRangeIsALoadError(String condition, String path) throws Exception {
        assertThat(problems(BuiltInTriggers.INTERVAL, condition, "{type: extinguish}")).extracting(ConfigProblem::path)
            .containsExactly(path);
    }

    @Test
    void crouchingHoldsForAWearerOnTheirOwnFeetWhoTurnedTheView() throws Exception {
        assertThat(moving("{type: crouching}", walked(0, Duration.ZERO))).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.detail()).isEqualTo("crouching");
        assertThat(last.notes()).containsExactly("The wearer does not crouch on their own feet.");
        host.sneaking.add("self");
        assertThat(moving("{type: crouching}", walked(0, Duration.ZERO))).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.notes()).containsExactly("The wearer does not crouch on their own feet.");

        host.crouching.add("self");
        assertThat(moving("{type: crouching}", walked(0, Duration.ofSeconds(60)))).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(moving("{type: crouching}", new MotionCheck(true, true, 70, null, false, Duration.ZERO)))
            .isEqualTo(Attempt.Outcome.FIRED);
        assertThat(moving("{type: crouching}", walked(0, Duration.ofSeconds(61))))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.detail()).isEqualTo("crouching");
        assertThat(last.notes()).containsExactly("The wearer has not turned the view for more than 1m.");
        assertThat(moving("{type: crouching, turned-within: 10s}", walked(0, Duration.ofSeconds(11))))
            .isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.notes()).containsExactly("The wearer has not turned the view for more than 10s.");
        assertThat(moving("{type: crouching, turned-within: 10m}", walked(0, Duration.ofMinutes(9))))
            .isEqualTo(Attempt.Outcome.FIRED);
    }

    @Test
    void crouchingWithoutAMotionIsFalseWithANote() throws Exception {
        host.crouching.add("self");

        assertThat(moving("{type: crouching}", null)).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.detail()).isEqualTo("crouching");
        assertThat(last.notes()).containsExactly("The trigger interval carries no check of how the wearer moved.");
    }

    @Test
    void crouchingUnderMeleeHitIsAnError() throws Exception {
        assertThat(problems("{type: crouching}", "{type: extinguish}")).singleElement()
            .extracting(ConfigProblem::message)
            .isEqualTo("triggers[0].conditions[0].type is crouching, which holds only under the trigger interval;"
                + " move it under trigger: interval.");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "{type: crouching, turned-within: 0s} | triggers[0].conditions[0].turned-within",
        "{type: crouching, turned-within: 11m} | triggers[0].conditions[0].turned-within",
        "{type: crouching, turned-within: soon} | triggers[0].conditions[0].turned-within",
    })
    void aCrouchingOptionOutsideItsRangeIsALoadError(String condition, String path) throws Exception {
        assertThat(problems(BuiltInTriggers.INTERVAL, condition, "{type: extinguish}")).extracting(ConfigProblem::path)
            .containsExactly(path);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "{type: damage_cause} | triggers[0].conditions[0].causes",
        "{type: damage_cause, causes: []} | triggers[0].conditions[0].causes",
        "{type: health_below, percent: 101} | triggers[0].conditions[0].percent",
        "{type: target_type, types: [zombi]} | triggers[0].conditions[0].types[0]",
        "{type: item_group, groups: [wand]} | triggers[0].conditions[0].groups[0]",
        "{type: block_group, groups: [ore]} | triggers[0].conditions[0].groups[0]",
        "{type: block_group} | triggers[0].conditions[0].groups",
        "{type: entity_group, groups: [nether_mob]} | triggers[0].conditions[0].groups[0]",
        "{type: entity_group, groups: [zombie]} | triggers[0].conditions[0].groups[0]",
        "{type: entity_group} | triggers[0].conditions[0].groups",
        "{type: entity_group, groups: []} | triggers[0].conditions[0].groups",
        "{type: entity_group, groups: [nether_mobs], target: bystander} | triggers[0].conditions[0].target",
        "{type: entity_group, groups: [nether_mobs], outside: maybe} | triggers[0].conditions[0].outside",
        "{type: entity_group, groups: [nether_mobs], riders: 1} | triggers[0].conditions[0].riders",
        "{type: sneaking, target: bystander} | triggers[0].conditions[0].target",
        "{type: world} | triggers[0].conditions[0].worlds",
        "{type: health_at_most, health: 2000} | triggers[0].conditions[0].health",
        "{type: food_below} | triggers[0].conditions[0].food",
        "{type: food_below, food: 0} | triggers[0].conditions[0].food",
        "{type: food_below, food: 21} | triggers[0].conditions[0].food",
        "{type: food_below, food: 2.5} | triggers[0].conditions[0].food",
        "{type: fallen} | triggers[0].conditions[0].blocks",
        "{type: fallen, blocks: 0} | triggers[0].conditions[0].blocks",
        "{type: fallen, blocks: 1025} | triggers[0].conditions[0].blocks",
        "{type: fallen, blocks: far} | triggers[0].conditions[0].blocks",
        "{type: fallen, blocks: 3, target: bystander} | triggers[0].conditions[0].target",
        "{type: has_potion} | triggers[0].conditions[0].potions",
        "{type: has_potion, potions: []} | triggers[0].conditions[0].potions",
        "{type: has_potion, potions: [posion]} | triggers[0].conditions[0].potions[0]",
        "{type: has_potion, potions: [poison], target: bystander} | triggers[0].conditions[0].target",
        "{type: out_of_fire, target: bystander} | triggers[0].conditions[0].target",
    })
    void aMistakeInAConditionIsALoadError(String condition, String path) throws Exception {
        assertThat(problems(condition, "{type: extinguish}")).extracting(ConfigProblem::path).containsExactly(path);
    }

    @Test
    void everyBuiltInTypeDescribesItself() {
        assertThat(types.targets().ids()).containsExactly("attacker", "self", "victim");
        assertThat(types.effects().ids()).containsExactly("area_damage", "area_push", "cleanse", "damage",
            "damage_add", "damage_cancel", "damage_multiply", "damage_per_friend", "damage_reduce", "extinguish",
            "feed", "friends_potion", "heal", "ignite", "launch", "lightning", "message", "particle", "potion", "pull",
            "push", "sound");
        assertThat(types.conditions().ids()).containsExactly("block_group", "crouching", "damage_cause",
            "entity_group", "fallen", "food_below", "friendly", "has_potion", "health_at_most", "health_below",
            "item_group", "lethal", "moving", "out_of_fire", "sneaking", "target_type", "world");
        assertThat(types.effects().all()).allSatisfy(type -> assertThat(type.description()).isNotBlank());
        assertThat(types.conditions().all()).allSatisfy(type -> assertThat(type.description()).isNotBlank());
        assertThat(types.targets().find("victim").orElseThrow().resolve(
            new Activation("melee_hit", self, "sample", 1, null))).isNull();
    }

    /** Fires {@code effects} on {@code trigger} with a victim and an attacker and returns what the host did. */
    private List<String> on(String trigger, String effects) throws Exception {
        run(trigger, 1, "", effects, activation -> activation.set(Keys.VICTIM, victim).set(Keys.ATTACKER, attacker));
        return List.copyOf(host.calls);
    }

    private void deny(Protection.Action action, String reason) {
        protection.answers.put(action, Protection.Decision.deny(action, reason));
    }

    @Test
    void theDirectTargetIsTheVictimOfAHitOrAShotOnly() {
        for (String trigger : List.of("melee_hit", "projectile_hit")) {
            Activation hit = new Activation(trigger, self, "sample", 1, null).set(Keys.VICTIM, victim)
                .set(Keys.ATTACKER, attacker);
            assertThat(BuiltInEffects.direct(hit)).contains(victim);
            assertThat(BuiltInEffects.secondary(hit, self)).isFalse();
            assertThat(BuiltInEffects.secondary(hit, victim)).isFalse();
            assertThat(BuiltInEffects.secondary(hit, attacker)).isTrue();
            hit.cancelStood();
            assertThat(BuiltInEffects.direct(hit)).as(trigger).isEmpty();
            assertThat(BuiltInEffects.secondary(hit, victim)).isTrue();
            assertThat(BuiltInEffects.secondary(hit, self)).isFalse();
        }
        for (String trigger : List.of("damage_taken", "kill", "fish", "death", "interact")) {
            Activation other = new Activation(trigger, self, "sample", 1, null).set(Keys.VICTIM, victim)
                .set(Keys.ATTACKER, attacker);
            assertThat(BuiltInEffects.direct(other)).as(trigger).isEmpty();
            assertThat(BuiltInEffects.secondary(other, self)).isFalse();
            assertThat(BuiltInEffects.secondary(other, victim)).isTrue();
            assertThat(BuiltInEffects.secondary(other, attacker)).isTrue();
        }
        assertThat(BuiltInEffects.direct(new Activation("melee_hit", self, "sample", 1, null))).isEmpty();
    }

    @Test
    void aPotionOnTheAttackerIsAskedForAndADenialIsNotedOnAFiredAttempt() throws Exception {
        String poison = "{type: potion, target: attacker, potion: poison, duration: 1s}";
        assertThat(on("damage_taken", poison)).containsExactly("potion attacker poison 0 20");
        assertThat(protection.asked).containsExactly("apply_effect attacker");
        assertThat(last.notes()).isEmpty();

        deny(Protection.Action.APPLY_EFFECT, "PvP is off in the world spawn");
        assertThat(on("damage_taken", poison + ", {type: extinguish}")).containsExactly("extinguish self");
        assertThat(last.outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(last.notes()).containsExactly("Protection stopped potion on the attacker: PvP is off in the world"
            + " spawn.");
    }

    @Test
    void aHelpfulPotionIsNotAskedForAndInstantHealthAlwaysIs() throws Exception {
        host.beneficial.addAll(List.of("speed", "instant_health", "minecraft:instant_health", "minecraft:speed"));
        deny(Protection.Action.APPLY_EFFECT, "no");

        assertThat(on("damage_taken", "{type: potion, target: attacker, potion: speed, duration: 1s}"))
            .containsExactly("potion attacker speed 0 20");
        assertThat(protection.asked).isEmpty();
        assertThat(on("damage_taken", "{type: potion, target: attacker, potion: instant_health, duration: 1s}"))
            .isEmpty();
        assertThat(protection.asked).containsExactly("apply_effect attacker");
        assertThat(BuiltInEffects.helpful(host, "minecraft:instant_health")).isFalse();
        assertThat(BuiltInEffects.helpful(host, "MINECRAFT:INSTANT_HEALTH")).isFalse();
        assertThat(BuiltInEffects.helpful(host, "minecraft:speed")).isTrue();
        assertThat(BuiltInEffects.helpful(host, "poison")).isFalse();
    }

    @Test
    void aPotionOnTheDirectVictimOrOnSelfIsNotAskedForAndOnAKillOrFishVictimItIs() throws Exception {
        deny(Protection.Action.APPLY_EFFECT, "no");
        String both = "{type: potion, potion: poison, duration: 1s}, {type: potion, target: self, potion: wither,"
            + " duration: 1s}";

        assertThat(on("melee_hit", both)).containsExactly("potion victim poison 0 20", "potion self wither 0 20");
        assertThat(on("projectile_hit", both)).containsExactly("potion victim poison 0 20", "potion self wither 0 20");
        assertThat(protection.asked).isEmpty();
        assertThat(on("kill", both)).containsExactly("potion self wither 0 20");
        assertThat(protection.asked).containsExactly("apply_effect victim");
        assertThat(on("fish", both)).containsExactly("potion self wither 0 20");
        assertThat(protection.asked).containsExactly("apply_effect victim");
    }

    @Test
    void cleanseOnTheAttackerIsAskedForAndHealFeedAndExtinguishAreNot() throws Exception {
        host.beneficial.add("speed");
        deny(Protection.Action.APPLY_EFFECT, "no");

        assertThat(on("damage_taken", "{type: cleanse, target: attacker, potions: [speed]},"
            + " {type: heal, target: attacker, amount: 1}, {type: feed, target: attacker, food: 1},"
            + " {type: extinguish, target: attacker}"))
            .containsExactly("heal attacker 1.0", "feed attacker 1 0.0", "extinguish attacker");
        assertThat(protection.asked).containsExactly("apply_effect attacker");
        assertThat(last.notes()).containsExactly("Protection stopped cleanse on the attacker: no.");
    }

    @Test
    void fireOnTheAttackerGoesThroughProtectionAndOnTheDirectVictimThroughTheHost() throws Exception {
        assertThat(on("damage_taken", "{type: ignite, target: attacker, duration: 1s}"))
            .containsExactly("ignite attacker 20");
        assertThat(protection.asked).containsExactly("ignite attacker");
        assertThat(on("melee_hit", "{type: ignite, duration: 1s}")).containsExactly("ignite victim 20");
        assertThat(protection.asked).isEmpty();

        deny(Protection.Action.APPLY_EFFECT, "a plugin cancelled the fire");
        assertThat(on("damage_taken", "{type: ignite, target: attacker, duration: 1s}")).isEmpty();
        assertThat(last.notes()).containsExactly("Protection stopped ignite on the attacker: a plugin cancelled the"
            + " fire.");
    }

    @Test
    void aPushPullOrLaunchOfTheAttackerIsAskedForAndADenialMovesNothing() throws Exception {
        String moves = "{type: push, target: attacker, power: 1}, {type: pull, target: attacker, power: 1},"
            + " {type: launch, target: attacker, power: 1}";
        assertThat(on("damage_taken", moves)).containsExactly("knock attacker from self 1.0 0.0",
            "knock attacker from self -1.0 0.0", "knock attacker from nobody 0.0 1.0");
        assertThat(protection.asked).containsExactly("move_entity attacker", "move_entity attacker",
            "move_entity attacker");

        deny(Protection.Action.MOVE_ENTITY, "a protection plugin cancelled the probe");
        assertThat(on("damage_taken", moves)).isEmpty();
        assertThat(last.notes()).containsExactly(
            "Protection stopped push on the attacker: a protection plugin cancelled the probe.",
            "Protection stopped pull on the attacker: a protection plugin cancelled the probe.",
            "Protection stopped launch on the attacker: a protection plugin cancelled the probe.");
    }

    @Test
    void aPushOfTheDirectVictimOrOfSelfIsNotAskedForAndTheOriginNeverIs() throws Exception {
        deny(Protection.Action.MOVE_ENTITY, "no");

        assertThat(on("melee_hit", "{type: push, power: 1}")).containsExactly("knock victim from self 1.0 0.0");
        assertThat(on("damage_taken", "{type: push, target: self, from: attacker, power: 1}"))
            .containsExactly("knock self from attacker 1.0 0.0");
        assertThat(protection.asked).isEmpty();
        assertThat(on("damage_taken", "{type: push, target: attacker, from: victim, power: 1}")).isEmpty();
        assertThat(protection.asked).containsExactly("move_entity attacker");
    }

    @Test
    void damageOnTheAttackerGoesThroughProtectionAndNotesADenialOrNothingDealt() throws Exception {
        String damage = "{type: damage, target: attacker, amount: 2}";
        assertThat(on("damage_taken", damage)).containsExactly("damage attacker 2.0 by self");
        assertThat(protection.asked).containsExactly("damage attacker");
        assertThat(on("melee_hit", "{type: damage, amount: 2}, {type: damage, target: self, amount: 1}"))
            .containsExactly("damage victim 2.0 by self", "damage self 1.0 by self");
        assertThat(protection.asked).isEmpty();

        deny(Protection.Action.DAMAGE_ENTITY, "a plugin cancelled the damage");
        assertThat(on("damage_taken", damage)).isEmpty();
        assertThat(last.notes()).containsExactly("Protection stopped damage on the attacker: a plugin cancelled the"
            + " damage.");

        protection.answers.put(Protection.Action.DAMAGE_ENTITY,
            Protection.Decision.noEffect(Protection.Action.DAMAGE_ENTITY, "the server refused it"));
        assertThat(on("damage_taken", damage)).isEmpty();
        assertThat(last.notes()).containsExactly("The damage effect dealt nothing to the attacker: the server refused"
            + " it.");
    }

    @Test
    void lightningOnTheAttackerAndAroundItGoesThroughProtection() throws Exception {
        assertThat(on("damage_taken", "{type: lightning, target: attacker, damage: 3}"))
            .containsExactly("lightning attacker", "damage attacker 3.0 by self");
        assertThat(protection.asked).containsExactly("damage attacker");
        assertThat(on("melee_hit", "{type: lightning, damage: 3}"))
            .containsExactly("lightning victim", "damage victim 3.0 by self");
        assertThat(protection.asked).isEmpty();
    }

    @Test
    void lightningSkipsEntitiesAnotherThreadOwnsAndSumsUpWhatProtectionStopped() throws Exception {
        host.nearby.addAll(List.of(self, victim, Fakes.living("far1"), Fakes.living("near1"), Fakes.living("near2"),
            Fakes.living("near3"), Fakes.living("far2")));
        host.foreign.addAll(List.of("far1", "far2"));
        targets = 2;
        deny(Protection.Action.DAMAGE_ENTITY, "the target is in creative mode");

        assertThat(on("melee_hit", "{type: lightning, damage: 4, radius: 3}"))
            .containsExactly("lightning victim", "damage victim 4.0 by self", "near victim 3.0");
        assertThat(protection.asked).containsExactly("damage near1", "damage near2");
        assertThat(last.notes()).containsExactly(
            "Part of the area near the victim is in a part of the world another thread runs, so the effect did not"
                + " reach it.",
            "Protection stopped lightning on 2 of 2 entities near the victim; the first: the target is in creative"
                + " mode.",
            "The budget of targets or blocks ran out, so the effect stopped early.");

        protection.answers.put(Protection.Action.DAMAGE_ENTITY,
            Protection.Decision.noEffect(Protection.Action.DAMAGE_ENTITY, "hit too recently"));
        targets = 8;
        assertThat(on("melee_hit", "{type: lightning, damage: 4, radius: 3}"))
            .containsExactly("lightning victim", "damage victim 4.0 by self", "near victim 3.0");
        assertThat(last.notes()).containsExactly(
            "Part of the area near the victim is in a part of the world another thread runs, so the effect did not"
                + " reach it.",
            "The lightning effect dealt nothing to 3 of 3 entities near the victim; the first: hit too recently.");

        host.nearby.clear();
        host.nearby.add(Fakes.living("near1"));
        protection.answers.clear();
        assertThat(on("melee_hit", "{type: lightning, damage: 4, radius: 3}")).containsExactly("lightning victim",
            "damage victim 4.0 by self", "near victim 3.0", "damage near1 4.0 by self");
        assertThat(last.notes()).isEmpty();
    }

    @Test
    void lightningSparesFriendsAndLeavesOutPlayersKeptApart() throws Exception {
        host.nearby.addAll(List.of(victim, Fakes.living("friend"), Fakes.living("near1"), Fakes.living("ghost"),
            Fakes.living("unsure")));
        relationOf.put("friend", Relations.Relation.FRIENDLY);
        relationOf.put("unsure", Relations.Relation.UNKNOWN);
        host.spectators.add("ghost");
        targets = 1;

        assertThat(on("melee_hit", "{type: lightning, damage: 4, radius: 3}")).containsExactly("lightning victim",
            "damage victim 4.0 by self", "near victim 3.0", "damage near1 4.0 by self");
        assertThat(protection.asked).containsExactly("damage near1");
        assertThat(relationAsked).doesNotContain("ghost", "victim");
        assertThat(last.notes()).containsExactly("1 friend near the victim was spared.",
            "The relation check failed for 1 entity near the victim, so it was spared.");
    }

    @Test
    void cleanseOfHarmfulEffectsOnlyIsNeverAskedForSoAFriendIsCleansed() throws Exception {
        relationOf.put("attacker", Relations.Relation.FRIENDLY);
        protection.through = new ProtectionCheck(new ServerWithoutPlugins(host), RegionSource.NONE, relations,
            new ProbeCache(() -> 0L), () -> ProtectionSettings.DEFAULTS, (source, error) -> errors.add(source));
        host.beneficial.add("speed");

        assertThat(on("damage_taken", "{type: cleanse, target: attacker, potions: [poison, wither]}"))
            .containsExactly("cleanse attacker [poison, wither]");
        assertThat(protection.asked).isEmpty();

        assertThat(on("damage_taken", "{type: cleanse, target: attacker, potions: [poison, speed]}")).isEmpty();
        assertThat(protection.asked).containsExactly("apply_effect attacker");
        assertThat(last.notes()).containsExactly("Protection stopped cleanse on the attacker: they are friends.");
    }

    @Test
    void friendlyHoldsForAFriendOfTheWearerOnly() throws Exception {
        Consumer<Activation> hit = activation -> activation.set(Keys.VICTIM, victim).set(Keys.ATTACKER, attacker);
        relationOf.put("victim", Relations.Relation.FRIENDLY);
        assertThat(condition("{type: friendly}", hit)).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(relationAsked).containsExactly("victim");

        for (Relations.Relation relation : List.of(Relations.Relation.NEUTRAL, Relations.Relation.HOSTILE)) {
            relationOf.put("victim", relation);
            assertThat(condition("{type: friendly}", hit)).isEqualTo(Attempt.Outcome.CONDITION);
            assertThat(last.notes()).isEmpty();
        }

        relationAsked.clear();
        relationOf.put("self", Relations.Relation.FRIENDLY);
        assertThat(condition("{type: friendly, target: self}", hit)).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(relationAsked).isEmpty();

        relationOf.put("attacker", Relations.Relation.FRIENDLY);
        assertThat(run("damage_taken", 1, "{type: friendly, target: attacker}", "{type: extinguish}", hit))
            .isEqualTo(Attempt.Outcome.FIRED);
        assertThat(relationAsked).containsExactly("attacker");

        relationOf.put("victim", Relations.Relation.UNKNOWN);
        assertThat(condition("{type: friendly}", hit)).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.notes()).containsExactly("The relation check failed, so the victim did not count as a"
            + " friend.");

        assertThat(condition("{type: friendly}", activation -> { })).isEqualTo(Attempt.Outcome.CONDITION);
        assertThat(last.notes()).containsExactly("The trigger melee_hit has no victim, so nothing happened to it.");
    }

    @Test
    void damageCancelClaimsTheCancelOfItsActivation() throws Exception {
        Activation[] kept = new Activation[1];
        Consumer<Activation> hit = activation -> kept[0] = activation.set(Keys.DAMAGE, new DamageBox(10));

        run(1, "", "{type: damage_cancel}", hit);
        assertThat(kept[0].claimsCancel()).isTrue();
        run(1, "", "{type: damage_reduce, percent: 10}", hit);
        assertThat(kept[0].claimsCancel()).isFalse();
        run(1, "", "{type: damage_cancel}", activation -> kept[0] = activation);
        assertThat(kept[0].claimsCancel()).isFalse();
    }

    @Test
    void anActivationWhoseOwnCancelStoodAsksProtectionForTheEntityItStruck() throws Exception {
        for (Protection.Action action : Protection.Action.values()) {
            deny(action, "a test denies it");
        }
        String stun = "{type: damage_cancel}, {type: potion, potion: poison, duration: 1s},"
            + " {type: ignite, duration: 2s}, {type: push, power: 1}, {type: damage, amount: 2}";
        Consumer<Activation> hit = activation -> activation.set(Keys.VICTIM, victim)
            .set(Keys.DAMAGE, new DamageBox(10));

        for (String trigger : List.of("melee_hit", "projectile_hit")) {
            assertThat(run(trigger, 1, "", stun, hit, pending -> pending.settle(true)))
                .isEqualTo(Attempt.Outcome.FIRED);
            assertThat(host.calls).isEmpty();
            assertThat(protection.asked).containsExactly("apply_effect victim", "ignite victim", "move_entity victim",
                "damage victim");
            assertThat(last.notes()).containsExactly("Protection stopped potion on the victim: a test denies it.",
                "Protection stopped ignite on the victim: a test denies it.",
                "Protection stopped push on the victim: a test denies it.",
                "Protection stopped damage on the victim: a test denies it.");

            assertThat(run(trigger, 1, "", stun, hit, pending -> pending.settle(false)))
                .isEqualTo(Attempt.Outcome.FIRED);
            assertThat(host.calls).containsExactly("potion victim poison 0 20", "ignite victim 40",
                "knock victim from self 1.0 0.0", "damage victim 2.0 by self");
            assertThat(protection.asked).isEmpty();
        }
    }

    @Test
    void hitPercentReadsTheDamageTheHitLandedWith() throws Exception {
        DamageBox box = new DamageBox(10);

        run("melee_hit", 1, "", "{type: heal, hit-percent: 50}", activation -> activation.set(Keys.DAMAGE, box),
            pending -> {
                box.settle(8);
                pending.settle(false);
            });

        assertThat(host.calls).containsExactly("heal self 4.0");
    }

    @Test
    void theStageOfEachEffectIsEventOnlyForTheEffectsThatChangeTheEvent() {
        Set<String> changeTheHit = Set.of("damage_multiply", "damage_add", "damage_per_friend", "damage_reduce",
            "damage_cancel");
        assertThat(types.effects().all()).allSatisfy(effect -> assertThat(effect.stage()).as(effect.id())
            .isEqualTo(changeTheHit.contains(effect.id()) ? Effect.Stage.EVENT : Effect.Stage.OUTCOME));
        assertThat(types.effects().all()).filteredOn(effect -> effect.stage() == Effect.Stage.EVENT).hasSize(5);
    }

    @Test
    void onlyAHealWhoseTargetIsSelfHealsTheActor() throws Exception {
        List<TypeUse> uses = parser.parse("sample", "sample.yml", yaml(file("damage_taken", "",
            "{type: heal, amount: 1}, {type: heal, target: self, amount: 1}, {type: heal, target: attacker, amount: 1},"
                + " {type: damage, target: self, amount: 1}"))).entry().triggers().getFirst().effects();

        assertThat(uses).extracting(use -> BuiltInEffects.healsTheActor(types.effects().find(use.type()).orElseThrow(),
            use.options())).containsExactly(true, true, false, false);
        assertThat(BuiltInEffects.healsTheActor(Types.effect(BuiltInEffects.HEAL, "Restores health.",
            OptionSchema.NONE, (activation, options) -> { }), Options.NONE)).isFalse();
    }
}
