package so.alaz.glintwork.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import so.alaz.glintwork.config.AcquisitionSettings.Common;
import so.alaz.glintwork.config.AcquisitionSettings.Fishing;
import so.alaz.glintwork.config.AcquisitionSettings.Gives;
import so.alaz.glintwork.config.AcquisitionSettings.Loot;
import so.alaz.glintwork.config.AcquisitionSettings.LootLine;
import so.alaz.glintwork.config.AcquisitionSettings.Table;
import so.alaz.glintwork.config.AcquisitionSettings.Trades;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.platform.WorldMatcher;

class AcquisitionSettingsTest {

    /** A line that sets the base limit, so a read of the rest of a file warns of nothing else. */
    private static final String BASE = "enchanting: {base-limit: 8}\n";
    private static final String TABLE = "acquisition.enchanting-table";
    private static final String LOOT = "acquisition.loot";
    private static final String FISHING = "acquisition.fishing";
    private static final String TRADES = "acquisition.trades";
    private static final Set<String> ITEMS = Set.of("cod", "salmon", "pufferfish", "tropical_fish", "stick");
    private static final Set<String> CATEGORIES = Set.of("common", "rare", "legendary", "mythical", "glintwork");

    private final List<String> warnings = new ArrayList<>();

    private AcquisitionSettings read(String text) throws ConfigLoadException {
        return Settings.read(StrictYaml.parse(BASE + text, "config.yml"), "config.yml", warnings::add).acquisition();
    }

    private static String table(String keys) {
        return "acquisition:\n  enchanting-table: {" + keys + "}\n";
    }

    private static String loot(String keys) {
        return "acquisition:\n  loot: {" + keys + "}\n";
    }

    private static String fishing(String keys) {
        return "acquisition:\n  fishing: {" + keys + "}\n";
    }

    private static String trades(String keys) {
        return "acquisition:\n  trades: {" + keys + "}\n";
    }

    private List<ConfigProblem> errors(String text) {
        return catchThrowableOfType(ConfigLoadException.class, () -> read(text)).problems();
    }

    private static AcquisitionSettings on(Map<String, Integer> weights) {
        return new AcquisitionSettings(new Table(new Common(true, Gives.ENCHANTMENT, WorldMatcher.of(List.of("*")),
            weights), 500, 30), AcquisitionSettings.DEFAULTS.loot(), AcquisitionSettings.DEFAULTS.fishing(),
            AcquisitionSettings.DEFAULTS.trades());
    }

    private static AcquisitionSettings fishingOn(List<String> replaces) {
        AcquisitionSettings defaults = AcquisitionSettings.DEFAULTS;
        Fishing fishing = defaults.fishing();
        return new AcquisitionSettings(defaults.table(), defaults.loot(), new Fishing(new Common(true, Gives.BOOK,
            fishing.common().worlds(), AcquisitionSettings.WEIGHTS), fishing.chance(), fishing.openWaterOnly(),
            fishing.turnedWithin(), replaces), defaults.trades());
    }

