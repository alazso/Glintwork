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

    private ImportReport run() {
        return CeConfigFixture.run(source, categories, config, false);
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

        assertThat(categories.text).contains("    cost : 35\n    lost-book : {enabled: true, ")
            .doesNotContain("    cost: 35").doesNotContain("    lost-book: {");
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

    @Test
    void aLostBookIsWrittenWholeWhenOneOfItsThreeValuesIsEdited() {
        source.set("Categories.Legendary.LostBook.InGUI", true);
        source.set("Categories.Common.LostBook.Cost", 1500);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly(
            "categories.yml: common lost-book none to {enabled: false, cost: 1500, currency: money}",
            "categories.yml: legendary lost-book none to {enabled: true, cost: 3000, currency: money}");
        assertThat(report.warnings()).containsOnlyOnce(MONEY).containsOnlyOnce("A lost book of Glintwork costs what"
            + " its book costs unless lost-book says otherwise. The imported lost-book keys now set its price.")
            .contains("CrazyEnchantments did not sell the lost books of rare, mythical. Glintwork does. To match,"
                + " add lost-book: {enabled: false} to them in categories.yml.");
        assertThat(categories.text).isEqualTo(SHIPPED.replace("    color: gray\n", "    color: gray\n"
            + "    lost-book: {enabled: false, cost: 1500, currency: money}\n").replace("    color: gold\n",
            "    color: gold\n    lost-book: {enabled: true, cost: 3000, currency: money}\n"));
        assertThat(read().lostBook("legendary")).contains(new Price(true, 3000, "money"));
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
        assertThat(categories.text)
            .contains("    lost-book: {enabled: true, cost: 1000, currency: xp_levels} # cheap\n");
    }

    @Test
    void aLostBookAndARangeWithKeysBeneathThemAreSetThroughThoseKeys() {
        categories.text = SHIPPED.replace("    success: {min: 40, max: 90}\n", "    success:\n      # lowest\n"
            + "      min: 40\n      max: 90\n").replace("    color: gray\n", "    lost-book:\n      cost: 10\n"
            + "    color: gray\n");
        source.set("Categories.Common.LostBook.InGUI", true);
        source.set("Categories.Common.EnchOptions.SuccessPercent.Min", 30);

        ImportReport report = run();

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly(
            "categories.yml: common success {min: 40, max: 90} to {min: 30, max: 90}",
            "categories.yml: common lost-book {enabled: true, cost: 10, currency: xp_levels} to {enabled: true,"
                + " cost: 1000, currency: money}");
        assertThat(categories.text).contains("    success:\n      # lowest\n      min: 30\n      max: 90\n")
            .contains("    lost-book:\n      cost: 1000\n      enabled: true\n      currency: money\n    color: gray");
        assertThat(read().lostBook("common")).contains(new Price(true, 1000, "money"));
        assertThat(read().find("common").orElseThrow().success()).isEqualTo(new IntRange(30, 90));
    }

    @Test
    void aLostBookWithABadValueIsSkippedWhole() {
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
        assertThat(report.warnings()).contains("CrazyEnchantments did not sell the lost books of mythical. Glintwork"
            + " does. To match, add lost-book: {enabled: false} to them in categories.yml.");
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

        assertThat(report.imported()).isEmpty();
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
        assertThat(report.skipped()).containsExactly(
            "Categories.Heroic: categories.yml has no category heroic, so nothing of it is imported. Add it there,"
                + " then import again.",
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
        source.set("Categories.Legendary.LostBook.InGUI", true);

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
}
