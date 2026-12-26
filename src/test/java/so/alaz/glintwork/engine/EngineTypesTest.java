package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.List;
import java.util.NoSuchElementException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.config.ConfigReader;
import so.alaz.taffy.platform.Durations;

class EngineTypesTest {

    @Test
    void scalesANumberWithTheLevelAndKeepsItInRange() {
        Scaled rising = new Scaled(10, 5, 0, 30);
        assertThat(rising.at(1)).isEqualTo(10);
        assertThat(rising.at(2)).isEqualTo(15);
        assertThat(rising.at(50)).isEqualTo(30);

        Scaled falling = new Scaled(10, -4, 1, 100);
        assertThat(falling.at(3)).isEqualTo(2);
        assertThat(falling.at(4)).isEqualTo(1);

        assertThat(Scaled.constant(7).at(99)).isEqualTo(7);
        assertThatIllegalArgumentException().isThrownBy(() -> rising.at(0));
        assertThatIllegalArgumentException().isThrownBy(() -> new Scaled(1, 0, 5, 4));
        assertThatIllegalArgumentException().isThrownBy(() -> new Scaled(Double.NaN, 0, 0, 1));
    }

    @Test
    void acceptsOnlyIdsInLowerCase() {
        assertThat(Ids.valid("sticky_shot")).isTrue();
        assertThat(Ids.valid("a1")).isTrue();
        assertThat(Ids.valid("StickyShot")).isFalse();
        assertThat(Ids.valid("1up")).isFalse();
        assertThat(Ids.valid("sticky-shot")).isFalse();
        assertThat(Ids.valid("")).isFalse();
        assertThat(Ids.valid("a".repeat(65))).isFalse();
    }

    @Test
    void registersATypeOnceUnderAValidId() {
        TypeRegistry<EngineType> registry = new TypeRegistry<>("an effect");
        TypeSpec heal = registry.register(TypeSpec.of("heal", "Restores health."));
        registry.register(TypeSpec.of("burn", "Sets on fire."));

        assertThat(registry.noun()).isEqualTo("an effect");
        assertThat(registry.find("heal")).contains(heal);
        assertThat(registry.find("freeze")).isEmpty();
        assertThat(registry.ids()).containsExactly("burn", "heal");
        assertThat(registry.all()).extracting(EngineType::id).containsExactly("burn", "heal");
        assertThatIllegalArgumentException().isThrownBy(() -> registry.register(TypeSpec.of("heal", "Again.")))
            .withMessage("an effect with the id heal is already registered");
        assertThatIllegalArgumentException().isThrownBy(() -> registry.register(TypeSpec.of("Heal", "Upper case.")));
    }

    @Test
    void registersTheBuiltInTriggers() {
        EngineTypes types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());