    @Test
    void theShippedSectionHoldsTheDefaultsAndEverySourceIsOff() throws Exception {
        String text;
        try (InputStream stream = getClass().getResourceAsStream("/config.yml")) {
            text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        YamlConfiguration yaml = StrictYaml.parse(text, "config.yml");

        AcquisitionSettings shipped = Settings.read(yaml, "config.yml", warnings::add).acquisition();

        assertThat(yaml.getConfigurationSection("acquisition").getKeys(false))
            .containsExactly("enchanting-table", "loot", "fishing", "trades");
        assertThat(yaml.getConfigurationSection(TABLE).getKeys(false))
            .containsExactly("enabled", "chance", "min-cost", "gives", "worlds", "weights");
        assertThat(yaml.getConfigurationSection(LOOT).getKeys(false))
            .containsExactly("enabled", "gives", "refills", "plugin-fills", "worlds", "tables", "weights");
        assertThat(yaml.getConfigurationSection(FISHING).getKeys(false)).containsExactly("enabled", "chance", "gives",
            "open-water-only", "turned-within", "replaces", "worlds", "weights");
        assertThat(yaml.getConfigurationSection(TRADES).getKeys(false)).containsExactly("enabled", "chance",
            "min-level", "gives", "max-uses", "discounts", "worlds", "weights");
        assertThat(shipped).isEqualTo(AcquisitionSettings.DEFAULTS);
        assertThat(warnings).isEmpty();
        for (AcquisitionSource source : AcquisitionSource.values()) {
            assertThat(shipped.common(source).enabled()).as(source.id()).isFalse();
        }
        Table table = AcquisitionSettings.DEFAULTS.table();
        assertThat(table.chance()).isEqualTo(500);
        assertThat(table.minCost()).isEqualTo(30);
        assertThat(table.common().gives()).isEqualTo(Gives.ENCHANTMENT);
        assertThat(table.common().worlds().patterns()).containsExactly("*");
        assertThat(table.common().weights()).containsExactly(Map.entry("common", 60), Map.entry("rare", 25),
            Map.entry("legendary", 9), Map.entry("mythical", 1), Map.entry("glintwork", 5));
        assertThat(AcquisitionSettings.WEIGHTS.values().stream().mapToInt(Integer::intValue).sum()).isEqualTo(100);
        Loot loot = AcquisitionSettings.DEFAULTS.loot();
        assertThat(loot.common()).isEqualTo(new Common(false, Gives.BOOK, WorldMatcher.of(List.of("*")),
            AcquisitionSettings.WEIGHTS));
        assertThat(loot.refills()).isFalse();
        assertThat(loot.pluginFills()).isFalse();
        assertThat(loot.tables()).containsExactly(LootLine.of("minecraft:chests/village/*", 0),
            LootLine.of("minecraft:chests/jungle_temple_dispenser", 0), LootLine.of("minecraft:chests/*", 500));
        Fishing fishing = AcquisitionSettings.DEFAULTS.fishing();
        assertThat(fishing.common()).isEqualTo(loot.common());
        assertThat(fishing.chance()).isEqualTo(50);
        assertThat(fishing.openWaterOnly()).isTrue();
        assertThat(fishing.turnedWithin()).isEqualTo(Duration.ofMinutes(5));
        assertThat(fishing.replaces()).containsExactly("cod", "salmon", "pufferfish", "tropical_fish");
        Trades trades = AcquisitionSettings.DEFAULTS.trades();
        assertThat(trades.common()).isEqualTo(new Common(false, Gives.LOST_BOOK, WorldMatcher.of(List.of("*")),
            AcquisitionSettings.WEIGHTS));
        assertThat(trades.chance()).isEqualTo(1000);
        assertThat(trades.minLevel()).isEqualTo(2);
        assertThat(trades.maxUses()).isEqualTo(4);
        assertThat(trades.discounts()).isFalse();
    }

    @Test
    void aFileWithoutTheSectionHasEverySourceOff() throws Exception {
        AcquisitionSettings settings = Settings.read(StrictYaml.parse("config-version: 1\n", "config.yml"),
            "config.yml").acquisition();

        assertThat(settings).isEqualTo(AcquisitionSettings.DEFAULTS);
        assertThat(settings.table().common().enabled()).isFalse();
        assertThat(read("acquisition: {}\n")).isEqualTo(AcquisitionSettings.DEFAULTS);
        assertThat(read(table("enabled: true")).table().chance()).isEqualTo(500);
        assertThat(warnings).isEmpty();
    }

    @Test
    void aChanceIsReadInHundredthsAndMoreThanTwoDecimalsWarn() throws Exception {
        assertThat(read(table("chance: 0.5")).table().chance()).isEqualTo(50);
        assertThat(read(table("chance: 100")).table().chance()).isEqualTo(AcquisitionSettings.WHOLE);
        assertThat(read(table("chance: 0.29")).table().chance()).isEqualTo(29);
        assertThat(read(table("chance: 0.57")).table().chance()).isEqualTo(57);
        assertThat(read(table("chance: 0")).table().chance()).isZero();
        assertThat(warnings).isEmpty();

        assertThat(read(table("chance: 0.125")).table().chance()).isEqualTo(13);
        assertThat(warnings).containsExactly(TABLE + ".chance is 0.125, which has more than two decimals, so it"
            + " counts as 0.13; write at most two decimals.");
        warnings.clear();

        assertThat(read(table("chance: 1.005")).table().chance()).isEqualTo(101);
        assertThat(warnings).containsExactly(TABLE + ".chance is 1.005, which has more than two decimals, so it"
            + " counts as 1.01; write at most two decimals.");
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "101", "five", "[5]"})
    void aChanceOutsideZeroToAHundredIsAnErrorAtItsPath(String chance) {
        assertThat(errors(table("chance: " + chance))).singleElement().satisfies(problem -> {
            assertThat(problem.path()).isEqualTo(TABLE + ".chance");
            assertThat(problem.message()).endsWith(", which is not a number from 0 to 100; set it to a number from"
                + " 0 to 100.");
        });
    }

