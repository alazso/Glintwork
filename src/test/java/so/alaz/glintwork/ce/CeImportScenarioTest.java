package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;
import java.util.logging.Logger;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import so.alaz.glintwork.config.DustSettings;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.config.LoreSettings;
import so.alaz.glintwork.config.Settings;
import so.alaz.glintwork.config.ShopItem;
import so.alaz.glintwork.config.TinkererFile;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.IntRange;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.Price;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.enchanter.MysteryDustOpen;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.enchanter.ShopOffer;
import so.alaz.glintwork.enchanter.ShopOffers;
import so.alaz.glintwork.enchanter.TinkererPayout;
import so.alaz.glintwork.engine.ShippedTypes;
import so.alaz.glintwork.gui.ShopFile;
import so.alaz.glintwork.gui.ShopKind;
import so.alaz.glintwork.info.InfoDetail;
import so.alaz.glintwork.info.InfoText;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.Dust;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.LoreLines;
import so.alaz.glintwork.item.Verdict;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.platform.ImportReport;
import so.alaz.taffy.platform.Messages;
import so.alaz.taffy.platform.Scheduler;

/** What players see after an import, on a data folder as a server has it. */
class CeImportScenarioTest {

    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final String CARRIED = ". The cost comes with money, the currency CrazyEnchantments charged it in.";
    private static final String DESCRIPTION = "Poisons whoever you strike, for longer with each level of the book.";
    private static final String RENAMED = """
        Enchantments:
          Viper:
            Name: '&cVenom'
            Info:
              Name: '&e&lVenom &7(&bI-&bIII&7)'
              Description:
                - '&7Poisons whoever you strike,'
                - '&7for longer with each level of the book.'
                - ''
                - '&6Found in:'
                - '&7 - &a&l&nCommon'
        """;

