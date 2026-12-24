package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;

class CeSettingsDefaultsTest {

    /** The environment variable that names a folder with the default files of CrazyEnchantments. */
    static final String SOURCE = "GLINTWORK_CE_CONFIG_DEFAULTS";
    /** The environment variable that names a folder with the default files of CrazyEnchantments 2.8.1. */
    static final String SOURCE_281 = "GLINTWORK_CE_281_CONFIG_DEFAULTS";
    /** The table of the values CrazyEnchantments 2.8.1 has otherwise or in addition. */
    static final String TABLE_281 = "/ce-settings-defaults-2.8.1.properties";

    private static final String FILE = CeConfigFixture.FILE;
    private static final String COST = "Categories.Common.Cost";
    private static final int TINKER_SIZE = 258;
    private static final List<String> FILES = List.of(FILE, CeKeys.TINKER, CeKeys.BLOCKS, CeKeys.HEADS, CeKeys.KITS);

    private final CeSettingsDefaults defaults = CeConfigFixture.DEFAULTS;

    private boolean edited(String path, Object value) {
        return defaults.edited(CeKeys.rule(FILE, path).orElseThrow(), FILE, path, value);
    }

    @Test
    void theTableHoldsEveryValueOfTheDefaultFile() {
        assertThat(defaults.paths(FILE)).hasSize(364).startsWith("Settings.Prefix", "Settings.Toggle-Metrics");
        assertThat(defaults.paths(FILE)).filteredOn(path -> path.startsWith("Categories.")).hasSize(128);
        assertThat(defaults.of(FILE, COST)).contains("20");
        assertThat(defaults.of(FILE, "Settings.LostBook.Model.Key")).contains("");
        assertThat(defaults.of(FILE, "Categories.Common.LostBook.FireworkColors")).contains("Red, White, Blue");
        assertThat(defaults.of(FILE, "Settings.InvName").orElseThrow()).matches("#[0-9a-f]{16}");
        assertThat(defaults.of(FILE, "Settings.Nothing")).isEmpty();
        assertThat(defaults.of("Tinker.yml", COST)).isEmpty();
        assertThat(defaults.paths("Other.yml")).isEmpty();
    }

    @Test
    void theTableHoldsEveryValueOfTheOtherDefaultFiles() {
        assertThat(defaults.paths(CeKeys.TINKER)).hasSize(TINKER_SIZE).startsWith("Settings.GUIName");
        assertThat(defaults.paths(CeKeys.TINKER)).filteredOn(path -> path.startsWith("Tinker.Vanilla-Enchantments."))
            .hasSize(42);
        assertThat(defaults.paths(CeKeys.TINKER)).filteredOn(path -> path.endsWith(".Book")).hasSize(102);
        assertThat(defaults.of(CeKeys.TINKER, "Tinker.Vanilla-Enchantments.MENDING")).contains("25, 1");
        assertThat(defaults.of(CeKeys.TINKER, "Tinker.Crazy-Enchantments.Viper.Items")).contains("20, 1");
        assertThat(defaults.of(CeKeys.TINKER, "Settings.Currency")).contains("XP_Total");
        assertThat(defaults.of(CeKeys.TINKER, "Settings.GUIName").orElseThrow()).matches("#[0-9a-f]{16}");
        assertThat(defaults.paths(CeKeys.BLOCKS)).containsExactly("Block-List");
        assertThat(defaults.of(CeKeys.BLOCKS, "Block-List").orElseThrow().split(",")).hasSize(111)
            .startsWith("STONE", "DEEPSLATE");
        assertThat(defaults.paths(CeKeys.HEADS)).hasSize(6);
        assertThat(defaults.of(CeKeys.HEADS, "HeadOdds.ZOMBIE_HEAD")).contains("1.0");
        assertThat(defaults.of(CeKeys.HEADS, "HeadOdds.PIGLIN_HEAD")).contains("0.0");
    }

    @Test
    void theTableHoldsTheMenuSettingsAndTheTextsOfTheDefaultKits() {
        assertThat(defaults.paths(CeKeys.KITS)).containsExactly("Settings.GUI-Size", "Settings.Inventory-Name",
            "Settings.GUI-Customization", "GKitz.Hero.Display.Name", "GKitz.Hero.Display.Lore",
            "GKitz.PeaceKeeper.Display.Name", "GKitz.PeaceKeeper.Display.Lore", "GKitz.Villain.Display.Name",
            "GKitz.Villain.Display.Lore");
        assertThat(defaults.of(CeKeys.KITS, "Settings.GUI-Size")).contains("27");
        assertThat(defaults.of(CeKeys.KITS, "GKitz.Hero.Display.Lore").orElseThrow()).matches("#[0-9a-f]{16}");
        assertThat(defaults.of(CeKeys.KITS, "GKitz.Hero.Cooldown")).isEmpty();
    }