    @Test
    void aSourceThatIsOnWithChanceZeroWarns() throws Exception {
        AcquisitionSettings settings = read(table("enabled: true, chance: 0"));

        assertThat(settings.table().common().enabled()).isTrue();
        assertThat(settings.table().chance()).isZero();
        assertThat(warnings).containsExactly(TABLE + ".chance is 0 while enabled is true, so enchanting-table never"
            + " gives anything; set a chance above 0, or set enabled to false.");
        warnings.clear();

        read(table("enabled: true, chance: 0.001"));

        assertThat(warnings).hasSize(2).last().asString().startsWith(TABLE + ".chance is 0 while enabled is true");
        warnings.clear();

        read(table("enabled: false, chance: 0"));

        assertThat(warnings).isEmpty();
    }

    @Test
    void aWorldListThatIsEmptyOrHoldsAReservedPatternIsAnError() throws Exception {
        assertThat(errors(table("worlds: []"))).singleElement().satisfies(problem -> {
            assertThat(problem.path()).isEqualTo(TABLE + ".worlds");
            assertThat(problem.message()).startsWith(TABLE + ".worlds is empty, so enchanting-table works in no"
                + " world; write \"*\" for every world");
        });
        assertThat(errors(table("worlds: [world, \"!nether\"]"))).singleElement().satisfies(problem -> {
            assertThat(problem.path()).isEqualTo(TABLE + ".worlds");
            assertThat(problem.message()).isEqualTo(TABLE + ".worlds is not a list of world patterns: pattern 1"
                + " starts with !, which is reserved; write world names, where * stands for any run of characters.");
        });
        assertThat(errors(table("worlds: {world: true}"))).extracting(ConfigProblem::path)
            .containsExactly(TABLE + ".worlds");
        assertThat(errors(table("worlds: [world, true]"))).extracting(ConfigProblem::path)
            .containsExactly(TABLE + ".worlds[1]");

        WorldMatcher worlds = read(table("worlds: [world, \"mine_*\"]")).table().common().worlds();

        assertThat(worlds.matches("World")).isTrue();
        assertThat(worlds.matches("mine_east")).isTrue();
        assertThat(worlds.matches("world_nether")).isFalse();
        assertThat(read(table("worlds: world")).table().common().worlds().patterns()).containsExactly("world");
        assertThat(warnings).isEmpty();
    }

    @Test
    void anUnknownSourceOrKeyWarnsWithTheClosestName() throws Exception {
        AcquisitionSettings settings = read("acquisition:\n  enchanting-tabel: {enabled: true}\n"
            + "  enchanting-table: {chanse: 5}\n  anvil: {enabled: true}\n  fishin: {enabled: true}\n"
            + "  loot: {refils: true}\n  fishing: {turned-with: 5m}\n  trade: {enabled: true}\n"
            + "  trades: {max-use: 4}\n");

        assertThat(settings).isEqualTo(AcquisitionSettings.DEFAULTS);
        assertThat(warnings).containsExactly(
            "acquisition.enchanting-tabel is not a source, so it is left out; rename it to enchanting-table, or"
                + " remove it.",
            "acquisition.anvil is not a source, so it is left out; remove it.",
            "acquisition.fishin is not a source, so it is left out; rename it to fishing, or remove it.",
            "acquisition.trade is not a source, so it is left out; rename it to trades, or remove it.",
            TABLE + ".chanse is not a key of enchanting-table, so it is left out; rename it to chance, or remove it.",
            LOOT + ".refils is not a key of loot, so it is left out; rename it to refills, or remove it.",
            FISHING + ".turned-with is not a key of fishing, so it is left out; rename it to turned-within, or"
                + " remove it.",
            TRADES + ".max-use is not a key of trades, so it is left out; rename it to max-uses, or remove it.");
    }

