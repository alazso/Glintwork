package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.TreeMap;
import java.util.stream.Stream;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.taffy.platform.ImportReport;
import so.alaz.taffy.platform.Scheduler;

class CeImporterTest {

    private static final String SOURCE = """
        Enchantments:
          Viper:
            Enabled: true
            Name: '&7Viper'
            MaxPower: 7
            Enchantment-Type: 'Sword'
            Categories:
              - Common
              - Rare
              - Legendary
            Chance-System:
              Base: 10
              Increase: 5
        """;
    private static final String NO_TYPES = "Enchantment-Types.yml does not exist, so no item type is imported.";
    private static final String NO_ENCHANTMENTS = "Enchantments.yml does not exist, so no enchantment is imported.";
    private static final String NO_CONFIG = "config.yml does not exist, so no setting or category is imported.";

    @TempDir
    Path plugins;
    private Path source;
    private Path data;
    private String locale = "en";
    private CeImporter importer;

    @BeforeEach
    void folders() throws IOException {
        source = plugins.resolve("CrazyEnchantments");
        data = plugins.resolve("Glintwork");
        Files.createDirectories(data.resolve("enchantments"));
        Files.createDirectories(data.resolve("lang"));
        try (InputStream stream = getClass().getResourceAsStream("/enchantments/viper.yml")) {
            Files.write(data.resolve("enchantments/viper.yml"), stream.readAllBytes());
        }
        Files.writeString(data.resolve("lang/en.yml"), CeTextImportTest.shipped());
        Files.writeString(data.resolve("groups.yml"), GroupsEditTest.shipped());
        Files.writeString(data.resolve("categories.yml"), CeConfigFixture.shipped("/categories.yml"));
        Files.writeString(data.resolve("config.yml"), CeConfigFixture.shipped("/config.yml"));
        CeAliases aliases = CeAliases.load();
        CeDefaults defaults = CeDefaults.load();
        importer = new CeImporter(source, data, new CeEnchantmentImport(aliases, defaults, () -> Set.of("sword"),
            () -> Set.of("common", "rare", "legendary")), new CeTextImport(aliases, defaults),
            new CeGroupImport(defaults, new TestMaterials()), new CeConfigImport(CeConfigFixture.DEFAULTS),
            () -> locale, mock(Scheduler.class));
    }

    private void write(String text) throws IOException {
        Files.createDirectories(source);
        Files.writeString(source.resolve("Enchantments.yml"), text);
    }

    private void config(YamlConfiguration yaml) throws IOException {
        Files.createDirectories(source);
        Files.writeString(source.resolve("config.yml"), yaml.saveToString());
    }

    private void types(String... helmet) throws IOException {
        Files.createDirectories(source);
        Files.writeString(source.resolve("Enchantment-Types.yml"), CeGroupImportTest.types(CeDefaults.load(),
            lists -> lists.get("Helmet").addAll(List.of(helmet))).saveToString());
    }

    /** Every file under the plugins folder with its bytes as text. */
    private TreeMap<String, String> tree() throws IOException {
        TreeMap<String, String> tree = new TreeMap<>();
        try (Stream<Path> files = Files.walk(plugins)) {
            for (Path file : files.filter(Files::isRegularFile).toList()) {
                tree.put(plugins.relativize(file).toString().replace('\\', '/'),
                    new String(Files.readAllBytes(file), StandardCharsets.ISO_8859_1));
            }
        }
        return tree;
    }

    private List<String> copies() throws IOException {
        return tree().keySet().stream().filter(name -> name.startsWith("Glintwork/backups/import/")).toList();
    }

    @Test
    void theImportIsPresentOnlyWhileTheFolderOfCrazyEnchantmentsExists() throws IOException {
        assertThat(importer.id()).isEqualTo("crazyenchantments");
        assertThat(importer.present()).isFalse();
        write(SOURCE);
        assertThat(importer.present()).isTrue();
    }

    @Test
    void aDryRunLeavesEveryFileAsItWas() throws IOException {
        write(SOURCE.replace("'&7Viper'", "'&7Venom'"));
        types("CARVED_PUMPKIN");
        TreeMap<String, String> before = tree();

        ImportReport report = importer.work(true);

        assertThat(report.imported()).containsExactly("viper: max-level 3 to 7", "viper: name Viper to Venom",
            "groups.yml: helmet materials + carved_pumpkin",
            "groups.yml: armor exclude + carved_pumpkin, which Armor does not list");
        assertThat(report.read()).isEqualTo(11);
        assertThat(tree()).isEqualTo(before);
    }

