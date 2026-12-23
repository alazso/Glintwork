package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.ImportReport;

class CeEnchantmentImportTest {

    private static final Set<String> GROUPS = Set.of("helmet", "boots", "armor", "bow", "sword", "axe", "hoe",
        "pickaxe", "tool", "damaged_items");
    private static final Set<String> CATEGORIES = Set.of("common", "rare", "legendary", "mythical");

    private final CeAliases aliases = CeAliases.load();
    private final CeDefaults defaults = CeDefaults.load();
    private final CeEnchantmentImport importer = new CeEnchantmentImport(aliases, defaults, () -> GROUPS,
        () -> CATEGORIES);
    private final Files files = new Files();

    /** The shipped definition files, read from the jar when first asked for, with what the import wrote over them. */
    private static final class Files implements CeEnchantmentImport.Store {

        private final Map<String, String> texts = new HashMap<>();
        private int writes;

        @Override
        public @Nullable String read(String id) throws IOException {
            if (!texts.containsKey(id)) {
                try (InputStream stream = Files.class.getResourceAsStream("/enchantments/" + id + ".yml")) {
                    texts.put(id, stream == null ? null : new String(stream.readAllBytes(), StandardCharsets.UTF_8));
                }
            }
            return texts.get(id);
        }

        @Override
        public boolean write(String id, String before, String after) {
            writes++;
            return texts.replace(id, before, after);
        }
    }

    /** The default file of CrazyEnchantments, written out from the table of its values. */
    private YamlConfiguration standard() {
        YamlConfiguration yaml = new YamlConfiguration();
        aliases.all().keySet().forEach(lower -> {
            String key = aliases.key(aliases.id(lower).orElseThrow()).orElseThrow();
            CeDefaults.Entry entry = defaults.of(key).orElseThrow();
            String path = "Enchantments." + key;
            yaml.set(path + ".Enabled", true);
            yaml.set(path + ".Sound", CeDefaults.SOUND);
            yaml.set(path + ".Name", "&7" + key.replace("-", ""));
            yaml.set(path + ".MaxPower", entry.maxPower());
            yaml.set(path + ".Enchantment-Type", entry.type());
            yaml.set(path + ".Categories", entry.categories());
            if (!entry.conflicts().isEmpty()) {
                yaml.set(path + ".Conflicts", entry.conflicts());
            }
            if (entry.base() != null) {
                yaml.set(path + ".Chance-System.Base", entry.base());
                yaml.set(path + ".Chance-System.Increase", entry.increase());
            }
        });
        return yaml;
    }

    private ImportReport run(YamlConfiguration yaml, boolean dryRun) {
        ImportReport.Builder report = ImportReport.builder();
        ConfigurationSection section = yaml.getConfigurationSection("Enchantments");
        importer.run(section, files, dryRun, report);
        return report.build();
    }

    @Test
    void theDefaultFileChangesNothingInTheShippedDefinitions() {
        ImportReport report = run(standard(), false);

        assertThat(report.read()).isEqualTo(105);
        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(files.writes).isZero();
    }

    @Test
    void anEditedLevelCategoryListChanceTypeAndSwitchCarryOver() throws IOException {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.MaxPower", 7);
        yaml.set("Enchantments.Viper.Categories", List.of("Mythical"));
        yaml.set("Enchantments.Viper.Chance-System.Base", 40);
        yaml.set("Enchantments.Viper.Chance-System.Increase", 2);
        yaml.set("Enchantments.Viper.Enchantment-Type", "Axe");
        yaml.set("Enchantments.Glowing.Enabled", false);

        ImportReport report = run(yaml, false);

        assertThat(report.imported()).containsExactlyInAnyOrder("viper: max-level 3 to 7",
            "viper: groups [sword] to [axe]", "viper: categories [common, legendary, rare] to [mythical]",
            "viper: chance 10/5 to 40/2", "glowing: enabled true to false");
        assertThat(report.skipped()).isEmpty();
        String viper = files.read("viper");
        assertThat(viper).contains("max-level: 7\n", "groups: [axe]\n", "categories: [mythical]\n",
            "chance: {base: 40, per-level: 2}\n", "# A hit may poison the victim for 5 seconds.");
        assertThat(files.read("glowing")).contains("enabled: false\npassive:");
    }

    @Test
    void aDryRunReportsTheSameAndWritesNothingAndASecondRunFindsNothingNew() {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.MaxPower", 7);

        ImportReport dry = run(yaml, true);
        assertThat(files.writes).isZero();
        ImportReport real = run(yaml, false);
        ImportReport again = run(yaml, false);

        assertThat(dry).isEqualTo(real);
        assertThat(real.imported()).containsExactly("viper: max-level 3 to 7");
        assertThat(files.writes).isEqualTo(1);
        assertThat(again.imported()).isEmpty();
        assertThat(again.skipped()).isEmpty();
    }