    @Test
    void weightsKeepTheirOrderAndABadWeightIsAnError() throws Exception {
        assertThat(read(table("weights: {rare: 3, common: 1, epic: 0}")).table().common().weights())
            .containsExactly(Map.entry("rare", 3), Map.entry("common", 1), Map.entry("epic", 0));
        assertThat(read(table("weights: {}")).table().common().weights()).isEmpty();
        assertThat(warnings).isEmpty();

        assertThat(errors(table("weights: {rare: -1, common: 1000001, legendary: lots, mythical: 1000000}")))
            .extracting(ConfigProblem::path).containsExactly(TABLE + ".weights.rare", TABLE + ".weights.common",
                TABLE + ".weights.legendary");
        assertThat(errors(table("weights: {rare: -1}"))).singleElement().extracting(ConfigProblem::message)
            .isEqualTo(TABLE + ".weights.rare is -1, which is not a whole number from 0 to 1000000; set it to a whole"
                + " number from 0 to 1000000.");
        assertThat(errors(table("weights: 5"))).singleElement().extracting(ConfigProblem::message)
            .isEqualTo(TABLE + ".weights is 5, which is not a section; write a weight for each category beneath it.");
    }

    @Test
    void theKeysOfTheTableAreReadAndEachBadValueIsAnErrorAtItsPath() throws Exception {
        AcquisitionSettings settings = read(table("enabled: true, chance: 12.5, min-cost: 1, gives: lost-book,"
            + " worlds: [survival], weights: {rare: 1}"));

        assertThat(settings.table()).isEqualTo(new Table(new Common(true, Gives.LOST_BOOK,
            WorldMatcher.of(List.of("survival")), Map.of("rare", 1)), 1250, 1));
        assertThat(read(table("gives: book")).table().common().gives()).isEqualTo(Gives.BOOK);
        assertThat(read(table("min-cost: 1000")).table().minCost()).isEqualTo(1000);
        assertThat(warnings).isEmpty();

        assertThat(errors(table("enabled: \"yes\""))).singleElement().extracting(ConfigProblem::message)
            .isEqualTo(TABLE + ".enabled is \"yes\", which is not true or false; set it to true or false.");
        assertThat(errors(table("gives: lost_book"))).singleElement().extracting(ConfigProblem::message)
            .isEqualTo(TABLE + ".gives is \"lost_book\", which is not what enchanting-table gives; use lost-book.");
        assertThat(errors(table("min-cost: 0, gives: books"))).extracting(ConfigProblem::path)
            .containsExactly(TABLE + ".min-cost", TABLE + ".gives");
        assertThat(errors(table("min-cost: 1001"))).singleElement().extracting(ConfigProblem::message)
            .isEqualTo(TABLE + ".min-cost is 1001, which is not a whole number from 1 to 1000; set it to a whole"
                + " number from 1 to 1000.");
    }

    @Test
    void aSectionOrASourceThatIsNoSectionIsAnError() {
        assertThat(errors("acquisition: 5\n")).singleElement().extracting(ConfigProblem::message)
            .isEqualTo("acquisition is 5, which is not a section; write the sources beneath it.");
        assertThat(errors("acquisition: {enchanting-table: true}\n")).singleElement()
            .extracting(ConfigProblem::message).isEqualTo(TABLE + " is true, which is not a section; write enabled"
                + " and the other keys beneath it.");
    }

    @Test
    void theWarningsNameUnknownAndEmptyCategoriesAndNoCategoryLeftOnlyForSourcesThatAreOn() {
        Map<String, Integer> weights = new LinkedHashMap<>();
        weights.put("legendry", 5);
        weights.put("mythical", 1);
        weights.put("common", 0);
        weights.put("dragon", 0);

        assertThat(on(weights).warnings(CATEGORIES, id -> !id.equals("mythical"), ITEMS)).containsExactly(
            TABLE + ".weights.legendry names no category of categories.yml, so it is left out; rename it to"
                + " legendary, or remove it.",
            TABLE + ".weights.mythical names a category with no enabled enchantment, so it is left out and the"
                + " others keep their shares; enable an enchantment of mythical, or set its weight to 0.",
            TABLE + ".weights.dragon names no category of categories.yml, so it is left out; remove it.",
            TABLE + ".weights leaves no category with a weight above 0 and an enabled enchantment, so"
                + " enchanting-table gives nothing; give such a category a weight above 0.");
        assertThat(on(Map.of()).warnings(CATEGORIES, id -> true, ITEMS)).singleElement().asString()
            .startsWith(TABLE + ".weights leaves no category");
        assertThat(on(AcquisitionSettings.WEIGHTS).warnings(CATEGORIES, id -> true, ITEMS)).isEmpty();
        assertThat(on(AcquisitionSettings.WEIGHTS).warnings(CATEGORIES, id -> !id.equals("glintwork"), ITEMS))
            .singleElement().asString().startsWith(TABLE + ".weights.glintwork names a category with no enabled");
        assertThat(AcquisitionSettings.DEFAULTS.warnings(Set.of(), id -> false, Set.of())).isEmpty();
    }

