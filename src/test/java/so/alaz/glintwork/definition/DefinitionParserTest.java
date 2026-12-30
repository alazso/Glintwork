package so.alaz.glintwork.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;

class DefinitionParserTest {

    private final DefinitionParser parser = Fixtures.parser();

    private EnchantmentDefinition parse(String id, String text) throws Exception {
        return parser.parse(id, id + ".yml", yaml(text)).entry();
    }

    private List<ConfigProblem> problems(String id, String text) throws Exception {
        YamlConfiguration yaml = yaml(text);
        ConfigLoadException failure =
            catchThrowableOfType(ConfigLoadException.class, () -> parser.parse(id, id + ".yml", yaml));
        assertThat(failure).as("the file should fail").isNotNull();
        return failure.problems();
    }

    private static YamlConfiguration yaml(String text) throws InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml;
    }

    @Test
    void aDefinitionIsEnabledUnlessItsFileSaysOtherwise() throws Exception {
        assertThat(parse("stormguard", Fixtures.VALID).enabled()).isTrue();
        assertThat(parse("plain", Fixtures.minimal("enabled: false\n")).enabled()).isFalse();
        assertThat(problems("plain", Fixtures.minimal("enabled: maybe\n")))
            .singleElement().extracting(ConfigProblem::path).isEqualTo("enabled");
    }

    private static final String PASSIVE = """
        config-version: 1
        max-level: 5
        groups: [armor]
        passive:
          - {type: attribute, attribute: max_health, amount: {base: 4, per-level: 4}}
          - {type: potion, potion: night_vision, level: 1}
        """;

    @Test
    void readsADefinitionWithPassives() throws Exception {
        EnchantmentDefinition definition = parse("overload", PASSIVE);

        assertThat(definition.triggers()).isEmpty();
        assertThat(definition.passives()).extracting(TypeUse::type).containsExactly("attribute", "potion");
        assertThat(parse("both", PASSIVE + "triggers:\n  - trigger: melee_hit\n    effects:\n"
            + "      - {type: heal, amount: 1}\n").triggers()).hasSize(1);
    }

    @Test
    void aMistakeInAPassiveNamesItsPath() throws Exception {
        assertThat(problems("overload", PASSIVE.replace("max_health", "max_helth")))
            .singleElement().extracting(ConfigProblem::message)
            .isEqualTo("passive[0].attribute is \"max_helth\", which is not an attribute; use max_health.");
        assertThat(problems("overload", PASSIVE.replace("level: 1", "level: 0")))
            .singleElement().extracting(ConfigProblem::path).isEqualTo("passive[1].level");
        assertThat(problems("overload", PASSIVE.replace("type: potion", "type: poton")))
            .singleElement().extracting(ConfigProblem::path).isEqualTo("passive[1].type");
        assertThat(problems("overload", "config-version: 1\nmax-level: 5\ngroups: [armor]\npassive: []\n"))
            .singleElement().extracting(ConfigProblem::message)
            .isEqualTo("passive has no entry; add an entry with its type.");
        assertThat(problems("overload", PASSIVE + "mechanic:\n  type: test_mechanic\n  max-blocks: 8\n"))
            .extracting(ConfigProblem::message)
            .contains("mechanic cannot be set together with passive; remove one of the two.");
    }

    @Test
    void readsADefinitionWithTriggers() throws Exception {
        EnchantmentDefinition definition = parse("stormguard", Fixtures.VALID);

        assertThat(definition.id()).isEqualTo("stormguard");
        assertThat(definition.maxLevel()).isEqualTo(3);
        assertThat(definition.groups()).containsExactly("armor");
        assertThat(definition.slots()).containsExactly(Slot.CHEST);
        assertThat(definition.categories()).containsExactlyInAnyOrder("rare", "legendary");
        assertThat(definition.conflicts()).isEmpty();
        assertThat(definition.mechanic()).isEmpty();
        assertThat(definition.nameKey()).isEqualTo("enchant.stormguard.name");
        assertThat(definition.descriptionKey()).isEqualTo("enchant.stormguard.description");

        TriggerBinding trigger = definition.triggers().getFirst();
        assertThat(trigger.trigger()).isEqualTo("damage_taken");
        assertThat(trigger.chance().at(1)).isEqualTo(10);
        assertThat(trigger.chance().at(3)).isEqualTo(20);
        assertThat(trigger.chance().at(9)).isEqualTo(30);
        assertThat(trigger.cooldown()).isEqualTo(Duration.ofSeconds(4));
        assertThat(trigger.onGenerated()).isFalse();
        assertThat(trigger.conditions()).singleElement().satisfies(condition -> {
            assertThat(condition.type()).isEqualTo("damage_cause");
            assertThat(condition.options().get(Fixtures.VALUES)).containsExactly("melee");
        });
        assertThat(trigger.effects()).hasSize(2);
        TypeUse potion = trigger.effects().getFirst();
        assertThat(potion.type()).isEqualTo("potion");
        assertThat(potion.options().get(Fixtures.POTION)).isEqualTo("resistance");
        assertThat(potion.options().get(Fixtures.DURATION)).isEqualTo(Duration.ofSeconds(2));
        assertThat(potion.options().get(Fixtures.AMPLIFIER)).isZero();
        assertThat(trigger.effects().get(1).options().get(Fixtures.AMOUNT).at(5)).isEqualTo(2);
    }

    @Test
    void readsADefinitionWithAMechanic() throws Exception {
        EnchantmentDefinition definition = parse("veinminer", """
            config-version: 1
            max-level: 6
            groups: [pickaxe]
            categories: mythical
            conflicts: [blast]
            mechanic:
              type: test_mechanic
              max-blocks: {base: 6, per-level: 6}
            """);

        assertThat(definition.triggers()).isEmpty();
        assertThat(definition.categories()).containsExactly("mythical");
        assertThat(definition.conflicts()).containsExactly("blast");
        TypeUse mechanic = definition.mechanic().orElseThrow();
        assertThat(mechanic.type()).isEqualTo("test_mechanic");
        assertThat(mechanic.options().get(Fixtures.MAX_BLOCKS).at(6)).isEqualTo(36);
        assertThat(mechanic.options().get(Fixtures.MAX_BLOCKS).at(60)).isEqualTo(64);
        assertThat(mechanic.options().find(Fixtures.DURABILITY)).isEmpty();
        assertThat(mechanic.options().names()).containsExactly("max-blocks");
    }

    @Test
    void usesTheDefaultsOfATrigger() throws Exception {
        TriggerBinding trigger = parse("plain", Fixtures.minimal("")).triggers().getFirst();

        assertThat(trigger.chance().at(1)).isEqualTo(100);
        assertThat(trigger.cooldown()).isZero();
        assertThat(trigger.conditions()).isEmpty();
    }

    /** A file with one binding of {@code trigger}, with {@code per} set to {@code per} or left out when null. */
    private static String projectile(String trigger, String per) {
        return "config-version: 1\nmax-level: 1\ngroups: [sword]\ntriggers:\n  - trigger: " + trigger + "\n"
            + (per == null ? "" : "    per: " + per + "\n") + "    effects:\n      - {type: heal, amount: 1}\n";
    }

    @Test
    void perIsReadOnTheProjectileTriggersWithItsDefaults() throws Exception {
        TriggerBinding hit = parse("plain", projectile("projectile_hit", null)).triggers().getFirst();
        TriggerBinding launch = parse("plain", projectile("projectile_launch", null)).triggers().getFirst();

        assertThat(hit.options().get(BuiltInTriggers.PER_HIT)).isEqualTo("hit");
        assertThat(hit.options().names()).isEmpty();
        assertThat(launch.options().get(BuiltInTriggers.PER_LAUNCH)).isEqualTo("projectile");
        for (String per : List.of("hit", "projectile", "shot")) {
            assertThat(parse("plain", projectile("projectile_hit", per)).triggers().getFirst().options()
                .get(BuiltInTriggers.PER_HIT)).isEqualTo(per);
        }
        for (String per : List.of("projectile", "shot")) {
            assertThat(parse("plain", projectile("projectile_launch", per)).triggers().getFirst().options()
                .get(BuiltInTriggers.PER_LAUNCH)).isEqualTo(per);
        }
    }

    @Test
    void perIsReadOnProjectileFriendWithHitByDefault() throws Exception {
        TriggerBinding friend = parse("plain", projectile("projectile_friend", null)).triggers().getFirst();

        assertThat(friend.options().get(BuiltInTriggers.PER_FRIEND)).isEqualTo("hit");
        for (String per : List.of("hit", "projectile", "shot")) {
            assertThat(parse("plain", projectile("projectile_friend", per)).triggers().getFirst().options()
                .get(BuiltInTriggers.PER_FRIEND)).isEqualTo(per);
        }
        assertThat(problems("plain", projectile("projectile_friend", "friend"))).singleElement()
            .extracting(ConfigProblem::message)
            .isEqualTo("triggers[0].per is \"friend\", which is not hit, projectile or shot;"
                + " use one of: hit, projectile, shot.");
    }

    @Test
    void perHitUnderProjectileLaunchIsRefusedNamingProjectileAndShot() throws Exception {
        assertThat(problems("plain", projectile("projectile_launch", "hit"))).singleElement().satisfies(problem -> {
            assertThat(problem.path()).isEqualTo("triggers[0].per");
            assertThat(problem.message())
                .isEqualTo("triggers[0].per is \"hit\", which is not projectile or shot; use shot.");
        });
        assertThat(problems("plain", projectile("projectile_hit", "volley"))).singleElement()
            .extracting(ConfigProblem::message)
            .isEqualTo("triggers[0].per is \"volley\", which is not hit, projectile or shot;"
                + " use one of: hit, projectile, shot.");
    }

    @Test
    void perUnderAnotherTriggerIsAnUnknownKey() throws Exception {
        assertThat(problems("plain", projectile("melee_hit", "shot"))).singleElement().satisfies(problem -> {
            assertThat(problem.path()).isEqualTo("triggers[0].per");
            assertThat(problem.message()).isEqualTo("triggers[0].per is not a key a definition has; remove it.");
        });
    }

    static Stream<Arguments> errors() {
        String head = "config-version: 1\nmax-level: 1\ngroups: [sword]\n";
        String trigger = head + "triggers:\n  - trigger: melee_hit\n";
        String effect = "    effects:\n      - {type: heal, amount: 1}\n";
        return Stream.of(
            Arguments.of("a typo in an effect name",
                trigger + "    effects:\n      - {type: potoin, potion: speed, duration: 2s}\n",
                "triggers[0].effects[0].type", "which is not an effect; use potion."),
            Arguments.of("an unknown trigger", head + "triggers:\n  - trigger: melee_hti\n" + effect,
                "triggers[0].trigger", "which is not a trigger; use melee_hit."),
            Arguments.of("an unknown condition",
                trigger + "    conditions:\n      - {type: weather}\n" + effect,
                "triggers[0].conditions[0].type", "which is not a condition; use one of: damage_cause."),
            Arguments.of("an unknown target",
                trigger + "    effects:\n      - {type: heal, amount: 1, target: atacker}\n",
                "triggers[0].effects[0].target", "which is not a target; use attacker."),
            Arguments.of("an unknown key at the top", Fixtures.minimal("max-levels: 2\n"),
                "max-levels", "is not a key a definition has; rename it to max-level, or remove it."),
            Arguments.of("an unknown key in a trigger", trigger + "    chanse: 5\n" + effect,
                "triggers[0].chanse", "rename it to chance, or remove it."),
            Arguments.of("an unknown key in an effect",
                trigger + "    effects:\n      - {type: heal, amount: 1, colour: red}\n",
                "triggers[0].effects[0].colour", "is not a key a definition has; remove it."),
            Arguments.of("an unknown key in a scaled number",
                trigger + "    chance: {base: 10, bonus: 2}\n" + effect,
                "triggers[0].chance.bonus", "is not a key a definition has"),
            Arguments.of("a key with a dot at its end in a trigger", trigger + "    chance.: 20\n" + effect,
                "triggers[0].chance.", "is a key that ends with a dot, which cannot be read; remove the dot at"
                    + " its end."),
            Arguments.of("a key with a dot at its end in an effect",
                trigger + "    effects:\n      - {type: heal, amount: 1, target.: actor}\n",
                "triggers[0].effects[0].target.", "is a key that ends with a dot, which cannot be read"),
            Arguments.of("a key with a dot at its end in a condition",
                trigger + "    conditions:\n      - {type: damage_cause, values.: [melee]}\n" + effect,
                "triggers[0].conditions[0].values.", "is a key that ends with a dot, which cannot be read"),
            Arguments.of("a key with a dot at its end in a scaled number",
                trigger + "    chance: {base: 10, per-level.: 5}\n" + effect,
                "triggers[0].chance.per-level.", "is a key that ends with a dot, which cannot be read"),
            Arguments.of("a key with a dot at its end in a passive",
                head + "passive:\n  - {type: potion, potion.: speed}\n",
                "passive[0].potion.", "is a key that ends with a dot, which cannot be read"),
            Arguments.of("a key written empty in a trigger", trigger + "    \"\": 20\n" + effect,
                "triggers[0].\"\"", "is a key written \"\", which cannot be read; name the key, or remove it."),
            Arguments.of("a key written as a list in a trigger", trigger + "    ? [chance]\n    : 20\n" + effect,
                "triggers[0].[chance]", "is a key written as a list, which cannot be read; write the key as plain"
                    + " text."),
            Arguments.of("a key written as a group of keys in a trigger",
                trigger + "    ? {chance: 1}\n    : 20\n" + effect,
                "triggers[0].{chance=1}", "is a key written as a group of keys, which cannot be read"),
            Arguments.of("an unknown group", Fixtures.minimal("").replace("[sword]", "[sword, swrod]"),
                "groups[1]", "is \"swrod\", which is not an item group; use sword."),
            Arguments.of("an unknown category", Fixtures.minimal("categories: [epic]\n"),
                "categories[0]", "which is not a category; use one of: common, legendary, mythical, rare."),
            Arguments.of("an unknown slot", Fixtures.minimal("slots: chest_plate\n"),
                "slots", "which is not a slot"),
            Arguments.of("a missing level", Fixtures.minimal("").replace("max-level: 1\n", ""),
                "max-level", "max-level is missing; add a whole number from 1 to 255."),
            Arguments.of("a level out of range", Fixtures.minimal("").replace("max-level: 1", "max-level: 0"),
                "max-level", "is 0, which is not a whole number from 1 to 255"),
            Arguments.of("no group", Fixtures.minimal("").replace("groups: [sword]\n", ""),
                "groups", "groups is missing; add at least one item group, such as [sword]."),
            Arguments.of("a chance above 100", trigger + "    chance: 150\n" + effect,
                "triggers[0].chance", "is 150, which is not a number from 0 to 100"),
            Arguments.of("a scaled number without base", trigger + "    chance: {per-level: 5}\n" + effect,
                "triggers[0].chance.base", "is missing; add a number from 0 to 100."),
            Arguments.of("a cap below the base", trigger + "    chance: {base: 10, max: 5}\n" + effect,
                "triggers[0].chance.max", "is below base; set it to 10 or more."),
            Arguments.of("a cooldown that is no duration", trigger + "    cooldown: soon\n" + effect,
                "triggers[0].cooldown", "which is not a whole number followed by ms, s, m, h or d"),
            Arguments.of("a flag that is no boolean", trigger + "    on-generated: maybe\n" + effect,
                "triggers[0].on-generated", "which is not true or false"),
            Arguments.of("a trigger without effects", trigger,
                "triggers[0].effects", "effects is missing; add at least one effect with its type."),
            Arguments.of("an empty list of effects", trigger + "    effects: []\n",
                "triggers[0].effects", "has no entry"),
            Arguments.of("an empty list of triggers", head + "triggers: []\n",
                "triggers", "triggers has no entry; add an entry with trigger and effects."),
            Arguments.of("a trigger that is no group of keys", head + "triggers:\n  - melee_hit\n",
                "triggers[0]", "which is not a group of keys"),
            Arguments.of("an effect without its required option",
                trigger + "    effects:\n      - {type: potion, potion: speed}\n",
                "triggers[0].effects[0].duration", "is missing; add a whole number followed by"),
            Arguments.of("a list entry that is no text",
                trigger + "    conditions:\n      - {type: damage_cause, values: [melee, [a, b]]}\n" + effect,
                "triggers[0].conditions[0].values[1]", "which is not a text"),
            Arguments.of("neither triggers nor a mechanic", head,
                "triggers", "triggers is missing; add triggers, passive, or a mechanic with its type."),
            Arguments.of("triggers and a mechanic",
                Fixtures.minimal("mechanic:\n  type: test_mechanic\n  max-blocks: 4\n"),
                "mechanic", "cannot be set together with triggers; remove one of the two."),
            Arguments.of("a mechanic that is no group of keys", head + "mechanic: test_mechanic\n",
                "mechanic", "which is not a group of keys; put type and the options of the mechanic beneath it."),
            Arguments.of("a mechanic without a type", head + "mechanic:\n  max-blocks: 4\n",
                "mechanic.type", "is missing; add a mechanic."),
            Arguments.of("an unknown mechanic", head + "mechanic:\n  type: test_mechnic\n",
                "mechanic.type", "which is not a mechanic; use test_mechanic."),
            Arguments.of("a mechanic without its required option", head + "mechanic:\n  type: test_mechanic\n",
                "mechanic.max-blocks", "is missing; add a number from 1 to 64"),
            Arguments.of("an unknown key in a mechanic",
                head + "mechanic:\n  type: test_mechanic\n  max-blocks: 4\n  max-block: 5\n",
                "mechanic.max-block", "rename it to max-blocks, or remove it."),
            Arguments.of("an id that differs from the file name", Fixtures.minimal("id: other\n"),
                "id", "is \"other\", which differs from the file name; set it to sample or remove it."),
            Arguments.of("a conflict with itself", Fixtures.minimal("conflicts: [sample]\n"),
                "conflicts", "lists sample, the enchantment of this file; remove it."),
            Arguments.of("a conflict that is no id", Fixtures.minimal("conflicts: [Life Steal]\n"),
                "conflicts[0]", "which is not an enchantment id; write it as lowercase letters"),
            Arguments.of("groups that are a group of keys",
                Fixtures.minimal("").replace("groups: [sword]", "groups: {sword: true}"),
                "groups", "which is not a list"));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("errors")
    void reportsThePathAndTheFix(String name, String text, String path, String message) throws Exception {
        List<ConfigProblem> problems = problems("sample", text);

        assertThat(problems).allSatisfy(problem -> {
            assertThat(problem.file()).isEqualTo("sample.yml");
            assertThat(problem.severity()).isEqualTo(ConfigProblem.Severity.ERROR);
        });
        assertThat(problems)
            .filteredOn(problem -> path.equals(problem.path()))
            .as("problems at %s among %s", path, problems)
            .anySatisfy(problem -> assertThat(problem.message()).startsWith(path + " ").contains(message));
    }

    @Test
    void reportsOneErrorForOneMistake() throws Exception {
        assertThat(problems("sample", Fixtures.minimal("").replace("type: heal", "type: hael"))).hasSize(1);
        assertThat(problems("sample", Fixtures.minimal("extra:\n  nested: 1\n"))).hasSize(1);
    }

    @Test
    void refusesAFileNameThatIsNoId() throws Exception {
        List<ConfigProblem> problems = problems("Life-Steal", Fixtures.minimal(""));

        assertThat(problems).singleElement().satisfies(problem -> {
            assertThat(problem.path()).isNull();
            assertThat(problem.message()).contains("rename the file");
        });
    }

    @Test
    void acceptsTheIdOfTheFile() throws Exception {
        assertThat(parse("sample", Fixtures.minimal("id: sample\n")).id()).isEqualTo("sample");
    }

    @Test
    void joinsTheErrorLinesInTheMessage() throws Exception {
        YamlConfiguration yaml = yaml("config-version: 1\n");
        ConfigLoadException failure =
            catchThrowableOfType(ConfigLoadException.class, () -> parser.parse("sample", "sample.yml", yaml));

        assertThat(failure.getMessage()).contains("max-level is missing").contains("groups is missing");
        assertThat(failure.problems().stream().map(ConfigProblem::path))
            .containsExactlyInAnyOrder("max-level", "groups", "triggers");
    }

    @Test
    void readsTheVocabularyAtEachParse() throws Exception {
        Set<String> groups = new java.util.HashSet<>(Set.of("sword"));
        DefinitionParser changing =
            new DefinitionParser(Fixtures.types(), () -> new Vocabulary(groups, Set.of(), Set.of()));
        String text = Fixtures.minimal("").replace("[sword]", "[wand]");
        YamlConfiguration yaml = yaml(text);

        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> changing.parse("a", "a.yml", yaml)))
            .isNotNull();
        groups.add("wand");
        assertThat(changing.parse("a", "a.yml", yaml(text)).entry().groups()).containsExactly("wand");
    }
}