    @Test
    void theChanceIsReadAsWrittenWithAMissingPartFromTheDefault() throws IOException {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Inquisitive.Chance-System.Increase", 30);
        yaml.set("Enchantments.Disarmer.Chance-System.Base", 9);
        yaml.set("Enchantments.Disarmer.Chance-System.Increase", null);

        ImportReport report = run(yaml, false);

        assertThat(report.imported()).containsExactlyInAnyOrder("inquisitive: chance 50/25 to 50/30",
            "disarmer: chance 5/1 to 9/1");
    }

    @Test
    void aChanceWithNoSingleHomeOrOutOfRangeIsSkipped() {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Glowing.Chance-System.Base", 10);
        yaml.set("Enchantments.TreeFeller.Chance-System.Base", 50);
        yaml.set("Enchantments.Viper.Chance-System.Base", 150);
        yaml.set("Enchantments.Blindness.Chance-System.Base", "often");

        ImportReport report = run(yaml, false);

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactlyInAnyOrder(
            "Glowing: the chance 10/0 is not imported. The Glintwork enchantment has no single chance to set.",
            "TreeFeller: the chance 50/1 is not imported. The Glintwork enchantment has no single chance to set.",
            "Viper: Chance-System needs a whole Base from 0 to 100 and a whole Increase.",
            "Blindness: Chance-System needs a whole Base from 0 to 100 and a whole Increase.");
        assertThat(files.writes).isZero();
    }

    @Test
    void conflictsAreImportedByAliasAndAnUnknownOneIsAWarning() throws IOException {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.Conflicts", List.of("Wither", "Sticky-Shot", "Madeup"));

        ImportReport report = run(yaml, false);

        assertThat(report.imported()).containsExactly("viper: conflicts [] to [sticky_shot, wither]");
        assertThat(report.warnings()).containsExactly(
            "Viper: the conflict with Madeup is not imported. Glintwork has no enchantment for that key.");
        assertThat(files.read("viper")).contains("conflicts: [sticky_shot, wither]\ntriggers:");
    }

    @Test
    void aKeyWithoutAnAliasABadValueAndAnUnknownCategoryOrTypeAreSkipped() {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Madeup.MaxPower", 3);
        yaml.set("Enchantments.Viper.MaxPower", 0);
        yaml.set("Enchantments.Wither.Categories", List.of("Common", "Divine"));
        yaml.set("Enchantments.Blindness.Enchantment-Type", "Wands");

        ImportReport report = run(yaml, false);

        assertThat(report.read()).isEqualTo(106);
        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactlyInAnyOrder(
            "Madeup: Glintwork has no enchantment for this key.",
            "Viper: MaxPower 0 is not a whole number from 1 to 255.",
            "Wither: Categories names divine, which categories.yml does not have. Add it there, then import again.",
            "Blindness: Enchantment-Type Wands has no item group wands in groups.yml.");
    }

    @Test
    void theTypeIsMatchedWithoutRegardToCaseAndAHyphenBecomesAnUnderscore() {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Blast.Enchantment-Type", "pickaxe");
        yaml.set("Enchantments.Viper.Enchantment-Type", "Damaged-Items");

        ImportReport report = run(yaml, false);

        assertThat(report.imported()).containsExactly("viper: groups [sword] to [damaged_items]");
    }

