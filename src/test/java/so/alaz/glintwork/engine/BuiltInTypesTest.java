package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.Set;
import java.util.function.Consumer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;

class BuiltInTypesTest {

    private final RecordingHost host = new RecordingHost();
    private final EngineTypes types = EngineTypes.empty();
    private final List<String> errors = new ArrayList<>();
    private final LivingEntity self = Fakes.living("self");
    private final LivingEntity victim = Fakes.living("victim");
    private final LivingEntity attacker = Fakes.living("attacker");
    private final DefinitionParser parser;
    private int targets = 8;
    private Attempt last;

    BuiltInTypesTest() {
        Names names = new Names(() -> List.of("poison", "speed", "wither"), () -> List.of("zombie", "player", "husk"),
            () -> List.of("entity.generic.explode", "block.anvil.land"), () -> List.of("flame", "heart"),
            () -> List.of("fall", "entity_attack", "fire"), () -> List.of("armor", "sword", "axe"));
        BuiltInTriggers.register(types.triggers());
        BuiltInTargets.register(types.targets());
        BuiltInEffects.register(types, host, names);
        BuiltInConditions.register(types, host, names);
        parser = new DefinitionParser(types,
            () -> new Vocabulary(Set.of("armor", "sword", "axe"), Set.of("common")));
    }

    private static String file(String conditions, String effects) {
        return "config-version: 1\nmax-level: 10\ngroups: [armor]\ntriggers:\n  - trigger: melee_hit\n"
            + (conditions.isEmpty() ? "" : "    conditions: [" + conditions + "]\n")
            + "    effects: [" + effects + "]\n";
    }

    private static YamlConfiguration yaml(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml;
    }

    private List<ConfigProblem> problems(String conditions, String effects) throws Exception {
        YamlConfiguration yaml = yaml(file(conditions, effects));
        ConfigLoadException failure =
            catchThrowableOfType(ConfigLoadException.class, () -> parser.parse("sample", "sample.yml", yaml));
        assertThat(failure).as("the file should fail").isNotNull();
        return failure.problems();
    }

    private Attempt.Outcome run(int level, String conditions, String effects, Consumer<Activation> seed)
        throws Exception {
        EnchantmentDefinition definition = parser.parse("sample", "sample.yml", yaml(file(conditions, effects))).entry();
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(definition));
        Pipeline pipeline = new Pipeline(() -> registry, types, new Random(7), (actor, id) -> false,
            () -> new Budget(targets, 4), (source, error) -> errors.add(source + ": " + error));
        Held held = new Held(Slot.CHEST, StoredEnchant.of(ItemState.EMPTY.with("sample", level), registry));
        host.calls.clear();
        pipeline.fire("melee_hit", self, List.of(held), seed);
        assertThat(errors).isEmpty();
        last = pipeline.trace().of(self.getUniqueId()).getLast();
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

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "{type: damage_cause} | triggers[0].conditions[0].causes",
        "{type: damage_cause, causes: []} | triggers[0].conditions[0].causes",
        "{type: health_below, percent: 101} | triggers[0].conditions[0].percent",
        "{type: target_type, types: [zombi]} | triggers[0].conditions[0].types[0]",
        "{type: item_group, groups: [wand]} | triggers[0].conditions[0].groups[0]",
        "{type: sneaking, target: bystander} | triggers[0].conditions[0].target",
        "{type: world} | triggers[0].conditions[0].worlds",
        "{type: health_at_most, health: 2000} | triggers[0].conditions[0].health",
    })
    void aMistakeInAConditionIsALoadError(String condition, String path) throws Exception {
        assertThat(problems(condition, "{type: extinguish}")).extracting(ConfigProblem::path).containsExactly(path);
    }

    @Test
    void everyBuiltInTypeDescribesItself() {
        assertThat(types.targets().ids()).containsExactly("attacker", "self", "victim");
        assertThat(types.effects().ids()).containsExactly("cleanse", "damage", "damage_add", "damage_cancel",
            "damage_multiply", "damage_reduce", "extinguish", "feed", "heal", "ignite", "launch", "lightning",
            "message", "particle", "potion", "pull", "push", "sound");
        assertThat(types.conditions().ids()).containsExactly("damage_cause", "health_at_most", "health_below",
            "item_group", "lethal", "sneaking",
            "target_type", "world");
        assertThat(types.effects().all()).allSatisfy(type -> assertThat(type.description()).isNotBlank());
        assertThat(types.conditions().all()).allSatisfy(type -> assertThat(type.description()).isNotBlank());
        assertThat(types.targets().find("victim").orElseThrow().resolve(
            new Activation("melee_hit", self, "sample", 1, null))).isNull();
    }
}