    @Test
    void aRealRunChangesTheDefinitionKeepsACopyAndLeavesTheSourceAlone() throws IOException {
        write(SOURCE);
        TreeMap<String, String> before = tree();

        ImportReport report = importer.work(false);
        ImportReport again = importer.work(false);

        assertThat(report.imported()).containsExactly("viper: max-level 3 to 7");
        assertThat(report.warnings()).hasSize(2).first().asString().endsWith(NO_CONFIG);
        assertThat(report.warnings()).last().asString().endsWith(NO_TYPES);
        assertThat(again.imported()).isEmpty();
        TreeMap<String, String> after = tree();
        assertThat(after.get("CrazyEnchantments/Enchantments.yml")).isEqualTo(SOURCE);
        assertThat(after.get("Glintwork/enchantments/viper.yml"))
            .isEqualTo(before.get("Glintwork/enchantments/viper.yml").replace("max-level: 3", "max-level: 7"));
        assertThat(copies()).singleElement().satisfies(copy -> {
            assertThat(copy).contains("viper.yml").endsWith(".bak");
            assertThat(after.get(copy)).isEqualTo(before.get("Glintwork/enchantments/viper.yml"));
        });
        assertThat(after).hasSize(before.size() + 1);
        assertThat(after.get("Glintwork/lang/en.yml")).isEqualTo(before.get("Glintwork/lang/en.yml"));
        assertThat(after.get("Glintwork/groups.yml")).isEqualTo(before.get("Glintwork/groups.yml"));
    }

    @Test
    void aRealRunKeepsOneCopyOfEachFileItChanges() throws IOException {
        write(SOURCE.replace("'&7Viper'", "'&7Venom'"));
        types("CARVED_PUMPKIN");
        TreeMap<String, String> before = tree();

        ImportReport report = importer.work(false);

        assertThat(report.imported()).hasSize(4);
        assertThat(report.skipped()).isEmpty();
        TreeMap<String, String> after = tree();
        assertThat(copies()).hasSize(3);
        for (String file : List.of("enchantments/viper.yml", "lang/en.yml", "groups.yml")) {
            String name = file.substring(file.lastIndexOf('/') + 1);
            assertThat(copies()).filteredOn(copy -> copy.contains(name)).singleElement()
                .satisfies(copy -> assertThat(after.get(copy)).isEqualTo(before.get("Glintwork/" + file)));
            assertThat(after.get("Glintwork/" + file)).isNotEqualTo(before.get("Glintwork/" + file));
        }
        assertThat(after.get("Glintwork/lang/en.yml")).contains("  viper:\n    name: \"Venom\"");
        assertThat(after.get("Glintwork/groups.yml")).contains("turtle_helmet, carved_pumpkin]");
        assertThat(after).hasSize(before.size() + 3);

        ImportReport again = importer.work(false);
        assertThat(again.imported()).isEmpty();
        assertThat(again.skipped()).isEmpty();
        assertThat(tree()).isEqualTo(after);
    }

    @Test
    void aMissingABrokenAndAnEmptySourceFileAreWarnings() throws IOException {
        Files.createDirectories(source);
        assertThat(importer.work(false).warnings()).hasSize(3).first().asString().endsWith(NO_CONFIG);
        assertThat(importer.work(false).warnings()).element(1).asString().endsWith(NO_ENCHANTMENTS);
        assertThat(importer.work(false).warnings()).last().asString().endsWith(NO_TYPES);
        write("Enchantments: [");
        assertThat(importer.work(false).warnings()).hasSize(3).element(1).asString()
            .startsWith("Enchantments.yml of CrazyEnchantments has errors, so no enchantment is imported: ");
        write("Other: 1\n");
        assertThat(importer.work(false).warnings()).hasSize(3)
            .contains("Enchantments.yml of CrazyEnchantments has no Enchantments section.");
    }

    @Test
    void aMissingABrokenAndAnEmptyTypesFileAreWarnings() throws IOException {
        write(SOURCE);
        Files.writeString(source.resolve("Enchantment-Types.yml"), "Types: [");
        ImportReport broken = importer.work(true);
        assertThat(broken.warnings()).hasSize(2).last().asString()
            .startsWith("Enchantment-Types.yml of CrazyEnchantments has errors, so no item type is imported: ");
        assertThat(broken.imported()).containsExactly("viper: max-level 3 to 7");
        Files.writeString(source.resolve("Enchantment-Types.yml"), "Other: 1\n");
        assertThat(importer.work(true).warnings()).hasSize(2)
            .endsWith("Enchantment-Types.yml of CrazyEnchantments has no Types section.");
    }

