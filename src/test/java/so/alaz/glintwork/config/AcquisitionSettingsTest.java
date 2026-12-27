package so.alaz.glintwork.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import so.alaz.glintwork.config.AcquisitionSettings.Common;
import so.alaz.glintwork.config.AcquisitionSettings.Gives;
import so.alaz.glintwork.config.AcquisitionSettings.Table;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.platform.WorldMatcher;

class AcquisitionSettingsTest {

    /** A line that sets the base limit, so a read of the rest of a file warns of nothing else. */
    private static final String BASE = "enchanting: {base-limit: 8}\n";
    private static final String TABLE = "acquisition.enchanting-table";
    private static final Set<String> CATEGORIES = Set.of("common", "rare", "legendary", "mythical", "glintwork");

    private final List<String> warnings = new ArrayList<>();

    private AcquisitionSettings read(String text) throws ConfigLoadException {
        return Settings.read(StrictYaml.parse(BASE + text, "config.yml"), "config.yml", warnings::add).acquisition();
    }

    private static String table(String keys) {
        return "acquisition:\n  enchanting-table: {" + keys + "}\n";
    }

    private List<ConfigProblem> errors(String text) {
        return catchThrowableOfType(ConfigLoadException.class, () -> read(text)).problems();
    }

    private static AcquisitionSettings on(Map<String, Integer> weights) {
        return new AcquisitionSettings(new Table(new Common(true, Gives.ENCHANTMENT, WorldMatcher.of(List.of("*")),
            weights), 500, 30));
    }

    @Test
    void theShippedSectionHoldsTheDefaultsAndEverySourceIsOff() throws Exception {
        String text;
        try (InputStream stream = getClass().getResourceAsStream("/config.yml")) {
            text = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        YamlConfiguration yaml = StrictYaml.parse(text, "config.yml");

        AcquisitionSettings shipped = Settings.read(yaml, "config.yml", warnings::add).acquisition();

        assertThat(yaml.getConfigurationSection(TABLE).getKeys(false))
            .containsExactly("enabled", "chance", "min-cost", "gives", "worlds", "weights");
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
            + "  enchanting-table: {chanse: 5}\n  anvil: {enabled: true}\n");

        assertThat(settings).isEqualTo(AcquisitionSettings.DEFAULTS);
        assertThat(warnings).containsExactly(
            "acquisition.enchanting-tabel is not a source, so it is left out; rename it to enchanting-table, or"
                + " remove it.",
            "acquisition.anvil is not a source, so it is left out; remove it.",
            TABLE + ".chanse is not a key of enchanting-table, so it is left out; rename it to chance, or remove it.");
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

        assertThat(settings).isEqualTo(new AcquisitionSettings(new Table(new Common(true, Gives.LOST_BOOK,
            WorldMatcher.of(List.of("survival")), Map.of("rare", 1)), 1250, 1)));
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

        assertThat(on(weights).warnings(CATEGORIES, id -> !id.equals("mythical"))).containsExactly(
            TABLE + ".weights.legendry names no category of categories.yml, so it is left out; rename it to"
                + " legendary, or remove it.",
            TABLE + ".weights.mythical names a category with no enabled enchantment, so it is left out and the"
                + " others keep their shares; enable an enchantment of mythical, or set its weight to 0.",
            TABLE + ".weights.dragon names no category of categories.yml, so it is left out; remove it.",
            TABLE + ".weights leaves no category with a weight above 0 and an enabled enchantment, so"
                + " enchanting-table gives nothing; give such a category a weight above 0.");
        assertThat(on(Map.of()).warnings(CATEGORIES, id -> true)).singleElement().asString()
            .startsWith(TABLE + ".weights leaves no category");
        assertThat(on(AcquisitionSettings.WEIGHTS).warnings(CATEGORIES, id -> true)).isEmpty();
        assertThat(on(AcquisitionSettings.WEIGHTS).warnings(CATEGORIES, id -> !id.equals("glintwork")))
            .singleElement().asString().startsWith(TABLE + ".weights.glintwork names a category with no enabled");
        assertThat(AcquisitionSettings.DEFAULTS.warnings(Set.of(), id -> false)).isEmpty();
    }

    @ParameterizedTest
    @CsvSource({"-1, 30", "10001, 30", "500, 0", "500, 1001"})
    void theRecordsKeepTheirRanges(int chance, int minCost) {
        Common common = AcquisitionSettings.DEFAULTS.table().common();

        assertThatIllegalArgumentException().isThrownBy(() -> new Table(common, chance, minCost));
        assertThatIllegalArgumentException().isThrownBy(() -> new Common(false, Gives.BOOK, common.worlds(),
            Map.of("rare", -1)));
    }

    @Test
    void eachSourceNamesItsPathAndPermission() {
        AcquisitionSource table = AcquisitionSource.ENCHANTING_TABLE;

        assertThat(table.path()).isEqualTo(TABLE);
        assertThat(table.permission()).isEqualTo("glintwork.player.acquisition.enchanting-table");
        assertThat(table.title()).isEqualTo("Enchanting table");
        assertThat(AcquisitionSource.of("enchanting-table")).contains(table);
        assertThat(AcquisitionSource.of("ENCHANTING_TABLE")).isEmpty();
    }
}