    @Test
    void theFirstTableLineThatMatchesDecidesTheChance() throws Exception {
        Loot shipped = AcquisitionSettings.DEFAULTS.loot();

        assertThat(shipped.chance("minecraft:chests/village/village_plains_house")).hasValue(0);
        assertThat(shipped.chance("minecraft:chests/simple_dungeon")).hasValue(500);
        assertThat(shipped.chance("minecraft:chests/trial_chambers/reward_ominous")).hasValue(500);
        assertThat(shipped.chance("minecraft:chests/jungle_temple_dispenser")).hasValue(0);
        assertThat(shipped.chance("mypack:chests/tower")).isEqualTo(OptionalInt.empty());
        assertThat(shipped.chance("MINECRAFT:Chests/Simple_Dungeon")).hasValue(500);

        Loot read = read(loot("tables: [{table: \"chests/*\", chance: 2.5}, {table: \"mypack:*\", chance: 100},"
            + " {table: \"minecraft:chests/simple_dungeon\", chance: 50}]")).loot();

        assertThat(read.tables()).containsExactly(LootLine.of("minecraft:chests/*", 250),
            LootLine.of("mypack:*", AcquisitionSettings.WHOLE), LootLine.of("minecraft:chests/simple_dungeon", 5000));
        assertThat(read.chance("minecraft:chests/simple_dungeon")).hasValue(250);
        assertThat(read.chance("mypack:chests/tower")).hasValue(AcquisitionSettings.WHOLE);
        assertThat(read.chance("minecraft:gameplay/fishing")).isEmpty();
        assertThat(read(loot("tables: []")).loot().tables()).isEmpty();
        assertThat(warnings).isEmpty();
    }

