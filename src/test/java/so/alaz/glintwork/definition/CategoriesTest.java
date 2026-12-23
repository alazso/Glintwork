package so.alaz.glintwork.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.stream.Stream;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.StrictYaml;

class CategoriesTest {

    private static final String ONE = """
        categories:
          common:
            rarity: 1
            cost: 20
            currency: xp_levels
            success: {min: 40, max: 90}
            destroy: 5
            levels: {min: 1, max: 2}
        """;

    static Categories read(String text) throws ConfigLoadException {
        return Categories.read(StrictYaml.parse(text, "categories.yml"), "categories.yml");
    }

    static String shipped() throws Exception {
        try (InputStream stream = CategoriesTest.class.getResourceAsStream("/categories.yml")) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static List<String> errors(String text) {
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class, () -> read(text));
        assertThat(failure).as("the file loads").isNotNull();
        return failure.problems().stream().map(ConfigProblem::message).toList();
    }

    @Test
    void theShippedFileHoldsTheFourCrazyEnchantmentsTiersWithTheirNumbers() throws Exception {
        Categories categories = read(shipped());

        assertThat(categories.ids()).containsExactly("common", "rare", "legendary", "mythical", "glintwork");
        assertThat(categories.find("common")).contains(new Category("common", 1, 20, "xp_levels",
            new IntRange(40, 90), new IntRange(0, 10), new IntRange(1, 2), NamedTextColor.GRAY));
        assertThat(categories.find("rare")).contains(new Category("rare", 2, 40, "xp_levels",
            new IntRange(35, 70), new IntRange(10, 25), new IntRange(2, 3), NamedTextColor.AQUA));
        assertThat(categories.find("legendary")).contains(new Category("legendary", 3, 60, "xp_levels",
            new IntRange(25, 50), new IntRange(15, 35), new IntRange(3, 5), NamedTextColor.GOLD));
        assertThat(categories.find("mythical")).contains(new Category("mythical", 10, 120, "xp_levels",
            new IntRange(1, 15), new IntRange(20, 95), new IntRange(1, 10), NamedTextColor.LIGHT_PURPLE));
        assertThat(categories.all()).hasSize(5);
        assertThat(categories.find("epic")).isEmpty();
    }

    @Test
    void theShippedCategoryOfTheOriginalsIsPricedAsLegendaryAndSellsNoLostBook() throws Exception {
        Categories categories = read(shipped());
        Category legendary = categories.find("legendary").orElseThrow();

        assertThat(categories.find(Originals.CATEGORY)).contains(new Category("glintwork", 4, legendary.cost(),
            legendary.currency(), legendary.success(), legendary.destroy(), new IntRange(1, 3),
            NamedTextColor.GREEN));
        assertThat(categories.lostBook(Originals.CATEGORY)).contains(new Price(false, 60, "xp_levels"));
    }

    /** The shipped file as a server from before the category of the originals holds it. */
    static String withoutTheOriginals() throws Exception {
        String text = shipped();
        int block = text.indexOf("  # The enchantments that are Glintwork's own.");
        assertThat(block).isPositive();
        assertThat(text.substring(block)).contains("  " + Originals.CATEGORY + ":\n").doesNotContain("mythical");
        return text.substring(0, block);
    }

    private static Categories read(String text, String defaults) throws ConfigLoadException {
        return Categories.read(StrictYaml.parse(text, "categories.yml"), "categories.yml",
            defaults == null ? null : StrictYaml.parse(defaults, "categories.yml"));
    }

    @Test
    void aFileWithoutTheCategoryOfTheOriginalsTakesItFromThePluginAfterItsOwn() throws Exception {
        Categories shipped = read(shipped());

        Categories filled = read(withoutTheOriginals(), shipped());

        assertThat(filled.ids()).containsExactly("common", "rare", "legendary", "mythical", "glintwork");
        assertThat(filled.find(Originals.CATEGORY)).isEqualTo(shipped.find(Originals.CATEGORY));
        assertThat(filled.lostBook(Originals.CATEGORY)).isEqualTo(shipped.lostBook(Originals.CATEGORY));
        assertThat(filled.find("mythical")).isEqualTo(shipped.find("mythical"));
    }

