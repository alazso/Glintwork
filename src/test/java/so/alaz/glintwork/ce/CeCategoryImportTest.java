package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.IntRange;
import so.alaz.glintwork.definition.Price;
import so.alaz.taffy.platform.ImportReport;

class CeCategoryImportTest {

    private static final String SHIPPED = CeConfigFixture.shipped("/categories.yml");
    private static final String SOURCE = "config.yml of CrazyEnchantments: ";
    private static final String MONEY = "A price in money needs an economy plugin. See economy.provider in config.yml.";

    private final YamlConfiguration source = CeConfigFixture.source();
    private final MemoryFile categories = CeConfigFixture.categories();
    private final MemoryFile config = CeConfigFixture.config();
    private final MemoryFile shop = CeConfigFixture.shop();
    private final MemoryFile lang = CeConfigFixture.lang();

    private ImportReport run() {
        return CeConfigFixture.run(source, categories, config, shop, lang, false);
    }

    private Categories read() {
        try {
            return Categories.read(CeConfigFixture.parse(categories.text), "categories.yml");
        } catch (Exception failure) {
            throw new AssertionError(categories.text, failure);
        }
    }

    @Test
    void anEditedCostIsSetOnItsLine() {
        source.set("Categories.Common.Cost", 35);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("categories.yml: common cost 20 xp_levels to 35 xp_levels");
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).doesNotContain(MONEY);
        assertThat(categories.text).isEqualTo(SHIPPED.replace("    cost: 20\n", "    cost: 35\n"));
        assertThat(categories.writes).isEqualTo(1);
        assertThat(config.writes).isZero();
    }

    @Test
    void aCostAndItsCurrencyAreOnePair() {
        source.set("Categories.Common.Cost", "35");
        source.set("Categories.Common.Currency", "vault");
        source.set("Categories.Rare.Currency", "XP_Total");

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("categories.yml: common cost 20 xp_levels to 35 money",
            "categories.yml: rare cost 40 xp_levels to 40 xp_points");
        assertThat(report.warnings()).containsOnlyOnce(MONEY);
        assertThat(read().find("common").orElseThrow().currency()).isEqualTo("money");
        assertThat(read().find("rare").orElseThrow().currency()).isEqualTo("xp_points");
        assertThat(read().find("rare").orElseThrow().cost()).isEqualTo(40);
    }

    @Test
    void aDeletedCostHasTheValueCrazyEnchantmentsUsesForIt() {
        source.set("Categories.Common.Cost", null);
        source.set("Categories.Common.Currency", null);

        assertThat(run().imported()).containsExactly("categories.yml: common cost 20 xp_levels to 100 xp_points");
    }

    @Test
    void anUnknownCurrencySkipsThePair() {
        source.set("Categories.Common.Cost", 35);
        source.set("Categories.Common.Currency", "Gems");

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(SOURCE + "Categories.Common.Currency Gems is no currency of"
            + " CrazyEnchantments, which gave it for free. Set categories.common.cost and currency in categories.yml"
            + " by hand.");
        assertThat(categories.text).isEqualTo(SHIPPED);
    }

    @Test
    void anEditedCurrencyBesideACostThatIsNoAmountGetsItsOwnLine() {
        source.set("Categories.Common.Cost", "abc");
        source.set("Categories.Common.Currency", "Vault");
        source.set("Categories.Rare.Cost", "abc");

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(
            SOURCE + "Categories.Common.Cost abc is not a whole number from 0 to 1000000000, so it is not imported."
                + " Set categories.common.cost in categories.yml by hand.",
            SOURCE + "Categories.Common.Currency Vault is not imported without its cost. Set"
                + " categories.common.currency in categories.yml by hand.",
            SOURCE + "Categories.Rare.Cost abc is not a whole number from 0 to 1000000000, so it is not imported."
                + " Set categories.rare.cost in categories.yml by hand.");
        assertThat(categories.text).isEqualTo(SHIPPED);
    }

    @Test
    void aKeyWithSpaceBeforeItsColonIsSetOnItsLine() {
        categories.text = SHIPPED.replace("    cost: 20\n", "    cost : 20\n    lost-book : {enabled: false}\n");
        source.set("Categories.Common.Cost", 35);
        source.set("Categories.Common.LostBook.InGUI", true);

        run();

        assertThat(categories.text).contains("    cost : 35\n    lost-book : {enabled: true}\n")
            .doesNotContain("    cost: 35").doesNotContain("    lost-book: {enabled: true");
    }

    @Test
    void aCostThatIsNoAmountIsSkipped() {
        source.set("Categories.Common.Cost", -5);
        source.set("Categories.Rare.Cost", 2.5);
        source.set("Categories.Legendary.Cost", 2_000_000_000);
        String rest = " is not a whole number from 0 to 1000000000, so it is not imported. Set categories.";

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(
            SOURCE + "Categories.Common.Cost -5" + rest + "common.cost in categories.yml by hand.",
            SOURCE + "Categories.Rare.Cost 2.5" + rest + "rare.cost in categories.yml by hand.",
            SOURCE + "Categories.Legendary.Cost 2000000000" + rest + "legendary.cost in categories.yml by hand.");
    }

    @Test
    void anEditedRarityIsSetWithAWarning() {
        source.set("Categories.Common.Rarity", 5);
        source.set("Categories.Rare.Rarity", -1);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("categories.yml: common rarity 1 to 5");
        assertThat(report.skipped()).containsExactly(SOURCE + "Categories.Rare.Rarity -1 is not a whole number from 0"
            + " to 1000000000, so it is not imported. Set categories.rare.rarity in categories.yml by hand.");
        assertThat(report.warnings()).contains("Rarity also orders and colours the enchantment lines of items in"
            + " Glintwork. Check an item after the import.");
        assertThat(read().find("common").orElseThrow().rarity()).isEqualTo(5);
    }

    @Test
    void oneEditedEndOfARangeWritesBothEnds() {
        source.set("Categories.Common.EnchOptions.SuccessPercent.Min", 30);
        source.set("Categories.Rare.EnchOptions.DestroyPercent.Max", "30");

        ImportReport report = run();

        assertThat(report.imported()).containsExactly(
            "categories.yml: common success {min: 40, max: 90} to {min: 30, max: 90}",
            "categories.yml: rare destroy {min: 10, max: 25} to {min: 10, max: 30}");
        assertThat(report.warnings()).containsOnlyOnce(
            "CrazyEnchantments never drew the top number of a range. Glintwork does.");
        assertThat(categories.text).isEqualTo(SHIPPED.replace("success: {min: 40, max: 90}",
            "success: {min: 30, max: 90}").replace("destroy: {min: 10, max: 25}", "destroy: {min: 10, max: 30}"));
    }

    @Test
    void aRangeGlintworkDoesNotTakeIsSkipped() {
        source.set("Categories.Common.EnchOptions.SuccessPercent.Min", 95);
        source.set("Categories.Rare.EnchOptions.SuccessPercent.Max", 101);
        source.set("Categories.Legendary.EnchOptions.DestroyPercent.Min", "low");
        source.set("Categories.Mythical.EnchOptions.DestroyPercent.Min", null);
        String rest = " is not a range Glintwork takes (0 to 100, Min not above Max), so it is not imported. Set"
            + " categories.";

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(
            SOURCE + "Categories.Common.EnchOptions.SuccessPercent Min 95, Max 90" + rest
                + "common.success in categories.yml by hand.",
            SOURCE + "Categories.Rare.EnchOptions.SuccessPercent Min 35, Max 101" + rest
                + "rare.success in categories.yml by hand.",
            SOURCE + "Categories.Legendary.EnchOptions.DestroyPercent Min low, Max 35" + rest
                + "legendary.destroy in categories.yml by hand.",
            SOURCE + "Categories.Mythical.EnchOptions.DestroyPercent Min -1, Max 95" + rest
                + "mythical.destroy in categories.yml by hand.");
    }

    @Test
    void withoutALevelCapEveryLevelIsDrawn() {
        source.set("Categories.Common.EnchOptions.MaxLvlToggle", false);
        source.set("Categories.Common.EnchOptions.LvlRange.Max", 4);
        source.set("Categories.Rare.EnchOptions.MaxLvlToggle", null);
        source.set("Categories.Legendary.EnchOptions.MaxLvlToggle", "maybe");

        ImportReport report = run();

        assertThat(report.imported()).containsExactly(
            "categories.yml: common levels {min: 1, max: 2} to {min: 1, max: 255}",
            "categories.yml: rare levels {min: 2, max: 3} to {min: 1, max: 255}");
        assertThat(report.skipped()).containsExactly(SOURCE + "Categories.Legendary.EnchOptions.MaxLvlToggle maybe is"
            + " not true or false, so it is not imported. Set categories.legendary.levels in categories.yml by"
            + " hand.");
        assertThat(report.warnings()).containsOnlyOnce("CrazyEnchantments drew low levels more often. Glintwork draws"
            + " every level of the range equally.");
        assertThat(read().find("rare").orElseThrow().levels()).isEqualTo(new IntRange(1, 255));
    }

    @Test
    void aLevelRangeStartsAtOneAndEndsAtOneOrMore() {
        source.set("Categories.Rare.EnchOptions.LvlRange.Min", 0);
        source.set("Categories.Legendary.EnchOptions.LvlRange.Max", 0);
        source.set("Categories.Mythical.EnchOptions.LvlRange.Max", 300);
        source.set("Categories.Common.EnchOptions.LvlRange.Min", 3);
        String rest = " is not a range Glintwork takes (1 to 255, Min not above Max), so it is not imported. Set"
            + " categories.";

        ImportReport report = run();

        assertThat(report.imported()).containsExactly(
            "categories.yml: rare levels {min: 2, max: 3} to {min: 1, max: 3}");
        assertThat(report.skipped()).containsExactly(
            SOURCE + "Categories.Common.EnchOptions.LvlRange Min 3, Max 2" + rest
                + "common.levels in categories.yml by hand.",
            SOURCE + "Categories.Legendary.EnchOptions.LvlRange Min 3, Max 0" + rest
                + "legendary.levels in categories.yml by hand.",
            SOURCE + "Categories.Mythical.EnchOptions.LvlRange Min 1, Max 300" + rest
                + "mythical.levels in categories.yml by hand.");
    }

    private static final String CARRIED = ". The cost comes with money, the currency CrazyEnchantments charged it in.";
    private static final String LOST_PRICE = "A lost book of Glintwork costs what its book costs unless lost-book says"
        + " otherwise. The imported lost-book keys now set its price.";

    private static String unsoldLostBooks(String ids) {
        return "CrazyEnchantments did not sell the lost books of " + ids + ". Glintwork does. To match, add lost-book:"
            + " {enabled: false} to them in categories.yml.";
    }

    @Test
    void aRaisedLostBookCostLeavesTheLostBookOnSale() {
        source.set("Categories.Common.LostBook.Cost", 1500);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly(
            "categories.yml: common lost-book none to {enabled: true, cost: 1500, currency: money}" + CARRIED);
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).containsOnlyOnce(MONEY).containsOnlyOnce(LOST_PRICE)
            .contains(unsoldLostBooks("common, rare, legendary, mythical"));
        assertThat(categories.text).isEqualTo(SHIPPED.replace("    color: gray\n", "    color: gray\n"
            + "    lost-book: {enabled: true, cost: 1500, currency: money}\n"));
        assertThat(read().lostBook("common")).contains(new Price(true, 1500, "money"));
    }

    @Test
    void aLostBookSwitchedOnKeepsThePriceOfGlintworkAndTheDifferenceIsNamed() {
        source.set("Categories.Legendary.LostBook.InGUI", true);

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).contains("CrazyEnchantments sold the lost books of legendary for 3000 money."
            + " Glintwork keeps its own prices for them: what their book costs, unless lost-book in categories.yml"
            + " says otherwise.", unsoldLostBooks("common, rare, mythical")).doesNotContain(LOST_PRICE);
        assertThat(categories.writes).isZero();
        assertThat(read().lostBook("legendary")).contains(new Price(true, 60, "xp_levels"));
    }

    @Test
    void aSwitchOnlyChangeKeepsTheOtherKeysOfTheLostBook() {
        categories.text = SHIPPED.replace("    color: gray\n", "    color: gray\n    lost-book: {enabled: false}\n");
        source.set("Categories.Common.LostBook.InGUI", true);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("categories.yml: common lost-book {enabled: false, cost: 20,"
            + " currency: xp_levels} to {enabled: true, cost: 20, currency: xp_levels}");
        assertThat(report.warnings()).doesNotContain(LOST_PRICE, MONEY);
        assertThat(categories.text).isEqualTo(SHIPPED.replace("    color: gray\n", "    color: gray\n"
            + "    lost-book: {enabled: true}\n"));
        assertThat(read().lostBook("common")).contains(new Price(true, 20, "xp_levels"));
    }

    @Test
    void aLostBookTheFileHoldsOnOneLineIsReplaced() {
        categories.text = SHIPPED.replace("    color: gray\n", "    lost-book: {cost: 10} # cheap\n    color: gray\n");
        source.set("Categories.Common.LostBook.InGUI", true);
        source.set("Categories.Common.LostBook.Currency", "XP_Level");

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("categories.yml: common lost-book {enabled: true, cost: 10,"
            + " currency: xp_levels} to {enabled: true, cost: 1000, currency: xp_levels}");
        assertThat(report.warnings()).doesNotContain(MONEY);
        assertThat(categories.text).contains("    lost-book: {cost: 1000, currency: xp_levels} # cheap\n");
    }

    @Test
    void aLostBookAndARangeWithKeysBeneathThemAreSetThroughThoseKeys() {
        categories.text = SHIPPED.replace("    success: {min: 40, max: 90}\n", "    success:\n      # lowest\n"
            + "      min: 40\n      max: 90\n").replace("    color: gray\n", "    lost-book:\n      cost: 10\n"
            + "    color: gray\n");
        source.set("Categories.Common.LostBook.Cost", 1200);
        source.set("Categories.Common.EnchOptions.SuccessPercent.Min", 30);

        ImportReport report = run();

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly(
            "categories.yml: common success {min: 40, max: 90} to {min: 30, max: 90}",
            "categories.yml: common lost-book {enabled: true, cost: 10, currency: xp_levels} to {enabled: true,"
                + " cost: 1200, currency: money}" + CARRIED);
        assertThat(categories.text).contains("    success:\n      # lowest\n      min: 30\n      max: 90\n")
            .contains("    lost-book:\n      cost: 1200\n      currency: money\n    color: gray");
        assertThat(read().lostBook("common")).contains(new Price(true, 1200, "money"));
        assertThat(read().find("common").orElseThrow().success()).isEqualTo(new IntRange(30, 90));
    }

    @Test
    void aLostBookValueGlintworkDoesNotTakeIsSkipped() {
        source.set("Categories.Common.LostBook.Cost", -1);
        source.set("Categories.Rare.LostBook.Currency", "Gems");
        source.set("Categories.Legendary.LostBook.InGUI", "maybe");

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(
            SOURCE + "Categories.Common.LostBook.Cost -1 is not a whole number from 0 to 1000000000, so it is not"
                + " imported. Set categories.common.lost-book in categories.yml by hand.",
            SOURCE + "Categories.Rare.LostBook.Currency Gems is no currency of CrazyEnchantments, which gave it for"
                + " free. Set categories.rare.lost-book in categories.yml by hand.",
            SOURCE + "Categories.Legendary.LostBook.InGUI maybe is not true or false, so it is not imported. Set"
                + " categories.legendary.lost-book in categories.yml by hand.");
        assertThat(report.warnings()).contains(unsoldLostBooks("common, rare, mythical"));
    }

    @Test
    void aLostBookSwitchThatIsNoSwitchNamesNoSaleOfCrazyEnchantments() {
        source.set("Categories.Legendary.LostBook.InGUI", "maybe");

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(SOURCE + "Categories.Legendary.LostBook.InGUI maybe is not true"
            + " or false, so it is not imported. Set categories.legendary.lost-book in categories.yml by hand.");
        assertThat(report.warnings()).contains(unsoldLostBooks("common, rare, mythical"))
            .noneMatch(line -> line.startsWith("CrazyEnchantments sold the lost books"));
        assertThat(categories.writes).isZero();
    }

    @Test
    void aCommentAfterAValueStays() {
        categories.text = SHIPPED.replace("    cost: 20\n", "    cost: 20 # per book\n");
        source.set("Categories.Common.Cost", 35);

        run();

        assertThat(categories.text).isEqualTo(SHIPPED.replace("    cost: 20\n", "    cost: 35 # per book\n"));
    }

    @Test
    void aCategoryWrittenOnOneLineGetsALineAndTheFileStays() {
        categories.text = SHIPPED.replace("  mythical:\n", "  epic: {rarity: 5, cost: 80, currency: xp_levels, success:"
            + " 50, destroy: 5, levels: 1}\n  mythical:\n");
        source.set("Categories.Epic.Cost", 90);
        source.set("Categories.Epic.Currency", "XP_Level");

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("lang/en.yml: category.epic.name none to Epic");
        assertThat(report.skipped()).containsExactly("categories.yml: categories.epic.cost could not be set to 90. The"
            + " file writes it in a form the import does not change. Set it by hand.");
        assertThat(categories.writes).isZero();
    }

    @Test
    void aCategoryGlintworkLacksANameThatIsNoIdAndASecondNameAreSkipped() {
        source.set("Categories.Heroic.Cost", 5);
        source.set("Categories.Epic Tier.Cost", 5);
        source.set("Categories.common.Cost", 5);
        source.set("Categories.Loose", 5);
        source.set("Categories.Mythical", null);

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        String range = " Min -1, Max -1 is not a range Glintwork takes (0 to 100, Min not above Max), so it is not"
            + " imported. Set categories.heroic.";
        assertThat(report.skipped()).containsExactly(
            SOURCE + "Categories.Heroic.EnchOptions.SuccessPercent" + range + "success in categories.yml by hand.",
            SOURCE + "Categories.Heroic.EnchOptions.DestroyPercent" + range + "destroy in categories.yml by hand.",
            "Categories.Heroic: categories.yml has no category heroic, and it is not added, since the values named"
                + " above are not imported. Add it there by hand, then import again.",
            "Categories.Epic Tier: the name is not a category id of Glintwork (lower case letters, digits and"
                + " underscores, starting with a letter), so nothing of it is imported.",
            "Categories.common: Common already stands for the category common, so nothing of it is imported.",
            "Categories.Loose: it holds no keys, so nothing of it is imported.");
        assertThat(report.warnings()).contains(
            "categories.yml has the category mythical, which CrazyEnchantments does not have. It is kept.",
            "CrazyEnchantments did not sell the lost books of common, rare, legendary. Glintwork does. To match, add"
                + " lost-book: {enabled: false} to them in categories.yml.");
        assertThat(report.read()).isEqualTo(CeConfigFixture.leaves(source));
        assertThat(categories.text).isEqualTo(SHIPPED);
    }

    @Test
    void aCategoryInLowerCaseIsComparedWithTheDefaultOfItsName() {
        source.getConfigurationSection("Categories.Common").getValues(true).forEach((path, value) -> {
            if (!(value instanceof ConfigurationSection)) {
                source.set("Categories.common." + path, value);
            }
        });
        source.set("Categories.Common", null);

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).contains("CrazyEnchantments did not sell the lost books of rare, legendary,"
            + " mythical, common. Glintwork does. To match, add lost-book: {enabled: false} to them in"
            + " categories.yml.");
    }

    @Test
    void theSwitchesOfALostBookAreOnlyNamedWhereTheyDiffer() {
        for (String name : List.of("Common", "Rare", "Legendary", "Mythical")) {
            source.set("Categories." + name + ".LostBook.FireworkToggle", false);
            source.set("Categories." + name + ".LostBook.Sound-Toggle", !name.equals("Rare"));
        }

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).containsExactly(CeConfigFixture.UNSOLD, CeConfigFixture.LIMITS,
            CeConfigFixture.UNSOLD_ITEMS, CeConfigFixture.PRICES,
            "Opening a lost book played no sound in CrazyEnchantments (rare). Glintwork has lost-books.sound true in"
                + " config.yml.");
    }

    @Test
    void theSwitchesOfALostBookAreComparedWithTheFileOfGlintwork() {
        config.text = config.text.replace("  sound: true\n", "  sound: false\n")
            .replace("  firework: false\n", "  firework: true\n");
        source.set("Categories.Rare.LostBook.FireworkToggle", null);
        source.set("Categories.Rare.LostBook.Sound-Toggle", "TRUE");

        ImportReport report = run();

        assertThat(report.warnings()).contains(
            "Opening a lost book set off no firework in CrazyEnchantments (rare). Glintwork has lost-books.firework"
                + " true in config.yml.",
            "Opening a lost book played a sound in CrazyEnchantments (rare). Glintwork has lost-books.sound false in"
                + " config.yml.");
    }

    @Test
    void aSecondRunImportsNothing() {
        source.set("Categories.Common.Cost", 35);
        source.set("Categories.Common.Currency", "Vault");
        source.set("Categories.Rare.Rarity", 4);
        source.set("Categories.Rare.EnchOptions.SuccessPercent.Min", 30);
        source.set("Categories.Legendary.EnchOptions.MaxLvlToggle", false);
        source.set("Categories.Legendary.LostBook.Cost", 2500);

        ImportReport first = run();
        String after = categories.text;
        ImportReport second = run();

        assertThat(first.imported()).hasSize(5);
        assertThat(first.skipped()).isEmpty();
        assertThat(second.imported()).isEmpty();
        assertThat(second.skipped()).isEmpty();
        assertThat(categories.text).isEqualTo(after);
        assertThat(categories.writes).isEqualTo(1);
    }

    @Test
    void aFileThatCannotBeEditedImportsNoCategory() {
        categories.text = null;
        source.set("Categories.Common.Cost", 35);
        source.set("Categories.Common.Slot", 5);

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly("categories.yml does not exist, so no category is imported.");
        assertThat(report.warnings()).containsExactly(CeConfigFixture.LIMITS, CeConfigFixture.UNSOLD_ITEMS,
            CeConfigFixture.PRICES);
    }

    private static final String ADDED = "categories.yml: ultimate added with rarity 5, cost 80 money, success {min: 20,"
        + " max: 60}, destroy {min: 5, max: 30}, levels {min: 2, max: 6}, lost-book {enabled: true, cost: 150,"
        + " currency: xp_levels}";

    private void ultimate() {
        source.set("Categories.Ultimate.Cost", 80);
        source.set("Categories.Ultimate.Currency", "Vault");
        source.set("Categories.Ultimate.Rarity", 5);
        source.set("Categories.Ultimate.EnchOptions.SuccessPercent.Min", 20);
        source.set("Categories.Ultimate.EnchOptions.SuccessPercent.Max", 60);
        source.set("Categories.Ultimate.EnchOptions.DestroyPercent.Min", 5);
        source.set("Categories.Ultimate.EnchOptions.DestroyPercent.Max", 30);
        source.set("Categories.Ultimate.EnchOptions.MaxLvlToggle", true);
        source.set("Categories.Ultimate.EnchOptions.LvlRange.Min", 2);
        source.set("Categories.Ultimate.EnchOptions.LvlRange.Max", 6);
        source.set("Categories.Ultimate.LostBook.InGUI", true);
        source.set("Categories.Ultimate.LostBook.Cost", 150);
        source.set("Categories.Ultimate.LostBook.Currency", "XP_Level");
    }

    @Test
    void anAddedCategoryIsWrittenAsABlock() {
        ultimate();

        ImportReport report = run();

        assertThat(report.imported()).containsExactly(ADDED, "lang/en.yml: category.ultimate.name none to Ultimate");
        assertThat(report.skipped()).isEmpty();
        assertThat(categories.text).isEqualTo(SHIPPED + """
              ultimate:
                rarity: 5
                cost: 80
                currency: money
                success: {min: 20, max: 60}
                destroy: {min: 5, max: 30}
                levels: {min: 2, max: 6}
                lost-book: {enabled: true, cost: 150, currency: xp_levels}
            """);
        assertThat(categories.writes).isEqualTo(1);
        Categories read = read();
        assertThat(read.ids()).containsExactly("common", "rare", "legendary", "mythical", "glintwork", "ultimate");
        assertThat(read.find("ultimate").orElseThrow().success()).isEqualTo(new IntRange(20, 60));
        assertThat(read.find("ultimate").orElseThrow().levels()).isEqualTo(new IntRange(2, 6));
        assertThat(read.lostBook("ultimate")).contains(new Price(true, 150, "xp_levels"));
    }

    @Test
    void anAddedCategoryTakesTheValuesCrazyEnchantmentsUsesForMissingKeys() {
        source.set("Categories.Plain.EnchOptions.SuccessPercent.Min", 10);
        source.set("Categories.Plain.EnchOptions.SuccessPercent.Max", 20);
        source.set("Categories.Plain.EnchOptions.DestroyPercent.Min", 0);
        source.set("Categories.Plain.EnchOptions.DestroyPercent.Max", 5);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("categories.yml: plain added with rarity 0, cost 100 xp_points,"
            + " success {min: 10, max: 20}, destroy {min: 0, max: 5}, levels {min: 1, max: 255}, lost-book {enabled:"
            + " false, cost: 100, currency: xp_points}", "lang/en.yml: category.plain.name none to Plain");
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).doesNotContain(MONEY).contains(CeConfigFixture.UNSOLD);
        assertThat(read().find("plain").orElseThrow().levels()).isEqualTo(new IntRange(1, 255));
        assertThat(read().lostBook("plain")).contains(new Price(false, 100, "xp_points"));
    }

    @Test
    void anAddedCategoryWithABadValueIsNotAdded() {
        ultimate();
        source.set("Categories.Ultimate.Cost", "abc");
        source.set("Categories.Ultimate.Rarity", -1);
        source.set("Categories.Ultimate.EnchOptions.SuccessPercent.Min", 70);
        source.set("Categories.Ultimate.EnchOptions.MaxLvlToggle", "sometimes");
        source.set("Categories.Ultimate.LostBook.InGUI", "maybe");
        source.set("Categories.Ultimate.LostBook.Currency", "Gems");
        source.set("Categories.Ultimate.Slot", 14);
        String hand = " in categories.yml by hand.";

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(
            SOURCE + "Categories.Ultimate.Rarity -1 is not a whole number from 0 to 1000000000, so it is not"
                + " imported. Set categories.ultimate.rarity" + hand,
            SOURCE + "Categories.Ultimate.Cost abc is not a whole number from 0 to 1000000000, so it is not imported."
                + " Set categories.ultimate.cost" + hand,
            SOURCE + "Categories.Ultimate.Currency Vault is not imported without its cost. Set"
                + " categories.ultimate.currency" + hand,
            SOURCE + "Categories.Ultimate.EnchOptions.SuccessPercent Min 70, Max 60 is not a range Glintwork takes (0"
                + " to 100, Min not above Max), so it is not imported. Set categories.ultimate.success" + hand,
            SOURCE + "Categories.Ultimate.EnchOptions.MaxLvlToggle sometimes is not true or false, so it is not"
                + " imported. Set categories.ultimate.levels" + hand,
            SOURCE + "Categories.Ultimate.LostBook.InGUI maybe is not true or false, so it is not imported. Set"
                + " categories.ultimate.lost-book" + hand,
            SOURCE + "Categories.Ultimate.LostBook.Currency Gems is no currency of CrazyEnchantments, which gave it for"
                + " free. Set categories.ultimate.lost-book" + hand,
            "Categories.Ultimate: categories.yml has no category ultimate, and it is not added, since the values"
                + " named above are not imported. Add it there by hand, then import again.");
        assertThat(categories.text).isEqualTo(SHIPPED);
        assertThat(categories.writes + shop.reads + lang.reads).isZero();
    }

    @Test
    void anAddedCategoryInAFileWithItsCategoriesOnOneLineGetsALine() {
        categories.text = "config-version: 1\ncategories: {common: {rarity: 1, cost: 20, currency: xp_levels, success:"
            + " {min: 40, max: 90}, destroy: {min: 0, max: 10}, levels: {min: 1, max: 2}}}\n";
        String before = categories.text;
        ultimate();

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).contains("Categories.Ultimate: the category ultimate could not be added to"
            + " categories.yml, which writes its categories in a form the import does not change. Add it there by"
            + " hand, then import again.");
        assertThat(categories.text).isEqualTo(before);
        assertThat(lang.reads).isZero();
    }

    @Test
    void anAddedCategoryWarnsAboutItsColor() {
        ultimate();

        ImportReport report = run();

        assertThat(report.warnings()).contains(
            "categories.yml: ultimate has no color, so its books and enchantment lines are white. Set"
                + " categories.ultimate.color to change that.",
            CeCategoryImport.TOP, MONEY,
            "CrazyEnchantments drew low levels more often. Glintwork draws every level of the range equally.");
        assertThat(report.warnings()).noneMatch(line -> line.contains("which CrazyEnchantments does not have"));
    }

    private static final String RESTART = "The category ultimate is new. The shop shows its button after a restart"
        + " of the server.";

    @Test
    void theRestartForTheButtonOfAnAddedCategoryIsNamedOnlyWhenTheButtonIsAdded() {
        ultimate();
        assertThat(run().warnings()).doesNotContain(RESTART);

        categories.text = SHIPPED;
        source.set("Categories.Ultimate.Slot", 14);
        assertThat(run().warnings()).doesNotContain(RESTART);

        categories.text = SHIPPED;
        source.set("Categories.Ultimate.Item", "NETHER_STAR");
        source.set("Categories.Ultimate.Slot", 20);
        ImportReport taken = run();
        assertThat(taken.imported()).contains("menus/shop.yml: categories.ultimate added with slot 20 and material"
            + " NETHER_STAR. Slot 19 (20 in CrazyEnchantments, which counts from 1) holds categories.common.");
        assertThat(taken.skipped()).isEmpty();
        assertThat(taken.warnings()).containsOnlyOnce(RESTART);

        categories.text = SHIPPED;
        shop.text = CeConfigFixture.shipped("/menus/shop.yml");
        source.set("Categories.Ultimate.Slot", 14);
        source.set("Categories.Ultimate.InGUI", false);
        ImportReport hidden = run();
        assertThat(hidden.imported()).containsExactly(ADDED);
        assertThat(hidden.warnings()).doesNotContain(RESTART);
        assertThat(shop.text).isEqualTo(CeConfigFixture.shipped("/menus/shop.yml"));

        categories.text = SHIPPED;
        source.set("Categories.Ultimate.InGUI", true);
        ImportReport shown = run();
        assertThat(shown.imported()).contains("menus/shop.yml: categories.ultimate added with slot 13 and material"
            + " NETHER_STAR");
        assertThat(shown.warnings()).containsOnlyOnce(RESTART);
    }

    @Test
    void aDefaultCategoryOfCrazyEnchantmentsThatTheFileLacksIsNotAdded() {
        String without = SHIPPED.substring(0, SHIPPED.indexOf("  mythical:"));
        categories.text = without;
        assertThat(CeConfigFixture.parse(without).contains("categories.legendary")).isTrue();
        assertThat(CeConfigFixture.parse(without).contains("categories.mythical")).isFalse();

        ImportReport untouched = run();

        assertThat(untouched.imported()).isEmpty();
        assertThat(untouched.skipped()).isEmpty();
        assertThat(untouched.warnings()).containsOnlyOnce("CrazyEnchantments has the category mythical, which"
            + " categories.yml does not have. The server did not change it in CrazyEnchantments, so it is not"
            + " added.").doesNotContain(MONEY).noneMatch(line -> line.contains("is new"));
        assertThat(categories.text).isEqualTo(without);
        assertThat(categories.writes + shop.reads + lang.reads).isZero();

        source.set("Categories.Mythical.Cost", 300);
        source.set("Categories.Mythical.Slot", 14);
        ImportReport edited = run();

        assertThat(edited.imported()).isEmpty();
        assertThat(edited.skipped()).containsExactly("Categories.Mythical: categories.yml has no category mythical,"
            + " so nothing of it is imported. Add it there, then import again.");
        assertThat(categories.text).isEqualTo(without);
        assertThat(categories.writes + shop.reads + lang.reads).isZero();
    }

    @Test
    void anAddedCategoryTakesItsShopButtonFromItsSlotAndItem() {
        ultimate();
        source.set("Categories.Ultimate.Slot", 14);
        source.set("Categories.Ultimate.Item", "nether_star");

        ImportReport report = run();

        assertThat(report.imported()).containsExactly(ADDED,
            "menus/shop.yml: categories.ultimate added with slot 13 and material NETHER_STAR",
            "lang/en.yml: category.ultimate.name none to Ultimate");
        assertThat(report.skipped()).isEmpty();
        assertThat(shop.text).contains("    material: WRITTEN_BOOK\n  ultimate:\n    slot: 13\n"
            + "    material: NETHER_STAR\n");
    }

    @Test
    void anAddedCategoryWithoutAnItemGetsALineForItsSlot() {
        ultimate();
        source.set("Categories.Ultimate.Slot", 14);

        ImportReport report = run();

        assertThat(report.skipped()).containsExactly("menus/shop.yml has no categories.ultimate, so"
            + " Categories.Ultimate.Slot 14 is not imported. Add categories.ultimate there with slot and material by"
            + " hand.");
        assertThat(shop.writes).isZero();
    }

    @Test
    void aSecondRunAfterAnAddedCategoryImportsNothing() {
        ultimate();
        source.set("Categories.Ultimate.Slot", 14);
        source.set("Categories.Ultimate.Item", "NETHER_STAR");
        source.set("Categories.Ultimate.Name", "&5&lUltimate Tier");

        ImportReport first = run();
        String after = categories.text;
        String shopAfter = shop.text;
        String langAfter = lang.text;
        ImportReport second = run();

        assertThat(first.imported()).hasSize(3).last().isEqualTo("lang/en.yml: category.ultimate.name none to"
            + " Ultimate Tier");
        assertThat(first.skipped()).isEmpty();
        assertThat(second.imported()).isEmpty();
        assertThat(second.skipped()).isEmpty();
        assertThat(categories.text).isEqualTo(after);
        assertThat(shop.text).isEqualTo(shopAfter);
        assertThat(lang.text).isEqualTo(langAfter);
        assertThat(categories.writes + shop.writes + lang.writes).isEqualTo(3);
    }
}