    @Test
    void aTableLineWithoutTableOrChanceIsAnErrorAndTurnedWithinTakesZeroToAnHour() throws Exception {
        assertThat(errors(loot("tables: [{chance: 5}]"))).singleElement().extracting(ConfigProblem::message)
            .isEqualTo(LOOT + ".tables[0].table is missing; add the loot table, such as minecraft:chests/*.");
        assertThat(errors(loot("tables: [{table: \"minecraft:chests/*\"}]"))).singleElement()
            .extracting(ConfigProblem::message)
            .isEqualTo(LOOT + ".tables[0].chance is missing; add a number from 0 to 100.");
        assertThat(errors(loot("tables: [{table: \"a:*\", chance: 1}, {table: \"!b\", chance: 101}]")))
            .extracting(ConfigProblem::message).containsExactly(
                LOOT + ".tables[1].table is not a loot table pattern: pattern 0 starts with !, which is reserved;"
                    + " write a loot table such as minecraft:chests/simple_dungeon, where * stands for any run of"
                    + " characters.",
                LOOT + ".tables[1].chance is 101, which is not a number from 0 to 100; set it to a number from 0 to"
                    + " 100.");
        assertThat(errors(loot("tables: chests"))).singleElement().extracting(ConfigProblem::message)
            .isEqualTo(LOOT + ".tables is \"chests\", which is not a list; write one {table, chance} line for each"
                + " loot table.");
        assertThat(errors(loot("refills: \"yes\", plugin-fills: 1, gives: enchantment")))
            .extracting(ConfigProblem::message).containsExactly(
                LOOT + ".refills is \"yes\", which is not true or false; set it to true or false.",
                LOOT + ".plugin-fills is 1, which is not true or false; set it to true or false.",
                LOOT + ".gives is \"enchantment\", which is not what loot gives; use one of: book, lost-book.");
        assertThat(errors(fishing("gives: enchantment, open-water-only: 2"))).extracting(ConfigProblem::path)
            .containsExactly(FISHING + ".open-water-only", FISHING + ".gives");

        read(loot("tables: [{table: \"minecraft:chests/*\", chanse: 5, chance: 1}]"));

        assertThat(warnings).containsExactly(LOOT + ".tables[0].chanse is not a key of a table line, so it is left"
            + " out; rename it to chance, or remove it.");
        warnings.clear();

        assertThat(errors(loot("tables: [{table: \"minecraft:chests/*\", chance.: 5}]")))
            .extracting(ConfigProblem::message)
            .containsExactly(LOOT + ".tables[0].chance is missing; add a number from 0 to 100.");
        warnings.clear();
        read(loot("tables: [{table: \"minecraft:chests/*\", chance: 1, chance.: 5}]"));

        assertThat(warnings).containsExactly(LOOT + ".tables[0].chance. is a key that ends with a dot, which cannot"
            + " be read, so it is left out; remove the dot at its end.");
        warnings.clear();

        assertThat(read(fishing("turned-within: 0s")).fishing().turnedWithin()).isZero();
        assertThat(read(fishing("turned-within: 1h")).fishing().turnedWithin()).isEqualTo(Duration.ofHours(1));
        assertThat(read(fishing("turned-within: 90s")).fishing().turnedWithin()).isEqualTo(Duration.ofSeconds(90));
        for (String bad : List.of("\"soon\"", "61m", "2h")) {
            assertThat(errors(fishing("turned-within: " + bad))).as(bad).singleElement().satisfies(problem -> {
                assertThat(problem.path()).isEqualTo(FISHING + ".turned-within");
                assertThat(problem.message()).contains(", from 0s to 1h");
            });
        }
        assertThat(errors(fishing("replaces: {cod: true}"))).extracting(ConfigProblem::path)
            .containsExactly(FISHING + ".replaces");
        assertThat(read(fishing("replaces: [COD, Salmon]")).fishing().replaces()).containsExactly("cod", "salmon");
        assertThat(read(fishing("replaces: [\"minecraft:COD\", \"Minecraft:salmon\"]")).fishing().replaces())
            .containsExactly("cod", "salmon");
        assertThat(warnings).isEmpty();

        assertThat(fishingOn(List.of("cood", "salmon", "dragon")).warnings(CATEGORIES, id -> true, ITEMS))
            .containsExactly(
                FISHING + ".replaces names cood, which is no item, so it never matches; rename it to cod, or"
                    + " remove it.",
                FISHING + ".replaces names dragon, which is no item, so it never matches; remove it.");
        assertThat(AcquisitionSettings.DEFAULTS.warnings(CATEGORIES, id -> true, Set.of())).isEmpty();
    }

    @Test
    void theKeysOfLootAndFishingAreReadAndASourceThatIsOnWithNothingToRollWarns() throws Exception {
        AcquisitionSettings settings = read("acquisition:\n  loot: {enabled: true, gives: lost-book, refills: true,"
            + " plugin-fills: true, worlds: [survival]}\n  fishing: {enabled: true, chance: 1.5, gives: lost-book,"
            + " open-water-only: false, turned-within: 0s, replaces: [cod], worlds: [ocean], weights: {rare: 1}}\n");

        Loot loot = settings.loot();
        assertThat(loot.common()).isEqualTo(new Common(true, Gives.LOST_BOOK, WorldMatcher.of(List.of("survival")),
            AcquisitionSettings.WEIGHTS));
        assertThat(loot.refills()).isTrue();
        assertThat(loot.pluginFills()).isTrue();
        assertThat(loot.tables()).isEqualTo(AcquisitionSettings.DEFAULTS.loot().tables());
        assertThat(settings.fishing()).isEqualTo(new Fishing(new Common(true, Gives.LOST_BOOK,
            WorldMatcher.of(List.of("ocean")), Map.of("rare", 1)), 150, false, Duration.ZERO, List.of("cod")));
        assertThat(settings.common(AcquisitionSource.LOOT)).isSameAs(loot.common());
        assertThat(settings.common(AcquisitionSource.FISHING)).isSameAs(settings.fishing().common());
        assertThat(warnings).isEmpty();

        read(loot("enabled: true, tables: [{table: \"minecraft:chests/*\", chance: 0}]"));
        read(loot("enabled: true, tables: []"));
        read(loot("enabled: false, tables: []"));

        assertThat(warnings).hasSize(2).allSatisfy(line -> assertThat(line).isEqualTo(LOOT + ".tables gives every loot"
            + " table a chance of 0 while enabled is true, so loot never gives anything; give a line a chance above"
            + " 0, or set enabled to false."));
        warnings.clear();

        read(fishing("enabled: true, chance: 0"));

        assertThat(warnings).containsExactly(FISHING + ".chance is 0 while enabled is true, so fishing never gives"
            + " anything; set a chance above 0, or set enabled to false.");
        warnings.clear();

        assertThat(errors(loot("worlds: []"))).singleElement().extracting(ConfigProblem::message).asString()
            .startsWith(LOOT + ".worlds is empty, so loot works in no world");
        assertThat(errors("acquisition: {fishing: 5}\n")).singleElement().extracting(ConfigProblem::message)
            .isEqualTo(FISHING + " is 5, which is not a section; write enabled and the other keys beneath it.");
    }

