package so.alaz.glintwork.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.ShippedTypes;
import so.alaz.glintwork.engine.Types;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.StrictYaml;

class CatalogTest {

    private static final String[] SHIPPED_BLOCK_GROUPS = {"ores", "tree_logs", "fungus_stems", "tree_leaves",
        "fungus_caps", "blast_blocks", "farm_crops", "tillable", "soil"};

    /** A TreeFeller file that names the block groups logs and canopy, which the plugin jar does not hold. */
    private static final String LOGS_AND_CANOPY_TREEFELLER = """
        config-version: 1
        max-level: 5
        groups: [axe]
        categories: [common, rare, legendary]
        triggers:
          - trigger: block_mined
            conditions:
              - {type: block_group, groups: [logs]}
            effects:
              - type: tree_break
                blocks: logs
                through: canopy
                max-blocks: {base: 5, per-level: 5, max: 25}
                durability: per_block
        """;

    @TempDir
    Path folder;

    private final List<String> log = new ArrayList<>();
    private Logger logger;

    @BeforeEach
    void captureTheLog() {
        logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                log.add(record.getLevel() + " " + record.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
    }

    private static InputStream shipped(String name) {
        return name.startsWith("enchantments/") ? null : CatalogTest.class.getResourceAsStream("/" + name);
    }

    private Catalog catalog() throws ConfigLoadException {
        return Catalog.load(folder, CatalogTest::shipped, Fixtures.types(), new TestMaterials(), logger);
    }

    private void enchantment(String id, String text) throws Exception {
        Files.createDirectories(folder.resolve("enchantments"));
        Files.writeString(folder.resolve("enchantments").resolve(id + ".yml"), text);
    }

    private static String replaceIn(Path file, String old, String replacement) throws Exception {
        String text = Files.readString(file);
        assertThat(text).contains(old);
        Files.writeString(file, text.replace(old, replacement));
        return text;
    }

    @Test
    void validateListsTheErrorsOfEveryFileAndPutsNothingInEffect() throws Exception {
        enchantment("stormguard", Fixtures.VALID);
        Catalog catalog = catalog();
        assertThat(catalog.validate()).isEmpty();

        enchantment("broken", Fixtures.minimal("max-level: 0\n").replace("max-level: 1\n", ""));
        enchantment("fresh", Fixtures.minimal(""));
        String groups = replaceIn(folder.resolve("groups.yml"), "groups:", "groups:\n  bad group: {materials: [bow]}");
        List<String> lines = catalog.validate();

        assertThat(lines).anySatisfy(line -> assertThat(line).startsWith("broken.yml: ").contains("max-level"))
            .anySatisfy(line -> assertThat(line).startsWith("groups.yml: "))
            .noneSatisfy(line -> assertThat(line).startsWith("fresh.yml"));
        assertThat(catalog.enchantments().ids()).containsExactly("stormguard");

        Files.writeString(folder.resolve("groups.yml"), groups);
        Files.delete(folder.resolve("enchantments/broken.yml"));
        assertThat(catalog.validate()).isEmpty();
        assertThat(catalog.enchantments().ids()).containsExactly("stormguard");
        assertThat(catalog.reload()).isTrue();
        assertThat(catalog.enchantments().ids()).containsExactlyInAnyOrder("stormguard", "fresh");
    }

    @Test
    void validateChecksTheEnchantmentsAgainstTheGroupsAsTheFileNowHoldsThem() throws Exception {
        enchantment("stormguard", Fixtures.VALID);
        Catalog catalog = catalog();
        Files.writeString(folder.resolve("categories.yml"), "config-version: 1\ncategories: [");

        assertThat(catalog.validate()).anySatisfy(line -> assertThat(line).contains("categories.yml"));
    }

    @Test
    void theCategoryIdsOnDiskAreThoseAReloadWouldLeaveInEffect() throws Exception {
        Catalog catalog = catalog();
        List<String> inEffect = List.copyOf(catalog.categories().ids());
        String first = inEffect.getFirst();
        String shippedText = replaceIn(folder.resolve("categories.yml"), "  " + first + ":", "  renamed:");

        assertThat(catalog.categoryIdsOnDisk()).contains("renamed").doesNotContain(first)
            .hasSameSizeAs(inEffect);
        assertThat(catalog.categories().ids()).containsExactlyElementsOf(inEffect);
        assertThat(catalog.reload()).isTrue();
        assertThat(catalog.categoryIdsOnDisk()).containsExactlyElementsOf(catalog.categories().ids())
            .contains("renamed");

        Files.writeString(folder.resolve("categories.yml"), "config-version: 1\ncategories: [");
        assertThat(catalog.categoryIdsOnDisk()).containsExactlyElementsOf(catalog.categories().ids());
        assertThat(catalog.reload()).isFalse();
        assertThat(catalog.categoryIdsOnDisk()).contains("renamed");
        Files.writeString(folder.resolve("categories.yml"), shippedText);
        assertThat(catalog.categoryIdsOnDisk()).containsExactlyElementsOf(inEffect);
    }

    @Test
    void theShippedIdsAreTheNamesOfTheIndexOfTheJar() {
        assertThat(Catalog.shippedIds(name -> name.equals("enchantments/index.txt")
            ? new java.io.ByteArrayInputStream("viper.yml\n\n  rekt.yml \nnotes.txt\n".getBytes()) : null))
            .containsExactly("rekt", "viper");
        assertThat(Catalog.shippedIds(name -> null)).isEmpty();
        assertThat(Catalog.shippedIds(name -> CatalogTest.class.getResourceAsStream("/" + name))).hasSize(101)
            .contains("example", "viper");
        assertThat(Catalog.shippedIds(name -> new InputStream() {
            @Override
            public int read() throws java.io.IOException {
                throw new java.io.IOException("unreadable");
            }
        })).isEmpty();
    }

    @Test
    void aFreshFolderGetsTheDefaultFilesByteForByte() throws Exception {
        Catalog catalog = catalog();

        try (InputStream groups = shipped("groups.yml"); InputStream categories = shipped("categories.yml")) {
            assertThat(Files.readAllBytes(folder.resolve("groups.yml"))).isEqualTo(groups.readAllBytes());
            assertThat(Files.readAllBytes(folder.resolve("categories.yml"))).isEqualTo(categories.readAllBytes());
        }
        assertThat(folder.resolve("enchantments")).isDirectory();
        assertThat(catalog.groups().ids()).contains("sword", "mace", "damaged_items");
        assertThat(catalog.categories().ids()).containsExactly("common", "rare", "legendary", "mythical");
        assertThat(catalog.enchantments().size()).isZero();
        assertThat(log).contains("INFO Wrote the default groups.yml.", "INFO Wrote the default categories.yml.");
    }

    private static InputStream withStormguard(String name) {
        return switch (name) {
            case "enchantments/index.txt" -> new java.io.ByteArrayInputStream(
                "stormguard.yml\n\nabsent.yml\n".getBytes(java.nio.charset.StandardCharsets.UTF_8));
            case "enchantments/stormguard.yml" -> new java.io.ByteArrayInputStream(
                Fixtures.VALID.getBytes(java.nio.charset.StandardCharsets.UTF_8));
            default -> shipped(name);
        };
    }

    @Test
    void aFreshInstallGetsTheEnchantmentFilesOfTheJar() throws Exception {
        Catalog catalog = Catalog.load(folder, CatalogTest::withStormguard, Fixtures.types(), new TestMaterials(), logger);

        assertThat(catalog.enchantments().ids()).containsExactly("stormguard");
        assertThat(folder.resolve("enchantments").resolve("stormguard.yml")).hasContent(Fixtures.VALID);
        assertThat(log).contains("INFO Wrote 1 default enchantment file.");
    }

    @Test
    void aDeletedEnchantmentFileStaysDeleted() throws Exception {
        Catalog.load(folder, CatalogTest::withStormguard, Fixtures.types(), new TestMaterials(), logger);
        assertThat(Files.readAllLines(folder.resolve(Catalog.RECEIVED))).contains("stormguard.yml")
            .doesNotContain("absent.yml");
        Files.delete(folder.resolve("enchantments").resolve("stormguard.yml"));

        Catalog catalog = Catalog.load(folder, CatalogTest::withStormguard, Fixtures.types(), new TestMaterials(), logger);

        assertThat(catalog.enchantments().size()).isZero();
        assertThat(folder.resolve("enchantments")).isEmptyDirectory();
    }

    @Test
    void anInstallFromBeforeAFileShippedReceivesItAndKeepsItsOwnFiles() throws Exception {
        enchantment("stormguard", Fixtures.VALID.replace("max-level: 3", "max-level: 2"));
        Files.writeString(folder.resolve(Catalog.RECEIVED), "# note\nolder.yml\n");

        Catalog catalog = Catalog.load(folder, name -> name.equals("enchantments/index.txt")
            ? new java.io.ByteArrayInputStream("stormguard.yml\nbash.yml\n".getBytes(java.nio.charset.StandardCharsets.UTF_8))
            : name.equals("enchantments/bash.yml") ? new java.io.ByteArrayInputStream(
                Fixtures.minimal("").getBytes(java.nio.charset.StandardCharsets.UTF_8))
            : withStormguard(name), Fixtures.types(), new TestMaterials(), logger);

        assertThat(catalog.enchantments().ids()).containsExactly("bash", "stormguard");
        assertThat(catalog.enchantments().find("stormguard").orElseThrow().maxLevel()).isEqualTo(2);
        assertThat(Files.readAllLines(folder.resolve(Catalog.RECEIVED)))
            .contains("bash.yml", "older.yml", "stormguard.yml");
        assertThat(log).contains("INFO Wrote 1 default enchantment file.");
    }

    @Test
    void anEnchantmentForSwordsAndMacesAcceptsAMaceAndRejectsAPickaxe() throws Exception {
        enchantment("bash", Fixtures.minimal("groups: [sword, mace]\n"));

        Catalog catalog = catalog();

        assertThat(catalog.enchantments().ids()).containsExactly("bash");
        assertThat(catalog.applies("bash", "mace")).isTrue();
        assertThat(catalog.applies("bash", "copper_sword")).isTrue();
        assertThat(catalog.applies("bash", "diamond_pickaxe")).isFalse();
        assertThat(catalog.applies("nothing", "mace")).isFalse();
    }

    @Test
    void anEnchantmentMayNameAGroupTheOwnerAdded() throws Exception {
        catalog();
        replaceIn(folder.resolve("groups.yml"), "  bow:\n", "  stick:\n    materials: [stick]\n  bow:\n");
        enchantment("poke", Fixtures.minimal("groups: [stick]\n"));
        enchantment("lost", Fixtures.minimal("groups: [wand]\n"));

        Catalog catalog = catalog();

        assertThat(catalog.enchantments().ids()).containsExactly("poke");
        assertThat(catalog.applies("poke", "stick")).isTrue();
        assertThat(log).anyMatch(line -> line.startsWith("SEVERE lost.yml: groups[0] is \"wand\""));
    }

    /** The catalog of the plugin jar with every enchantment file of the jar, read with the built-in types. */
    private Catalog jar() throws Exception {
        return Catalog.load(folder, name -> CatalogTest.class.getResourceAsStream("/" + name),
            ShippedTypes.of(ItemGroups.read(StrictYaml.parse(ItemGroupsTest.shipped(), "groups.yml"), "groups.yml",
                new TestMaterials()).ids()), new TestMaterials(), logger);
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"venom", "icefreeze", "sniper", "piercing", "pull"})
    void aBowEnchantmentOfTheJarGoesOnABowACrossbowAndATrident(String id) throws Exception {
        Catalog catalog = jar();

        assertThat(log).noneMatch(line -> line.startsWith("SEVERE") || line.startsWith("WARNING"));
        assertThat(List.of("bow", "crossbow", "trident")).allMatch(item -> catalog.applies(id, item));
        assertThat(List.of("diamond_sword", "fishing_rod", "snowball", "mace")).noneMatch(item ->
            catalog.applies(id, item));
    }