    private final CeAliases aliases = CeAliases.load();
    private final CeDefaults defaults = CeDefaults.load();
    private final EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(
        definition("viper", "sword", "common", "rare", "legendary"), definition("glowing", "helmet", "common"),
        definition("hulk", "armor", "common")));

    @TempDir
    Path plugins;
    private Path source;
    private Path data;
    private Categories categories;

    private static EnchantmentDefinition definition(String id, String group, String... categories) {
        return new EnchantmentDefinition(id, true, 3, Set.of(group), Set.of(), Set.of(categories), Set.of(),
            List.of(), List.of(), null);
    }

    @BeforeEach
    void folders() throws Exception {
        source = Files.createDirectories(plugins.resolve("CrazyEnchantments"));
        data = plugins.resolve("Glintwork");
        Files.createDirectories(data.resolve("lang"));
        Files.createDirectories(data.resolve("enchantments"));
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
        try (InputStream stream = getClass().getResourceAsStream("/categories.yml")) {
            categories = Categories.read(
                StrictYaml.parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8), "categories.yml"),
                "categories.yml");
        }
    }

    private ImportReport apply(String locale) {
        return new CeImporter(source, data, new CeEnchantmentImport(aliases, defaults, Set::of, Set::of),
            new CeTextImport(aliases, defaults), new CeGroupImport(defaults, new TestMaterials()),
            new CeConfigImport(CeConfigFixture.DEFAULTS, CeConfigFixture.MATERIAL), CeFilesFixture.files(),
            () -> locale, () -> false, mock(Scheduler.class)).work(false);
    }

    private void types(Consumer<Map<String, List<String>>> edit) throws IOException {
        Files.writeString(source.resolve("Enchantment-Types.yml"),
            CeGroupImportTest.types(defaults, edit).saveToString());
    }

    private Messages messages(String locale) {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        return Messages.load(data, () -> getClass().getResourceAsStream("/lang/en.yml"), logger, locale, false);
    }

    private LoreLines lore(Messages messages) {
        return new LoreLines(() -> registry, () -> categories, messages, () -> LoreSettings.DEFAULTS);
    }

    private Eligibility eligibility() throws IOException {
        ItemGroups groups = GroupsEditTest.groups(Files.readString(data.resolve("groups.yml")));
        return new Eligibility(() -> registry, () -> groups,
            () -> new EnchantSettings(2, Integer.MAX_VALUE, false, false, false), line -> { });
    }

    private static Verdict.Reason book(Eligibility eligibility, String enchantment, String material) {
        return eligibility.check(new Eligibility.Request(enchantment, 1, ItemState.EMPTY, material, 0,
            Applicant.of("Alex", permission -> false))).reason();
    }

    private static TextColor color(Component line) {
        TextColor own = line.color();
        return own != null ? own : line.children().stream().map(CeImportScenarioTest::color)
            .filter(Objects::nonNull).findFirst().orElse(null);
    }

    private static TagResolver[] bookTags(Messages messages, int level) {
        return new TagResolver[] {
            Placeholder.component("name", messages.render((Locale) null, "enchant.viper.name")),
            Placeholder.unparsed("level", "I".repeat(level)),
            Placeholder.unparsed("success", "50"),
            Placeholder.unparsed("destroy", "10"),
            Placeholder.component("description", messages.render((Locale) null, "enchant.viper.description")),
        };
    }

    @Test
    void aRenamedEnchantmentShowsItsNewNameOnItemsBooksAndInTheInfo() throws IOException {
        Files.writeString(source.resolve("Enchantments.yml"), RENAMED);

        ImportReport report = apply("en");

        assertThat(report.imported()).containsExactly("viper: name Viper to Venom",
            "viper: description to " + DESCRIPTION);
        assertThat(report.warnings()).contains(
            "The colours of these names are not imported. Glintwork colours a name by its category: viper.");
        Messages messages = messages("en");
        Component line = lore(messages).render(ItemState.EMPTY.with("viper", 2)).getFirst();
        assertThat(PLAIN.serialize(line)).isEqualTo("Venom II");
        assertThat(color(line)).isEqualTo(categories.rarest(Set.of("common", "rare", "legendary")).orElseThrow()
            .color());
        Component book = messages.render((Locale) null, "book.name", bookTags(messages, 2));
        assertThat(PLAIN.serialize(book)).isEqualTo("Venom II");
        assertThat(color(book)).isEqualTo(NamedTextColor.YELLOW);
        assertThat(new InfoText(messages).plainName(null, "viper").toLowerCase(Locale.ROOT)).contains("venom");
    }

    @Test
    void aPrefixTagInANameOrADescriptionShowsAsTheOwnerWroteIt() throws IOException {
        Files.writeString(data.resolve("lang/en.yml"), CeTextImportTest.shipped() + "prefix: \"<red>[GW]\"\n");
        Files.writeString(source.resolve("Enchantments.yml"), """
            Enchantments:
              Viper:
                Name: '&cA <prefix> B'
                Info:
                  Description:
                    - '&7Bites <PREFIX> hard'
            """);

        ImportReport report = apply("en");

        assertThat(report.imported()).hasSize(2);
        Messages messages = messages("en");
        assertThat(PLAIN.serialize(messages.render((Locale) null, "enchant.viper.name"))).isEqualTo("A <prefix> B");
        assertThat(PLAIN.serialize(messages.render((Locale) null, "enchant.viper.description")))
            .isEqualTo("Bites <PREFIX> hard");
        assertThat(PLAIN.serialize(lore(messages).render(ItemState.EMPTY.with("viper", 2)).getFirst()))
            .isEqualTo("A <prefix> B II");
    }

    @Test
    void aRewrittenDescriptionIsOneGrayLineOnABookAndWrappedInTheInfoMenu() throws IOException {
        Files.writeString(source.resolve("Enchantments.yml"), RENAMED);

        apply("en");

        Messages messages = messages("en");
        List<Component> lore = messages.lines(null, "book.lore", bookTags(messages, 1));
        assertThat(lore.stream().map(PLAIN::serialize)).containsOnlyOnce(DESCRIPTION)
            .noneMatch(text -> text.contains("Found in"));
        Component shown = lore.stream().filter(text -> PLAIN.serialize(text).equals(DESCRIPTION)).findFirst()
            .orElseThrow();
        assertThat(color(shown)).isEqualTo(NamedTextColor.GRAY);
        List<String> info = new InfoText(messages).lines(null, new InfoDetail("viper", 3, List.of("sword"),
            List.of(), List.of(), List.of(), false), InfoText.WIDTH).stream().map(PLAIN::serialize).toList();
        assertThat(info).allSatisfy(text -> assertThat(text.length()).isLessThanOrEqualTo(InfoText.WIDTH))
            .noneMatch(text -> text.contains("Common") || text.contains("&"));
        assertThat(String.join(" ", info)).contains("Poisons whoever you strike, for longer");
    }

    @Test
    void anItemWithTheLoreLineOfCrazyEnchantmentsGetsOneLineOfGlintwork() throws IOException {
        Files.writeString(source.resolve("Enchantments.yml"), RENAMED);
        apply("en");
        List<Exception> failures = new ArrayList<>();
        CeItemFormat format = new CeItemFormat(aliases, () -> true, CeLore.load(aliases, source, failures::add));
        Component signed = Component.text("Signed by Steve");
        ItemState held = ItemState.EMPTY.with("viper", 2);

        List<Component> kept = format.withoutLore(List.of(Component.text("\u00a7cVenom II"), signed), held, held,
            held);

        assertThat(failures).isEmpty();
        assertThat(kept).containsExactly(signed);
        List<Component> shown = new ArrayList<>(lore(messages("en")).render(held));
        shown.addAll(kept);
        assertThat(shown.stream().map(PLAIN::serialize)).containsExactly("Venom II", "Signed by Steve");
    }

    @Test
    void theNameLandsInTheLanguageFileOfTheDefaultLocale() throws IOException {
        Files.writeString(source.resolve("Enchantments.yml"), RENAMED);
        Files.writeString(data.resolve("lang/de.yml"), "enchant:\n  viper:\n    name: \"Viper\"\n");
        String english = Files.readString(data.resolve("lang/en.yml"));

        ImportReport report = apply("de");

        assertThat(report.imported()).containsExactly("viper: name Viper to Venom",
            "viper: description to " + DESCRIPTION);
        assertThat(report.warnings()).contains("Names and descriptions are written to lang/de.yml. The other files in"
            + " lang keep their own texts for these enchantments.");
        assertThat(Files.readString(data.resolve("lang/en.yml"))).isEqualTo(english);
        assertThat(Files.readString(data.resolve("lang/de.yml"))).isEqualTo("enchant:\n  viper:\n"
            + "    name: \"Venom\"\nenchant.viper.description: \"" + DESCRIPTION + "\"\n");
        Messages german = messages("de");
        assertThat(PLAIN.serialize(lore(german).render(ItemState.EMPTY.with("viper", 2)).getFirst()))
            .isEqualTo("Venom II");
        assertThat(PLAIN.serialize(german.render((Locale) null, "enchant.viper.description")))
            .isEqualTo(DESCRIPTION);
    }

    @Test
    void aDefaultLocaleWithoutALanguageFileImportsNoText() throws IOException {
        Files.writeString(source.resolve("Enchantments.yml"), RENAMED);
        String english = Files.readString(data.resolve("lang/en.yml"));

        ImportReport report = apply("de");

        assertThat(report.skipped()).containsExactly("lang/de.yml does not exist, so no name or description is"
            + " imported. Create it, or set locale.default to a language that has a file in lang, then import again.");
        assertThat(report.imported()).isEmpty();
        assertThat(Files.readString(data.resolve("lang/en.yml"))).isEqualTo(english);
        assertThat(Files.exists(data.resolve("lang/de.yml"))).isFalse();
    }

    @Test
    void aCarvedPumpkinAddedToHelmetTakesHelmetBooksOnly() throws IOException {
        types(lists -> lists.get("Helmet").add("CARVED_PUMPKIN"));

        apply("en");

        Eligibility eligibility = eligibility();
        assertThat(book(eligibility, "glowing", "carved_pumpkin")).isEqualTo(Verdict.Reason.NONE);
        assertThat(book(eligibility, "hulk", "carved_pumpkin")).isEqualTo(Verdict.Reason.ITEM);
        assertThat(book(eligibility, "glowing", "copper_helmet")).isEqualTo(Verdict.Reason.NONE);
        assertThat(book(eligibility, "hulk", "copper_helmet")).isEqualTo(Verdict.Reason.NONE);
        assertThat(book(eligibility, "hulk", "diamond_chestplate")).isEqualTo(Verdict.Reason.NONE);
    }

    @Test
    void aLeatherHelmetTakenOutOfHelmetStillTakesArmorBooks() throws IOException {
        types(lists -> lists.get("Helmet").remove("LEATHER_HELMET"));

        apply("en");

        Eligibility eligibility = eligibility();
        assertThat(book(eligibility, "glowing", "leather_helmet")).isEqualTo(Verdict.Reason.ITEM);
        assertThat(book(eligibility, "hulk", "leather_helmet")).isEqualTo(Verdict.Reason.NONE);
        assertThat(book(eligibility, "glowing", "iron_helmet")).isEqualTo(Verdict.Reason.NONE);
    }

    private void settings(Consumer<YamlConfiguration> edit) throws IOException {
        YamlConfiguration yaml = CeConfigFixture.source();
        edit.accept(yaml);
        Files.writeString(source.resolve("config.yml"), yaml.saveToString());
    }

    private Categories categoriesOnDisk() throws Exception {
        return Categories.read(StrictYaml.parse(Files.readString(data.resolve("categories.yml")), "categories.yml"),
            "categories.yml");
    }

    private Settings settingsOnDisk() throws Exception {
        return Settings.read(StrictYaml.parse(Files.readString(data.resolve("config.yml")), "config.yml"),
            "config.yml");
    }

    private static List<String> comments(String text) {
        return text.lines().filter(line -> line.strip().startsWith("#")).toList();
    }

    @Test
    void aServerThatSellsCommonBooksFor35LevelsWithALimitOf5KeepsBoth() throws Exception {
        settings(yaml -> {
            yaml.set("Categories.Common.Cost", 35);
            yaml.set("Settings.EnchantmentOptions.Limit.Default-Limit", 5);
        });
        String categoriesBefore = Files.readString(data.resolve("categories.yml"));
        String configBefore = Files.readString(data.resolve("config.yml"));

        ImportReport report = apply("en");

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly("categories.yml: common cost 20 xp_levels to 35 xp_levels",
            "config.yml: enchanting.limit 10 to 5",
            "config.yml: enchanting.base-limit 8 to 5, so that enchanting.limit 5 holds");
        assertThat(categoriesOnDisk().find("common").orElseThrow().cost()).isEqualTo(35);
        assertThat(categoriesOnDisk().find("rare").orElseThrow().cost()).isEqualTo(40);
        Settings settings = settingsOnDisk();
        assertThat(settings.enchant().limit()).isEqualTo(5);
        assertThat(settings.enchant().baseLimit()).isEqualTo(5);
        assertThat(comments(Files.readString(data.resolve("categories.yml")))).isEqualTo(comments(categoriesBefore));
        assertThat(comments(Files.readString(data.resolve("config.yml")))).isEqualTo(comments(configBefore));
        List<String> ids = List.of("one", "two", "three", "four", "five", "six");
        EnchantmentRegistry six = EnchantmentRegistry.of(ids.stream()
            .map(id -> definition(id, "sword", "common")).toList());
        ItemGroups groups = GroupsEditTest.groups(Files.readString(data.resolve("groups.yml")));
        Eligibility eligibility = new Eligibility(() -> six, () -> groups, settings::enchant, line -> { });
        ItemState sword = ItemState.EMPTY;
        for (String id : ids.subList(0, 4)) {
            sword = sword.with(id, 1);
        }
        Applicant alex = Applicant.of("Alex", permission -> false);
        assertThat(eligibility.check(new Eligibility.Request("five", 1, sword, "diamond_sword", 0, alex)).reason())
            .isEqualTo(Verdict.Reason.NONE);
        assertThat(eligibility.check(new Eligibility.Request("six", 1, sword.with("five", 1), "diamond_sword", 0,
            alex)).reason()).isEqualTo(Verdict.Reason.LIMIT);
    }

    @Test
    void aServerThatSoldLostBooksForLegendaryOnlyStillSellsThatOne() throws Exception {
        settings(yaml -> yaml.set("Categories.Legendary.LostBook.InGUI", true));

        ImportReport report = apply("en");

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).contains(
            "CrazyEnchantments sold the lost books of legendary for 3000 money. Glintwork keeps its own prices for"
                + " them: what their book costs, unless lost-book in categories.yml says otherwise.",
            "CrazyEnchantments did not sell the lost books of common, rare, mythical. Glintwork does. To match, add"
                + " lost-book: {enabled: false} to them in categories.yml.");
        Categories read = categoriesOnDisk();
        assertThat(read.lostBook("legendary")).contains(new Price(true, 60, "xp_levels"));
        assertThat(read.lostBook("common")).contains(new Price(true, 20, "xp_levels"));
        assertThat(read.find("legendary").orElseThrow().cost()).isEqualTo(60);
    }

    @Test
    void aCategoriesFileTheOwnerTunedKeepsItsFormAndStillLoads() throws Exception {
        String tuned = """
            # Our tiers. Do not touch without asking.
            config-version: 1

            categories:
              common:
                rarity: 1
                cost: 20 # cheap on purpose
                currency: xp_levels
                success:
                  # never below this
                  min: 40
                  max: 90
                destroy: {min: 0, max: 10}
                levels: {min: 1, max: 2}
                color: gray
                lost-book:
                  cost: 10
              rare:
                rarity: 2
                cost: 40
                currency: xp_levels
                success: {min: 35, max: 70}
                destroy: {min: 10, max: 25}
                levels: {min: 2, max: 3}
                color: aqua
              legendary: {rarity: 3, cost: 60, currency: xp_levels, success: 50, destroy: 15, levels: 3}
              mythical:
                rarity: 10
                cost: 120
                currency: xp_levels
                success: {min: 1, max: 15}
                destroy: {min: 20, max: 95}
                levels: {min: 1, max: 10}
                color: light_purple
            """;
        Files.writeString(data.resolve("categories.yml"), tuned);
        settings(yaml -> {
            yaml.set("Categories.Common.Cost", 25);
            yaml.set("Categories.Common.EnchOptions.SuccessPercent.Min", 30);
            yaml.set("Categories.Common.LostBook.Cost", 1200);
            yaml.set("Categories.Rare.Rarity", 4);
            yaml.set("Categories.Legendary.Cost", 75);
        });

        ImportReport report = apply("en");

        assertThat(report.imported()).containsExactly("categories.yml: common cost 20 xp_levels to 25 xp_levels",
            "categories.yml: common success {min: 40, max: 90} to {min: 30, max: 90}",
            "categories.yml: common lost-book {enabled: true, cost: 10, currency: xp_levels} to {enabled: true, cost:"
                + " 1200, currency: money}" + CARRIED, "categories.yml: rare rarity 2 to 4");
        assertThat(report.skipped()).containsExactly("categories.yml: categories.legendary.cost could not be set to"
            + " 75. The file writes it in a form the import does not change. Set it by hand.");
        String after = Files.readString(data.resolve("categories.yml"));
        assertThat(comments(after)).isEqualTo(comments(tuned));
        assertThat(after).contains("    cost: 25 # cheap on purpose\n", "      # never below this\n      min: 30\n",
            "  legendary: {rarity: 3, cost: 60, currency: xp_levels, success: 50, destroy: 15, levels: 3}\n");
        Categories read = categoriesOnDisk();
        assertThat(read.find("common").orElseThrow().success()).isEqualTo(new IntRange(30, 90));
        assertThat(read.lostBook("common")).contains(new Price(true, 1200, "money"));
        assertThat(read.find("rare").orElseThrow().rarity()).isEqualTo(4);
        assertThat(read.find("legendary").orElseThrow().cost()).isEqualTo(60);
    }

    @Test
    void valuesGlintworkDoesNotTakeGetALineAndTheOtherEditsAreWritten() throws Exception {
        settings(yaml -> {
            yaml.set("Categories.Common.Cost", -5);
            yaml.set("Categories.Common.Rarity", -1);
            yaml.set("Categories.Rare.Currency", "Gems");
            yaml.set("Categories.Legendary.EnchOptions.SuccessPercent.Min", 80);
            yaml.set("Categories.Legendary.EnchOptions.SuccessPercent.Max", 40);
            yaml.set("Categories.Mythical.EnchOptions.LvlRange.Max", 0);
            yaml.set("Settings.EnchantmentOptions.Limit.Default-Limit", 5000);
            yaml.set("Categories.Legendary.Cost", 75);
            yaml.set("Settings.EnchantmentOptions.Limit.Change-On-Fail", false);
        });

        ImportReport report = apply("en");

        String start = "config.yml of CrazyEnchantments: ";
        assertThat(report.skipped()).hasSize(6).allMatch(line -> line.startsWith(start)).satisfiesExactly(
            line -> assertThat(line).contains("Categories.Common.Cost -5 is not a whole number"),
            line -> assertThat(line).contains("Categories.Common.Rarity -1 is not a whole number"),
            line -> assertThat(line).contains("Categories.Rare.Currency Gems is no currency"),
            line -> assertThat(line).contains("Categories.Legendary.EnchOptions.SuccessPercent Min 80, Max 40 is not"),
            line -> assertThat(line).contains("Categories.Mythical.EnchOptions.LvlRange Min 1, Max 0 is not a range"),
            line -> assertThat(line).contains("Limit.Default-Limit 5000 is not a whole number from 0 to 1000"));
        assertThat(report.imported()).containsExactly("categories.yml: legendary cost 60 xp_levels to 75 xp_levels",
            "config.yml: books.fail-takes-slot true to false");
        Categories read = categoriesOnDisk();
        assertThat(read.find("legendary").orElseThrow().cost()).isEqualTo(75);
        assertThat(read.find("common").orElseThrow().cost()).isEqualTo(20);
        assertThat(read.find("rare").orElseThrow().currency()).isEqualTo("xp_levels");
        assertThat(read.find("mythical").orElseThrow().levels()).isEqualTo(new IntRange(1, 10));
        Settings settings = settingsOnDisk();
        assertThat(settings.books().failTakesSlot()).isFalse();
        assertThat(settings.enchant().limit()).isEqualTo(10);
    }

    private void tinker(Consumer<YamlConfiguration> edit) throws IOException {
        YamlConfiguration yaml = CeConfigFixture.source(CeKeys.TINKER);
        edit.accept(yaml);
        Files.writeString(source.resolve("Tinker.yml"), yaml.saveToString());
    }

    /** Writes the default block list of CrazyEnchantments after {@code edit} changed it. */
    private void blockList(Consumer<List<String>> edit) throws IOException {
        List<String> names = new ArrayList<>(List.of(CeConfigFixture.DEFAULTS.of(CeKeys.BLOCKS, "Block-List")
            .orElseThrow().split(",")));
        edit.accept(names);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("Block-List", names);
        Files.writeString(source.resolve("BlockList.yml"), yaml.saveToString());
    }

    private TinkererFile tinkererOnDisk() throws Exception {
        return TinkererFile.read(StrictYaml.parse(Files.readString(data.resolve("tinkerer.yml")), TinkererFile.NAME),
            TinkererFile.NAME);
    }

    /** The groups of the data folder as the plugin loads them on a server where an item is not always a block. */
    private ItemGroups groupsOnDisk() throws Exception {
        return ItemGroups.read(StrictYaml.parse(Files.readString(data.resolve("groups.yml")), "groups.yml"),
            "groups.yml", new TestBlocks(), StrictYaml.parse(GroupsEditTest.shipped(), "groups.yml"));
    }

    private static TinkererPayout.Appraisal sell(TinkererFile rates, String enchantment, int level) {
        return TinkererPayout.appraise(new TinkererPayout.Item(TinkererPayout.Kind.ITEM,
            Map.of(enchantment, level), 1), rates);
    }

    /** Every file of the data folder with its text. */
    private TreeMap<String, String> dataFiles() throws IOException {
        TreeMap<String, String> files = new TreeMap<>();
        try (Stream<Path> paths = Files.walk(data)) {
            for (Path file : paths.filter(Files::isRegularFile).toList()) {
                files.put(data.relativize(file).toString().replace('\\', '/'), Files.readString(file));
            }
        }
        return files;
    }

    @Test
    void aServerThatPaid50PlusTwoPerLevelForSharpnessStillDoes() throws Exception {
        tinker(yaml -> yaml.set("Tinker.Vanilla-Enchantments.DAMAGE_ALL", "50, 2"));

        ImportReport report = apply("en");

        assertThat(report.imported())
            .containsExactly("tinkerer.yml: items.enchantments.minecraft:sharpness none to {base: 50, per-level: 2}");
        assertThat(report.skipped()).isEmpty();
        TinkererFile rates = tinkererOnDisk();
        assertThat(sell(rates, "minecraft:sharpness", 1))
            .isEqualTo(new TinkererPayout.Appraisal(null, TinkererFile.Reward.XP_BOTTLE, 52));
        assertThat(sell(rates, "minecraft:sharpness", 5).amount()).isEqualTo(60);
        assertThat(sell(rates, "minecraft:looting", 3).amount()).isEqualTo(30);
        assertThat(TinkererPayout.appraise(new TinkererPayout.Item(TinkererPayout.Kind.ITEM,
            Map.of("minecraft:sharpness", 5, "minecraft:looting", 3), 1), rates).amount()).isEqualTo(90);
    }

    @Test
    void aServerThatPaid100ForAViperItemStillDoes() throws Exception {
        tinker(yaml -> yaml.set("Tinker.Crazy-Enchantments.Viper.Items", "100, 0"));

        ImportReport report = apply("en");

        assertThat(report.imported())
            .containsExactly("tinkerer.yml: items.enchantments.viper none to {base: 100, per-level: 0}");
        TinkererFile rates = tinkererOnDisk();
        assertThat(sell(rates, "viper", 1).amount()).isEqualTo(100);
        assertThat(sell(rates, "viper", 3).amount()).isEqualTo(100);
        assertThat(sell(rates, "glowing", 3).amount()).isEqualTo(30);
    }

    @Test
    void aServerThatPaidTheTinkererInMoneyStillDoes() throws Exception {
        tinker(yaml -> yaml.set("Settings.Currency", "Vault"));

        ImportReport report = apply("en");

        assertThat(report.imported()).containsExactly("tinkerer.yml: items.reward xp-bottle to currency");
        assertThat(report.warnings()).contains("A payout in money needs an economy plugin. See economy.provider in"
            + " config.yml.");
        TinkererFile rates = tinkererOnDisk();
        assertThat(rates.currency()).isEqualTo("money");
        assertThat(sell(rates, "minecraft:sharpness", 3))
            .isEqualTo(new TinkererPayout.Appraisal(null, TinkererFile.Reward.CURRENCY, 30));
        assertThat(rates.books().reward()).isEqualTo(TinkererFile.Reward.XP_BOTTLE);
    }

    @Test
    void aServerThatTookTntOffTheBlastListNoLongerBlastsIt() throws Exception {
        assertThat(groupsOnDisk().holdsBlock("blast_blocks", "obsidian")).isFalse();
        blockList(names -> names.remove("TNT"));

        ImportReport report = apply("en");

        assertThat(report.imported())
            .containsExactly("groups.yml: block-groups.blast_blocks is now the 107 blocks of Block-List");
        ItemGroups groups = groupsOnDisk();
        assertThat(groups.holdsBlock("blast_blocks", "tnt")).isFalse();
        assertThat(groups.holdsBlock("blast_blocks", "stone")).isTrue();
        assertThat(groups.holdsBlock("blast_blocks", "obsidian")).isTrue();
        assertThat(groups.blocks("ores")).hasSize(18);
        assertThat(groups.materials("helmet")).contains("leather_helmet");
    }

    @Test
    void aWallOfObsidianIsBlastedOnlyWhileTheListHoldsObsidian() throws Exception {
        blockList(names -> names.add("BEDROCK"));
        apply("en");
        assertThat(groupsOnDisk().holdsBlock("blast_blocks", "obsidian")).isTrue();
        assertThat(groupsOnDisk().holdsBlock("blast_blocks", "bedrock")).isTrue();

        blockList(names -> names.remove("OBSIDIAN"));
        ImportReport report = apply("en");

        assertThat(report.imported())
            .containsExactly("groups.yml: block-groups.blast_blocks is now the 107 blocks of Block-List");
        ItemGroups groups = groupsOnDisk();
        assertThat(groups.holdsBlock("blast_blocks", "obsidian")).isFalse();
        assertThat(groups.holdsBlock("blast_blocks", "bedrock")).isFalse();
        assertThat(groups.holdsBlock("blast_blocks", "stone")).isTrue();
    }

    @Test
    void aBuildOfStoneBricksIsNotBlastedAlthoughTheListNamesStoneBrick() throws Exception {
        blockList(names -> names.add("BEDROCK"));

        ImportReport report = apply("en");

        assertThat(report.warnings()).filteredOn(line -> line.startsWith("BlockList.yml")).singleElement().asString()
            .contains("STONE_BRICK, NETHER_BRICK, BROW_TERRACOTTA", "stone_bricks, nether_bricks, brown_terracotta");
        ItemGroups groups = groupsOnDisk();
        assertThat(groups.holdsBlock("blast_blocks", "stone_bricks")).isFalse();
        assertThat(groups.holdsBlock("blast_blocks", "nether_bricks")).isFalse();
        assertThat(groups.holdsBlock("blast_blocks", "brown_terracotta")).isFalse();
        assertThat(groups.holdsBlock("blast_blocks", "stone")).isTrue();
    }

    @Test
    void anOwnerWhoEditedNothingKeepsEveryFileOfGlintwork() throws Exception {
        settings(yaml -> { });
        tinker(yaml -> { });
        blockList(names -> { });
        Files.writeString(source.resolve("HeadMap.yml"), CeConfigFixture.source(CeKeys.HEADS).saveToString());
        Files.writeString(source.resolve("Messages.yml"), "Messages:\n  Prefix: '&8[&bCE&8]'\n");
        types(lists -> { });
        TreeMap<String, String> before = dataFiles();

        ImportReport report = apply("en");

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).filteredOn(line -> line.contains("Tinker.yml") || line.contains("BlockList.yml")
            || line.contains("HeadMap.yml") || line.contains("tinkerer.yml") || line.contains("groups.yml")).isEmpty();
        assertThat(report.warnings()).last().isEqualTo("Messages.yml of CrazyEnchantments is not imported. Glintwork"
            + " words its messages in the files of its lang folder.");
        assertThat(dataFiles()).isEqualTo(before);
    }

    @Test
    void aTinkererFileTheOwnerTunedKeepsItsCommentsAndStillLoads() throws Exception {
        String tuned = """
            # Our tinkerer. Ask before changing.
            config-version: 1
            currency: xp_levels # levels feel better
            mystery-dust-percent: 45

            books:
              reward: mystery-dust
              base: 1
              per-level: 1
              enchantments: {}

            items:
              reward: xp-bottle
              base: 5
              per-level: 15
              enchantments:
                # never pay for curses
                minecraft:binding_curse: 0
                minecraft:mending: 80 # rare
                viper: {base: 10, per-level: 5}
            """;
        Files.writeString(data.resolve("tinkerer.yml"), tuned);
        tinker(yaml -> {
            yaml.set("Settings.Currency", "Vault");
            yaml.set("Tinker.Vanilla-Enchantments.MENDING", "90, 5");
            yaml.set("Tinker.Vanilla-Enchantments.DAMAGE_ALL", "50, 2");
            yaml.set("Tinker.Crazy-Enchantments.Viper.Items", "0, 7");
            yaml.set("Tinker.Crazy-Enchantments.Viper.Book", "10, 5");
        });

        ImportReport report = apply("en");

        assertThat(report.imported()).containsExactly("tinkerer.yml: currency xp_levels to money",
            "tinkerer.yml: items.reward xp-bottle to currency",
            "tinkerer.yml: items.enchantments.minecraft:sharpness none to {base: 50, per-level: 2}",
            "tinkerer.yml: items.enchantments.minecraft:mending 80 to {base: 90, per-level: 5}",
            "tinkerer.yml: items.enchantments.viper {base: 10, per-level: 5} to 7");
        assertThat(report.skipped()).singleElement().asString().contains("the Book amounts of Viper");
        String after = Files.readString(data.resolve("tinkerer.yml"));
        assertThat(comments(after)).isEqualTo(comments(tuned));
        assertThat(after).isEqualTo(tuned.replace("currency: xp_levels # levels", "currency: money # levels")
            .replace("items:\n  reward: xp-bottle", "items:\n  reward: currency")
            .replace("minecraft:mending: 80 # rare", "minecraft:mending: {base: 90, per-level: 5} # rare")
            .replace("viper: {base: 10, per-level: 5}", "viper: 7")
            + "    minecraft:sharpness: {base: 50, per-level: 2}\n");
        TinkererFile rates = tinkererOnDisk();
        assertThat(rates.dustPercent()).isEqualTo(45);
        assertThat(rates.books()).isEqualTo(new TinkererFile.Rates(TinkererFile.Reward.MYSTERY_DUST, 1, 1, Map.of()));
        assertThat(sell(rates, "minecraft:mending", 1))
            .isEqualTo(new TinkererPayout.Appraisal(null, TinkererFile.Reward.CURRENCY, 5 + 90 + 5));
        assertThat(sell(rates, "viper", 2).amount()).isEqualTo(5 + 14);
        assertThat(apply("en").imported()).isEmpty();
        assertThat(Files.readString(data.resolve("tinkerer.yml"))).isEqualTo(after);
    }

    @Test
    void aServerThatSoldScramblersForMoneyStillDoes() throws Exception {
        settings(yaml -> {
            yaml.set("Settings.Scrambler.InGUI", true);
            yaml.set("Settings.Costs.Scrambler.Cost", 1200);
        });
        String before = Files.readString(data.resolve("config.yml"));

        ImportReport report = apply("en");

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly("config.yml: shop.items.scrambler {enabled: true, cost: 25,"
            + " currency: xp_levels} to {enabled: true, cost: 1200, currency: money}" + CARRIED);
        assertThat(report.warnings()).contains(
            "A price in money needs an economy plugin. See economy.provider in config.yml.",
            "CrazyEnchantments did not sell mystery-dust, transmog-scroll, slot-crystal, protection-crystal in its"
                + " shop. Glintwork does. To match, set enabled: false for them under shop.items in config.yml.");
        ShopOffers offers = ShopOffers.of(categoriesOnDisk(), registry, settingsOnDisk().shop());
        assertThat(offers.group("scrambler")).extracting(ShopOffers.Entry::offer)
            .containsExactly(new ShopOffer(ShopItem.SCRAMBLER, "", 0, new Price(true, 1200, "money")));
        assertThat(offers.group("scrolls")).extracting(ShopOffers.Entry::offer)
            .contains(new ShopOffer(ShopItem.TRANSMOG_SCROLL, "", 0, new Price(true, 5, "xp_levels")));
        String after = Files.readString(data.resolve("config.yml"));
        assertThat(comments(after)).isEqualTo(comments(before));
        assertThat(after).isEqualTo(before.replace("    scrambler: {enabled: true, cost: 25, currency: xp_levels}\n",
            "    scrambler: {enabled: true, cost: 1200, currency: money}\n"));
        try (Stream<Path> copies = Files.list(data.resolve("backups/import"))) {
            assertThat(copies.toList()).singleElement().satisfies(copy -> {
                assertThat(copy.getFileName().toString()).contains("config.yml");
                assertThat(Files.readString(copy)).isEqualTo(before);
            });
        }
    }

    @Test
    void aServerThatRaisedTheScramblerCostStillSellsIt() throws Exception {
        settings(yaml -> yaml.set("Settings.Costs.Scrambler.Cost", 1500));
        String before = Files.readString(data.resolve("config.yml"));

        ImportReport report = apply("en");

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly("config.yml: shop.items.scrambler {enabled: true, cost: 25,"
            + " currency: xp_levels} to {enabled: true, cost: 1500, currency: money}" + CARRIED);
        assertThat(report.warnings()).contains("A price in money needs an economy plugin. See economy.provider in"
            + " config.yml.", CeConfigFixture.UNSOLD_ITEMS);
        assertThat(Files.readString(data.resolve("config.yml"))).isEqualTo(before.replace(
            "    scrambler: {enabled: true, cost: 25, currency: xp_levels}\n",
            "    scrambler: {enabled: true, cost: 1500, currency: money}\n"));
        ShopOffers offers = ShopOffers.of(categoriesOnDisk(), registry, settingsOnDisk().shop());
        assertThat(offers.group("scrambler")).extracting(ShopOffers.Entry::offer)
            .containsExactly(new ShopOffer(ShopItem.SCRAMBLER, "", 0, new Price(true, 1500, "money")));
        TreeMap<String, String> after = dataFiles();

        assertThat(apply("en").imported()).isEmpty();
        assertThat(dataFiles()).isEqualTo(after);
    }

    @Test
    void aServerThatTookFailedDustOutOfMysteryDustNeverGivesIt() throws Exception {
        settings(yaml -> yaml.set("Settings.Dust.MysteryDust.Dust-Toggle.Failed", false));

        ImportReport report = apply("en");

        assertThat(report.imported()).containsExactly("config.yml: dust.mystery.failed 20 to 0");
        DustSettings dust = settingsOnDisk().dust();
        List<Dust.Kind> drawn = new ArrayList<>();
        for (int draw = 0; draw < dust.success() + dust.destroy() + dust.failed(); draw++) {
            drawn.add(MysteryDustOpen.draw(25, dust, ShopFixtures.scripted(draw, 0)).kind());
        }
        assertThat(drawn).doesNotContain(Dust.Kind.FAILED).contains(Dust.Kind.SUCCESS, Dust.Kind.DESTROY);
        assertThat(drawn.stream().filter(kind -> kind == Dust.Kind.SUCCESS).count() * 2).isEqualTo(drawn.size());
    }

    @Test
    void anOwnerWhoRewroteTheShopSectionKeepsItsForm() throws Exception {
        String tuned = "# Our server. Ask before you edit.\n" + CeConfigFixture.shipped("/config.yml")
            .replace("    white-scroll: {enabled: true, cost: 30, currency: xp_levels}\n", "    white-scroll:\n"
                + "      # the scroll everyone wants\n      enabled: true\n      cost: 30 # per scroll\n"
                + "      currency: xp_levels\n")
            .replace("    success: {min: 30, max: 70}\n", "    success: 50\n");
        Files.writeString(data.resolve("config.yml"), tuned);
        settings(yaml -> {
            yaml.set("Settings.Costs.WhiteScroll.Cost", 50);
            yaml.set("Settings.BlackScroll.SuccessChance.Max", 60);
        });

        ImportReport report = apply("en");

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly("config.yml: shop.items.white-scroll {enabled: true, cost: 30,"
            + " currency: xp_levels} to {enabled: true, cost: 50, currency: money}" + CARRIED,
            "config.yml: scrolls.black.success {min: 50, max: 50} to {min: 35, max: 60}");
        String after = Files.readString(data.resolve("config.yml"));
        assertThat(comments(after)).isEqualTo(comments(tuned));
        assertThat(after).startsWith("# Our server. Ask before you edit.\n").contains("    white-scroll:\n"
            + "      # the scroll everyone wants\n      enabled: true\n      cost: 50 # per scroll\n"
            + "      currency: money\n", "    success: {min: 35, max: 60}\n");
        Settings settings = settingsOnDisk();
        assertThat(settings.shop().items().get(ShopItem.WHITE_SCROLL).price()).isEqualTo(new Price(true, 50, "money"));
        assertThat(settings.scrolls().blackSuccess()).isEqualTo(new IntRange(35, 60));
        ImportReport again = apply("en");
        assertThat(again.imported()).isEmpty();
        assertThat(again.skipped()).isEmpty();
        assertThat(Files.readString(data.resolve("config.yml"))).isEqualTo(after);
    }

    @Test
    void valuesGlintworkDoesNotTakeLeaveTheShopAsItWas() throws Exception {
        settings(yaml -> {
            yaml.set("Settings.Costs.Scrambler.Cost", -5);
            yaml.set("Settings.Costs.WhiteScroll.Currency", "Gems");
            yaml.set("Settings.Dust.SuccessDust.PercentRange.Max", 20);
            yaml.set("Settings.Costs.BlackScroll.Cost", 700);
            yaml.set("Settings.Dust.MysteryDust.Dust-Toggle.Failed", false);
        });

        ImportReport report = apply("en");

        assertThat(report.skipped()).hasSize(3).allMatch(line -> line.endsWith(" in config.yml by hand."))
            .satisfiesExactly(
                line -> assertThat(line).contains("Settings.Dust.SuccessDust.PercentRange Min 2, Max 20 is not"),
                line -> assertThat(line).contains("Settings.Costs.WhiteScroll.Currency Gems is no currency"),
                line -> assertThat(line).contains("Settings.Costs.Scrambler.Cost -5 is not a whole number"));
        assertThat(report.imported()).containsExactly("config.yml: shop.items.black-scroll {enabled: true, cost: 30,"
            + " currency: xp_levels} to {enabled: true, cost: 700, currency: money}" + CARRIED,
            "config.yml: dust.mystery.failed 20 to 0");
        Settings settings = settingsOnDisk();
        Map<ShopItem, Price> prices = Map.of(ShopItem.SCRAMBLER, new Price(true, 25, "xp_levels"),
            ShopItem.WHITE_SCROLL, new Price(true, 30, "xp_levels"), ShopItem.BLACK_SCROLL,
            new Price(true, 700, "money"));
        prices.forEach((item, price) -> assertThat(settings.shop().items().get(item).price()).isEqualTo(price));
        assertThat(settings.shop().items().get(ShopItem.SUCCESS_DUST).percent()).isEqualTo(10);
        assertThat(settings.dust().failed()).isZero();
    }

    /** The tags a lost book of {@code category} gives its name and lore. */
    private TagResolver[] lostBookTags(Messages messages, String category) {
        Category found = categories.find(category).orElseThrow();
        return new TagResolver[] {Placeholder.component("category",
            messages.render((Locale) null, found.nameKey()).colorIfAbsent(found.color()))};
    }

    private static List<String> plain(List<Component> lines) {
        return lines.stream().map(PLAIN::serialize).toList();
    }

    /** Whether no text of {@code line} is shown in the italics an item gives its name and lore. */
    private static boolean upright(Component line) {
        return line.decoration(TextDecoration.ITALIC) == TextDecoration.State.FALSE
            || PLAIN.serialize(line.children(List.of())).isEmpty() && !line.children().isEmpty()
                && line.children().stream().allMatch(CeImportScenarioTest::upright);
    }

    @Test
    void aServerThatRenamedCommonSeesTheNewNameOnALostBook() throws Exception {
        settings(yaml -> yaml.set("Categories.Common.Name", "&a&lBasic"));

        ImportReport report = apply("en");

        assertThat(report.imported()).containsExactly("lang/en.yml: category.common.name Common to Basic");
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).contains("A category name takes the color of its category in categories.yml.");
        Messages messages = messages("en");
        Component name = messages.render((Locale) null, "lost-book.name", lostBookTags(messages, "common"));
        assertThat(PLAIN.serialize(name)).isEqualTo("Lost Basic book");
        assertThat(upright(name)).isTrue();
        assertThat(plain(messages.lines(null, "lost-book.lore", lostBookTags(messages, "common"))))
            .first().isEqualTo("Holds one random enchantment of the category Basic.");
        assertThat(PLAIN.serialize(messages.render((Locale) null, "lost-book.name",
            lostBookTags(messages, "rare")))).isEqualTo("Lost Rare book");
        assertThat(apply("en").imported()).isEmpty();
    }

    @Test
    void aServerThatRewroteTheLostBookLoreSeesItsLinesOnALostBook() throws Exception {
        settings(yaml -> yaml.set("Settings.LostBook.Lore", List.of("&7A dusty tome of the &l%category%&7 shelf.",
            "&7Nobody knows what <it> holds.", "", "&e&lRight click &7to find out, %Category% or not.")));

        ImportReport report = apply("en");

        assertThat(report.imported()).hasSize(1).first().asString().startsWith("lang/en.yml: lost-book.lore to ");
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).contains("Items made before the import keep the name and lore they have, and"
            + " do not stack with new ones.");
        Messages messages = messages("en");
        List<Component> lore = messages.lines(null, "lost-book.lore", lostBookTags(messages, "legendary"));
        assertThat(plain(lore)).containsExactly("A dusty tome of the Legendary shelf.",
            "Nobody knows what <it> holds.", "", "Right click to find out, Legendary or not.");
        assertThat(lore).filteredOn(line -> !PLAIN.serialize(line).isEmpty()).hasSize(3)
            .allMatch(CeImportScenarioTest::upright);
        assertThat(color(lore.getFirst())).isEqualTo(NamedTextColor.GRAY);
        assertThat(color(lore.get(1))).isEqualTo(NamedTextColor.DARK_GRAY);
        assertThat(PLAIN.serialize(messages.render((Locale) null, "lost-book.name",
            lostBookTags(messages, "legendary")))).isEqualTo("Lost Legendary book");
    }

    @Test
    void aServerThatRewroteTheBookLoreSeesRatesAndDescriptionOnABook() throws Exception {
        settings(yaml -> yaml.set("Settings.EnchantmentBookLore", List.of("&a%success_rate%% to work",
            "&c%destroy_rate%% to break", "", "&7%description%", "&7Drop it on gear, 100% safe in a {chest}")));

        ImportReport refused = apply("en");

        assertThat(refused.imported()).isEmpty();
        assertThat(refused.skipped()).containsExactly("config.yml of CrazyEnchantments: Settings.EnchantmentBookLore"
            + " holds {chest}, which Glintwork would read as a placeholder, so it is not imported. Set book.lore in"
            + " lang/en.yml by hand. <success> stands for %success_rate%. <destroy> stands for %destroy_rate%."
            + " <description> stands for %description%.");
        assertThat(Files.readString(data.resolve("lang/en.yml"))).isEqualTo(CeTextImportTest.shipped());

        settings(yaml -> yaml.set("Settings.EnchantmentBookLore", List.of("&a%success_rate%% to work",
            "&c%destroy_rate%% to break", "", "&7%description%", "&7Drop it on gear, 100% safe in a chest")));
        ImportReport report = apply("en");

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).hasSize(1);
        Messages messages = messages("en");
        List<Component> lore = messages.lines(null, "book.lore", bookTags(messages, 2));
        assertThat(plain(lore)).containsExactly("50% to work", "10% to break", "",
            PLAIN.serialize(messages.render((Locale) null, "enchant.viper.description")),
            "Drop it on gear, 100% safe in a chest");
        assertThat(lore).filteredOn(line -> !PLAIN.serialize(line).isEmpty()).allMatch(CeImportScenarioTest::upright);
        assertThat(color(lore.getFirst())).isEqualTo(NamedTextColor.GREEN);
        assertThat(color(lore.get(1))).isEqualTo(NamedTextColor.RED);
        assertThat(color(lore.getLast())).isEqualTo(NamedTextColor.DARK_GRAY);
        assertThat(PLAIN.serialize(messages.render((Locale) null, "book.name", bookTags(messages, 2))))
            .isEqualTo("Viper II");
    }

    @Test
    void aServerThatRenamedTheBottleSeesTheNameOnANewBottle() throws Exception {
        tinker(yaml -> {
            yaml.set("Settings.BottleOptions.Name", "&a&lXP Flask");
            yaml.set("Settings.BottleOptions.Lore", List.of("&7Holds &a%total% &7XP", "&7Drink up"));
            yaml.set("Settings.GUIName", "&8Scrap dealer");
        });

        ImportReport report = apply("en");

        assertThat(report.imported()).containsExactly("lang/en.yml: gui.tinkerer.title Tinkerer to Scrap dealer",
            "lang/en.yml: xp-bottle.name <!italic><green>Bottle of experience to <!italic><green>XP Flask",
            "lang/en.yml: xp-bottle.lore to <!italic><gold>Holds <points> XP | <!italic><dark_gray>Drink up");
        assertThat(report.skipped()).isEmpty();
        Messages messages = messages("en");
        TagResolver points = Placeholder.unparsed("points", "120");
        Component name = messages.render((Locale) null, "xp-bottle.name", points);
        assertThat(PLAIN.serialize(name)).isEqualTo("XP Flask");
        assertThat(color(name)).isEqualTo(NamedTextColor.GREEN);
        assertThat(upright(name)).isTrue();
        assertThat(plain(messages.lines(null, "xp-bottle.lore", points))).containsExactly("Holds 120 XP", "Drink up");
        assertThat(PLAIN.serialize(messages.render((Locale) null, "gui.tinkerer.title"))).isEqualTo("Scrap dealer");
        assertThat(PLAIN.serialize(messages.render((Locale) null, "xp-bottle.redeemed", points)))
            .isEqualTo("You drank 120 experience points.");
        assertThat(tinkererOnDisk().items().reward()).isEqualTo(TinkererFile.Reward.XP_BOTTLE);
    }

    @Test
    void aLanguageFileTheOwnerTunedKeepsItsCommentsAndStillLoads() throws Exception {
        String tuned = CeTextImportTest.shipped()
            .replace("lost-book:\n  name: \"<!italic><yellow>Lost <category> book\"\n",
                "lost-book:\n  # ours\n  name: \"<!italic><gold><bold>Lost <category> book\" # keep gold\n")
            .replace("    - \"<!italic><gray>Holds one random enchantment of the category <category>.\"\n",
                "    # the first line names the category\n"
                + "    - '<!italic><aqua>Holds one random enchantment of the category <category>.' # aqua\n\n")
            .replace("  count: \"<!italic><gray> [<count>]\"", "  count: \"<!italic><gray> [<count>]\"  # suffix");
        assertThat(comments(tuned)).hasSize(comments(CeTextImportTest.shipped()).size() + 2);
        Files.writeString(data.resolve("lang/en.yml"), tuned);
        settings(yaml -> {
            yaml.set("Settings.LostBook.Name", "&e%category% mystery book");
            yaml.set("Settings.LostBook.Lore", List.of("&7One enchantment of %category%.", "&7Open it.",
                "&7Good luck."));
            yaml.set("Settings.TransmogScroll.Amount-of-Enchantments", " &8<%amount%>");
        });

        ImportReport report = apply("en");

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly(
            "lang/en.yml: lost-book.name <!italic><gold><bold>Lost <category> book to"
                + " <!italic><gold><bold><category> mystery book",
            "lang/en.yml: lost-book.lore to <!italic><aqua>One enchantment of <category>. |"
                + " <!italic><dark_gray>Open it. | <!italic><dark_gray>Good luck.",
            "lang/en.yml: lore.count <!italic><gray> [<count>] to <!italic><gray> <<count>>");
        String after = Files.readString(data.resolve("lang/en.yml"));
        assertThat(comments(after)).isEqualTo(comments(tuned));
        assertThat(after).isEqualTo(tuned
            .replace("\"<!italic><gold><bold>Lost <category> book\" # keep gold",
                "\"<!italic><gold><bold><category> mystery book\" # keep gold")
            .replace("'<!italic><aqua>Holds one random enchantment of the category <category>.' # aqua",
                "\"<!italic><aqua>One enchantment of <category>.\" # aqua")
            .replace("    - \"<!italic><dark_gray>Right click with it in your hand to open it.\"\n  opened:",
                "    - \"<!italic><dark_gray>Open it.\"\n    - \"<!italic><dark_gray>Good luck.\"\n  opened:")
            .replace("\"<!italic><gray> [<count>]\"  # suffix", "\"<!italic><gray> <<count>>\"  # suffix"));
        Messages messages = messages("en");
        Component name = messages.render((Locale) null, "lost-book.name", lostBookTags(messages, "rare"));
        assertThat(PLAIN.serialize(name)).isEqualTo("Rare mystery book");
        assertThat(color(name)).isEqualTo(NamedTextColor.GOLD);
        assertThat(plain(messages.lines(null, "lost-book.lore", lostBookTags(messages, "rare"))))
            .containsExactly("One enchantment of Rare.", "Open it.", "Good luck.");
        LoreLines lines = lore(messages);
        assertThat(PLAIN.serialize(lines.count(3))).isEqualTo(" <3>");
        assertThat(lines.anyCount().matcher(" <12>").matches()).isTrue();
        assertThat(lines.anyCount().matcher(" [12]").matches()).isFalse();
        assertThat(apply("en").imported()).isEmpty();
        assertThat(Files.readString(data.resolve("lang/en.yml"))).isEqualTo(after);
    }

    @Test
    void aPortugueseServerGetsTheTextsInItsOwnFile() throws Exception {
        String sparse = "# Textos.\nlost-book:\n  name: \"<!italic><gold>Livro perdido <category>\"\n";
        Files.writeString(data.resolve("lang/pt_br.yml"), sparse);
        settings(yaml -> {
            yaml.set("Settings.LostBook.Name", "&eLivro %category% misterioso");
            yaml.set("Settings.LostBook.Lore", List.of("&7Um encantamento de %category%.", "&7Abra."));
            yaml.set("Settings.InvName", "&4Loja de encantamentos");
            yaml.set("Settings.Scrambler.Lore", List.of("&7Sorteia de novo"));
        });
        String english = Files.readString(data.resolve("lang/en.yml"));

        ImportReport report = apply("pt_br");

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly(
            "lang/pt_br.yml: gui.shop.title none to Loja de encantamentos",
            "lang/pt_br.yml: lost-book.name <!italic><gold>Livro perdido <category> to"
                + " <!italic><gold>Livro <category> misterioso",
            "lang/pt_br.yml: lost-book.lore to <!italic><gray>Um encantamento de <category>. |"
                + " <!italic><dark_gray>Abra.",
            "lang/pt_br.yml: scrambler.lore to <!italic><gray>Sorteia de novo");
        assertThat(report.warnings()).contains("The texts of config.yml are written to lang/pt_br.yml. The other"
            + " files in lang keep their own texts.");
        assertThat(Files.readString(data.resolve("lang/en.yml"))).isEqualTo(english);
        assertThat(Files.readString(data.resolve("lang/pt_br.yml"))).isEqualTo("# Textos.\nlost-book:\n"
            + "  name: \"<!italic><gold>Livro <category> misterioso\"\n"
            + "gui.shop.title: \"Loja de encantamentos\"\nlost-book.lore:\n"
            + "  - \"<!italic><gray>Um encantamento de <category>.\"\n  - \"<!italic><dark_gray>Abra.\"\n"
            + "scrambler.lore:\n  - \"<!italic><gray>Sorteia de novo\"\n");
        Messages messages = messages("pt_br");
        assertThat(plain(messages.lines(null, "lost-book.lore", lostBookTags(messages, "common"))))
            .containsExactly("Um encantamento de Common.", "Abra.");
        assertThat(plain(messages.lines(null, "scrambler.lore"))).containsExactly("Sorteia de novo");
        assertThat(PLAIN.serialize(messages.render((Locale) null, "gui.shop.title")))
            .isEqualTo("Loja de encantamentos");
        assertThat(PLAIN.serialize(messages.render((Locale) null, "lost-book.name",
            lostBookTags(messages, "common")))).isEqualTo("Livro Common misterioso");
        assertThat(PLAIN.serialize(messages.render((Locale) null, "scrambler.name"))).isEqualTo("Scrambler");
        assertThat(apply("pt_br").imported()).isEmpty();
    }

    @Test
    void theDefaultFilesOfThisMachineGiveNoSkippedLine() throws Exception {
        String folder = System.getenv(CeSettingsDefaultsTest.SOURCE);
        assumeTrue(folder != null && !folder.isBlank(), CeSettingsDefaultsTest.SOURCE + " names no folder");
        Files.copy(Path.of(folder, "config.yml"), source.resolve("config.yml"));
        Files.copy(Path.of(folder, "Tinker.yml"), source.resolve("Tinker.yml"));
        TreeMap<String, String> before = dataFiles();

        ImportReport report = apply("en");

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).isEmpty();
        assertThat(report.warnings()).noneMatch(line -> line.contains("lang/en.yml"));
        assertThat(dataFiles()).isEqualTo(before);
    }

    @Test
    void theDefaultFilesOf281GiveOnlyTheAliasLine() throws Exception {
        String folder = System.getenv(CeSettingsDefaultsTest.SOURCE_281);
        assumeTrue(folder != null && !folder.isBlank(), CeSettingsDefaultsTest.SOURCE_281 + " names no folder");
        for (String name : List.of("config.yml", "Tinker.yml", "Messages.yml")) {
            Files.copy(Path.of(folder, name), source.resolve(name));
        }
        TreeMap<String, String> before = dataFiles();
        Scheduler scheduler = mock(Scheduler.class);
        when(scheduler.async(any())).thenAnswer(call -> {
            call.<Runnable>getArgument(0).run();
            return true;
        });
        CeImporter importer = new CeImporter(source, data, new CeEnchantmentImport(aliases, defaults, Set::of,
            Set::of), new CeTextImport(aliases, defaults), new CeGroupImport(defaults, new TestMaterials()),
            new CeConfigImport(CeConfigFixture.DEFAULTS, CeConfigFixture.MATERIAL), CeFilesFixture.files(), () -> "en",
            () -> false, scheduler);

        ImportReport report = new CeAliasSwitch(importer, source, data, Runnable::run).detailed(false).join().flat();

        assertThat(report.imported()).containsExactly("config.yml: import.ce-aliases false to true");
        assertThat(report.skipped()).isEmpty();
        assertThat(Stream.of(report.imported(), report.skipped(), report.warnings()).flatMap(List::stream))
            .noneMatch(line -> line.contains("Settings.Prefix") || line.contains("Settings.Tinker-Version"));
        TreeMap<String, String> after = dataFiles();
        after.keySet().removeIf(name -> name.startsWith("backups/"));
        assertThat(after.remove("config.yml")).isNotEqualTo(before.remove("config.yml"));
        assertThat(after).isEqualTo(before);
    }

    private static final List<String> OPTION_FILES = List.of("rage", "wings", "blast", "veinminer", "treefeller");

    /** Writes the shipped definition files the enchantment options of CrazyEnchantments go to. */
    private void optionFiles() throws IOException {
        for (String id : OPTION_FILES) {
            Files.writeString(data.resolve("enchantments/" + id + ".yml"),
                CeConfigFixture.shipped("/enchantments/" + id + ".yml"));
        }
    }

    /** The definition {@code id} of the data folder as the plugin loads it, over the shipped groups and categories. */
    private EnchantmentDefinition loaded(String id) throws Exception {
        YamlConfiguration groups = StrictYaml.parse(CeConfigFixture.shipped("/groups.yml"), "groups.yml");
        Set<String> ids = groups.getConfigurationSection("groups").getKeys(false);
        DefinitionParser parser = new DefinitionParser(ShippedTypes.of(ids), () -> new Vocabulary(ids,
            ShippedTypes.BLOCK_GROUPS, Set.of("common", "rare", "legendary")));
        String file = id + ".yml";
        return parser.parse(id, file, StrictYaml.parse(Files.readString(data.resolve("enchantments/" + file)), file))
            .entry();
    }

    @ParameterizedTest
    @ValueSource(strings = {CeSettingsDefaultsTest.SOURCE, CeSettingsDefaultsTest.SOURCE_281})
    void theDefaultOptionsOfEitherReleaseLeaveTheDefinitionFilesAlone(String variable) throws Exception {
        String folder = System.getenv(variable);
        assumeTrue(folder != null && !folder.isBlank(), variable + " names no folder");
        optionFiles();
        Files.copy(Path.of(folder, "config.yml"), source.resolve("config.yml"));
        TreeMap<String, String> before = dataFiles();

        ImportReport report = apply("en");

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).noneMatch(line -> line.contains("enchantments/")
            || line.contains("EnchantmentOptions"));
        assertThat(dataFiles()).isEqualTo(before);
    }

    @Test
    void theEditedWingsWorldsAndRageOptionsOfTheDefaultFileLoadInTheDefinitions() throws Exception {
        String folder = System.getenv(CeSettingsDefaultsTest.SOURCE);
        assumeTrue(folder != null && !folder.isBlank(), CeSettingsDefaultsTest.SOURCE + " names no folder");
        optionFiles();
        YamlConfiguration edited = new YamlConfiguration();
        edited.loadFromString(Files.readString(Path.of(folder, "config.yml")));
        String options = "Settings.EnchantmentOptions.";
        edited.set(options + "Wings.Worlds.Whitelisted", List.of("hub", "spawn world"));
        edited.set(options + "Wings.Regions", List.of("Free_Fly"));
        edited.set(options + "Wings.Distance", 12);
        edited.set(options + "Rage-Boss-Bar", true);
        edited.set(options + "Rage-Increase", 0.15);
        edited.set(options + "MaxRageLevel", 1);
        edited.set(options + "TreeFeller-Full-Durability", false);
        Files.writeString(source.resolve("config.yml"), edited.saveToString());

        ImportReport report = apply("en");

        assertThat(report.imported()).containsExactly(
            "enchantments/rage.yml: step {base: 0.1, per-level: 0.05} to {base: 0.15, per-level: 0.15}",
            "enchantments/rage.yml: hits 5 to 1", "enchantments/rage.yml: display action_bar to boss_bar",
            "enchantments/treefeller.yml: durability per_block to once",
            "enchantments/wings.yml: enemy-radius 25 to 12", "enchantments/wings.yml: regions [] to [Free_Fly]",
            "enchantments/wings.yml: worlds [world] to [hub, 'spawn world']");
        assertThat(report.skipped()).isEmpty();
        for (String id : OPTION_FILES) {
            assertThat(loaded(id).id()).isEqualTo(id);
        }
        YamlConfiguration wings = StrictYaml.parse(Files.readString(data.resolve("enchantments/wings.yml")), "wings");
        assertThat(wings.getMapList("triggers").getFirst().get("effects")).asString()
            .contains("worlds=[hub, spawn world]", "regions=[Free_Fly]", "enemy-radius=12");
        assertThat(apply("en").imported()).isEmpty();
    }

    private static final Set<String> SHIPPED_CATEGORIES = Set.of("common", "rare", "legendary", "mythical",
        "glintwork");

    /** Runs the import on a server whose categories in effect are the shipped ones. */
    private ImportReport work(boolean dryRun) {
        return new CeImporter(source, data, new CeEnchantmentImport(aliases, defaults, () -> Set.of("sword"),
            () -> SHIPPED_CATEGORIES), new CeTextImport(aliases, defaults),
            new CeGroupImport(defaults, new TestMaterials()),
            new CeConfigImport(CeConfigFixture.DEFAULTS, CeConfigFixture.MATERIAL), CeFilesFixture.files(), () -> "en",
            () -> false, mock(Scheduler.class)).work(dryRun);
    }

    /** The shop file of the data folder as a server reads it whose categories in effect are {@code current}. */
    private ShopFile shopOnDisk(Set<String> current) throws Exception {
        return ShopFile.read(StrictYaml.parse(Files.readString(data.resolve("menus/shop.yml")), ShopFile.NAME),
            ShopFile.NAME, SHIPPED_CATEGORIES, current, CeConfigFixture.MATERIAL);
    }

    private List<String> copies(String name) throws IOException {
        Path folder = data.resolve("backups/import");
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> files = Files.walk(folder)) {
            return files.filter(Files::isRegularFile).map(file -> file.getFileName().toString())
                .filter(file -> file.contains(name)).toList();
        }
    }

    /** A category of its own in the settings, and Viper found in it alone. */
    private void ultimate(String name) throws IOException {
        own(name, "&5&lUltimate", 14, "NETHER_STAR");
    }

    /** The category {@code name} of its own in the settings, with its shop button, and Viper found in it alone. */
    private void own(String name, String shown, int slot, String item) throws IOException {
        settings(yaml -> {
            String category = "Categories." + name + ".";
            yaml.set(category + "Name", shown);
            yaml.set(category + "Slot", slot);
            yaml.set(category + "Item", item);
            yaml.set(category + "Cost", 80);
            yaml.set(category + "Currency", "XP_Level");
            yaml.set(category + "Rarity", 5);
            yaml.set(category + "EnchOptions.SuccessPercent.Min", 20);
            yaml.set(category + "EnchOptions.SuccessPercent.Max", 60);
            yaml.set(category + "EnchOptions.DestroyPercent.Min", 5);
            yaml.set(category + "EnchOptions.DestroyPercent.Max", 30);
            yaml.set(category + "EnchOptions.MaxLvlToggle", true);
            yaml.set(category + "EnchOptions.LvlRange.Min", 2);
            yaml.set(category + "EnchOptions.LvlRange.Max", 6);
            yaml.set(category + "LostBook.InGUI", true);
            yaml.set(category + "LostBook.Cost", 150);
            yaml.set(category + "LostBook.Currency", "XP_Level");
        });
        Files.writeString(source.resolve("Enchantments.yml"), "Enchantments:\n  Viper:\n    Categories:\n      - '"
            + name + "'\n");
    }

    @Test
    void aServerThatMovedItsButtonsFindsThemInTheSameSlots() throws Exception {
        settings(yaml -> {
            yaml.set("Categories.Common.Slot", 11);
            yaml.set("Settings.Info.Item", "BOOK");
            yaml.set("Settings.Tinker.Slot", 5);
        });
        String before = Files.readString(data.resolve("menus/shop.yml"));

        ImportReport report = work(false);

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly("menus/shop.yml: categories.common.slot 19 to 10",
            "menus/shop.yml: buttons.tinkerer.slot 43 to 4", "menus/shop.yml: buttons.info.material COMPASS to BOOK");
        ShopFile shop = shopOnDisk(SHIPPED_CATEGORIES);
        assertThat(shop.warnings()).isEmpty();
        assertThat(shop.buttons()).hasSize(13).contains(new ShopFile.Button(ShopKind.action("common"), 10, "BOOK"),
            new ShopFile.Button("info", 49, "BOOK"), new ShopFile.Button("tinkerer", 4, "GRINDSTONE"),
            new ShopFile.Button("blacksmith", 42, "ANVIL"));
        assertThat(comments(Files.readString(data.resolve("menus/shop.yml")))).isEqualTo(comments(before));
        assertThat(copies("shop.yml")).hasSize(1);
    }

    @Test
    void aServerWithItsOwnCategoryGetsItEverywhere() throws Exception {
        ultimate("Ultimate");

        ImportReport report = work(false);

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly("categories.yml: ultimate added with rarity 5, cost 80 xp_levels,"
            + " success {min: 20, max: 60}, destroy {min: 5, max: 30}, levels {min: 2, max: 6}, lost-book {enabled:"
            + " true, cost: 150, currency: xp_levels}",
            "menus/shop.yml: categories.ultimate added with slot 13 and material NETHER_STAR",
            "lang/en.yml: category.ultimate.name none to Ultimate",
            "viper: categories [common, legendary, rare] to [ultimate]");
        Categories read = categoriesOnDisk();
        assertThat(read.ids()).containsExactly("common", "rare", "legendary", "mythical", "glintwork", "ultimate");
        assertThat(read.find("ultimate").orElseThrow().cost()).isEqualTo(80);
        assertThat(read.find("ultimate").orElseThrow().rarity()).isEqualTo(5);
        assertThat(read.find("ultimate").orElseThrow().color()).isEqualTo(NamedTextColor.WHITE);
        assertThat(read.find("ultimate").orElseThrow().levels()).isEqualTo(new IntRange(2, 6));
        assertThat(read.lostBook("ultimate")).contains(new Price(true, 150, "xp_levels"));
        assertThat(read.find("common").orElseThrow().cost()).isEqualTo(20);
        ShopFile shop = shopOnDisk(read.ids());
        assertThat(shop.warnings()).containsExactly("categories.ultimate names a category that is new since the server"
            + " started; restart the server to show its button.");
        assertThat(shop.buttons()).hasSize(13);
        assertThat(PLAIN.serialize(messages("en").render((Locale) null, "category.ultimate.name")))
            .isEqualTo("Ultimate");
        assertThat(PLAIN.serialize(messages("en").render((Locale) null, "category.common.name"))).isEqualTo("Common");
        assertThat(StrictYaml.parse(Files.readString(data.resolve("enchantments/viper.yml")), "viper.yml")
            .getStringList("categories")).containsExactly("ultimate");
        assertThat(report.warnings()).contains("The category ultimate is new. The shop shows its button after a"
            + " restart of the server.", "categories.yml: ultimate has no color, so its books and enchantment lines"
            + " are white. Set categories.ultimate.color to change that.");
    }

    @Test
    void aCategoryTheServerAddedOnTheSlotOfAButtonIsSoldFromTheNextFreeSlot() throws Exception {
        own("Godly", "&dGodly", 40, "MAGENTA_STAINED_GLASS_PANE");

        ImportReport report = work(false);

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).contains("menus/shop.yml: categories.godly added with slot 44 and material"
            + " MAGENTA_STAINED_GLASS_PANE. Slot 39 (40 in CrazyEnchantments, which counts from 1) holds"
            + " buttons.scrolls.", "lang/en.yml: category.godly.name none to Godly");
        assertThat(report.warnings()).contains("The category godly is new. The shop shows its button after a restart"
            + " of the server.");
        Set<String> ids = categoriesOnDisk().ids();
        assertThat(ids).contains("godly");
        ShopFile shop = ShopFile.read(StrictYaml.parse(Files.readString(data.resolve("menus/shop.yml")),
            ShopFile.NAME), ShopFile.NAME, ids, ids, CeConfigFixture.MATERIAL);
        assertThat(shop.warnings()).isEmpty();
        assertThat(shop.buttons()).contains(new ShopFile.Button(ShopKind.action("godly"), 44,
            "MAGENTA_STAINED_GLASS_PANE"), new ShopFile.Button("scrolls", 39, "PAPER"));
        TreeMap<String, String> after = dataFiles();

        ImportReport again = work(false);

        assertThat(again.imported()).isEmpty();
        assertThat(again.skipped()).singleElement().asString().startsWith("menus/shop.yml: categories.godly.slot 39"
            + " is not imported. The file would not load with it: ");
        assertThat(dataFiles()).isEqualTo(after);
    }

    @Test
    void thePreviewOfAnAddedCategoryListsWhatApplyDoes() throws Exception {
        ultimate("Ultimate");
        TreeMap<String, String> before = dataFiles();

        ImportReport preview = work(true);

        assertThat(dataFiles()).isEqualTo(before);
        ImportReport applied = work(false);
        assertThat(preview.imported()).hasSize(4).isEqualTo(applied.imported());
        assertThat(preview.skipped()).isEqualTo(applied.skipped());
        assertThat(preview.warnings()).isEqualTo(applied.warnings());
        assertThat(dataFiles()).isNotEqualTo(before);
    }

    @Test
    void aSecondImportAfterAnAddedCategoryChangesNothing() throws Exception {
        ultimate("Ultimate");
        work(false);
        TreeMap<String, String> after = dataFiles();

        ImportReport again = work(false);

        assertThat(again.imported()).isEmpty();
        assertThat(again.skipped()).isEmpty();
        assertThat(dataFiles()).isEqualTo(after);
    }

    @Test
    void aButtonOnATakenSlotIsReportedAndTheShopStillLoads() throws Exception {
        settings(yaml -> {
            yaml.set("Settings.Tinker.Slot", 38);
            yaml.set("Settings.BlackSmith.Slot", 5);
        });

        ImportReport report = work(false);

        assertThat(report.imported()).containsExactly("menus/shop.yml: buttons.blacksmith.slot 42 to 4");
        assertThat(report.skipped()).singleElement().asString().startsWith("menus/shop.yml: buttons.tinkerer.slot 37 is"
            + " not imported. The file would not load with it: ").contains("buttons.lost-books");
        ShopFile shop = shopOnDisk(SHIPPED_CATEGORIES);
        assertThat(shop.buttons()).hasSize(13).contains(new ShopFile.Button("tinkerer", 43, "GRINDSTONE"),
            new ShopFile.Button("lost-books", 37, "BOOKSHELF"), new ShopFile.Button("blacksmith", 4, "ANVIL"));
    }

    @Test
    void aButtonCrazyEnchantmentsHidIsGone() throws Exception {
        settings(yaml -> yaml.set("Settings.BlackSmith.InGUI", false));
        String before = Files.readString(data.resolve("menus/shop.yml"));

        ImportReport report = work(false);

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly("menus/shop.yml: buttons.blacksmith removed. CrazyEnchantments"
            + " did not show it.");
        ShopFile shop = shopOnDisk(SHIPPED_CATEGORIES);
        assertThat(shop.buttons()).hasSize(12).extracting(ShopFile.Button::action).doesNotContain("blacksmith")
            .contains("tinkerer", "info");
        assertThat(comments(Files.readString(data.resolve("menus/shop.yml")))).isEqualTo(comments(before));
        assertThat(work(false).imported()).isEmpty();
    }

    @Test
    void aCategoryWithANameThatIsNoIdIsReported() throws Exception {
        ultimate("Epic Tier");
        TreeMap<String, String> before = dataFiles();

        ImportReport report = work(false);

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly("Categories.Epic Tier: the name is not a category id of Glintwork"
            + " (lower case letters, digits and underscores, starting with a letter), so nothing of it is imported.",
            "Viper: Categories names epic tier, which categories.yml does not have. Add it there, then import again.");
        assertThat(dataFiles()).isEqualTo(before);
    }
}