    @Test
    void theTypesAreImportedWithoutTheEnchantmentsFile() throws IOException {
        types("CARVED_PUMPKIN");

        ImportReport report = importer.work(false);

        assertThat(report.warnings()).hasSize(2).last().asString().endsWith(NO_ENCHANTMENTS);
        assertThat(report.imported()).hasSize(2);
        assertThat(Files.readString(data.resolve("groups.yml"))).contains("turtle_helmet, carved_pumpkin]");
    }

    @Test
    void aMissingGroupsFileKeepsOnlyTheTypesFromBeingImported() throws IOException {
        write(SOURCE);
        types("CARVED_PUMPKIN");
        Files.delete(data.resolve("groups.yml"));

        ImportReport report = importer.work(false);

        assertThat(report.skipped()).containsExactly("groups.yml does not exist, so no item type is imported.");
        assertThat(report.imported()).containsExactly("viper: max-level 3 to 7");
    }

    @Test
    void theLanguageFileIsTheOneOfTheDefaultLocale() throws IOException {
        write(SOURCE.replace("'&7Viper'", "'&7Venom'"));
        Files.writeString(data.resolve("lang/pt-BR.yml"), "enchant:\n  viper:\n    name: Vibora\n");
        Files.writeString(data.resolve("lang/notes.txt"), "keep");
        locale = "pt_br";

        ImportReport report = importer.work(false);

        assertThat(report.imported()).contains("viper: name Vibora to Venom");
        assertThat(report.warnings()).contains("Names and descriptions are written to lang/pt-BR.yml. The other files"
            + " in lang keep their own texts for these enchantments.");
        assertThat(Files.readString(data.resolve("lang/pt-BR.yml"))).isEqualTo(
            "enchant:\n  viper:\n    name: \"Venom\"\n");
        assertThat(Files.readString(data.resolve("lang/en.yml"))).isEqualTo(CeTextImportTest.shipped());
    }

    @Test
    void twoLanguageFilesForTheDefaultLocaleAndNoneAreSkipped() throws IOException {
        write(SOURCE.replace("'&7Viper'", "'&7Venom'"));
        Files.writeString(data.resolve("lang/pt-BR.yml"), "enchant:\n  viper:\n    name: Vibora\n");
        Files.writeString(data.resolve("lang/pt_br.yml"), "enchant:\n  viper:\n    name: Vibora\n");
        locale = "pt-BR";
        TreeMap<String, String> before = tree();

        assertThat(importer.work(true).skipped()).containsExactly("lang has two files for the language pt_br, so no"
            + " name or description is imported. Remove one, then import again.");
        locale = "fr";
        assertThat(importer.work(true).skipped()).containsExactly("lang/fr.yml does not exist, so no name or"
            + " description is imported. Create it, or set locale.default to a language that has a file in lang,"
            + " then import again.");
        locale = "";
        assertThat(importer.work(true).imported()).contains("viper: name Viper to Venom");
        assertThat(tree()).isEqualTo(before);
    }

    @Test
    void aLanguageFileThatIsNotUtf8IsSkipped() throws IOException {
        write(SOURCE.replace("'&7Viper'", "'&7Venom'"));
        Files.write(data.resolve("lang/en.yml"), "enchant:\n  viper:\n    name: Vip\u00e8re\n"
            .getBytes(StandardCharsets.ISO_8859_1));

        assertThat(importer.work(false).skipped()).containsExactly("lang/en.yml has errors or is not UTF-8, so no name"
            + " or description is imported. Fix it, then import again.");
    }

    @Test
    void aSourceFileThatIsNotUtf8IsReadWithAWarning() throws IOException {
        Files.createDirectories(source);
        Files.write(source.resolve("Enchantments.yml"),
            SOURCE.replace("'&7Viper'", "'&7Vip\u00e8re'").getBytes(StandardCharsets.ISO_8859_1));

        ImportReport report = importer.work(true);

        assertThat(report.imported()).containsExactly("viper: max-level 3 to 7");
        assertThat(report.warnings()).contains("Enchantments.yml of CrazyEnchantments is not UTF-8 text. It is read as"
            + " Latin-1, so check the letters outside English.");
        assertThat(report.skipped()).containsExactly("Viper: the name holds letters outside English and"
            + " Enchantments.yml is not UTF-8. Save it as UTF-8, then import again.");
    }