    @Test
    void aBowEnchantmentFileReceivedBeforeStaysOnBowsUntilItsGroupsLineChangesOrItIsReceivedAgain()
        throws Exception {
        Path venom = folder.resolve("enchantments").resolve("venom.yml");
        String jarVenom;
        try (InputStream stream = CatalogTest.class.getResourceAsStream("/enchantments/venom.yml")) {
            jarVenom = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
        enchantment("venom", jarVenom.replace("groups: [bow, crossbow, trident]", "groups: [bow]"));
        Files.writeString(folder.resolve(Catalog.RECEIVED), "venom.yml\n");
        Catalog catalog = jar();
        assertThat(catalog.applies("venom", "bow")).isTrue();
        assertThat(catalog.applies("venom", "crossbow")).isFalse();
        assertThat(catalog.applies("venom", "trident")).isFalse();

        replaceIn(venom, "groups: [bow]\n", "groups: [bow, crossbow, trident]\n");
        assertThat(catalog.reload()).isTrue();
        assertThat(catalog.applies("venom", "crossbow")).isTrue();
        assertThat(catalog.applies("venom", "trident")).isTrue();

        replaceIn(venom, "groups: [bow, crossbow, trident]\n", "groups: [bow]\n");
        assertThat(catalog.reload()).isTrue();
        assertThat(catalog.applies("venom", "crossbow")).isFalse();
        Files.delete(venom);
        Path received = folder.resolve(Catalog.RECEIVED);
        Files.write(received, Files.readAllLines(received).stream().filter(line -> !line.equals("venom.yml"))
            .toList());

        Catalog again = jar();

        assertThat(venom).hasContent(jarVenom);
        assertThat(again.applies("venom", "crossbow")).isTrue();
        assertThat(again.applies("venom", "trident")).isTrue();
    }

    @Test
    void anUnknownMaterialStopsTheFirstLoadAndNamesTheFileAndPath() throws Exception {
        catalog();
        log.clear();
        replaceIn(folder.resolve("groups.yml"), "materials: [mace]", "materials: [maec]");

        assertThatThrownBy(this::catalog).isInstanceOf(ConfigLoadException.class)
            .hasMessageContaining("groups.yml has errors");
        assertThat(log).containsExactly(
            "SEVERE groups.yml: groups.mace.materials[0] is \"maec\", which is not an item of this server; use mace.");
    }

    @Test
    void aBrokenCategoriesFileStopsTheFirstLoad() throws Exception {
        catalog();
        log.clear();
        replaceIn(folder.resolve("categories.yml"), "rarity: 10", "rarity: ten");

        assertThatThrownBy(this::catalog).isInstanceOf(ConfigLoadException.class)
            .hasMessageContaining("categories.yml has errors");
        assertThat(log).singleElement().asString()
            .startsWith("SEVERE categories.yml: categories.mythical.rarity is \"ten\"");
    }

    @Test
    void aFileThatIsNotYamlStopsTheFirstLoad() throws Exception {
        Files.writeString(folder.resolve("groups.yml"), "groups: [\n");

        assertThatThrownBy(this::catalog).isInstanceOf(ConfigLoadException.class);
        assertThat(log).singleElement().asString().startsWith("SEVERE groups.yml");
    }

    @Test
    void aFileOfANewerLayoutIsNotRead() throws Exception {
        catalog();
        log.clear();
        replaceIn(folder.resolve("groups.yml"), "config-version: 1", "config-version: 2");

        assertThatThrownBy(this::catalog).isInstanceOf(ConfigLoadException.class);
        assertThat(log).containsExactly("SEVERE groups.yml: config-version is 2, newer than the version 1 this"
            + " build knows, so the file is not read");
    }

    @Test
    void aMissingDefaultInTheJarIsAnError() {
        assertThatThrownBy(() -> Catalog.load(folder, name -> null, Fixtures.types(), new TestMaterials(), logger))
            .isInstanceOf(ConfigLoadException.class);
        assertThat(log).containsExactly(
            "SEVERE groups.yml does not exist and the plugin jar holds no default for it");
    }

    @Test
    void aReloadWithAnErrorKeepsWhatWasInEffect() throws Exception {
        enchantment("bash", Fixtures.minimal("groups: [sword, mace]\n"));
        Catalog catalog = catalog();
        String groups = replaceIn(folder.resolve("groups.yml"), "materials: [mace]", "materials: [maec]");

        assertThat(catalog.reload()).isFalse();
        assertThat(catalog.applies("bash", "mace")).isTrue();
        assertThat(log).anyMatch(line -> line.contains("groups.mace.materials[0] is \"maec\""));

        Files.writeString(folder.resolve("groups.yml"), groups);
        replaceIn(folder.resolve("categories.yml"), "cost: 120", "cost: -5");

        assertThat(catalog.reload()).isFalse();
        assertThat(catalog.categories().find("mythical").orElseThrow().cost()).isEqualTo(120);
    }

    @Test
    void aReloadPutsEditedFilesInEffect() throws Exception {
        enchantment("bash", Fixtures.minimal("groups: [sword, mace]\n"));
        Catalog catalog = catalog();
        replaceIn(folder.resolve("groups.yml"), "materials: [mace]", "materials: [mace, stick]");
        replaceIn(folder.resolve("categories.yml"), "cost: 120", "cost: 150");

        assertThat(catalog.reload()).isTrue();
        assertThat(catalog.applies("bash", "stick")).isTrue();
        assertThat(catalog.categories().find("mythical").orElseThrow().cost()).isEqualTo(150);
    }

    @Test
    void aReloadDropsNothingWhenAGroupAnEnchantmentNamesIsRemoved() throws Exception {
        enchantment("bash", Fixtures.minimal("groups: [sword, mace]\n"));
        Catalog catalog = catalog();
        replaceIn(folder.resolve("groups.yml"), "  mace:\n    materials: [mace]\n", "");
        replaceIn(folder.resolve("groups.yml"), "trident, mace, spear", "trident, spear");

        assertThat(catalog.reload()).isFalse();
        assertThat(catalog.enchantments().ids()).containsExactly("bash");
        assertThat(log).anyMatch(line -> line.startsWith("SEVERE bash.yml: groups[1] is \"mace\""));
    }

    private static String oldGroups() throws Exception {
        String text = ItemGroupsTest.shipped();
        return text.substring(0, text.indexOf("\n# The blocks the mining and farming enchantments act on.")) + "\n";
    }

    private Catalog shippedWithOldGroups() throws Exception {
        return Catalog.load(folder, name -> CatalogTest.class.getResourceAsStream("/" + name),
            ShippedTypes.of(ItemGroups.read(StrictYaml.parse(oldGroups(), "groups.yml"), "groups.yml",
                new TestMaterials()).ids()), new TestMaterials(), logger);
    }

    @Test
    void aGroupsFileWithoutBlockGroupsLoadsTheMiningEnchantmentsWithTheDefaults() throws Exception {
        Files.writeString(folder.resolve("groups.yml"), oldGroups());

        Catalog catalog = shippedWithOldGroups();

        assertThat(catalog.enchantments().ids()).contains("blast", "treefeller", "veinminer");
        assertThat(catalog.enchantments().conflict("veinminer", "blast")).isTrue();
        assertThat(catalog.groups().blockIds()).containsExactly(SHIPPED_BLOCK_GROUPS);
        assertThat(catalog.groups().defaulted()).containsExactly(SHIPPED_BLOCK_GROUPS);
        assertThat(Files.readString(folder.resolve("groups.yml"))).isEqualTo(oldGroups());
        assertThat(log).containsOnlyOnce("INFO groups.yml does not define the block groups blast_blocks, farm_crops,"
            + " fungus_caps, fungus_stems, ores, soil, tillable, tree_leaves, tree_logs; the plugin's defaults are"
            + " used.");
        assertThat(log).noneMatch(line -> line.startsWith("SEVERE") || line.startsWith("WARNING"));

        log.clear();
        assertThat(catalog.reload()).isTrue();
        assertThat(log).noneMatch(line -> line.contains("block groups"));
        assertThat(catalog.validate()).isEmpty();
    }

    @Test
    void aTreeFellerFileThatNamesLogsAndCanopyIsRefusedByName() throws Exception {
        Files.writeString(folder.resolve("groups.yml"), oldGroups());
        enchantment("treefeller", LOGS_AND_CANOPY_TREEFELLER);
        Files.writeString(folder.resolve(Catalog.RECEIVED), "treefeller.yml\n");

        Catalog catalog = shippedWithOldGroups();

        assertThat(catalog.enchantments().ids()).contains("blast", "veinminer").doesNotContain("treefeller");
        assertThat(folder.resolve("enchantments").resolve("treefeller.yml")).hasContent(LOGS_AND_CANOPY_TREEFELLER);
        assertThat(log).anySatisfy(line -> assertThat(line).startsWith("SEVERE treefeller.yml")
            .contains("\"logs\", which is not a block group"));
    }

    @Test
    void aGroupsFileThatDefinesEveryBlockGroupUsesNoDefault() throws Exception {
        catalog();

        assertThat(log).noneMatch(line -> line.contains("block groups"));
    }

    @Test
    void aConflictWithAnEnchantmentThatDidNotLoadIsAWarning() throws Exception {
        enchantment("stormguard", Fixtures.VALID);
        enchantment("lonely", Fixtures.minimal("conflicts: [stormguard]\n"));
        enchantment("typo", Fixtures.minimal("conflicts: [nowhere]\n").replace("max-level: 1", "max-level: x"));
        replaceIn(folder.resolve("enchantments").resolve("stormguard.yml"), "max-level: 3", "max-level: three");

        Catalog catalog = catalog();

        assertThat(catalog.enchantments().ids()).containsExactly("lonely");
        assertThat(log).anyMatch(line -> line.startsWith("WARNING lonely.yml: conflicts lists stormguard"));
        assertThat(log).anyMatch(line -> line.startsWith("SEVERE stormguard.yml: max-level"));
        assertThat(catalog.validate())
            .anyMatch(line -> line.startsWith("lonely.yml: warning: conflicts lists stormguard"));
    }

    @Test
    void validateChecksABlockGroupAgainstTheGroupsFileAsItNowReads() throws Exception {
        EngineTypes types = Fixtures.types();
        Option<List<String>> groups = Option.required("groups", OptionTypes.choices("a block group",
            () -> Vocabulary.parsing().map(Vocabulary::blockGroups).orElse(Set.of())), "The block groups.");
        types.conditions().register(Types.condition("block_group", "The block is in a group.",
            OptionSchema.of(groups), (activation, options) -> true));
        enchantment("digger", Fixtures.minimal("").replace("    effects:",
            "    conditions:\n      - {type: block_group, groups: [gems]}\n    effects:"));
        Files.writeString(folder.resolve("groups.yml"), oldGroups());
        Catalog catalog = Catalog.load(folder, CatalogTest::shipped, types, new TestMaterials(), logger);
        assertThat(catalog.enchantments().ids()).isEmpty();
        assertThat(log).anyMatch(line -> line.startsWith("SEVERE digger.yml: triggers[0].conditions[0].groups[0]"));

        Files.writeString(folder.resolve("groups.yml"), oldGroups() + "block-groups:\n  gems: {materials: [stone]}\n");

        assertThat(catalog.validate()).isEmpty();
        assertThat(catalog.reload()).isTrue();
        assertThat(catalog.enchantments().ids()).containsExactly("digger");
        assertThat(catalog.groups().blocks("gems")).containsExactly("stone");
    }
}