    /** The lines of the table for the default file {@code file}: for GKitz.yml, those of the keys with a rule. */
    private static List<String> table(String file, YamlConfiguration yaml) {
        if (!file.equals(CeKeys.KITS)) {
            return CeConfigFixture.table(file, yaml);
        }
        YamlConfiguration kept = new YamlConfiguration();
        yaml.getValues(true).forEach((path, value) -> {
            if (!(value instanceof ConfigurationSection) && CeKeys.rule(file, path).isPresent()) {
                kept.set(path, value);
            }
        });
        return CeConfigFixture.table(file, kept);
    }

    @Test
    void aCategoryIsFoundWithoutRegardToTheCaseOfItsName() {
        assertThat(defaults.of(FILE, "Categories.common.Cost")).contains("20");
        assertThat(defaults.of(FILE, "Categories.MYTHICAL.Rarity")).contains("10");
        assertThat(defaults.of(FILE, "Categories.common.cost")).isEmpty();
        assertThat(defaults.of(FILE, "Categories.Heroic.Cost")).isEmpty();
        assertThat(defaults.of(FILE, "Categories.Common")).isEmpty();
    }

    @Test
    void aScalarIsComparedAsTextWithoutRegardToCase() {
        assertThat(edited(COST, 20)).isFalse();
        assertThat(edited(COST, "20")).isFalse();
        assertThat(edited(COST, " 20 ")).isFalse();
        assertThat(edited(COST, 21)).isTrue();
        assertThat(edited("Categories.Common.Currency", "xp_level")).isFalse();
        assertThat(edited("Categories.Common.Currency", "XP_LEVEL")).isFalse();
        assertThat(edited("Categories.Common.Currency", "Vault")).isTrue();
        assertThat(edited("Settings.Toggle-Metrics", "TRUE")).isFalse();
        assertThat(edited("Settings.Toggle-Metrics", false)).isTrue();
        assertThat(edited("Settings.EnchantmentOptions.Rage-Increase", 0.1)).isFalse();
    }

    @Test
    void aMissingKeyHasTheValueCrazyEnchantmentsUsesForIt() {
        assertThat(edited("Categories.Common.EnchOptions.MaxLvlToggle", null)).isTrue();
        assertThat(edited("Settings.Toggle-Metrics", null)).isTrue();
        assertThat(edited("Categories.Common.InGUI", null)).isFalse();
        assertThat(edited("Settings.GUISize", null)).isFalse();
        assertThat(edited("Settings.Costs.Scrambler.Cost", null)).isTrue();
    }

    @Test
    void aKeyTheDefaultFileLacksIsEditedWhenItHoldsSomething() {
        assertThat(edited("Settings.Scrambler.Player", null)).isFalse();
        assertThat(edited("Settings.Scrambler.Player", "")).isFalse();
        assertThat(edited("Settings.Scrambler.Player", "Notch")).isTrue();
        assertThat(edited("Categories.Heroic.Cost", null)).isFalse();
        assertThat(edited("Categories.Heroic.Cost", 5)).isTrue();
        assertThat(edited("Categories.Heroic.Lore", List.of())).isFalse();
    }

    @Test
    void aTextIsComparedByTheHashOfItsLinesWithoutColourCodes() {
        CeSettingsDefaults changed = defaults.with(FILE, "Settings.InvName",
            CeSettingsDefaults.stored(CeKeys.Shape.TEXT, "&4&lThe Shop"));
        CeKeys.Rule rule = CeKeys.rule(FILE, "Settings.InvName").orElseThrow();

        assertThat(changed.edited(rule, FILE, "Settings.InvName", "&4&lThe Shop")).isFalse();
        assertThat(changed.edited(rule, FILE, "Settings.InvName", "&a The  Shop ")).isFalse();
        assertThat(changed.edited(rule, FILE, "Settings.InvName", "The Store")).isTrue();
        assertThat(defaults.edited(rule, FILE, "Settings.InvName", "&4&lThe Shop")).isTrue();
        assertThat(CeSettingsDefaults.hash(List.of("&7one", "two"))).isEqualTo(CeSettingsDefaults.hash("one\ntwo"))
            .isNotEqualTo(CeSettingsDefaults.hash(List.of("two", "one"))).matches("[0-9a-f]{16}");
    }

    @Test
    void aBareHexColourIsACodeOnlyWhereTheCallerSaysSo() {
        CeKeys.Rule rule = CeKeys.rule(FILE, "Settings.InvName").orElseThrow();

        assertThat(defaults.edited(rule, FILE, "Settings.InvName", "#ff0000Crazy Enchanter", true)).isFalse();
        assertThat(defaults.edited(rule, FILE, "Settings.InvName", "#ff0000Crazy Enchanter", false)).isTrue();
        assertThat(defaults.edited(rule, FILE, "Settings.InvName", "#ff0000Crazy Shop", true)).isTrue();
        assertThat(defaults.edited(rule, FILE, "Settings.InvName", "&4&l&nCrazy Enchanter", true)).isFalse();
    }

