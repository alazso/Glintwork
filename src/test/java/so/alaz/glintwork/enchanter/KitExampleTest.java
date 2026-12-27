package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.logging.Logger;
import java.util.stream.Stream;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.ShippedTypes;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.config.YamlFolder;

/** The kit file the plugin jar ships, read through the real parser against the enchantment files the jar ships. */
class KitExampleTest {

    private static final String EXAMPLE = "kits/example.yml";

    @TempDir
    Path folder;

    private static Logger quiet() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        return logger;
    }

    private static InputStream shipped(String name) {
        return KitExampleTest.class.getResourceAsStream("/" + name);
    }

    /** The enchantments of the plugin jar, as its files and its {@code groups.yml} give them. */
    private static EnchantmentRegistry shippedCatalog() throws Exception {
        YamlConfiguration groups = StrictYaml.parse(KitFixtures.shipped("groups.yml"), "groups.yml");
        Set<String> groupIds = groups.getConfigurationSection("groups").getKeys(false);
        YamlConfiguration categories = StrictYaml.parse(KitFixtures.shipped("categories.yml"), "categories.yml");
        Set<String> entityGroupIds = groups.getConfigurationSection(ItemGroups.ENTITY_GROUPS).getKeys(false);
        DefinitionParser parser = new DefinitionParser(ShippedTypes.of(groupIds), () -> new Vocabulary(groupIds,
            ShippedTypes.BLOCK_GROUPS, categories.getConfigurationSection("categories").getKeys(false),
            entityGroupIds));
        List<EnchantmentDefinition> definitions = new ArrayList<>();
        for (String file : KitFixtures.shipped("enchantments/index.txt").lines().filter(line -> !line.isBlank())
            .toList()) {
            definitions.add(parser.parse(file.replace(".yml", ""), file,
                StrictYaml.parse(KitFixtures.shipped("enchantments/" + file), file)).entry());
        }
        return EnchantmentRegistry.of(definitions);
    }

    private static KitParser shippedParser() throws Exception {
        EnchantmentRegistry registry = shippedCatalog();
        ItemGroups groups = KitFixtures.groups();
        return new KitParser(KitFixtures.server(),
            new Eligibility(() -> registry, () -> groups, () -> EnchantSettings.DEFAULTS, line -> { }));
    }

    @Test
    void theShippedExampleLoadsWithoutAProblemAgainstTheShippedEnchantments() throws Exception {
        YamlFolder.Parsed<Kit> parsed = shippedParser().parse("example", "example.yml",
            StrictYaml.parse(KitFixtures.shipped(EXAMPLE), "example.yml"));
        Kit kit = parsed.entry();

        assertThat(parsed.problems()).isEmpty();
        assertThat(kit.enabled()).isFalse();
        assertThat(kit.order()).isZero();
        assertThat(kit.cooldown()).isEqualTo(Duration.ofHours(12));
        assertThat(kit.autoEquip()).isTrue();
        assertThat(kit.icon()).isEqualTo(new Kit.Icon("iron_chestplate", true, null, List.of()));
        assertThat(kit.items()).extracting(KitItem::material)
            .containsExactly("iron_helmet", "iron_chestplate", "iron_boots", "iron_sword", "bread");
        assertThat(kit.items().getFirst().enchantments()).containsExactly(
            new KitEnchant("minecraft:protection", true, 2, 2), new KitEnchant("minecraft:respiration", true, 1, 3),
            new KitEnchant("glowing", false, 0, 1));
        assertThat(kit.items().getFirst().trim()).isEqualTo(new KitItem.Trim("copper", "coast"));
        assertThat(kit.items().getFirst().flags()).containsExactly("hide_armor_trim");
        assertThat(kit.items().get(1).unbreakable()).isTrue();
        assertThat(kit.items().get(3).damage()).isEqualTo(40);
        assertThat(kit.items().get(4).amount()).isEqualTo(16);
        assertThat(kit.previewItems()).extracting(KitItem::material).containsExactly("enchanted_book");
        assertThat(kit.commands()).containsExactly("glintwork book gears 2 1 <player>");
        assertThat(kit.setAside()).isEmpty();
        assertThat(kit.slots()).isEqualTo(2);
    }

    @Test
    void theItemTextTheExampleNamesInACommentIsOneTheFixedServerReads() throws Exception {
        String text = KitFixtures.shipped(EXAMPLE);
        assertThat(text).contains("#   - item: '" + KitFixtures.POTION + "'");

        Kit kit = shippedParser().parse("potions", "potions.yml", StrictYaml.parse(
            KitFixtures.items("item: '" + KitFixtures.POTION + "'"), "potions.yml")).entry();
        assertThat(kit.items().getFirst().material()).isEqualTo("potion");
    }

    @Test
    void theExampleHasItsNameAndItsDescriptionInTheEnglishFile() throws Exception {
        YamlConfiguration english = StrictYaml.parse(KitFixtures.shipped("lang/en.yml"), "en.yml");

        assertThat(english.getString("kit.example.name")).isEqualTo("Scout Kit");
        assertThat(english.getStringList("kit.example.description")).containsExactly("Light armor for a first trip.");
    }

    @Test
    void theIndexNamesEveryKitFileOfTheJar() throws Exception {
        Path kits = Path.of(KitExampleTest.class.getResource("/kits/index.txt").toURI()).getParent();
        try (Stream<Path> files = Files.list(kits)) {
            assertThat(KitFixtures.shipped("kits/index.txt").lines().filter(line -> !line.isBlank()).toList())
                .containsExactlyElementsOf(files.map(file -> file.getFileName().toString())
                    .filter(name -> name.endsWith(".yml")).sorted().toList());
        }
    }

    @Test
    void theExampleSaysThatItIsSwitchedOffAndHowToTryIt() {
        String text = KitFixtures.shipped(EXAMPLE);

        assertThat(text).startsWith("# An example to learn from. It is switched off.")
            .contains("set enabled to true, run /glintwork reload, then /glintwork kits give example.")
            .contains("To claim it as a player would, give yourself glintwork.kit.example and click it in"
                + " /glintwork kits.")
            .contains("the file name is the id of the kit")
            .contains("kit.<id>.name and kit.<id>.description")
            .contains("/glintwork validate names it")
            .contains("All of it has to fit, or nothing is given and no wait starts.")
            .contains("A worn piece is never replaced");
        assertThat(text.lines()).allSatisfy(line -> assertThat(line.length()).isLessThanOrEqualTo(120));
    }

    @Test
    void theFirstStartWritesTheExampleAndRecordsIt() throws Exception {
        Path kits = KitLoader.writeShipped(folder, KitExampleTest::shipped, quiet());

        assertThat(kits).isEqualTo(folder.resolve("kits"));
        assertThat(Files.readString(kits.resolve("example.yml"))).isEqualTo(KitFixtures.shipped(EXAMPLE));
        assertThat(Files.readAllLines(folder.resolve("received-kits.txt"))).containsExactly(
            "# The kit files this server received, from the jar or from an import. Each is written once, so a file you",
            "# delete stays deleted. Remove a line to get that file back at the next start or the next import.",
            "example.yml");
        assertThat(kits.resolve("index.txt")).doesNotExist();
    }

    @Test
    void aDeletedExampleStaysDeleted() throws Exception {
        Path kits = KitLoader.writeShipped(folder, KitExampleTest::shipped, quiet());
        Files.delete(kits.resolve("example.yml"));

        KitLoader.writeShipped(folder, KitExampleTest::shipped, quiet());

        assertThat(kits.resolve("example.yml")).doesNotExist();
    }

    @Test
    void anExampleTheOwnerChangedIsNeverReplaced() throws Exception {
        Files.createDirectories(folder.resolve("kits"));
        Files.writeString(folder.resolve("kits/example.yml"), "my own\n");

        KitLoader.writeShipped(folder, KitExampleTest::shipped, quiet());
        KitLoader.writeShipped(folder, KitExampleTest::shipped, quiet());

        assertThat(Files.readString(folder.resolve("kits/example.yml"))).isEqualTo("my own\n");
        assertThat(Files.readString(folder.resolve("received-kits.txt"))).contains("example.yml");
    }

    @Test
    void aLineTakenOutOfTheRecordBringsTheFileBack() throws Exception {
        Path kits = KitLoader.writeShipped(folder, KitExampleTest::shipped, quiet());
        Files.delete(kits.resolve("example.yml"));
        Files.delete(folder.resolve("received-kits.txt"));

        KitLoader.writeShipped(folder, KitExampleTest::shipped, quiet());

        assertThat(kits.resolve("example.yml")).exists();
    }

    @Test
    void aJarWithoutKitFilesWritesNothingButTheFolder() {
        Path kits = KitLoader.writeShipped(folder, name -> null, quiet());

        assertThat(kits).isEmptyDirectory();
        assertThat(folder.resolve("received-kits.txt")).doesNotExist();
    }

    @Test
    void aFolderThatCannotBeMadeStopsNothing() throws Exception {
        Files.writeString(folder.resolve("kits"), "a file where the folder goes");
        List<String> log = new ArrayList<>();
        Logger logger = quiet();
        logger.addHandler(new java.util.logging.Handler() {
            @Override
            public void publish(java.util.logging.LogRecord record) {
                log.add(record.getLevel() + " " + record.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });

        KitLoader.writeShipped(folder, name -> new ByteArrayInputStream("example.yml\n".getBytes(
            StandardCharsets.UTF_8)), logger);

        assertThat(log).singleElement().asString().startsWith("WARNING The default kit files could not be written: ");
    }

    @Test
    void theExampleLoadsThroughTheStoreAsAKitThatIsNotShown() throws Exception {
        Path kits = KitLoader.writeShipped(folder, KitExampleTest::shipped, quiet());

        KitStore store = KitStore.load(new KitLoader(kits, shippedParser(), quiet()), quiet());

        assertThat(store.validate(KitFixtures.eligibility(shippedCatalog()))).isEmpty();
        assertThat(store.get().keySet()).containsExactly("example");
        assertThat(store.shown()).isEmpty();
    }
}
