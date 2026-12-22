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
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.config.LoreSettings;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.info.InfoDetail;
import so.alaz.glintwork.info.InfoText;
import so.alaz.glintwork.item.Applicant;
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
        try (InputStream stream = getClass().getResourceAsStream("/categories.yml")) {
            categories = Categories.read(
                StrictYaml.parse(new String(stream.readAllBytes(), StandardCharsets.UTF_8), "categories.yml"),
                "categories.yml");
        }
    }

    private ImportReport apply(String locale) {
        return new CeImporter(source, data, new CeEnchantmentImport(aliases, defaults, Set::of, Set::of),
            new CeTextImport(aliases, defaults), new CeGroupImport(defaults, new TestMaterials()), () -> locale,
            mock(Scheduler.class)).work(false);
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
}