    @Test
    void theSettingsAndCategoriesAreImportedFirstAndWithoutTheOtherFiles() throws IOException {
        YamlConfiguration yaml = CeConfigFixture.source();
        yaml.set("Categories.Common.Cost", 35);
        yaml.set("Settings.EnchantmentOptions.Limit.Default-Limit", 5);
        config(yaml);
        write(SOURCE);
        TreeMap<String, String> before = tree();

        ImportReport preview = importer.work(true);
        assertThat(tree()).isEqualTo(before);
        ImportReport report = importer.work(false);

        assertThat(report.imported()).containsExactly("categories.yml: common cost 20 xp_levels to 35 xp_levels",
            "config.yml: enchanting.limit 10 to 5",
            "config.yml: enchanting.base-limit 8 to 5, so that enchanting.limit 5 holds", "viper: max-level 3 to 7");
        assertThat(preview).isEqualTo(report);
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).noneMatch(line -> line.endsWith(NO_CONFIG)).last().asString().endsWith(NO_TYPES);
        TreeMap<String, String> after = tree();
        assertThat(copies()).hasSize(3);
        for (String file : List.of("categories.yml", "config.yml", "enchantments/viper.yml")) {
            String name = file.substring(file.lastIndexOf('/') + 1);
            assertThat(copies()).filteredOn(copy -> copy.contains(name)).singleElement()
                .satisfies(copy -> assertThat(after.get(copy)).isEqualTo(before.get("Glintwork/" + file)));
        }
        assertThat(after.get("Glintwork/categories.yml")).isEqualTo(
            before.get("Glintwork/categories.yml").replace("    cost: 20\n", "    cost: 35\n"));
        assertThat(after.get("CrazyEnchantments/config.yml")).isEqualTo(before.get("CrazyEnchantments/config.yml"));
        assertThat(importer.work(false).imported()).isEmpty();
        assertThat(tree()).isEqualTo(after);
    }

    @Test
    void aBrokenSettingsFileIsAWarningAndTheOtherFilesAreImported() throws IOException {
        write(SOURCE);
        Files.writeString(source.resolve("config.yml"), "Settings: [");

        ImportReport report = importer.work(false);

        assertThat(report.warnings()).first().asString()
            .startsWith("config.yml of CrazyEnchantments has errors, so no setting or category is imported: ");
        assertThat(report.imported()).containsExactly("viper: max-level 3 to 7");
        assertThat(report.skipped()).isEmpty();
    }

    @Test
    void aSettingsFileThatIsNotUtf8IsReadWithAWarning() throws IOException {
        YamlConfiguration yaml = CeConfigFixture.source();
        yaml.set("Categories.Common.Cost", 35);
        yaml.set("Settings.Scrambler.Player", "Ren\u00e9");
        Files.createDirectories(source);
        Files.write(source.resolve("config.yml"), yaml.saveToString().getBytes(StandardCharsets.ISO_8859_1));

        ImportReport report = importer.work(false);

        assertThat(report.warnings()).first().isEqualTo("config.yml of CrazyEnchantments is not UTF-8 text. It is read"
            + " as Latin-1, so check the letters outside English.");
        assertThat(report.imported()).containsExactly("categories.yml: common cost 20 xp_levels to 35 xp_levels");
        assertThat(report.skipped()).containsExactly("config.yml of CrazyEnchantments: Settings.Scrambler.Player"
            + " Ren\u00e9 is not imported. Glintwork has no skull owner setting.");
    }

    @Test
    void aMissingFileOfGlintworkKeepsOnlyItsValuesFromBeingImported() throws IOException {
        YamlConfiguration yaml = CeConfigFixture.source();
        yaml.set("Categories.Common.Cost", 35);
        yaml.set("Settings.EnchantmentOptions.Limit.Default-Limit", 5);
        config(yaml);
        Files.delete(data.resolve("categories.yml"));
        Files.write(data.resolve("config.yml"), "locale:\n  default: fran\u00e7ais\n"
            .getBytes(StandardCharsets.ISO_8859_1));

        ImportReport report = importer.work(false);

        assertThat(report.skipped()).containsExactly("categories.yml does not exist, so no category is imported.",
            "config.yml has errors or is not UTF-8, so no setting is imported. Fix it, then import again.");
        assertThat(report.imported()).isEmpty();
        assertThat(copies()).isEmpty();
    }
}
