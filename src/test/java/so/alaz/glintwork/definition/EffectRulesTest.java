package so.alaz.glintwork.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Types;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;

class EffectRulesTest {

    /** An effect that acts only under the given triggers and never on a generated event. */
    private static Effect narrow(String id, Set<String> triggers) {
        return new Effect() {
            @Override
            public String id() {
                return id;
            }

            @Override
            public String description() {
                return "Acts under some triggers only.";
            }

            @Override
            public OptionSchema options() {
                return OptionSchema.NONE;
            }

            @Override
            public void apply(Activation activation, Options options) {
            }

            @Override
            public Set<String> triggers() {
                return triggers;
            }

            @Override
            public boolean onGenerated() {
                return false;
            }
        };
    }

    private final List<String> seen = new ArrayList<>();
    private final DefinitionParser parser;

    EffectRulesTest() {
        EngineTypes types = Fixtures.types();
        types.effects().register(narrow("dig", Set.of("block_mined")));
        types.effects().register(narrow("chop", Set.of("block_mined", "block_break")));
        types.conditions().register(Types.condition("lit", "Holds under some triggers only.", OptionSchema.NONE,
            Set.of("block_mined"), (activation, options) -> true));
        types.conditions().register(Types.condition("dug", "Holds under some triggers only.", OptionSchema.NONE,
            Set.of("block_mined", "block_break"), (activation, options) -> true));
        parser = new DefinitionParser(types, () -> {
            seen.add(Vocabulary.parsing().map(Vocabulary::categories).orElse(Set.of()).toString());
            return new Vocabulary(Set.of("pickaxe"), Set.of("ores"), Set.of("common"));
        });
    }

    private static String file(String trigger, String extra, String effects) {
        return "config-version: 1\nmax-level: 1\ngroups: [pickaxe]\ntriggers:\n  - trigger: " + trigger + "\n"
            + extra + "    effects:\n" + effects;
    }

    private List<String> errors(String text) throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class,
            () -> parser.parse("test", "test.yml", yaml));
        assertThat(failure).as("the file loads").isNotNull();
        return failure.problems().stream().map(ConfigProblem::message).toList();
    }

    @Test
    void anEffectLoadsUnderATriggerItActsUnder() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(file("block_mined", "", "      - {type: dig}\n      - {type: heal, amount: 1}\n"));

        assertThat(parser.parse("test", "test.yml", yaml).entry().triggers()).singleElement()
            .satisfies(binding -> assertThat(binding.effects()).hasSize(2));
    }

    @Test
    void anEffectUnderAnotherTriggerIsAnErrorThatNamesItsTrigger() throws Exception {
        assertThat(errors(file("melee_hit", "", "      - {type: heal, amount: 1}\n      - {type: dig}\n")))
            .containsExactly("triggers[0].effects[1].type is dig, which acts only under"
                + " the trigger block_mined; move it under trigger: block_mined.");
        assertThat(errors(file("melee_hit", "", "      - {type: chop}\n")))
            .containsExactly("triggers[0].effects[0].type is chop, which acts only under"
                + " the triggers block_break, block_mined; move it under one of the triggers block_break,"
                + " block_mined.");
    }

    @Test
    void aConditionLoadsUnderATriggerItHoldsUnder() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(file("block_mined", "    conditions:\n      - {type: lit}\n      - {type: dug}\n",
            "      - {type: heal, amount: 1}\n"));

        assertThat(parser.parse("test", "test.yml", yaml).entry().triggers()).singleElement()
            .satisfies(binding -> assertThat(binding.conditions()).hasSize(2));
        assertThat(Types.condition("any", "Holds anywhere.", OptionSchema.NONE, (activation, options) -> true)
            .triggers()).isEmpty();
    }

    @Test
    void aConditionUnderAnotherTriggerIsAnErrorThatNamesItsTrigger() throws Exception {
        assertThat(errors(file("melee_hit", "    conditions:\n      - {type: lit}\n      - {type: dug}\n",
            "      - {type: heal, amount: 1}\n")))
            .containsExactly("triggers[0].conditions[0].type is lit, which holds only under the trigger block_mined;"
                + " move it under trigger: block_mined.", "triggers[0].conditions[1].type is dug, which holds only"
                + " under the triggers block_break, block_mined; move it under one of the triggers block_break,"
                + " block_mined.");
    }

    @Test
    void anEffectThatRefusesGeneratedEventsCannotRunOnOne() throws Exception {
        assertThat(errors(file("block_mined", "    on-generated: true\n",
            "      - {type: dig}\n      - {type: chop}\n")))
            .containsExactly("triggers[0].on-generated is true, but dig never runs on an"
                + " event an enchantment caused; remove on-generated.");
    }

    @Test
    void theParseRunsWithItsVocabularyInScope() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(file("block_mined", "", "      - {type: dig}\n"));

        parser.parse("test", "test.yml", yaml);

        assertThat(seen).containsExactly("[]");
        assertThat(Vocabulary.parsing()).isEmpty();
        assertThat(Vocabulary.during(new Vocabulary(Set.of("a"), Set.of("b"), Set.of("c")),
            () -> Vocabulary.during(new Vocabulary(Set.of("x"), Set.of(), Set.of()),
                () -> Vocabulary.parsing().orElseThrow().groups()) + " "
                + Vocabulary.parsing().orElseThrow().blockGroups())).isEqualTo("[x] [b]");
        assertThat(Vocabulary.parsing()).isEmpty();
    }

    @Test
    void theRegistryKnowsWhichTriggersAnEnabledEnchantmentAnswersGenerated() throws Exception {
        YamlConfiguration generated = new YamlConfiguration();
        generated.loadFromString(file("block_drop", "    on-generated: true\n", "      - {type: heal, amount: 1}\n"));
        YamlConfiguration off = new YamlConfiguration();
        off.loadFromString(file("melee_hit", "    on-generated: true\n", "      - {type: heal, amount: 1}\n")
            + "enabled: false\n");
        YamlConfiguration plain = new YamlConfiguration();
        plain.loadFromString(file("block_mined", "", "      - {type: dig}\n"));

        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(
            parser.parse("drops", "drops.yml", generated).entry(), parser.parse("off", "off.yml", off).entry(),
            parser.parse("digs", "digs.yml", plain).entry()));

        assertThat(registry.answersGenerated("block_drop")).isTrue();
        assertThat(registry.answersGenerated("melee_hit")).isFalse();
        assertThat(registry.answersGenerated("block_mined")).isFalse();
        assertThat(EnchantmentRegistry.EMPTY.answersGenerated("block_drop")).isFalse();
    }

    @Test
    void everyProblemOfTheseRulesIsAnError() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(file("melee_hit", "    on-generated: true\n", "      - {type: dig}\n"));
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class,
            () -> parser.parse("test", "test.yml", yaml));

        assertThat(failure.problems()).hasSize(2)
            .allMatch(problem -> problem.severity() == ConfigProblem.Severity.ERROR);
    }
}