    @Test
    void staleColoursAndAnotherSoundAreNotesAndAnEditedNameIsNone() {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.Color", "&7");
        yaml.set("Enchantments.Wither.BookColor", "&b&l");
        yaml.set("Enchantments.Viper.Sound", "BLOCK_ANVIL_USE");
        yaml.set("Enchantments.Blindness.Name", "&cBlinder");

        ImportReport report = run(yaml, false);

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).containsExactlyInAnyOrder(
            "Viper: Sound BLOCK_ANVIL_USE is not imported. Glintwork plays one sound for every book.",
            "Color and BookColor are not imported. CrazyEnchantments 2.9.0 does not read them. Found on: Viper,"
                + " Wither.");
    }

    @Test
    void aDefinitionWrittenInAnotherFormADeletedOneAndOneWithErrorsAreSkipped() throws IOException {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.Categories", List.of("Mythical"));
        yaml.set("Enchantments.Viper.MaxPower", 7);
        yaml.set("Enchantments.Wither.MaxPower", 7);
        yaml.set("Enchantments.Blindness.MaxPower", 7);
        files.texts.put("viper", files.read("viper").replace("categories: [common, rare, legendary]",
            "categories:\n  - common\n  - rare"));
        files.texts.put("wither", null);
        files.texts.put("blindness", "max-level: [");

        ImportReport report = run(yaml, false);

        assertThat(report.imported()).containsExactly("viper: max-level 3 to 7");
        assertThat(report.skipped()).containsExactlyInAnyOrder(
            "Viper: categories [mythical] could not be set in enchantments/viper.yml, which writes it in a form the"
                + " import does not change. Set it by hand.",
            "Wither: enchantments/wither.yml does not exist.",
            "Blindness: enchantments/blindness.yml has errors. Fix it, then import again.");
        assertThat(files.read("viper")).contains("max-level: 7", "categories:\n  - common\n  - rare");
    }

    @Test
    void aConflictWithItselfIsLeftOutSoTheDefinitionStillLoads() throws IOException {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Blast.Conflicts", List.of("VeinMiner", "Blast", "Viper"));

        ImportReport report = run(yaml, false);

        assertThat(report.imported()).containsExactly("blast: conflicts [] to [veinminer, viper]");
        assertThat(report.warnings()).containsExactly("Blast: the conflict with itself is not imported.");
        assertThat(files.read("blast")).contains("conflicts: [veinminer, viper]\n");
    }

    @Test
    void aChanceWithAMaxIsSkippedAndTheMaxStays() throws IOException {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.Chance-System.Base", 20);
        String capped = files.read("viper").replace("per-level: 5}", "per-level: 5, max: 40}");
        files.texts.put("viper", capped);

        ImportReport report = run(yaml, false);

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly("Viper: the chance 20/5 is not imported. The Glintwork"
            + " enchantment sets a max on its chance. Set it by hand.");
        assertThat(files.read("viper")).isEqualTo(capped);
    }

    @Test
    void aQuotedKeyInTheDefinitionIsNotWrittenASecondTime() throws IOException {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.MaxPower", 7);
        String quoted = files.read("viper").replace("max-level: 3", "\"max-level\": 3");
        files.texts.put("viper", quoted);

        ImportReport report = run(yaml, false);

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).singleElement().asString().startsWith("Viper: max-level 7 could not be set");
        assertThat(files.read("viper")).isEqualTo(quoted);
    }

    @Test
    void aNumberOrASwitchWrittenAsTextIsRead() {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.MaxPower", "7");
        yaml.set("Enchantments.Viper.Chance-System.Base", "20");
        yaml.set("Enchantments.Glowing.Enabled", "false");

        ImportReport report = run(yaml, false);

        assertThat(report.imported()).containsExactlyInAnyOrder("viper: max-level 3 to 7",
            "viper: chance 10/5 to 20/5", "glowing: enabled true to false");
        assertThat(report.skipped()).isEmpty();
    }

    @Test
    void aFileThatChangedDuringTheImportIsSkipped() {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Viper.MaxPower", 7);
        ImportReport.Builder report = ImportReport.builder();

        importer.run(yaml.getConfigurationSection("Enchantments"), new CeEnchantmentImport.Store() {
            @Override
            public String read(String id) throws IOException {
                return files.read(id);
            }

            @Override
            public boolean write(String id, String before, String after) {
                return false;
            }
        }, false, report);

        assertThat(report.build().imported()).isEmpty();
        assertThat(report.build().skipped()).containsExactly(
            "Viper: enchantments/viper.yml changed while the import ran. Import again.");
    }

    @Test
    void theTableOfDefaultsHoldsEveryKeyOfTheAliases() {
        assertThat(defaults.size()).isEqualTo(105);
        assertThat(aliases.all().keySet()).allSatisfy(key -> assertThat(defaults.of(key)).isPresent());
    }

    @Test
    void aCategoryTheFileHoldsIsAcceptedBeforeAReload() {
        YamlConfiguration yaml = standard();
        yaml.set("Enchantments.Wither.Categories", List.of("Common", "Divine"));
        yaml.set("Enchantments.Viper.Categories", List.of("Divine", "Heroic"));
        ImportReport.Builder report = ImportReport.builder();

        importer.run(yaml.getConfigurationSection("Enchantments"), files, Set.of("divine"), false, report);

        ImportReport built = report.build();
        assertThat(built.imported()).containsExactly("wither: categories [common, legendary, rare] to [common,"
            + " divine]");
        assertThat(built.skipped()).containsExactly("Viper: Categories names heroic, which categories.yml does not"
            + " have. Add it there, then import again.");
    }
}
