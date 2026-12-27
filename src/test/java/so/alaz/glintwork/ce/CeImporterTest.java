package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import so.alaz.glintwork.definition.MaterialSource;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.enchanter.MemoryKitCooldowns;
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
    private static final String MESSAGES = "Messages.yml of CrazyEnchantments is not imported. Glintwork words its"
        + " messages in the files of its lang folder.";
    private static final String NO_CONFIG = "config.yml does not exist, so no setting or category is imported.";
    private static final String KNIGHT = "Kit Knight is imported as kits/knight.yml: 2 items, 0 preview items, 1"
        + " command, cooldown 1d.";
    private static final String BANDIT = "Kit Bandit is imported as kits/bandit.yml: 1 item, 0 preview items, 0"
        + " commands, cooldown 12h.";
    private static final String HULK = "Kit Bandit, Items line 1: \"Hulk:2\" names hulk, which the Enchantments.yml"
        + " of CrazyEnchantments does not hold. The option is left out.";

    @TempDir
    Path plugins;
    private Path source;
    private Path data;
    private String locale = "en";
    private CeImporter importer;
    private Action beforeBlocks = () -> { };
    private boolean standby;
    private final MemoryKitCooldowns cooldowns = new MemoryKitCooldowns(CeFilesFixture.CLOCK);

    /** A step of a test that works on files. */
    private interface Action {
        void run() throws IOException;
    }

    /** The types of {@link TestBlocks}, which runs {@link #beforeBlocks} before it gives the block types. */
    private final class Blocks implements MaterialSource {

        private final TestBlocks types = new TestBlocks();

        @Override
        public Set<String> items() {
            return types.items();
        }

        @Override
        public Optional<Set<String>> tag(String name) {
            return types.tag(name);
        }

        @Override
        public Set<String> blocks() {
            try {
                beforeBlocks.run();
            } catch (IOException failure) {
                throw new UncheckedIOException(failure);
            }
            return types.blocks();
        }

        @Override
        public Optional<Set<String>> blockTag(String name) {
            return types.blockTag(name);
        }

        @Override
        public Set<String> entities() {
            return types.entities();
        }

        @Override
        public Optional<Set<String>> entityTag(String name) {
            return types.entityTag(name);
        }
    }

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
        Files.writeString(data.resolve("tinkerer.yml"), CeConfigFixture.shipped("/tinkerer.yml"));
        Files.createDirectories(data.resolve("menus"));
        Files.writeString(data.resolve("menus/shop.yml"), CeConfigFixture.shipped("/menus/shop.yml"));
        Files.writeString(data.resolve("enchantments/blast.yml"), CeConfigFixture.shipped("/enchantments/blast.yml"));
        CeAliases aliases = CeAliases.load();
        CeDefaults defaults = CeDefaults.load();
        importer = new CeImporter(source, data, new CeEnchantmentImport(aliases, defaults, () -> Set.of("sword"),
            () -> Set.of("common", "rare", "legendary")), new CeTextImport(aliases, defaults),
            new CeGroupImport(defaults, new TestMaterials()),
            new CeConfigImport(CeConfigFixture.DEFAULTS, CeConfigFixture.MATERIAL),
            CeFilesFixture.files(new Blocks(), cooldowns, CeFilesFixture.CLOCK), () -> locale, () -> standby,
            mock(Scheduler.class));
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
    void theEnchantmentOptionsGoToTheDefinitionFilesUnderTheSettingsFile() throws Exception {
        for (String id : List.of("rage", "wings")) {
            Files.writeString(data.resolve("enchantments/" + id + ".yml"),
                CeConfigFixture.shipped("/enchantments/" + id + ".yml"));
        }
        YamlConfiguration yaml = CeConfigFixture.source();
        yaml.set("Settings.EnchantmentOptions.Wings.Worlds.Whitelisted", List.of("hub"));
        yaml.set("Settings.EnchantmentOptions.Wings.Enemy-Toggle", false);
        yaml.set("Settings.EnchantmentOptions.Rage-Boss-Bar", true);
        config(yaml);
        write("Enchantments:\n  Rage:\n    MaxPower: 4\n");
        TreeMap<String, String> before = tree();

        CeReport preview = importer.sections(true);
        assertThat(tree()).isEqualTo(before);
        CeReport report = importer.sections(false);

        assertThat(report).isEqualTo(preview);
        assertThat(section(report, "config.yml").lines().imported()).containsExactly(
            "enchantments/rage.yml: display action_bar to boss_bar", "enchantments/wings.yml: enemy-radius 25 to 0",
            "enchantments/wings.yml: worlds [world] to [hub]");
        assertThat(section(report, "config.yml").lines().skipped()).isEmpty();
        assertThat(section(report, "Enchantments.yml").lines().imported()).containsExactly("rage: max-level 3 to 4");
        TreeMap<String, String> after = tree();
        String rage = before.get("Glintwork/enchantments/rage.yml");
        assertThat(after.get("Glintwork/enchantments/rage.yml")).isEqualTo(rage
            .replace("display: action_bar", "display: boss_bar").replace("max-level: 3", "max-level: 4"));
        assertThat(copies()).filteredOn(copy -> copy.contains("rage.yml"))
            .anySatisfy(copy -> assertThat(after.get(copy)).isEqualTo(rage));
        assertThat(copies()).filteredOn(copy -> copy.contains("wings.yml")).singleElement()
            .satisfies(copy -> assertThat(after.get(copy)).isEqualTo(before.get("Glintwork/enchantments/wings.yml")));
        assertThat(after.get("CrazyEnchantments/config.yml")).isEqualTo(before.get("CrazyEnchantments/config.yml"));
        assertThat(importer.work(false).imported()).isEmpty();
        assertThat(tree()).isEqualTo(after);
    }

    @Test
    void theRageOptionsAreCountedAtTheMaxLevelTheEnchantmentsFileSetsAndASecondImportChangesNothing()
        throws Exception {
        Files.writeString(data.resolve("enchantments/rage.yml"), CeConfigFixture.shipped("/enchantments/rage.yml"));
        YamlConfiguration yaml = CeConfigFixture.source();
        yaml.set("Settings.EnchantmentOptions.MaxRageLevel", 2);
        yaml.set("Settings.EnchantmentOptions.Rage-Increase", 0.25);
        config(yaml);
        write("Enchantments:\n  Rage:\n    MaxPower: 2\n");

        CeReport report = importer.sections(false);

        assertThat(section(report, "config.yml").lines().imported()).containsExactly(
            "enchantments/rage.yml: step {base: 0.1, per-level: 0.05} to {base: 0.25, per-level: 0.25}",
            "enchantments/rage.yml: hits 5 to {base: 5, per-level: -2}");
        assertThat(section(report, "config.yml").lines().skipped()).isEmpty();
        assertThat(section(report, "Enchantments.yml").lines().imported()).containsExactly("rage: max-level 3 to 2");
        TreeMap<String, String> after = tree();
        assertThat(importer.work(false).imported()).isEmpty();
        assertThat(tree()).isEqualTo(after);

        write("Enchantments:\n  Rage:\n    MaxPower: 5\n");
        yaml.set("Settings.EnchantmentOptions.MaxRageLevel", 4);
        config(yaml);
        Files.writeString(data.resolve("enchantments/rage.yml"), CeConfigFixture.shipped("/enchantments/rage.yml"));
        report = importer.sections(false);
        assertThat(section(report, "config.yml").lines().imported()).isEmpty();
        assertThat(section(report, "config.yml").lines().skipped()).containsExactly("config.yml of"
            + " CrazyEnchantments: Settings.EnchantmentOptions.Rage-Increase 0.25 is not imported. CrazyEnchantments"
            + " added 0.25 times the level to the multiplier for each hit, which is 1.25 at level 5, and Glintwork"
            + " adds at most 1. Set step in enchantments/rage.yml by hand.");
        TreeMap<String, String> raised = tree();
        assertThat(section(importer.sections(false), "config.yml").lines())
            .isEqualTo(section(report, "config.yml").lines());
        assertThat(tree()).isEqualTo(raised);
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
        yaml.set("Settings.InvName", "Caf\u00e9");
        yaml.set("Settings.Scrambler.Name", "Mixer");
        Files.createDirectories(source);
        Files.write(source.resolve("config.yml"), yaml.saveToString().getBytes(StandardCharsets.ISO_8859_1));

        ImportReport report = importer.work(false);

        assertThat(report.warnings()).first().isEqualTo("config.yml of CrazyEnchantments is not UTF-8 text. It is read"
            + " as Latin-1, so check the letters outside English.");
        assertThat(report.imported()).containsExactly("categories.yml: common cost 20 xp_levels to 35 xp_levels",
            "lang/en.yml: scrambler.name <!italic><yellow>Scrambler to <!italic><yellow>Mixer");
        assertThat(report.skipped()).containsExactly("config.yml of CrazyEnchantments: Settings.InvName holds letters"
            + " outside English and config.yml is not UTF-8, so it is not imported. Save config.yml as UTF-8, then"
            + " import again.", "config.yml of CrazyEnchantments: Settings.Scrambler.Player"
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

    private void tinker(Consumer<YamlConfiguration> edit) throws IOException {
        YamlConfiguration yaml = CeConfigFixture.source(CeKeys.TINKER);
        edit.accept(yaml);
        Files.createDirectories(source);
        Files.writeString(source.resolve("Tinker.yml"), yaml.saveToString());
    }

    private void blocks(String... names) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("Block-List", List.of(names));
        Files.createDirectories(source);
        Files.writeString(source.resolve("BlockList.yml"), yaml.saveToString());
    }

    private void heads(Consumer<YamlConfiguration> edit) throws IOException {
        YamlConfiguration yaml = CeConfigFixture.source(CeKeys.HEADS);
        edit.accept(yaml);
        Files.createDirectories(source);
        Files.writeString(source.resolve("HeadMap.yml"), yaml.saveToString());
    }

    /** Writes every file of CrazyEnchantments the import reads, each with an edit. */
    private void everything() throws IOException {
        YamlConfiguration yaml = CeConfigFixture.source();
        yaml.set("Categories.Common.Cost", 35);
        yaml.set("Settings.InvName", "&4My Shop");
        config(yaml);
        write(SOURCE);
        types("CARVED_PUMPKIN");
        blocks("STONE", "GOLD_BLOCK", "DIAMOND_SWORD");
        tinker(file -> {
            file.set("Settings.GUIName", "&cSell here");
            file.set("Settings.Currency", "Vault");
            file.set("Tinker.Vanilla-Enchantments.DAMAGE_ALL", "50, 2");
            file.set("Tinker.Crazy-Enchantments.Viper.Book", "9, 9");
        });
        heads(file -> file.set("HeadOdds.ZOMBIE_HEAD", 0.5));
        Files.writeString(source.resolve("Messages.yml"), "Messages:\n  Prefix: 'x'\n");
    }

    @Test
    void groupsFileIsWrittenOnceAndCopiedOnceWhenTypesAndBlocksChangeIt() throws IOException {
        types("CARVED_PUMPKIN");
        blocks("STONE", "GOLD_BLOCK");
        TreeMap<String, String> before = tree();

        ImportReport report = importer.work(false);

        assertThat(report.imported()).containsExactly("groups.yml: helmet materials + carved_pumpkin",
            "groups.yml: armor exclude + carved_pumpkin, which Armor does not list",
            "groups.yml: block-groups.blast_blocks is now the 2 blocks of Block-List");
        assertThat(report.skipped()).isEmpty();
        assertThat(report.read()).isEqualTo(11);
        TreeMap<String, String> after = tree();
        assertThat(copies()).singleElement().satisfies(copy -> {
            assertThat(copy).contains("groups.yml");
            assertThat(after.get(copy)).isEqualTo(before.get("Glintwork/groups.yml"));
        });
        assertThat(after.get("Glintwork/groups.yml")).contains("turtle_helmet, carved_pumpkin]")
            .contains("  blast_blocks:\n    materials: [stone, gold_block]\n  # The crops");
        assertThat(after.get("Glintwork/enchantments/blast.yml")).isEqualTo(
            before.get("Glintwork/enchantments/blast.yml"));
        assertThat(after).hasSize(before.size() + 1);
    }

    /** Edits the types and the block list so that a group that includes a changed group follows each change. */
    private void followed() throws IOException {
        Files.writeString(data.resolve("groups.yml"), GroupsEditTest.beforeEntityGroups(GroupsEditTest.shipped()
            .replace("  bow:\n", "  ranged:\n    include: [bow, crossbow]\n  bow:\n"),
            "  quarry:\n    include: [blast_blocks]\n    materials: [dirt]\n"));
        Files.createDirectories(source);
        Files.writeString(source.resolve("Enchantment-Types.yml"), CeGroupImportTest.types(CeDefaults.load(),
            lists -> lists.get("Bow").add("ARROW")).saveToString());
        blocks("STONE", "GOLD_BLOCK");
    }

    @Test
    void theGroupsThatFollowAChangeAreNamedWhenTheGroupsFileIsWritten() throws IOException {
        followed();

        ImportReport report = importer.work(false);

        assertThat(report.imported()).contains("groups.yml: bow materials + arrow",
            "groups.yml: block-groups.blast_blocks is now the 2 blocks of Block-List");
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).filteredOn(warning -> warning.startsWith("These ")).containsExactly(
            "These groups include a changed group and follow the change: ranged.",
            "These block groups include blast_blocks and follow the change: quarry.");
    }

    @Test
    void aGroupsFileThatChangedMeanwhileIsNotWrittenAndNoChangeIsReported() throws IOException {
        followed();
        String edited = Files.readString(data.resolve("groups.yml")) + "# edited\n";
        beforeBlocks = () -> Files.writeString(data.resolve("groups.yml"), edited);

        ImportReport report = importer.work(false);

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(
            "groups.yml changed while the import ran, so nothing was written to it. Import again.");
        assertThat(report.warnings()).allSatisfy(warning -> assertThat(warning).endsWith(" is imported."))
            .hasSize(2);
        assertThat(Files.readString(data.resolve("groups.yml"))).isEqualTo(edited);
        assertThat(copies()).isEmpty();
    }

    @Test
    void aGroupsFileThatCannotBeWrittenIsSkippedAndNoChangeIsReported() throws IOException {
        followed();
        String before = Files.readString(data.resolve("groups.yml"));
        Files.writeString(data.resolve("backups"), "");

        ImportReport report = importer.work(false);

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).singleElement().asString()
            .startsWith("groups.yml could not be read or written: ");
        assertThat(report.warnings()).allSatisfy(warning -> assertThat(warning).endsWith(" is imported."))
            .hasSize(2);
        assertThat(Files.readString(data.resolve("groups.yml"))).isEqualTo(before);
    }

    @Test
    void aDryRunWithEveryFileEditedLeavesEveryFileAsItWas() throws IOException {
        everything();
        TreeMap<String, String> before = tree();

        ImportReport report = importer.work(true);

        assertThat(report.imported()).containsExactly("categories.yml: common cost 20 xp_levels to 35 xp_levels",
            "lang/en.yml: gui.shop.title Enchantment shop to My Shop",
            "viper: max-level 3 to 7", "groups.yml: helmet materials + carved_pumpkin",
            "groups.yml: armor exclude + carved_pumpkin, which Armor does not list",
            "groups.yml: block-groups.blast_blocks is now the 2 blocks of Block-List",
            "tinkerer.yml: items.reward xp-bottle to currency",
            "tinkerer.yml: items.enchantments.minecraft:sharpness none to {base: 50, per-level: 2}",
            "lang/en.yml: gui.tinkerer.title Tinkerer to Sell here");
        assertThat(tree()).isEqualTo(before);
    }

    @Test
    void thePreviewOfEveryFileEqualsTheApply() throws IOException {
        everything();

        ImportReport preview = importer.work(true);
        ImportReport apply = importer.work(false);

        assertThat(preview).isEqualTo(apply);
        assertThat(apply.imported()).hasSize(9);
        assertThat(apply.skipped()).hasSize(3).first().asString()
            .startsWith("BlockList.yml of CrazyEnchantments: DIAMOND_SWORD is an item and no block");
        assertThat(apply.skipped()).element(1).asString().contains("the Book amounts of Viper");
        assertThat(apply.skipped()).last().asString().startsWith("HeadMap.yml of CrazyEnchantments is not imported.");
        assertThat(apply.warnings()).contains(CeTinkerImport.MONEY).last().isEqualTo(MESSAGES);
        assertThat(apply.warnings()).filteredOn(line -> line.startsWith("The colours of the texts of ")).hasSize(2);
        assertThat(copies()).hasSize(5);
    }

    @Test
    void aSecondApplyChangesNoFileAndImportsNothing() throws IOException {
        everything();
        ImportReport first = importer.work(false);
        TreeMap<String, String> after = tree();

        ImportReport again = importer.work(false);

        assertThat(again.imported()).isEmpty();
        assertThat(again.skipped()).isEqualTo(first.skipped());
        assertThat(again.read()).isEqualTo(first.read());
        assertThat(tree()).isEqualTo(after);
    }

    @Test
    void theOptionalFilesMayBeMissingWithoutALine() throws IOException {
        write(SOURCE);

        ImportReport missing = importer.work(true);
        tinker(file -> { });
        blocks(CeConfigFixture.DEFAULTS.of(CeKeys.BLOCKS, "Block-List").orElseThrow().split(","));
        heads(file -> { });
        ImportReport unedited = importer.work(true);

        assertThat(missing.warnings()).hasSize(2).first().asString().endsWith(NO_CONFIG);
        assertThat(missing.warnings()).last().asString().endsWith(NO_TYPES);
        assertThat(missing.skipped()).isEmpty();
        assertThat(unedited.warnings()).isEqualTo(missing.warnings());
        assertThat(unedited.skipped()).isEmpty();
        assertThat(unedited.imported()).isEqualTo(missing.imported());
        assertThat(unedited.read()).isEqualTo(missing.read() + 253 + 1 + 6);
    }

    @Test
    void aBrokenTinkerFileIsAWarningAndTheOtherFilesAreImported() throws IOException {
        blocks("STONE", "GOLD_BLOCK");
        Files.writeString(source.resolve("Tinker.yml"), "Tinker: [");

        ImportReport report = importer.work(false);

        assertThat(report.warnings()).last().asString()
            .startsWith("Tinker.yml of CrazyEnchantments has errors, so no tinkerer amount is imported: ");
        assertThat(report.imported())
            .containsExactly("groups.yml: block-groups.blast_blocks is now the 2 blocks of Block-List");
        assertThat(report.skipped()).isEmpty();
        Files.writeString(source.resolve("BlockList.yml"), "Block-List: [");
        Files.writeString(source.resolve("HeadMap.yml"), "HeadOdds: [");
        assertThat(importer.work(false).warnings())
            .anyMatch(line -> line.startsWith("BlockList.yml of CrazyEnchantments has errors, so no block list is"
                + " imported: "))
            .anyMatch(line -> line.startsWith("HeadMap.yml of CrazyEnchantments has errors, so no head is imported:"
                + " "));
    }

    @Test
    void aTinkerFileThatIsNotUtf8IsReadWithAWarning() throws IOException {
        Files.createDirectories(source);
        Files.write(source.resolve("Tinker.yml"), ("Settings:\n  GUIName: 'Vip\u00e8re'\nTinker:\n"
            + "  Vanilla-Enchantments:\n    DAMAGE_ALL: '50, 2'\n").getBytes(StandardCharsets.ISO_8859_1));

        ImportReport report = importer.work(false);

        assertThat(report.warnings()).contains("Tinker.yml of CrazyEnchantments is not UTF-8 text. It is read as"
            + " Latin-1, so check the letters outside English.");
        assertThat(report.imported())
            .containsExactly("tinkerer.yml: items.enchantments.minecraft:sharpness none to {base: 50, per-level: 2}");
        assertThat(report.skipped()).containsExactly("Tinker.yml of CrazyEnchantments: Settings.GUIName holds letters"
            + " outside English and Tinker.yml is not UTF-8, so it is not imported. Save Tinker.yml as UTF-8, then"
            + " import again.");
    }

    /** Edits one text of each of the three files whose texts go to the language file. */
    private void texts() throws IOException {
        YamlConfiguration yaml = CeConfigFixture.source();
        yaml.set("Settings.InvName", "&4My Shop");
        yaml.set("Categories.Common.Name", "&aBasic");
        config(yaml);
        write(SOURCE.replace("'&7Viper'", "'&7Venom'"));
        tinker(file -> file.set("Settings.BottleOptions.Name", "&aXP Flask"));
    }

    @Test
    void theLanguageFileIsWrittenOnceAndCopiedOnceWhenConfigNamesAndTinkerChangeIt() throws IOException {
        texts();
        TreeMap<String, String> before = tree();

        ImportReport preview = importer.work(true);
        assertThat(tree()).isEqualTo(before);
        ImportReport report = importer.work(false);

        assertThat(preview).isEqualTo(report);
        assertThat(report.imported()).containsExactly("lang/en.yml: category.common.name Common to Basic",
            "lang/en.yml: gui.shop.title Enchantment shop to My Shop", "viper: max-level 3 to 7",
            "viper: name Viper to Venom",
            "lang/en.yml: xp-bottle.name <!italic><green>Bottle of experience to <!italic><green>XP Flask");
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).contains("The colours of the texts of config.yml are not imported. Each text"
            + " keeps the style its line has in lang/en.yml.", "The colours of the texts of Tinker.yml are not"
            + " imported. Each text keeps the style its line has in lang/en.yml.")
            .filteredOn(line -> line.startsWith("Items made before the import")).hasSize(1);
        TreeMap<String, String> after = tree();
        assertThat(copies()).filteredOn(copy -> copy.contains("en.yml")).singleElement()
            .satisfies(copy -> assertThat(after.get(copy)).isEqualTo(before.get("Glintwork/lang/en.yml")));
        assertThat(copies()).hasSize(2);
        assertThat(Files.readString(data.resolve("lang/en.yml"))).isEqualTo(CeTextImportTest.shipped()
            .replace("    name: \"Common\"", "    name: \"Basic\"")
            .replace("    title: \"Enchantment shop\"", "    title: \"My Shop\"")
            .replace("    name: \"Viper\"", "    name: \"Venom\"")
            .replace("\"<!italic><green>Bottle of experience\"", "\"<!italic><green>XP Flask\""));
        ImportReport again = importer.work(false);
        assertThat(again.imported()).isEmpty();
        assertThat(again.skipped()).isEmpty();
        assertThat(tree()).isEqualTo(after);
    }

    @Test
    void aLanguageFileThatChangedMeanwhileIsNotWrittenAndNoTextIsReported() throws IOException {
        texts();
        blocks("STONE", "GOLD_BLOCK");
        String edited = Files.readString(data.resolve("lang/en.yml")) + "# edited\n";
        beforeBlocks = () -> Files.writeString(data.resolve("lang/en.yml"), edited);

        ImportReport report = importer.work(false);

        assertThat(report.imported()).containsExactly("viper: max-level 3 to 7",
            "groups.yml: block-groups.blast_blocks is now the 2 blocks of Block-List");
        assertThat(report.skipped()).containsExactly(
            "lang/en.yml changed while the import ran, so no text of config.yml was written. Import again.",
            "lang/en.yml changed while the import ran, so no name or description was written. Import again.",
            "lang/en.yml changed while the import ran, so no text of Tinker.yml was written. Import again.");
        assertThat(report.warnings()).noneMatch(line -> line.contains("lang/en.yml") || line.startsWith("Items made")
            || line.equals(CeTextImport.REMEMBERED));
        assertThat(Files.readString(data.resolve("lang/en.yml"))).isEqualTo(edited);
        assertThat(copies()).noneMatch(copy -> copy.contains("en.yml"));
    }

    @Test
    void aLanguageFileThatChangedMeanwhileGetsItsLineUnderEachFileWhoseTextsWereNotWritten() throws IOException {
        YamlConfiguration yaml = CeConfigFixture.source();
        yaml.set("Settings.InvName", "&4My Shop");
        config(yaml);
        write(SOURCE.replace("'&7Viper'", "'&7Venom'"));
        blocks("STONE", "GOLD_BLOCK");
        String edited = Files.readString(data.resolve("lang/en.yml")) + "# edited\n";
        beforeBlocks = () -> Files.writeString(data.resolve("lang/en.yml"), edited);

        CeReport report = importer.sections(false);

        assertThat(section(report, "config.yml").lines().skipped()).containsExactly(
            "lang/en.yml changed while the import ran, so no text of config.yml was written. Import again.");
        assertThat(section(report, "config.yml").lines().imported()).isEmpty();
        assertThat(section(report, "Enchantments.yml").lines().skipped()).containsExactly(
            "lang/en.yml changed while the import ran, so no name or description was written. Import again.");
        assertThat(section(report, "Enchantments.yml").lines().imported()).containsExactly("viper: max-level 3 to 7");
        assertThat(section(report, "Tinker.yml").present()).isFalse();
        assertThat(section(report, "Tinker.yml").lines().skipped()).isEmpty();
        assertThat(report.open()).isTrue();
        assertThat(Files.readString(data.resolve("lang/en.yml"))).isEqualTo(edited);
    }

    @Test
    void aLanguageFileThatCannotBeWrittenIsSkippedAndNoTextIsReported() throws IOException {
        texts();
        String before = Files.readString(data.resolve("lang/en.yml"));
        Files.delete(data.resolve("enchantments/viper.yml"));
        Files.writeString(data.resolve("backups"), "");

        ImportReport report = importer.work(false);

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).last().asString().startsWith("lang/en.yml could not be read or written: ");
        assertThat(Files.readString(data.resolve("lang/en.yml"))).isEqualTo(before);
    }

    @Test
    void withoutALanguageFolderEachSourceFileGetsOneLineAndTheOtherEditsAreImported() throws IOException {
        texts();
        Files.delete(data.resolve("lang/en.yml"));
        Files.delete(data.resolve("lang"));
        String none = "lang/en.yml does not exist, so no %s is imported. Create it, or set locale.default to a"
            + " language that has a file in lang, then import again.";

        ImportReport report = importer.work(false);

        assertThat(report.imported()).containsExactly("viper: max-level 3 to 7");
        assertThat(report.skipped()).containsExactly(none.formatted("text of config.yml"),
            none.formatted("name or description"), none.formatted("text of Tinker.yml"));
        assertThat(Files.exists(data.resolve("lang"))).isFalse();
    }

    @Test
    void aMessagesFileGivesItsOneWarning() throws IOException {
        write(SOURCE);
        Files.writeString(source.resolve("Messages.yml"), "Messages: [");

        ImportReport report = importer.work(true);

        assertThat(report.warnings()).hasSize(3).last().isEqualTo(MESSAGES);
        assertThat(report.skipped()).isEmpty();
    }

    @Test
    void theTinkererFileIsCopiedBeforeItChanges() throws IOException {
        tinker(file -> file.set("Tinker.Vanilla-Enchantments.DAMAGE_ALL", "50, 2"));
        TreeMap<String, String> before = tree();

        ImportReport report = importer.work(false);

        assertThat(report.imported())
            .containsExactly("tinkerer.yml: items.enchantments.minecraft:sharpness none to {base: 50, per-level: 2}");
        TreeMap<String, String> after = tree();
        assertThat(copies()).singleElement().satisfies(copy -> {
            assertThat(copy).contains("tinkerer.yml").endsWith(".bak");
            assertThat(after.get(copy)).isEqualTo(before.get("Glintwork/tinkerer.yml"));
        });
        assertThat(after.get("Glintwork/tinkerer.yml")).isEqualTo(before.get("Glintwork/tinkerer.yml")
            + "    minecraft:sharpness: {base: 50, per-level: 2}\n");
        assertThat(after.get("CrazyEnchantments/Tinker.yml")).isEqualTo(before.get("CrazyEnchantments/Tinker.yml"));
    }

    @Test
    void aMissingTinkererFileAndAMissingBlastFileKeepOnlyTheirValuesFromBeingImported() throws IOException {
        tinker(file -> file.set("Tinker.Vanilla-Enchantments.DAMAGE_ALL", "50, 2"));
        blocks("STONE", "GOLD_BLOCK");
        types("CARVED_PUMPKIN");
        Files.delete(data.resolve("tinkerer.yml"));
        Files.delete(data.resolve("enchantments/blast.yml"));

        ImportReport report = importer.work(false);

        assertThat(report.skipped()).containsExactly("enchantments/blast.yml does not break the block group"
            + " blast_blocks alone, so the block list is not imported. Set the blocks of the group it breaks in"
            + " groups.yml by hand.", "tinkerer.yml does not exist, so no tinkerer amount is imported.");
        assertThat(report.imported()).hasSize(2).allMatch(line -> line.startsWith("groups.yml: "));
        assertThat(copies()).singleElement().asString().contains("groups.yml");
    }

    private static CeSection section(CeReport report, String file) {
        return report.sections().stream().filter(section -> section.file().equals(file)).findFirst().orElseThrow();
    }

    /** Two kits, the name of one edited, and three of their cooldowns. */
    private void kits() throws IOException {
        write(SOURCE);
        Files.writeString(source.resolve("GKitz.yml"), """
            GKitz:
              Knight:
                Display:
                  Item: DIAMOND_SWORD
                  Name: '&cSir Knight'
                Cooldown: '1d'
                Items:
                  - 'Item:DIAMOND_SWORD, Name:&cLong Edge, Sharpness:3, Viper:1-2'
                  - 'Item:BREAD, Amount:16'
                Commands:
                  - '/ce book viper 1 1 %player%'
              Bandit:
                Time: '12h'
                Items:
                  - 'Item:IRON_SWORD, Hulk:2'
            """);
        Files.writeString(source.resolve("Data.yml"), "3c0f2a5e-1d2b-4c3d-8e4f-5a6b7c8d9e0f:\n  GKitz:\n"
            + "    Knight: 1798000000000\n    Bandit: 1798000000001\nPlayers:\n"
            + "  7d1e3b6f-2e3c-4d4e-9f5a-6b7c8d9e0f1a:\n    GKitz:\n      Knight: 1798000000002\n");
    }

    @Test
    void theSectionsFollowTheOrderOfTheImportAndTheirLinesAreTheFlatReport() throws IOException {
        everything();

        CeReport report = importer.sections(true);

        assertThat(report.sections()).extracting(CeSection::file).containsExactly("config.yml", "Enchantments.yml",
            "Enchantment-Types.yml", "BlockList.yml", "Tinker.yml", "HeadMap.yml", "GKitz.yml", "Data.yml",
            "Messages.yml");
        assertThat(report.flat()).isEqualTo(importer.work(true));
        assertThat(section(report, "config.yml").lines().imported()).containsExactly(
            "categories.yml: common cost 20 xp_levels to 35 xp_levels",
            "lang/en.yml: gui.shop.title Enchantment shop to My Shop");
        assertThat(section(report, "Enchantments.yml").lines().imported()).containsExactly("viper: max-level 3 to 7");
        assertThat(section(report, "Enchantment-Types.yml").lines().imported()).containsExactly(
            "groups.yml: helmet materials + carved_pumpkin",
            "groups.yml: armor exclude + carved_pumpkin, which Armor does not list");
        assertThat(section(report, "BlockList.yml").lines().imported())
            .containsExactly("groups.yml: block-groups.blast_blocks is now the 2 blocks of Block-List");
        assertThat(section(report, "BlockList.yml").lines().skipped()).singleElement().asString()
            .startsWith("BlockList.yml of CrazyEnchantments: DIAMOND_SWORD is an item and no block");
        assertThat(section(report, "Tinker.yml").lines().imported()).containsExactly(
            "tinkerer.yml: items.reward xp-bottle to currency",
            "tinkerer.yml: items.enchantments.minecraft:sharpness none to {base: 50, per-level: 2}",
            "lang/en.yml: gui.tinkerer.title Tinkerer to Sell here");
        assertThat(section(report, "HeadMap.yml").lines().skipped()).singleElement().asString()
            .startsWith("HeadMap.yml of CrazyEnchantments is not imported.");
        assertThat(section(report, "Messages.yml").lines().warnings()).containsExactly(MESSAGES);
        assertThat(section(report, "GKitz.yml").lines()).isEqualTo(ImportReport.builder().build());
        assertThat(section(report, "Data.yml").lines()).isEqualTo(ImportReport.builder().build());
        assertThat(report.sections().stream().mapToInt(section -> section.lines().read()).sum())
            .isEqualTo(report.flat().read());
    }

    @Test
    void aSectionSaysWhetherItsFileIsThere() throws IOException {
        write(SOURCE);
        Files.writeString(source.resolve("Data.yml"), "Players: {}\n");

        CeReport report = importer.sections(true);

        assertThat(report.sections()).filteredOn(CeSection::present).extracting(CeSection::file)
            .containsExactly("Enchantments.yml", "Data.yml");
        assertThat(section(report, "Data.yml").nothing()).isEqualTo("It holds no kit cooldowns.");
        assertThat(section(report, "Data.yml").lines()).isEqualTo(ImportReport.builder().build());
        assertThat(section(report, "GKitz.yml").nothing())
            .isEqualTo("Nothing to import: it holds no kit that differs from the kits folder.");
        assertThat(report.sections()).filteredOn(section -> !List.of("Data.yml", "GKitz.yml").contains(section.file()))
            .extracting(CeSection::nothing).containsOnly("Nothing to report.");
        assertThat(section(report, "Tinker.yml").lines()).isEqualTo(ImportReport.builder().build());
    }

    @Test
    void aGroupsFileThatChangedMeanwhileIsNamedUnderTheBlockList() throws IOException {
        followed();
        String edited = Files.readString(data.resolve("groups.yml")) + "# edited\n";
        beforeBlocks = () -> Files.writeString(data.resolve("groups.yml"), edited);

        CeReport report = importer.sections(false);

        assertThat(section(report, "Enchantment-Types.yml").lines().imported()).isEmpty();
        assertThat(section(report, "Enchantment-Types.yml").lines().skipped()).isEmpty();
        assertThat(section(report, "Enchantment-Types.yml").lines().warnings()).isEmpty();
        assertThat(section(report, "BlockList.yml").lines().imported()).isEmpty();
        assertThat(section(report, "BlockList.yml").lines().skipped()).containsExactly(
            "groups.yml changed while the import ran, so nothing was written to it. Import again.");
        assertThat(section(report, "BlockList.yml").lines().warnings()).isEmpty();
        assertThat(report.flat().imported()).isEmpty();
    }

    @Test
    void theKitsAreImportedAsKitFilesAndTheirCooldownsAreReported() throws IOException {
        kits();
        TreeMap<String, String> before = tree();

        CeReport preview = importer.sections(true);
        assertThat(tree()).isEqualTo(before);
        CeReport apply = importer.sections(false);

        assertThat(apply).isEqualTo(preview);
        CeSection kits = section(apply, "GKitz.yml");
        assertThat(kits.lines().imported()).containsExactly(KNIGHT, BANDIT,
            "The name of kit Knight is written to lang/en.yml.");
        assertThat(kits.lines().skipped()).containsExactly(HULK);
        assertThat(kits.lines().warnings()).isEmpty();
        assertThat(kits.lines().read()).isEqualTo(2);
        assertThat(section(apply, "Data.yml").lines().imported()).containsExactly("3 running kit cooldowns of 2"
            + " players are imported with their end times.");
        assertThat(section(apply, "Data.yml").lines().skipped()).isEmpty();
        assertThat(cooldowns.endsAt(UUID.fromString("3c0f2a5e-1d2b-4c3d-8e4f-5a6b7c8d9e0f"), "knight"))
            .hasValue(1_798_000_000_000L);
        assertThat(cooldowns.endsAt(UUID.fromString("3c0f2a5e-1d2b-4c3d-8e4f-5a6b7c8d9e0f"), "bandit"))
            .hasValue(1_798_000_000_001L);
        assertThat(cooldowns.endsAt(UUID.fromString("7d1e3b6f-2e3c-4d4e-9f5a-6b7c8d9e0f1a"), "knight"))
            .hasValue(1_798_000_000_002L);
        TreeMap<String, String> after = tree();
        assertThat(after.get("Glintwork/kits/knight.yml")).startsWith("# The kit Knight of the GKitz.yml of"
            + " CrazyEnchantments, as the import wrote it.\n").doesNotContain("order:")
            .contains("cooldown: 1d\n").contains("icon:\n  material: diamond_sword\n")
            .contains("      minecraft:sharpness: 3\n      viper: {min: 1, max: 2}\n    bypass-policy: true\n")
            .contains("commands:\n  - \"ce book viper 1 1 <player>\"\n");
        assertThat(after.get("Glintwork/kits/bandit.yml")).contains("cooldown: 12h\n")
            .contains("  - material: iron_sword\n").doesNotContain("bypass-policy");
        assertThat(after.get("Glintwork/received-kits.txt").lines().filter(line -> !line.startsWith("#")))
            .containsExactly("bandit.yml", "knight.yml");
        assertThat(after.get("Glintwork/lang/en.yml")).contains("\nkit.knight.name: \"Sir Knight\"\n");
        assertThat(copies()).noneMatch(copy -> copy.contains("knight") || copy.contains("received"));
        assertThat(after.get("CrazyEnchantments/GKitz.yml")).isEqualTo(before.get("CrazyEnchantments/GKitz.yml"));

        CeReport again = importer.sections(false);

        assertThat(again.flat().imported()).isEmpty();
        assertThat(section(again, "GKitz.yml").lines().skipped()).containsExactly(HULK);
        assertThat(section(again, "Data.yml").lines().imported()).isEmpty();
        assertThat(section(again, "Data.yml").nothing()).isEqualTo("Nothing to import: its running kit cooldowns were"
            + " imported before.");
        assertThat(tree()).isEqualTo(after);
    }

    @Test
    void thePreviewOfTheCooldownsWritesNoWait() throws IOException {
        kits();

        CeReport preview = importer.sections(true);

        assertThat(section(preview, "Data.yml").lines().imported()).containsExactly("3 running kit cooldowns of 2"
            + " players are imported with their end times.");
        assertThat(cooldowns.size()).isZero();
        assertThat(cooldowns.imported().join()).isEmpty();
    }

    @Test
    void whileCrazyEnchantmentsRunsTheCooldownsGetANote() throws IOException {
        kits();
        standby = true;

        CeReport report = importer.sections(true);

        assertThat(section(report, "Data.yml").lines().warnings()).containsExactly("CrazyEnchantments is still"
            + " running, so Data.yml may miss the waits of players who are online. After CrazyEnchantments is"
            + " removed and the server restarted, run the import once more.");
        assertThat(section(report, "Data.yml").lines().imported()).hasSize(1);
        assertThat(importer.sections(false)).isEqualTo(report);
        Files.delete(source.resolve("Data.yml"));
        assertThat(section(importer.sections(true), "Data.yml").lines().warnings()).hasSize(1);
        Files.writeString(source.resolve("GKitz.yml"), "GKitz: {}\n");
        assertThat(section(importer.sections(true), "Data.yml").lines().warnings()).isEmpty();
        standby = false;
        kits();
        assertThat(section(importer.sections(true), "Data.yml").lines().warnings()).isEmpty();
    }

    @Test
    void theCooldownsOfAKitThatStaysDeletedOrIsNotImportedAreLeftOut() throws IOException {
        kits();
        importer.work(false);
        Files.delete(data.resolve("kits/bandit.yml"));
        Files.writeString(data.resolve("kits/knight.yml"), "config-version: 1\nitems:\n  - material: stone\n");
        Files.writeString(source.resolve("Data.yml"), "3c0f2a5e-1d2b-4c3d-8e4f-5a6b7c8d9e0f:\n  GKitz:\n"
            + "    Knight: 1799000000000\n    Bandit: 1799000000001\n    Thief: 1799000000002\n");

        CeReport report = importer.sections(false);

        assertThat(section(report, "Data.yml").lines().imported()).containsExactly("1 running kit cooldown of 1"
            + " player is imported with its end time.");
        assertThat(section(report, "Data.yml").lines().skipped()).containsExactly("2 kit cooldowns belong to kits that"
            + " are not kits of Glintwork and are not imported: Bandit and Thief.");
        assertThat(cooldowns.endsAt(UUID.fromString("3c0f2a5e-1d2b-4c3d-8e4f-5a6b7c8d9e0f"), "knight"))
            .hasValue(1_799_000_000_000L);
        assertThat(cooldowns.endsAt(UUID.fromString("3c0f2a5e-1d2b-4c3d-8e4f-5a6b7c8d9e0f"), "bandit"))
            .hasValue(1_798_000_000_001L);
    }

    @Test
    void aMissingGkitzFileImportsNoCooldown() throws IOException {
        kits();
        Files.delete(source.resolve("GKitz.yml"));

        CeReport report = importer.sections(false);

        assertThat(section(report, "Data.yml").lines().imported()).isEmpty();
        assertThat(section(report, "Data.yml").lines().skipped()).containsExactly("3 kit cooldowns belong to kits that"
            + " are not kits of Glintwork and are not imported: Knight and Bandit.");
        assertThat(cooldowns.size()).isZero();
    }

    @ParameterizedTest
    @ValueSource(strings = {"data-2.8.1.yml", "data-2.9.0.yml"})
    void aFolderOfEitherVersionOfCrazyEnchantmentsCarriesItsRunningCooldowns(String file) throws IOException {
        write(SOURCE);
        Files.writeString(source.resolve("GKitz.yml"), "GKitz:\n  Hero:\n    Cooldown: '2d'\n    Items:\n"
            + "      - 'Item:IRON_SWORD'\n  PeaceKeeper:\n    Cooldown: '1d'\n    Items:\n      - 'Item:BREAD'\n");
        try (InputStream stream = getClass().getResourceAsStream("/ce/2.9.0/built/" + file)) {
            Files.write(source.resolve("Data.yml"), stream.readAllBytes());
        }
        UUID player = UUID.fromString("069a79f4-44e9-4726-a5be-fca90e38aaf5");

        CeReport report = importer.sections(false);

        assertThat(section(report, "Data.yml").lines().imported()).containsExactly("2 running kit cooldowns of 1"
            + " player are imported with their end times.");
        assertThat(cooldowns.endsAt(player, "hero")).hasValue(1_797_379_200_000L);
        assertThat(cooldowns.endsAt(player, "peacekeeper")).hasValue(1_797_292_800_000L);
        assertThat(CeAliasSwitch.reloads(report.flat())).isTrue();
    }

    @Test
    void aKitFileTheOwnerEditedOrDeletedStaysAsItIs() throws IOException {
        kits();
        importer.work(false);
        Files.writeString(data.resolve("kits/knight.yml"), "config-version: 1\nitems:\n  - material: stone\n");
        Files.delete(data.resolve("kits/bandit.yml"));

        CeReport report = importer.sections(false);

        assertThat(section(report, "GKitz.yml").lines().imported()).isEmpty();
        assertThat(section(report, "GKitz.yml").lines().warnings()).containsExactly("kits/knight.yml differs from the"
            + " kit Knight of GKitz.yml and stays as it is, since the import never replaces a kit file. To take the kit"
            + " of CrazyEnchantments, delete kits/knight.yml and its line in received-kits.txt, then run the import"
            + " once more.", "Kit Bandit was imported before and kits/bandit.yml is gone, so the kit stays deleted."
            + " To take it once more, remove the line bandit.yml from received-kits.txt, then run the import.");
        assertThat(Files.readString(data.resolve("kits/knight.yml")))
            .isEqualTo("config-version: 1\nitems:\n  - material: stone\n");
        assertThat(data.resolve("kits/bandit.yml")).doesNotExist();
    }

    @Test
    void aKitsFolderThatHoldsAFileOfTheSameIdKeepsIt() throws IOException {
        kits();
        Files.createDirectories(data.resolve("kits"));
        Files.writeString(data.resolve("kits/knight.yml"), "config-version: 1\nitems:\n  - material: stone\n");

        ImportReport report = importer.work(false);

        assertThat(report.imported()).contains(BANDIT).doesNotContain(KNIGHT);
        assertThat(report.warnings()).anyMatch(line -> line.startsWith("kits/knight.yml differs from the kit Knight"));
        assertThat(Files.readString(data.resolve("kits/knight.yml")))
            .isEqualTo("config-version: 1\nitems:\n  - material: stone\n");
        assertThat(Files.readString(data.resolve("received-kits.txt")).lines()
            .filter(line -> !line.startsWith("#"))).containsExactly("bandit.yml");
        assertThat(report.imported()).noneMatch(line -> line.contains("kit Knight"));
        assertThat(Files.readString(data.resolve("lang/en.yml"))).doesNotContain("kit.knight");
    }

    @Test
    void anImportThatAddsToTheRecordOfKitFilesKeepsACopyOfTheRecordAsItWas() throws IOException {
        kits();
        Files.createDirectories(data);
        Files.writeString(data.resolve("received-kits.txt"), "# The kit files.\nexample.yml\n");

        importer.work(false);

        assertThat(Files.readString(data.resolve("received-kits.txt")).lines()
            .filter(line -> !line.startsWith("#"))).containsExactly("bandit.yml", "example.yml", "knight.yml");
        assertThat(copies()).filteredOn(copy -> copy.contains("received-kits.txt")).singleElement()
            .satisfies(copy -> assertThat(Files.readString(plugins.resolve(copy)))
                .isEqualTo("# The kit files.\nexample.yml\n"));

        importer.work(false);

        assertThat(copies()).filteredOn(copy -> copy.contains("received-kits.txt")).hasSize(1);
    }

    @Test
    void theKitSwitchAndUnsafeEnchantmentsOfConfigYmlReachTheKits() throws IOException {
        kits();
        YamlConfiguration yaml = CeConfigFixture.source();
        yaml.set("Settings.GKitz.Enabled", false);
        yaml.set("Settings.EnchantmentOptions.UnSafe-Enchantments", false);
        config(yaml);
        Files.writeString(source.resolve("GKitz.yml"), Files.readString(source.resolve("GKitz.yml"))
            .replace("Viper:1-2", "Viper:5-9"));

        CeReport report = importer.sections(false);

        assertThat(section(report, "config.yml").lines().imported()).contains("config.yml: kits.enabled true to false");
        assertThat(section(report, "config.yml").lines().skipped())
            .anyMatch(line -> line.contains("UnSafe-Enchantments") && line.endsWith("Kits imported from GKitz.yml"
                + " follow this value: with false their levels stop at MaxPower."));
        assertThat(section(report, "GKitz.yml").lines().warnings()).containsExactly("Kit Knight: 1 level is lowered to"
            + " the MaxPower of its enchantment, since UnSafe-Enchantments is false.");
        assertThat(Files.readString(data.resolve("kits/knight.yml"))).contains("      viper: {min: 5, max: 7}\n");
        assertThat(Files.readString(data.resolve("config.yml"))).contains("kits:\n");
    }

    @Test
    void aBrokenKitFileIsAWarningAndTheOtherFilesAreImported() throws IOException {
        write(SOURCE);
        Files.writeString(source.resolve("GKitz.yml"), "GKitz: [");
        Files.writeString(source.resolve("Data.yml"), "Players: [");

        CeReport report = importer.sections(false);

        assertThat(section(report, "GKitz.yml").lines().warnings()).singleElement().asString()
            .startsWith("GKitz.yml of CrazyEnchantments has errors, so no kit is imported: ");
        assertThat(section(report, "Data.yml").lines().warnings()).singleElement().asString()
            .startsWith("Data.yml of CrazyEnchantments has errors, so no kit cooldown is imported: ");
        assertThat(report.flat().imported()).containsExactly("viper: max-level 3 to 7");
        assertThat(report.flat().skipped()).isEmpty();
        Files.writeString(source.resolve("GKitz.yml"), "Other: 1\n");
        assertThat(section(importer.sections(true), "GKitz.yml").lines().warnings())
            .containsExactly("GKitz.yml of CrazyEnchantments holds no kits.");
    }

    /** A category of its own in the settings, with a shop button and a name, that Viper is found in. */
    private void ultimate() throws IOException {
        ultimate("&5Ultimate");
    }

    /** The settings and enchantments of {@link #ultimate()}, with the category shown as {@code name}. */
    private void ultimate(String name) throws IOException {
        YamlConfiguration yaml = CeConfigFixture.source();
        yaml.set("Categories.Ultimate.Slot", 14);
        yaml.set("Categories.Ultimate.Item", "NETHER_STAR");
        yaml.set("Categories.Ultimate.Name", name);
        yaml.set("Categories.Ultimate.EnchOptions.SuccessPercent.Min", 20);
        yaml.set("Categories.Ultimate.EnchOptions.SuccessPercent.Max", 60);
        yaml.set("Categories.Ultimate.EnchOptions.DestroyPercent.Min", 5);
        yaml.set("Categories.Ultimate.EnchOptions.DestroyPercent.Max", 30);
        config(yaml);
        write(SOURCE.replace("'&7Viper'", "'&7Venom'").replace("      - Legendary\n", "      - Ultimate\n"));
    }

    @Test
    void aPreviewAndAnApplyAgreeForAnAddedCategory() throws IOException {
        ultimate();
        TreeMap<String, String> before = tree();

        ImportReport preview = importer.work(true);

        assertThat(tree()).isEqualTo(before);
        ImportReport apply = importer.work(false);
        assertThat(preview).isEqualTo(apply);
        assertThat(apply.skipped()).isEmpty();
        assertThat(apply.imported()).contains(
            "menus/shop.yml: categories.ultimate added with slot 13 and material NETHER_STAR",
            "lang/en.yml: category.ultimate.name none to Ultimate",
            "viper: categories [common, legendary, rare] to [common, rare, ultimate]", "viper: name Viper to Venom");
        assertThat(apply.imported()).first().asString().startsWith("categories.yml: ultimate added with rarity 0,");
        TreeMap<String, String> after = tree();
        assertThat(after.get("Glintwork/enchantments/viper.yml")).contains("categories: [common, rare, ultimate]");

        ImportReport again = importer.work(false);
        assertThat(again.imported()).isEmpty();
        assertThat(again.skipped()).isEmpty();
        assertThat(tree()).isEqualTo(after);
    }

    @Test
    void aLaterChangeOfTheNameOfAnAddedCategoryIsImported() throws IOException {
        ultimate();
        importer.work(false);
        ultimate("&5Godly");
        TreeMap<String, String> before = tree();

        ImportReport preview = importer.work(true);

        assertThat(tree()).isEqualTo(before);
        ImportReport apply = importer.work(false);
        assertThat(preview).isEqualTo(apply);
        assertThat(apply.imported()).containsExactly("lang/en.yml: category.ultimate.name Ultimate to Godly");
        assertThat(apply.skipped()).isEmpty();
        TreeMap<String, String> after = tree();
        assertThat(after.get("Glintwork/lang/en.yml")).contains("category.ultimate.name: \"Godly\"");

        ImportReport again = importer.work(false);
        assertThat(again.imported()).isEmpty();
        assertThat(again.skipped()).isEmpty();
        assertThat(tree()).isEqualTo(after);
    }

    @Test
    void theLanguageFileAndTheShopFileAreWrittenAndCopiedOnce() throws IOException {
        ultimate();
        TreeMap<String, String> before = tree();

        importer.work(false);

        TreeMap<String, String> after = tree();
        assertThat(copies()).filteredOn(copy -> copy.contains("shop.yml")).singleElement()
            .satisfies(copy -> assertThat(after.get(copy)).isEqualTo(before.get("Glintwork/menus/shop.yml")));
        assertThat(copies()).filteredOn(copy -> copy.contains("categories.yml")).hasSize(1);
        assertThat(copies()).filteredOn(copy -> copy.contains("en.yml")).singleElement()
            .satisfies(copy -> assertThat(after.get(copy)).isEqualTo(before.get("Glintwork/lang/en.yml")));
        assertThat(after.get("Glintwork/lang/en.yml")).contains("category.ultimate.name: \"Ultimate\"",
            "    name: \"Venom\"");
    }

    @Test
    void aMissingShopFileKeepsOnlyTheLayoutFromBeingImported() throws IOException {
        YamlConfiguration yaml = CeConfigFixture.source();
        yaml.set("Categories.Common.Slot", 11);
        yaml.set("Categories.Common.Cost", 35);
        config(yaml);
        Files.delete(data.resolve("menus/shop.yml"));

        ImportReport report = importer.work(false);

        assertThat(report.imported()).containsExactly("categories.yml: common cost 20 xp_levels to 35 xp_levels");
        assertThat(report.skipped()).containsExactly("menus/shop.yml does not exist, so no shop button is imported.");
    }
}