    @Test
    void theWarningsOfLootAndFishingNameTheirOwnWeights() {
        AcquisitionSettings defaults = AcquisitionSettings.DEFAULTS;
        Loot loot = defaults.loot();
        AcquisitionSettings settings = new AcquisitionSettings(defaults.table(), new Loot(new Common(true, Gives.BOOK,
            loot.common().worlds(), Map.of("legendry", 1)), false, false, loot.tables()), defaults.fishing(),
            defaults.trades());

        assertThat(settings.warnings(CATEGORIES, id -> true, ITEMS)).containsExactly(
            LOOT + ".weights.legendry names no category of categories.yml, so it is left out; rename it to"
                + " legendary, or remove it.",
            LOOT + ".weights leaves no category with a weight above 0 and an enabled enchantment, so loot gives"
                + " nothing; give such a category a weight above 0.");
    }

    @Test
    void minLevelAndMaxUsesKeepTheirRangesAndOnlyTheTableGivesAnEnchantment() {
        assertThat(errors(trades("min-level: 0"))).singleElement().extracting(ConfigProblem::message)
            .isEqualTo(TRADES + ".min-level is 0, which is not a whole number from 1 to 5; set it to a whole number"
                + " from 1 to 5.");
        assertThat(errors(trades("min-level: 6"))).extracting(ConfigProblem::path)
            .containsExactly(TRADES + ".min-level");
        assertThat(errors(trades("max-uses: 0"))).singleElement().extracting(ConfigProblem::message)
            .isEqualTo(TRADES + ".max-uses is 0, which is not a whole number from 1 to 64; set it to a whole number"
                + " from 1 to 64.");
        assertThat(errors(trades("max-uses: 65"))).extracting(ConfigProblem::path)
            .containsExactly(TRADES + ".max-uses");
        assertThat(errors(trades("gives: enchantment"))).singleElement().extracting(ConfigProblem::message)
            .isEqualTo(TRADES + ".gives is \"enchantment\", which is not what trades gives; use one of: book,"
                + " lost-book.");
        assertThat(errors(trades("gives: lost_book"))).singleElement().extracting(ConfigProblem::message)
            .isEqualTo(TRADES + ".gives is \"lost_book\", which is not what trades gives; use lost-book.");
        assertThat(errors(trades("discounts: \"no\", chance: 101"))).extracting(ConfigProblem::path)
            .containsExactly(TRADES + ".chance", TRADES + ".discounts");
    }

    @Test
    void theKeysOfTradesAreReadAndATradeSourceThatIsOnWithChanceZeroWarns() throws Exception {
        AcquisitionSettings settings = read(trades("enabled: true, chance: 2.5, min-level: 1, gives: book,"
            + " max-uses: 64, discounts: true, worlds: [survival], weights: {rare: 1}"));

        assertThat(settings.trades()).isEqualTo(new Trades(new Common(true, Gives.BOOK,
            WorldMatcher.of(List.of("survival")), Map.of("rare", 1)), 250, 1, 64, true));
        assertThat(settings.common(AcquisitionSource.TRADES)).isSameAs(settings.trades().common());
        assertThat(read(trades("min-level: 5, max-uses: 1")).trades()).satisfies(trades -> {
            assertThat(trades.minLevel()).isEqualTo(5);
            assertThat(trades.maxUses()).isEqualTo(1);
        });
        assertThat(warnings).isEmpty();

        read(trades("enabled: true, chance: 0"));

        assertThat(warnings).containsExactly(TRADES + ".chance is 0 while enabled is true, so trades never gives"
            + " anything; set a chance above 0, or set enabled to false.");
        assertThat(errors("acquisition: {trades: true}\n")).singleElement().extracting(ConfigProblem::message)
            .isEqualTo(TRADES + " is true, which is not a section; write enabled and the other keys beneath it.");
    }