    @Test
    void aFileWithItsOwnCategoryOfTheOriginalsKeepsIt() throws Exception {
        String own = withoutTheOriginals() + """
              glintwork:
                rarity: 1
                cost: 5
                currency: money
                success: 100
                destroy: 0
                levels: 1
            """;

        Categories kept = read(own, shipped());

        assertThat(kept.find(Originals.CATEGORY)).contains(new Category("glintwork", 1, 5, "money",
            new IntRange(100, 100), new IntRange(0, 0), new IntRange(1, 1), NamedTextColor.WHITE));
        assertThat(kept.lostBook(Originals.CATEGORY)).contains(new Price(true, 5, "money"));
    }

    @Test
    void onlyTheCategoryOfTheOriginalsIsTakenFromThePlugin() throws Exception {
        Categories one = read(ONE, shipped());

        assertThat(one.ids()).containsExactly("common", "glintwork");
        assertThat(one.find("common").orElseThrow().cost()).isEqualTo(20);
        assertThat(read(ONE, null).ids()).containsExactly("common");
        assertThat(read(ONE, withoutTheOriginals()).ids()).containsExactly("common");
        assertThat(read(ONE).ids()).containsExactly("common");
    }

    @Test
    void aFileWithNoCategoryIsAnErrorAlsoWhenThePluginHasTheCategoryOfTheOriginals() throws Exception {
        String shipped = shipped();

        for (String empty : List.of("categories: {}\n", "config-version: 1\n")) {
            ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class,
                () -> read(empty, shipped));
            assertThat(failure).as(empty).isNotNull();
            assertThat(failure.problems()).extracting(ConfigProblem::message).as(empty)
                .anyMatch(line -> line.contains("categories holds no category; add at least one category."));
        }
    }

    @Test
    void aMistakeInTheFileIsStillAnErrorWhenTheCategoryOfTheOriginalsIsFilled() throws Exception {
        String shipped = shipped();

        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class,
            () -> read(withoutTheOriginals().replace("rarity: 10", "rarity: ten"), shipped));

        assertThat(failure).isNotNull();
        assertThat(failure.problems()).extracting(ConfigProblem::message).singleElement().asString()
            .startsWith("categories.mythical.rarity is \"ten\"");
    }

    @Test
    void aRangeMayBeOneNumberAndTheColorDefaultsToWhite() throws Exception {
        Category common = read(ONE).find("common").orElseThrow();

        assertThat(common.destroy()).isEqualTo(new IntRange(5, 5));
        assertThat(common.color()).isEqualTo(NamedTextColor.WHITE);
        assertThat(common.nameKey()).isEqualTo("category.common.name");
        assertThat(common.success().contains(40)).isTrue();
        assertThat(common.success().contains(91)).isFalse();
    }

    @Test
    void aColorMayBeHex() throws Exception {
        assertThat(read(ONE + "    color: \"#FFAA00\"\n").find("common").orElseThrow().color())
            .isEqualTo(TextColor.color(0xFFAA00));
    }

    @Test
    void aRangeRefusesAMinimumAboveItsMaximum() {
        assertThatThrownBy(() -> new IntRange(3, 2)).isInstanceOf(IllegalArgumentException.class);
    }

    static Stream<Arguments> mistakes() {
        return Stream.of(
            Arguments.of("categories: {}\n", "categories holds no category; add at least one category."),
            Arguments.of(ONE.replace("    rarity: 1\n", ""), "categories.common.rarity is missing;"),
            Arguments.of(ONE.replace("cost: 20", "cost: -1"), "categories.common.cost is -1"),
            Arguments.of(ONE.replace("cost: 20", "cost: lots"), "categories.common.cost is \"lots\""),
            Arguments.of(ONE.replace("xp_levels", "xp_level"),
                "categories.common.currency is \"xp_level\", which is not a currency; use xp_levels."),
            Arguments.of(ONE.replace("max: 90", "max: 101"), "categories.common.success.max is 101"),
            Arguments.of(ONE.replace("{min: 40, max: 90}", "{min: 40}"),
                "categories.common.success.max is missing;"),
            Arguments.of(ONE.replace("{min: 40, max: 90}", "{min: 90, max: 40}"),
                "categories.common.success.max is below min; set it to 90 or more."),
            Arguments.of(ONE.replace("{min: 1, max: 2}", "{min: 0, max: 2}"), "categories.common.levels.min is 0"),
            Arguments.of(ONE.replace("    destroy: 5\n", ""), "categories.common.destroy is missing;"),
            Arguments.of(ONE + "    color: glod\n",
                "categories.common.color is \"glod\", which is not a color; use gold."),
            Arguments.of(ONE + "    color: \"#12\"\n", "categories.common.color is \"#12\", which is not a color;"
                + " use a color name such as gold, or \"#RRGGBB\" in quotes."),
            Arguments.of(ONE + "    colour: gold\n",
                "categories.common.colour is not a key this file has; rename it to color, or remove it."),
            Arguments.of(ONE.replace("common:", "Common:"), "categories.Common is not a category id;"),
            Arguments.of("categories:\n  common: 3\n", "categories.common is 3, which is not a group of keys;"));
    }

    @ParameterizedTest
    @MethodSource("mistakes")
    void aMistakeIsAnErrorThatNamesItsPath(String text, String expected) {
        assertThat(errors(text)).anyMatch(line -> line.contains(expected), expected);
    }

    @Test
    void oneMistakeGivesOneError() {
        assertThat(errors(ONE.replace("xp_levels", "xp_level"))).hasSize(1);
        assertThat(errors(ONE.replace("{min: 40, max: 90}", "{min: 90, max: 40}"))).hasSize(1);
    }

    @Test
    void aLostBookCostsWhatTheBookOfItsCategoryCostsUnlessItSaysOtherwise() throws Exception {
        Categories categories = read(ONE + """
              rare:
                rarity: 2
                cost: 40
                currency: money
                success: 50
                destroy: 5
                levels: 1
                lost-book: {cost: 7, currency: xp_points}
              hidden:
                rarity: 3
                cost: 9
                currency: xp_levels
                success: 50
                destroy: 5
                levels: 1
                lost-book: {enabled: false}
            """);

        assertThat(categories.lostBook("common")).contains(new Price(true, 20, "xp_levels"));
        assertThat(categories.lostBook("rare")).contains(new Price(true, 7, "xp_points"));
        assertThat(categories.lostBook("hidden")).contains(new Price(false, 9, "xp_levels"));
        assertThat(categories.lostBook("epic")).isEmpty();
    }

    @Test
    void theShippedLostBooksFollowThePricesOfTheirBooks() throws Exception {
        Categories shipped = read(shipped());
        Categories repriced = read(shipped().replace("cost: 40", "cost: 100")
            .replace("    currency: xp_levels", "    currency: money"));

        assertThat(shipped.all()).filteredOn(category -> !category.id().equals(Originals.CATEGORY)).hasSize(4)
            .allSatisfy(category -> assertThat(shipped.lostBook(category.id()))
                .contains(new Price(true, category.cost(), category.currency())));
        assertThat(repriced.lostBook("rare")).contains(new Price(true, 100, "money"));
        assertThat(repriced.all()).filteredOn(category -> !category.id().equals(Originals.CATEGORY)).hasSize(4)
            .allSatisfy(category -> assertThat(repriced.lostBook(category.id()))
                .contains(new Price(true, category.cost(), "money")));
        assertThat(repriced.lostBook(Originals.CATEGORY)).contains(new Price(false, 60, "money"));
    }

    @Test
    void aWrongLostBookIsAnErrorThatNamesItsPath() {
        assertThat(errors(ONE + "    lost-book: free\n")).singleElement().asString()
            .startsWith("categories.common.lost-book is \"free\"").contains("not a group of keys");
        assertThat(errors(ONE + "    lost-book: {enabled: often, cost: -1, currency: gold, price: 3}\n"))
            .hasSize(4).anySatisfy(message -> assertThat(message).startsWith("categories.common.lost-book.enabled"))
            .anySatisfy(message -> assertThat(message).startsWith("categories.common.lost-book.cost"))
            .anySatisfy(message -> assertThat(message).startsWith("categories.common.lost-book.currency"))
            .anySatisfy(message -> assertThat(message).contains("categories.common.lost-book.price"));
    }
}