        assertThat(types.triggers().ids()).hasSize(18)
            .contains("melee_hit", "damage_taken", "fish", "block_mined", "block_use", "block_damage");
        assertThat(BuiltInTriggers.BLOCK_USE).isEqualTo("block_use");
        assertThat(BuiltInTriggers.BLOCK_DAMAGE).isEqualTo("block_damage");
        assertThat(types.triggers().find("block_damage")).get().extracting(EngineType::description)
            .isEqualTo("The holder starts to dig a block with the item in the main hand, and no plugin cancelled the"
                + " hit. A player in creative mode, and a hit in adventure or spectator mode on a block the item may"
                + " not break, start nothing.");
        assertThat(types.triggers().find("block_use")).get().extracting(EngineType::description)
            .isEqualTo("The holder right-clicks a block with the item, including a block that answers the click such"
                + " as a chest or a door, and no plugin denied the use.");
        assertThat(types.triggers().all()).allSatisfy(trigger -> {
            assertThat(trigger.description()).endsWith(".");
            assertThat(trigger.options()).isEqualTo(switch (trigger.id()) {
                case BuiltInTriggers.PROJECTILE_LAUNCH -> OptionSchema.of(BuiltInTriggers.PER_LAUNCH);
                case BuiltInTriggers.PROJECTILE_HIT -> OptionSchema.of(BuiltInTriggers.PER_HIT);
                case BuiltInTriggers.PROJECTILE_FRIEND -> OptionSchema.of(BuiltInTriggers.PER_FRIEND);
                default -> OptionSchema.NONE;
            });
        });
        assertThat(BuiltInTriggers.PER_HIT.fallback()).isEqualTo("hit");
        assertThat(BuiltInTriggers.PER_LAUNCH.fallback()).isEqualTo("projectile");
        assertThat(BuiltInTriggers.PER_FRIEND.fallback()).isEqualTo("hit");
        assertThat(BuiltInTriggers.PER_FRIEND.description()).endsWith(" Each friend is reached at most once per shot"
            + " whatever this says.");
        assertThat(types.triggers().find(BuiltInTriggers.PROJECTILE_FRIEND)).get().extracting(EngineType::description)
            .isEqualTo("A projectile the holder shot reaches a friend, a player on the holder's team, once per friend"
                + " and shot. The projectile does the friend no harm.");
        assertThat(List.of(BuiltInTriggers.PER_HIT, BuiltInTriggers.PER_LAUNCH, BuiltInTriggers.PER_FRIEND))
            .allSatisfy(per -> {
                assertThat(per.name()).isEqualTo("per");
                assertThat(per.required()).isFalse();
                assertThat(per.description()).startsWith("How often a ").endsWith(".");
            });
        assertThat(types.effects().ids()).isEmpty();
        assertThat(types.conditions().noun()).isEqualTo("a condition");
        assertThat(types.targets().noun()).isEqualTo("a target");
        assertThat(types.mechanics().noun()).isEqualTo("a mechanic");
    }

    @Test
    void theIntervalTriggerHasNoOptions() {
        EngineTypes types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());

        assertThat(BuiltInTriggers.INTERVAL).isEqualTo("interval");
        assertThat(types.triggers().find(BuiltInTriggers.INTERVAL)).get().satisfies(interval -> {
            assertThat(interval.options()).isEqualTo(OptionSchema.NONE);
            assertThat(interval.description()).isEqualTo("Once a second while a player wears or holds the item in a"
                + " slot where it is active. Mobs, armor stands and mannequins start nothing.");
        });
    }

    @Test
    void refusesTwoOptionsOfOneName() {
        Option<String> first = Option.required("name", OptionTypes.text(), "One.");
        Option<String> second = Option.absent("name", OptionTypes.text(), "Two.");

        assertThatIllegalArgumentException().isThrownBy(() -> OptionSchema.of(first, second));
        assertThat(OptionSchema.of(first).names()).containsExactly("name");
    }

    @Test
    void readsOptionsWithTheirFallbacks() throws Exception {
        Option<Integer> count = Option.optional("count", OptionTypes.integer(1, 9), 3, "How many.");
        Option<Double> ratio = Option.required("ratio", OptionTypes.decimal(0, 1), "The share.");
        Option<String> note = Option.absent("note", OptionTypes.text(), "A note.");
        Option<Boolean> loud = Option.optional("loud", OptionTypes.bool(), false, "Whether it makes a sound.");
        Option<List<String>> tags = Option.absent("tags", OptionTypes.texts(), "Tags.");
        OptionSchema schema = OptionSchema.of(count, ratio, note, loud, tags);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("ratio: 0.5\nloud: true\ntags: one\n");
        ConfigReader reader = new ConfigReader(yaml, line -> { });

        Options options = schema.read(reader, "");

        assertThat(reader.errors()).isEmpty();
        assertThat(options.get(count)).isEqualTo(3);
        assertThat(options.get(ratio)).isEqualTo(0.5);
        assertThat(options.get(loud)).isTrue();
        assertThat(options.get(tags)).containsExactly("one");
        assertThat(options.find(note)).isEmpty();
        assertThatThrownBy(() -> options.get(note)).isInstanceOf(NoSuchElementException.class);
        assertThat(options.names()).containsExactlyInAnyOrder("ratio", "loud", "tags");
        assertThat(options).isEqualTo(schema.read(new ConfigReader(yaml, line -> { }), "")).hasSameHashCodeAs(
            schema.read(new ConfigReader(yaml, line -> { }), ""));
        assertThat(options).isNotEqualTo(Options.NONE);
        assertThat(options.toString()).contains("ratio=0.5");
    }

    @Test
    void reportsValuesAnOptionDoesNotAccept() throws Exception {
        OptionSchema schema = OptionSchema.of(
            Option.required("count", OptionTypes.integer(1, 9), "How many."),
            Option.required("ratio", OptionTypes.decimal(0, 1.5), "The share."),
            Option.required("note", OptionTypes.text(), "A note."),
            Option.required("tags", OptionTypes.texts(), "Tags."),
            Option.required("power", OptionTypes.scaled(0, 10), "The power."),
            Option.required("missing", OptionTypes.bool(), "A flag."));
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("""
            box:
              count: 10
              ratio: high
              note: ''
              tags: {a: 1}
              power: {base: 2, per-level: fast, max: 11}
            """);
        ConfigReader reader = new ConfigReader(yaml, line -> { });

        Options options = schema.read(reader, "box.");

        assertThat(options.names()).isEmpty();
        assertThat(reader.errors()).containsExactly(
            "box.count is 10, which is not a whole number from 1 to 9; set it to a whole number from 1 to 9.",
            "box.ratio is \"high\", which is not a number from 0 to 1.5; set it to a number from 0 to 1.5.",
            "box.note is \"\", which is not a text; set it to a text.",
            "box.tags is a group of keys, which is not a list of texts; set it to a list of texts.",
            "box.power.per-level is \"fast\", which is not a number; set it to a number.",
            "box.power.max is 11, which is not a number from 0 to 10; set it to a number from 0 to 10.",
            "box.missing is missing; add true or false.");
    }

    @Test
    void aDurationBetweenTwoLengthsRefusesOneShorterOrLonger() throws Exception {
        Option<Duration> idle = Option.required("idle",
            OptionTypes.duration(Duration.ofSeconds(1), Duration.ofMinutes(1)), "How long.");
        String expected = Durations.EXPECTED + ", from 1s to 1m";
        OptionSchema schema = OptionSchema.of(idle);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("""
            fine: {idle: 5s}
            shortest: {idle: 1s}
            longest: {idle: 60s}
            short: {idle: 0s}
            long: {idle: 2m}
            word: {idle: soon}
            """);
        ConfigReader reader = new ConfigReader(yaml, line -> { });

        assertThat(idle.type().expected()).isEqualTo(expected);
        assertThat(schema.read(reader, "fine.").get(idle)).isEqualTo(Duration.ofSeconds(5));
        assertThat(schema.read(reader, "shortest.").get(idle)).isEqualTo(Duration.ofSeconds(1));
        assertThat(schema.read(reader, "longest.").get(idle)).isEqualTo(Duration.ofMinutes(1));
        assertThat(reader.errors()).isEmpty();
        assertThat(schema.read(reader, "short.").names()).isEmpty();
        assertThat(schema.read(reader, "long.").names()).isEmpty();
        assertThat(schema.read(reader, "word.").names()).isEmpty();
        assertThat(reader.errors()).containsExactly(
            "short.idle is \"0s\", which is not " + expected + "; set it to " + expected + ".",
            "long.idle is \"2m\", which is not " + expected + "; set it to " + expected + ".",
            "word.idle is \"soon\", which is not " + expected + "; set it to " + expected + ".");
    }

    @Test
    void suggestsTheClosestNameOrListsThem() {
        assertThat(Suggest.fix("potoin", List.of("heal", "potion"))).isEqualTo("use potion");
        assertThat(Suggest.fix("zzzzzz", List.of("heal", "potion"))).isEqualTo("use one of: heal, potion");
        assertThat(Suggest.fix("zzzzzz", List.of())).isEqualTo("remove it, because this build has none to choose from");
        List<String> many = java.util.stream.IntStream.range(0, 15).mapToObj(index -> "name_" + (char) ('a' + index))
            .toList();
        assertThat(Suggest.fix("zzzzzzzzzz", many)).startsWith("use one of: name_a, ").endsWith("name_l and 3 more");
        assertThat(Suggest.closest("heel", List.of("heal", "hell"))).isEqualTo("heal");
        assertThat(Suggest.closest("", List.of("heal"))).isNull();
        assertThat(Suggest.distance("kitten", "sitting")).isEqualTo(3);
    }
}
