package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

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
import java.util.function.Consumer;
import java.util.logging.Logger;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.config.DustSettings;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.config.LoreSettings;
import so.alaz.glintwork.config.Settings;
import so.alaz.glintwork.config.ShopItem;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.IntRange;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.Price;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.enchanter.MysteryDustOpen;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.enchanter.ShopOffer;
import so.alaz.glintwork.enchanter.ShopOffers;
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
        try (InputStream stream = getClass().getResourceAsStream("/categories.yml")) {
            categories = Categories.read(
                StrictYaml.parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8), "categories.yml"),
                "categories.yml");
        }
    }

    private ImportReport apply(String locale) {
        return new CeImporter(source, data, new CeEnchantmentImport(aliases, defaults, Set::of, Set::of),
            new CeTextImport(aliases, defaults), new CeGroupImport(defaults, new TestMaterials()),
            new CeConfigImport(CeConfigFixture.DEFAULTS), () -> locale, mock(Scheduler.class)).work(false);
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

        assertThat(report.imported()).containsExactly(
            "categories.yml: legendary lost-book none to {enabled: true, cost: 3000, currency: money}");
        assertThat(report.warnings()).contains(
            "A price in money needs an economy plugin. See economy.provider in config.yml.",
            "CrazyEnchantments did not sell the lost books of common, rare, mythical. Glintwork does. To match, add"
                + " lost-book: {enabled: false} to them in categories.yml.");
        Categories read = categoriesOnDisk();
        assertThat(read.lostBook("legendary")).contains(new Price(true, 3000, "money"));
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
            yaml.set("Categories.Common.LostBook.InGUI", true);
            yaml.set("Categories.Rare.Rarity", 4);
            yaml.set("Categories.Legendary.Cost", 75);
        });

        ImportReport report = apply("en");

        assertThat(report.imported()).containsExactly("categories.yml: common cost 20 xp_levels to 25 xp_levels",
            "categories.yml: common success {min: 40, max: 90} to {min: 30, max: 90}",
            "categories.yml: common lost-book {enabled: true, cost: 10, currency: xp_levels} to {enabled: true, cost:"
                + " 1000, currency: money}", "categories.yml: rare rarity 2 to 4");
        assertThat(report.skipped()).containsExactly("categories.yml: categories.legendary.cost could not be set to"
            + " 75. The file writes it in a form the import does not change. Set it by hand.");
        String after = Files.readString(data.resolve("categories.yml"));
        assertThat(comments(after)).isEqualTo(comments(tuned));
        assertThat(after).contains("    cost: 25 # cheap on purpose\n", "      # never below this\n      min: 30\n",
            "  legendary: {rarity: 3, cost: 60, currency: xp_levels, success: 50, destroy: 15, levels: 3}\n");
        Categories read = categoriesOnDisk();
        assertThat(read.find("common").orElseThrow().success()).isEqualTo(new IntRange(30, 90));
        assertThat(read.lostBook("common")).contains(new Price(true, 1000, "money"));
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
            + " currency: xp_levels} to {enabled: true, cost: 1200, currency: money}");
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
            + " currency: xp_levels} to {enabled: true, cost: 50, currency: money}",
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
            + " currency: xp_levels} to {enabled: true, cost: 700, currency: money}",
            "config.yml: dust.mystery.failed 20 to 0");
        Settings settings = settingsOnDisk();
        Map<ShopItem, Price> prices = Map.of(ShopItem.SCRAMBLER, new Price(true, 25, "xp_levels"),
            ShopItem.WHITE_SCROLL, new Price(true, 30, "xp_levels"), ShopItem.BLACK_SCROLL,
            new Price(true, 700, "money"));
        prices.forEach((item, price) -> assertThat(settings.shop().items().get(item).price()).isEqualTo(price));
        assertThat(settings.shop().items().get(ShopItem.SUCCESS_DUST).percent()).isEqualTo(10);
        assertThat(settings.dust().failed()).isZero();
    }
}