    @Test
    void theWarningsOfTradesNameItsOwnWeights() {
        AcquisitionSettings defaults = AcquisitionSettings.DEFAULTS;
        Trades trades = defaults.trades();
        AcquisitionSettings settings = new AcquisitionSettings(defaults.table(), defaults.loot(), defaults.fishing(),
            new Trades(new Common(true, Gives.LOST_BOOK, trades.common().worlds(), Map.of("mythical", 1)),
                trades.chance(), trades.minLevel(), trades.maxUses(), trades.discounts()));

        assertThat(settings.warnings(CATEGORIES, id -> !id.equals("mythical"), ITEMS)).containsExactly(
            TRADES + ".weights.mythical names a category with no enabled enchantment, so it is left out and the"
                + " others keep their shares; enable an enchantment of mythical, or set its weight to 0.",
            TRADES + ".weights leaves no category with a weight above 0 and an enabled enchantment, so trades gives"
                + " nothing; give such a category a weight above 0.");
    }

    @ParameterizedTest
    @CsvSource({"-1, 30", "10001, 30", "500, 0", "500, 1001"})
    void theRecordsKeepTheirRanges(int chance, int minCost) {
        Common common = AcquisitionSettings.DEFAULTS.table().common();

        assertThatIllegalArgumentException().isThrownBy(() -> new Table(common, chance, minCost));
        assertThatIllegalArgumentException().isThrownBy(() -> new Common(false, Gives.BOOK, common.worlds(),
            Map.of("rare", -1)));
        assertThatIllegalArgumentException().isThrownBy(() -> LootLine.of("minecraft:chests/*", chance > 0 ? -chance
            : 10_001));
        assertThatIllegalArgumentException().isThrownBy(() -> new Fishing(common, chance > 0 ? -chance : 10_001,
            true, Duration.ZERO, List.of()));
        assertThatIllegalArgumentException().isThrownBy(() -> new Fishing(common, 50, true, Duration.ofSeconds(-1),
            List.of()));
        assertThatIllegalArgumentException().isThrownBy(() -> new Trades(common, chance > 0 ? -chance : 10_001, 2,
            4, false));
    }

    @ParameterizedTest
    @CsvSource({"0, 4", "6, 4", "2, 0", "2, 65"})
    void theTradesKeepTheirLevelAndUses(int minLevel, int maxUses) {
        Common common = AcquisitionSettings.DEFAULTS.trades().common();

        assertThatIllegalArgumentException().isThrownBy(() -> new Trades(common, 1000, minLevel, maxUses, false));
    }

    @Test
    void eachSourceNamesItsPathAndPermission() {
        AcquisitionSource table = AcquisitionSource.ENCHANTING_TABLE;

        assertThat(table.path()).isEqualTo(TABLE);
        assertThat(table.permission()).isEqualTo("glintwork.player.acquisition.enchanting-table");
        assertThat(table.title()).isEqualTo("Enchanting table");
        assertThat(AcquisitionSource.of("enchanting-table")).contains(table);
        assertThat(AcquisitionSource.of("ENCHANTING_TABLE")).isEmpty();
        assertThat(AcquisitionSource.LOOT.path()).isEqualTo(LOOT);
        assertThat(AcquisitionSource.LOOT.permission()).isEqualTo("glintwork.player.acquisition.loot");
        assertThat(AcquisitionSource.LOOT.title()).isEqualTo("Chests");
        assertThat(AcquisitionSource.FISHING.path()).isEqualTo(FISHING);
        assertThat(AcquisitionSource.FISHING.permission()).isEqualTo("glintwork.player.acquisition.fishing");
        assertThat(AcquisitionSource.FISHING.title()).isEqualTo("Fishing");
        assertThat(AcquisitionSource.of("fishing")).contains(AcquisitionSource.FISHING);
        assertThat(AcquisitionSource.TRADES.path()).isEqualTo(TRADES);
        assertThat(AcquisitionSource.TRADES.permission()).isEqualTo("glintwork.player.acquisition.trades");
        assertThat(AcquisitionSource.TRADES.title()).isEqualTo("Librarian trades");
        assertThat(AcquisitionSource.of("trades")).contains(AcquisitionSource.TRADES);
    }
}
