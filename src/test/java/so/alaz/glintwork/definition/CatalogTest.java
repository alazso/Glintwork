package so.alaz.glintwork.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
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
import org.junit.jupiter.params.provider.CsvSource;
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
        "fungus_caps", "blast_blocks", "farm_crops", "tillable", "soil", "glass"};

    private static final String[] SHIPPED_ENTITY_GROUPS = {"end_mobs", "nether_mobs", "allure_spared"};

    /** The line a load logs when groups.yml defines none of the entity groups of the plugin jar. */
    private static final String ENTITY_GROUPS_DEFAULTED = "INFO groups.yml does not define the entity groups"
        + " allure_spared, end_mobs, nether_mobs; the plugin's defaults are used.";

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

    /** The ids of the enchantments of the plugin jar in the category of the originals, sorted. */
    private static final List<String> ORIGINALS = List.of("allure", "blackout", "blood_pact", "cure", "double_catch",
        "ender_bane", "extinguish", "frenzy", "glass_breaker", "iron_stance", "last_stand", "lucky_catch",
        "nether_bane", "nightfall", "spiked_hook", "tremor", "updraft");

    /** The ids of the enchantments of the plugin jar that the jar of 0.5.0 did not hold, sorted. */
    private static final List<String> AFTER_050 = List.of("allure", "cure", "double_catch", "ender_bane",
        "extinguish", "glass_breaker", "iron_stance", "nether_bane", "nightfall");

    /** A category of the originals as an owner may write one. */
    private static final String OWN_ORIGINALS_CATEGORY = """
          glintwork:
            rarity: 1
            cost: 5
            currency: xp_levels
            success: 100
            destroy: 0
            levels: 1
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
    void aCheckGivesTheEnchantmentsAndTheGroupsAReloadWouldLeaveInEffect() throws Exception {
        enchantment("stormguard", Fixtures.VALID);
        enchantment("steady", Fixtures.minimal(""));
        Catalog catalog = catalog();
        int inEffect = catalog.enchantments().find("stormguard").orElseThrow().maxLevel();

        replaceIn(folder.resolve("enchantments").resolve("stormguard.yml"), "max-level: " + inEffect,
            "max-level: " + (inEffect + 4));
        replaceIn(folder.resolve("enchantments").resolve("steady.yml"), "max-level: 1", "max-level: none");
        enchantment("fresh", Fixtures.minimal(""));
        replaceIn(folder.resolve("groups.yml"), "\ngroups:\n", "\ngroups:\n  quivers: {materials: [bow]}\n");
        Catalog.Checked checked = catalog.check();

        assertThat(checked.lines()).isEqualTo(catalog.validate()).singleElement().asString()
            .startsWith("steady.yml: max-level");
        assertThat(checked.enchantments().ids()).containsExactlyInAnyOrder("stormguard", "steady", "fresh");
        assertThat(checked.enchantments().find("stormguard").orElseThrow().maxLevel()).isEqualTo(inEffect + 4);
        assertThat(checked.enchantments().find("steady").orElseThrow().maxLevel()).isEqualTo(1);
        assertThat(checked.groups().ids()).contains("quivers");
        assertThat(catalog.enchantments().ids()).containsExactlyInAnyOrder("stormguard", "steady");
        assertThat(catalog.enchantments().find("stormguard").orElseThrow().maxLevel()).isEqualTo(inEffect);
        assertThat(catalog.groups().ids()).doesNotContain("quivers");

        assertThat(catalog.reload()).isFalse();
        assertThat(catalog.enchantments().ids()).isEqualTo(checked.enchantments().ids());
        assertThat(catalog.groups().ids()).isEqualTo(checked.groups().ids());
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
    void theGroupIdsOnDiskAreThoseAReloadWouldLeaveInEffect() throws Exception {
        Catalog catalog = catalog();
        List<String> inEffect = List.copyOf(catalog.groups().ids());
        String shippedText = replaceIn(folder.resolve("groups.yml"), "  sword:\n",
            "  blade:\n    materials: [wooden_sword]\n  sword:\n");

        assertThat(catalog.groupIdsOnDisk()).contains("blade", "sword");
        assertThat(catalog.groups().ids()).contains("sword").doesNotContain("blade");

        replaceIn(folder.resolve("groups.yml"), "  blade:\n    materials: [wooden_sword]",
            "  blade:\n    materials: [no_such_sword]");
        assertThat(catalog.groupIdsOnDisk()).containsExactlyInAnyOrderElementsOf(inEffect);
        assertThat(catalog.reload()).isFalse();
        Files.writeString(folder.resolve("groups.yml"), "config-version: 1\ngroups: [");
        assertThat(catalog.groupIdsOnDisk()).containsExactlyInAnyOrderElementsOf(inEffect);
        Files.writeString(folder.resolve("groups.yml"), shippedText);
        assertThat(catalog.groupIdsOnDisk()).containsExactlyInAnyOrderElementsOf(inEffect);
    }

    @Test
    void theShippedIdsAreTheNamesOfTheIndexOfTheJar() {
        assertThat(Catalog.shippedIds(name -> name.equals("enchantments/index.txt")
            ? new java.io.ByteArrayInputStream("viper.yml\n\n  rekt.yml \nnotes.txt\n".getBytes()) : null))
            .containsExactly("rekt", "viper");
        assertThat(Catalog.shippedIds(name -> null)).isEmpty();
        assertThat(Catalog.shippedIds(name -> CatalogTest.class.getResourceAsStream("/" + name))).hasSize(123)
            .contains("example", "viper").containsAll(ORIGINALS);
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
        assertThat(catalog.categories().ids()).containsExactly("common", "rare", "legendary", "mythical",
            "glintwork");
        assertThat(catalog.enchantments().size()).isZero();
        assertThat(catalog.arrivedOriginals()).isEmpty();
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
        assertThat(catalog.groups().entityIds()).containsExactly(SHIPPED_ENTITY_GROUPS);
        assertThat(catalog.groups().defaultedEntities()).containsExactly(SHIPPED_ENTITY_GROUPS);
        assertThat(Files.readString(folder.resolve("groups.yml"))).isEqualTo(oldGroups());
        assertThat(log).containsOnlyOnce("INFO groups.yml does not define the block groups blast_blocks, farm_crops,"
            + " fungus_caps, fungus_stems, glass, ores, soil, tillable, tree_leaves, tree_logs; the plugin's defaults"
            + " are used.");
        assertThat(log).containsOnlyOnce(ENTITY_GROUPS_DEFAULTED);
        assertThat(log).noneMatch(line -> line.startsWith("SEVERE") || line.startsWith("WARNING"));

        log.clear();
        assertThat(catalog.reload()).isTrue();
        assertThat(log).noneMatch(line -> line.contains("block groups") || line.contains("entity groups"));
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

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "last_stand | diamond_chestplate | diamond_leggings",
        "blood_pact | iron_helmet, turtle_helmet | iron_leggings",
        "frenzy | diamond_sword, netherite_axe | mace",
        "blackout | iron_axe | iron_sword",
        "tremor | mace | diamond_sword",
        "updraft | crossbow, trident | bow",
        "lucky_catch | fishing_rod | bow",
        "spiked_hook | fishing_rod | trident",
        "glass_breaker | diamond_pickaxe, iron_axe | diamond_shovel",
        "allure | diamond_sword, iron_axe | bow",
        "double_catch | fishing_rod | bow",
        "ender_bane | netherite_sword, golden_axe | trident",
        "nether_bane | iron_sword, diamond_axe | mace",
        "iron_stance | diamond_leggings, chainmail_leggings | diamond_chestplate",
        "cure | iron_helmet, golden_boots | diamond_sword",
        "extinguish | netherite_chestplate, leather_leggings | iron_axe",
        "nightfall | bow, crossbow, trident | mace",
    })
    void anOriginalOfTheJarLoadsEnabledInItsCategoryAndGoesOnItsItems(String id, String on, String off)
        throws Exception {
        Catalog catalog = jar();

        assertThat(log).noneMatch(line -> line.startsWith("SEVERE") || line.startsWith("WARNING"));
        EnchantmentDefinition definition = catalog.enchantments().find(id).orElseThrow();
        assertThat(definition.enabled()).isTrue();
        assertThat(definition.categories()).containsExactly(Originals.CATEGORY);
        assertThat(catalog.categories().find(Originals.CATEGORY)).isPresent();
        assertThat(on.split(", ")).allMatch(item -> catalog.applies(id, item));
        assertThat(off.split(", ")).noneMatch(item -> catalog.applies(id, item));
    }

    private static String jarText(String name) throws Exception {
        try (InputStream stream = CatalogTest.class.getResourceAsStream("/" + name)) {
            assertThat(stream).as(name).isNotNull();
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    /** The plugin jar as it was before the originals: none of their files, and no category for them. */
    private static InputStream jarBeforeTheOriginals(String name) {
        try {
            if (name.equals("categories.yml")) {
                return new ByteArrayInputStream(
                    CategoriesTest.withoutTheOriginals().getBytes(StandardCharsets.UTF_8));
            }
            if (name.equals("enchantments/index.txt")) {
                return new ByteArrayInputStream(jarText(name).lines()
                    .filter(line -> !ORIGINALS.contains(line.strip().replace(".yml", "")))
                    .collect(java.util.stream.Collectors.joining("\n", "", "\n")).getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
        return CatalogTest.class.getResourceAsStream("/" + name);
    }

    /**
     * Leaves in the data folder what a server that ran the plugin before the originals holds after a start that
     * finished: its {@code categories.yml} without their category, every other enchantment file of the jar, and the
     * record of the files received without theirs.
     *
     * @return how many enchantments that server had
     */
    private int installedBeforeTheOriginals() throws Exception {
        Catalog before = Catalog.load(folder, CatalogTest::jarBeforeTheOriginals,
            ShippedTypes.of(ItemGroups.read(StrictYaml.parse(ItemGroupsTest.shipped(), "groups.yml"), "groups.yml",
                new TestMaterials()).ids()), new TestMaterials(), logger);
        assertThat(log).noneMatch(line -> line.startsWith("SEVERE") || line.startsWith("WARNING"));
        assertThat(before.categories().ids()).containsExactly("common", "rare", "legendary", "mythical");
        assertThat(before.enchantments().ids()).doesNotContainAnyElementsOf(ORIGINALS);
        assertThat(before.arrivedOriginals()).isEmpty();
        assertThat(Files.readAllLines(folder.resolve(Catalog.RECEIVED))).contains("viper.yml")
            .noneMatch(line -> ORIGINALS.contains(line.replace(".yml", "")));
        before.announced();
        log.clear();
        return before.enchantments().size();
    }

    @Test
    void aServerFromBeforeTheOriginalsReceivesThemEnabledAndKeepsItsCategoriesFile() throws Exception {
        int before = installedBeforeTheOriginals();
        byte[] categories = Files.readAllBytes(folder.resolve("categories.yml"));
        assertThat(new String(categories, StandardCharsets.UTF_8)).doesNotContain(Originals.CATEGORY);
        Categories shipped = CategoriesTest.read(CategoriesTest.shipped());

        Catalog catalog = jar();

        assertThat(log).noneMatch(line -> line.startsWith("SEVERE") || line.startsWith("WARNING"));
        assertThat(log).containsOnlyOnce("INFO Wrote 17 default enchantment files.");
        assertThat(catalog.arrivedOriginals()).containsExactlyElementsOf(ORIGINALS);
        assertThat(catalog.enchantments().size()).isEqualTo(before + 17);
        assertThat(ORIGINALS).allSatisfy(id -> {
            EnchantmentDefinition definition = catalog.enchantments().find(id).orElseThrow();
            assertThat(definition.enabled()).as(id).isTrue();
            assertThat(definition.categories()).as(id).containsExactly(Originals.CATEGORY);
            assertThat(folder.resolve("enchantments").resolve(id + ".yml"))
                .hasContent(jarText("enchantments/" + id + ".yml"));
        });
        assertThat(catalog.categories().ids()).containsExactly("common", "rare", "legendary", "mythical",
            "glintwork");
        assertThat(catalog.categories().find(Originals.CATEGORY)).isEqualTo(shipped.find(Originals.CATEGORY));
        assertThat(catalog.categories().lostBook(Originals.CATEGORY)).contains(new Price(false, 60, "xp_levels"));
        assertThat(catalog.categories().find("mythical")).isEqualTo(shipped.find("mythical"));
        assertThat(Files.readAllBytes(folder.resolve("categories.yml"))).isEqualTo(categories);
        assertThat(catalog.categoryIdsOnDisk()).containsExactlyElementsOf(catalog.categories().ids());
        assertThat(catalog.validate()).isEmpty();
        assertThat(Files.readAllLines(folder.resolve(Catalog.RECEIVED)))
            .containsAll(ORIGINALS.stream().map(id -> id + ".yml").toList());
    }

    @Test
    void theStartAfterTheOriginalsArrivedWritesNothingAndKeepsADeletedAndAnEditedFile() throws Exception {
        installedBeforeTheOriginals();
        jar().announced();
        Path tremor = folder.resolve("enchantments").resolve("tremor.yml");
        Files.delete(tremor);
        replaceIn(folder.resolve("enchantments").resolve("frenzy.yml"), "max-level: 2", "max-level: 1");
        replaceIn(folder.resolve("enchantments").resolve("blackout.yml"), "max-level: 3\n",
            "enabled: false\nmax-level: 3\n");
        log.clear();

        Catalog catalog = jar();

        assertThat(catalog.arrivedOriginals()).isEmpty();
        assertThat(tremor).doesNotExist();
        assertThat(catalog.enchantments().find("tremor")).isEmpty();
        assertThat(catalog.enchantments().find("frenzy").orElseThrow().maxLevel()).isEqualTo(1);
        assertThat(catalog.enchantments().find("blackout").orElseThrow().enabled()).isFalse();
        assertThat(catalog.categories().find(Originals.CATEGORY)).isPresent();
        assertThat(log).noneMatch(line -> line.contains("default enchantment file"));
        assertThat(log).noneMatch(line -> line.startsWith("SEVERE") || line.startsWith("WARNING"));
    }

    @Test
    void theOriginalsOfAStartThatDidNotFinishArriveAtTheNextStartAndNotAfterOneThatFinished() throws Exception {
        installedBeforeTheOriginals();
        Path unannounced = folder.resolve(Catalog.UNANNOUNCED);
        assertThat(unannounced).doesNotExist();

        assertThat(jar().arrivedOriginals()).containsExactlyElementsOf(ORIGINALS);

        assertThat(Files.readAllLines(unannounced)).filteredOn(line -> !line.startsWith("#"))
            .containsExactlyElementsOf(ORIGINALS.stream().map(id -> id + ".yml").toList());
        log.clear();
        Catalog second = jar();
        assertThat(second.arrivedOriginals()).containsExactlyElementsOf(ORIGINALS);
        assertThat(log).noneMatch(line -> line.contains("default enchantment file"));
        assertThat(log).noneMatch(line -> line.startsWith("SEVERE") || line.startsWith("WARNING"));

        second.announced();

        assertThat(unannounced).doesNotExist();
        assertThat(second.arrivedOriginals()).containsExactlyElementsOf(ORIGINALS);
        assertThat(jar().arrivedOriginals()).isEmpty();
        assertThat(unannounced).doesNotExist();
        assertThat(log).noneMatch(line -> line.startsWith("SEVERE") || line.startsWith("WARNING"));
    }

    @Test
    void anOriginalDeletedOrSwitchedOffAfterAStartThatDidNotFinishDoesNotArrive() throws Exception {
        installedBeforeTheOriginals();
        jar();
        Files.delete(folder.resolve("enchantments").resolve("tremor.yml"));
        replaceIn(folder.resolve("enchantments").resolve("blackout.yml"), "max-level: 3\n",
            "enabled: false\nmax-level: 3\n");

        Catalog second = jar();

        assertThat(second.arrivedOriginals()).containsExactly("allure", "blood_pact", "cure", "double_catch",
            "ender_bane", "extinguish", "frenzy", "glass_breaker", "iron_stance", "last_stand", "lucky_catch",
            "nether_bane", "nightfall", "spiked_hook", "updraft");
        assertThat(folder.resolve("enchantments").resolve("tremor.yml")).doesNotExist();
    }

    @Test
    void aFileWrittenAtALaterStartJoinsThoseOfAStartThatDidNotFinish() throws Exception {
        Catalog.load(folder, CatalogTest::withStormguard, Fixtures.types(), new TestMaterials(), logger);
        Path unannounced = folder.resolve(Catalog.UNANNOUNCED);
        assertThat(Files.readAllLines(unannounced)).filteredOn(line -> !line.startsWith("#"))
            .containsExactly("stormguard.yml");

        Catalog catalog = Catalog.load(folder, name -> name.equals("enchantments/index.txt")
            ? new ByteArrayInputStream("stormguard.yml\nbash.yml\n".getBytes(StandardCharsets.UTF_8))
            : name.equals("enchantments/bash.yml")
                ? new ByteArrayInputStream(Fixtures.minimal("").getBytes(StandardCharsets.UTF_8))
                : withStormguard(name), Fixtures.types(), new TestMaterials(), logger);

        assertThat(Files.readAllLines(unannounced)).filteredOn(line -> !line.startsWith("#"))
            .containsExactly("bash.yml", "stormguard.yml");
        assertThat(catalog.arrivedOriginals()).isEmpty();
        catalog.announced();
        catalog.announced();
        assertThat(unannounced).doesNotExist();
        assertThat(log).noneMatch(line -> line.startsWith("SEVERE") || line.startsWith("WARNING"));
    }

    @Test
    void aStartThatWritesNoFileLeavesNoListOfUnannouncedFiles() throws Exception {
        enchantment("stormguard", Fixtures.VALID);

        Catalog catalog = catalog();

        assertThat(catalog.enchantments().ids()).containsExactly("stormguard");
        assertThat(folder.resolve(Catalog.UNANNOUNCED)).doesNotExist();
        catalog.announced();
        assertThat(log).noneMatch(line -> line.startsWith("SEVERE") || line.startsWith("WARNING"));
    }

    @Test
    void aListOfUnannouncedFilesThatCannotBeReadOrWrittenDoesNotStopTheStart() throws Exception {
        installedBeforeTheOriginals();
        Path unannounced = folder.resolve(Catalog.UNANNOUNCED);
        Files.write(unannounced, new byte[] {(byte) 0xC3, (byte) 0x28, '\n'});

        Catalog unread = jar();

        assertThat(unread.arrivedOriginals()).containsExactlyElementsOf(ORIGINALS);
        assertThat(log).filteredOn(line -> line.startsWith("WARNING")).singleElement().asString()
            .startsWith("WARNING " + Catalog.UNANNOUNCED + " could not be read, so it counts as empty: ");
        assertThat(log).noneMatch(line -> line.startsWith("SEVERE"));
        assertThat(Files.readAllLines(unannounced)).contains("tremor.yml");
    }

    @Test
    void aListOfUnannouncedFilesThatCannotBeWrittenLeavesTheOriginalsArrivedAtThatStart() throws Exception {
        installedBeforeTheOriginals();
        Files.createDirectories(folder.resolve(Catalog.UNANNOUNCED));

        Catalog catalog = jar();

        assertThat(catalog.arrivedOriginals()).containsExactlyElementsOf(ORIGINALS);
        assertThat(log).filteredOn(line -> line.startsWith("WARNING")).singleElement().asString()
            .startsWith("WARNING " + Catalog.UNANNOUNCED + " could not be written, so a start that does not finish"
                + " forgets the enchantment files it wrote: ");
        assertThat(log).noneMatch(line -> line.startsWith("SEVERE"));
        assertThat(Files.readAllLines(folder.resolve(Catalog.RECEIVED))).contains("tremor.yml");
    }

    @Test
    void aListOfUnannouncedFilesThatCannotBeDeletedIsNamedInAWarning() throws Exception {
        Catalog catalog = catalog();
        Path unannounced = folder.resolve(Catalog.UNANNOUNCED);
        Files.createDirectories(unannounced.resolve("kept"));
        log.clear();

        catalog.announced();

        assertThat(log).singleElement().asString().startsWith("WARNING " + Catalog.UNANNOUNCED
            + " could not be deleted, so the next start names the new enchantments again: ");
    }

    @Test
    void anOwnFileWithTheNameOfAnOriginalIsKeptAndDidNotArrive() throws Exception {
        installedBeforeTheOriginals();
        String own = jarText("enchantments/viper.yml");
        enchantment("tremor", own);

        Catalog catalog = jar();

        assertThat(folder.resolve("enchantments").resolve("tremor.yml")).hasContent(own);
        assertThat(catalog.enchantments().find("tremor").orElseThrow().categories())
            .doesNotContain(Originals.CATEGORY);
        assertThat(Files.readAllLines(folder.resolve(Catalog.RECEIVED))).contains("tremor.yml");
        assertThat(catalog.arrivedOriginals()).containsExactly("allure", "blackout", "blood_pact", "cure",
            "double_catch", "ender_bane", "extinguish", "frenzy", "glass_breaker", "iron_stance", "last_stand",
            "lucky_catch", "nether_bane", "nightfall", "spiked_hook", "updraft");
        assertThat(log).contains("INFO Wrote 16 default enchantment files.");
        assertThat(log).noneMatch(line -> line.startsWith("SEVERE") || line.startsWith("WARNING"));
    }

    /**
     * The groups.yml of the plugin jar without the block group glass and without the entity groups, as a server of
     * 0.5.0 kept it.
     */
    private static String groupsOf050() throws Exception {
        String text = ItemGroupsTest.shipped();
        int glass = text.indexOf("  # The blocks Glass Breaker breaks");
        assertThat(glass).isPositive();
        String withoutGlass = text.substring(0, glass) + text.substring(text.indexOf("\n\n", glass) + 1);
        int entities = withoutGlass.indexOf("\n# The mobs and other entities");
        assertThat(entities).isPositive();
        assertThat(withoutGlass.substring(entities)).doesNotContain("block-groups:");
        return withoutGlass.substring(0, entities + 1);
    }

    /**
     * The plugin jar of 0.5.0: none of the files of {@link #AFTER_050} in the index, no block group glass and no
     * entity groups.
     */
    private static InputStream jarOf050(String name) {
        try {
            if (name.equals("groups.yml")) {
                return new ByteArrayInputStream(groupsOf050().getBytes(StandardCharsets.UTF_8));
            }
            if (name.equals("enchantments/index.txt")) {
                return new ByteArrayInputStream(jarText(name).lines()
                    .filter(line -> !AFTER_050.contains(line.strip().replace(".yml", "")))
                    .collect(java.util.stream.Collectors.joining("\n", "", "\n")).getBytes(StandardCharsets.UTF_8));
            }
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
        return CatalogTest.class.getResourceAsStream("/" + name);
    }

    @Test
    void aServerOf050ReceivesTheNewFilesOnceWithTheDefaultGroupsAndKeepsItsGroupsFile() throws Exception {
        Catalog before = Catalog.load(folder, CatalogTest::jarOf050,
            ShippedTypes.of(ItemGroups.read(StrictYaml.parse(groupsOf050(), "groups.yml"), "groups.yml",
                new TestMaterials()).ids()), new TestMaterials(), logger);
        assertThat(AFTER_050).allSatisfy(id -> assertThat(before.enchantments().find(id)).as(id).isEmpty());
        assertThat(before.groups().blockIds()).doesNotContain("glass");
        assertThat(before.groups().entityIds()).isEmpty();
        before.announced();
        byte[] groups = Files.readAllBytes(folder.resolve("groups.yml"));
        assertThat(new String(groups, StandardCharsets.UTF_8)).isEqualTo(groupsOf050());
        int had = before.enchantments().size();
        log.clear();

        Catalog catalog = jar();

        assertThat(log).noneMatch(line -> line.startsWith("SEVERE") || line.startsWith("WARNING"));
        assertThat(log).containsOnlyOnce("INFO Wrote 9 default enchantment files.");
        assertThat(log).containsOnlyOnce("INFO groups.yml does not define the block groups glass; the plugin's"
            + " defaults are used.");
        assertThat(log).containsOnlyOnce(ENTITY_GROUPS_DEFAULTED);
        assertThat(catalog.arrivedOriginals()).containsExactlyElementsOf(AFTER_050);
        assertThat(catalog.enchantments().size()).isEqualTo(had + 9);
        for (String id : AFTER_050) {
            assertThat(catalog.enchantments().find(id).orElseThrow().enabled()).as(id).isTrue();
            String file = "enchantments/" + id + ".yml";
            assertThat(folder.resolve(file)).hasContent(jarText(file));
        }
        assertThat(catalog.groups().defaulted()).containsExactly("glass");
        assertThat(catalog.groups().blocks("glass")).hasSize(35).contains("glass", "tinted_glass", "glass_pane");
        assertThat(catalog.groups().defaultedEntities()).containsExactly(SHIPPED_ENTITY_GROUPS);
        assertThat(catalog.groups().entities("end_mobs")).contains("enderman", "ender_dragon");
        assertThat(Files.readAllBytes(folder.resolve("groups.yml"))).isEqualTo(groups);
        assertThat(catalog.validate()).isEmpty();
        assertThat(Files.readAllLines(folder.resolve(Catalog.RECEIVED)))
            .containsAll(AFTER_050.stream().map(id -> id + ".yml").toList());

        catalog.announced();
        Files.delete(folder.resolve("enchantments").resolve("allure.yml"));
        log.clear();
        Catalog later = jar();

        assertThat(folder.resolve("enchantments").resolve("allure.yml")).doesNotExist();
        assertThat(later.enchantments().find("allure")).isEmpty();
        assertThat(later.enchantments().find("ender_bane")).isPresent();
        assertThat(later.arrivedOriginals()).isEmpty();
        assertThat(log).noneMatch(line -> line.contains("default enchantment file"));
        assertThat(log).noneMatch(line -> line.startsWith("SEVERE") || line.startsWith("WARNING"));
    }

    @Test
    void anOwnCategoryWithTheIdOfThatOfTheOriginalsIsUsedAsWritten() throws Exception {
        installedBeforeTheOriginals();
        String own = CategoriesTest.withoutTheOriginals() + OWN_ORIGINALS_CATEGORY;
        Files.writeString(folder.resolve("categories.yml"), own);

        Catalog catalog = jar();

        assertThat(catalog.categories().find(Originals.CATEGORY).orElseThrow().cost()).isEqualTo(5);
        assertThat(catalog.categories().lostBook(Originals.CATEGORY)).contains(new Price(true, 5, "xp_levels"));
        assertThat(catalog.arrivedOriginals()).containsExactlyElementsOf(ORIGINALS);
        assertThat(folder.resolve("categories.yml")).hasContent(own);
        assertThat(log).noneMatch(line -> line.startsWith("SEVERE") || line.startsWith("WARNING"));
    }

    @Test
    void aReloadOfAServerFromBeforeTheOriginalsKeepsTheirCategoryUntilTheFileHasItsOwn() throws Exception {
        installedBeforeTheOriginals();
        Catalog catalog = jar();
        Category filled = catalog.categories().find(Originals.CATEGORY).orElseThrow();
        log.clear();

        assertThat(catalog.reload()).isTrue();

        assertThat(catalog.categories().find(Originals.CATEGORY)).contains(filled);
        assertThat(catalog.enchantments().ids()).containsAll(ORIGINALS);
        assertThat(catalog.arrivedOriginals()).containsExactlyElementsOf(ORIGINALS);
        assertThat(log).noneMatch(line -> line.startsWith("SEVERE") || line.startsWith("WARNING"));

        Files.writeString(folder.resolve("categories.yml"),
            CategoriesTest.withoutTheOriginals() + OWN_ORIGINALS_CATEGORY);
        assertThat(catalog.categoryIdsOnDisk()).containsExactly("common", "rare", "legendary", "mythical",
            "glintwork");
        assertThat(catalog.reload()).isTrue();
        assertThat(catalog.categories().find(Originals.CATEGORY).orElseThrow().cost()).isEqualTo(5);
        assertThat(catalog.enchantments().ids()).containsAll(ORIGINALS);
    }

    @Test
    void aCategoriesFileWithNoCategoryStillStopsTheLoadOfTheJar() throws Exception {
        installedBeforeTheOriginals();
        Files.writeString(folder.resolve("categories.yml"), "config-version: 1\ncategories: {}\n");

        assertThatThrownBy(this::jar).isInstanceOf(ConfigLoadException.class)
            .hasMessageContaining("categories.yml has errors");
        assertThat(log).singleElement().asString()
            .startsWith("SEVERE categories.yml: categories holds no category");
    }

    @Test
    void aServerWhoseCategoriesFileNamesNoneOfTheTiersStillLoadsTheOriginals() throws Exception {
        installedBeforeTheOriginals();
        Files.writeString(folder.resolve("categories.yml"), """
            config-version: 1
            categories:
              basic:
                rarity: 1
                cost: 10
                currency: xp_levels
                success: 100
                destroy: 0
                levels: 1
            """);

        Catalog catalog = jar();

        assertThat(catalog.categories().ids()).containsExactly("basic", "glintwork");
        assertThat(catalog.enchantments().ids()).containsExactlyInAnyOrderElementsOf(ORIGINALS);
        assertThat(catalog.arrivedOriginals()).containsExactlyElementsOf(ORIGINALS);
    }

    @Test
    void aFreshInstallReceivesTheOriginalsAndACategoriesFileThatHoldsTheirCategory() throws Exception {
        Catalog catalog = jar();

        assertThat(catalog.arrivedOriginals()).containsExactlyElementsOf(ORIGINALS);
        assertThat(Files.readString(folder.resolve("categories.yml"))).contains("\n  glintwork:\n");
        assertThat(catalog.enchantments().ids()).containsAll(ORIGINALS);
        assertThat(log).noneMatch(line -> line.startsWith("SEVERE") || line.startsWith("WARNING"));
        assertThatThrownBy(() -> catalog.arrivedOriginals().add("other"))
            .isInstanceOf(UnsupportedOperationException.class);
    }
}