    @Test
    void theSuffixOfATransmogScrollIsComparedWithItsSpaces() {
        String suffix = "Settings.TransmogScroll.Amount-of-Enchantments";

        assertThat(edited(suffix, " &7[&6&n%amount%&7]")).isFalse();
        assertThat(edited(suffix, " &c[%amount%]")).isFalse();
        assertThat(edited(suffix, "&7[&6&n%amount%&7]")).isTrue();
        assertThat(edited(suffix, " &7[&6&n%amount%&7] ")).isTrue();
        assertThat(edited(suffix, "  &7[&6&n%amount%&7]")).isTrue();
    }

    @Test
    void aListOfNamesIsComparedAsASet() {
        String regions = "Settings.EnchantmentOptions.Wings.Regions";

        assertThat(defaults.of(FILE, regions)).contains("Free_Fly,SafeZone");
        assertThat(edited(regions, List.of("safezone", "FREE_FLY"))).isFalse();
        assertThat(edited(regions, List.of("Free_Fly"))).isTrue();
        assertThat(edited(regions, List.of("Free_Fly", "SafeZone", "Spawn"))).isTrue();
        assertThat(edited("Settings.EnchantmentOptions.Wings.Worlds.Whitelisted", "hub_example")).isFalse();
    }

    @Test
    void aDefaultOfCrazyEnchantments281IsNoEdit() {
        assertThat(edited("Settings.Prefix", "&8[&aCrazyEnchantments&8]: ")).isFalse();
        assertThat(edited("Settings.Prefix", "<dark_gray>[<green>CrazyEnchantments<dark_gray>]: ")).isFalse();
        assertThat(edited("Settings.Prefix", "&8[&aMyServer&8]: ")).isTrue();
        assertThat(defaults.defaults(FILE, "Settings.Prefix")).containsExactly("#6e101685c5597006",
            "#9fdad47510ef12ba");
        assertThat(defaults.defaults(FILE, COST)).containsExactly("20");
        assertThat(defaults.of(CeKeys.TINKER, "Settings.Tinker-Version")).isEmpty();
        assertThat(defaults.paths(CeKeys.TINKER)).doesNotContain("Settings.Tinker-Version");
    }

    @Test
    void aMarkerIsNeverAnEdit() {
        CeKeys.Rule rule = CeKeys.rule(CeKeys.TINKER, "Settings.Tinker-Version").orElseThrow();

        assertThat(defaults.edited(rule, CeKeys.TINKER, "Settings.Tinker-Version", 1.1)).isFalse();
        assertThat(defaults.edited(rule, CeKeys.TINKER, "Settings.Tinker-Version", "1.0")).isFalse();
        assertThat(defaults.edited(rule, CeKeys.TINKER, "Settings.Tinker-Version", "7")).isFalse();
        assertThat(defaults.edited(rule, CeKeys.TINKER, "Settings.Tinker-Version", null)).isFalse();
    }

    @Test
    void theTableMatchesTheDefaultFiles() throws Exception {
        String source = System.getenv(SOURCE);
        assumeTrue(source != null && !source.isBlank(), SOURCE + " names no folder");
        List<String> header = CeConfigFixture.shipped("/ce-settings-defaults.properties").lines()
            .filter(line -> line.startsWith("#")).toList();

        List<String> corrected = new ArrayList<>(header);
        for (String file : FILES) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(Files.readString(Path.of(source, file)));
            corrected.addAll(table(file, yaml));
        }

        assertThat(CeConfigFixture.shipped("/ce-settings-defaults.properties").lines().toList())
            .as("ce-settings-defaults.properties as it has to be:\n" + String.join("\n", corrected))
            .isEqualTo(corrected);
    }

    @Test
    void theTableOf281MatchesItsDefaultFiles() throws Exception {
        String source = System.getenv(SOURCE_281);
        assumeTrue(source != null && !source.isBlank(), SOURCE_281 + " names no folder");
        Set<String> newest = Set.copyOf(CeConfigFixture.shipped("/ce-settings-defaults.properties").lines().toList());

        List<String> corrected = new ArrayList<>(CeConfigFixture.shipped(TABLE_281).lines()
            .filter(line -> line.startsWith("#")).toList());
        for (String file : FILES) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(Files.readString(Path.of(source, file)));
            table(file, yaml).stream().filter(line -> !newest.contains(line)).forEach(corrected::add);
        }

        assertThat(CeConfigFixture.shipped(TABLE_281).lines().toList())
            .as(TABLE_281.substring(1) + " as it has to be:\n" + String.join("\n", corrected))
            .isEqualTo(corrected);
    }
}
