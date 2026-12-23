package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.DustSettings;
import so.alaz.glintwork.config.Settings;
import so.alaz.glintwork.config.ShopItem;
import so.alaz.glintwork.config.ShopItemSettings;
import so.alaz.glintwork.definition.IntRange;
import so.alaz.glintwork.definition.Price;
import so.alaz.glintwork.enchanter.MysteryDustOpen;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.item.Dust;
import so.alaz.taffy.platform.ImportReport;

class CeRatesImportTest {

    private static final String SHIPPED = CeConfigFixture.shipped("/config.yml");
    private static final String SOURCE = "config.yml of CrazyEnchantments: ";
    private static final String MONEY = CeConfigFixture.MONEY_WARNING;
    private static final String TOP = "CrazyEnchantments never drew the top number of a range. Glintwork does.";
    private static final String SCRAMBLER = "    scrambler: {enabled: true, cost: 25, currency: xp_levels}\n";
    private static final String CARRIED = ". The cost comes with money, the currency CrazyEnchantments charged it in.";
    private static final String SCRAMBLER_LINE = "config.yml: shop.items.scrambler {enabled: true, cost: 25, currency:"
        + " xp_levels} to {enabled: true, cost: 900, currency: money}" + CARRIED;
    private static final String SCRAMBLER_COST = "Settings.Costs.Scrambler.Cost";
    private static final String DUST = "{enabled: true, cost: 15, currency: xp_levels, percent: 10}";
    private static final String SUCCESS_RANGE = "Settings.Dust.SuccessDust.PercentRange.";
    private static final String DESTROY_RANGE = "Settings.Dust.DestroyDust.PercentRange.";
    private static final String BLACK = "Settings.BlackScroll.";
    private static final String TOGGLE = "Settings.Dust.MysteryDust.Dust-Toggle.";
    private static final String NO_PERCENT = " is not a percent Glintwork takes (whole numbers from 1 to 100, Min not"
        + " above Max), so it is not imported. Set shop.items.";
    private static final String NO_RANGE = " is not a range Glintwork takes (0 to 100, Min not above Max), so it is not"
        + " imported. Set scrolls.black.";

    private final YamlConfiguration source = CeConfigFixture.source();
    private final MemoryFile categories = CeConfigFixture.categories();
    private final MemoryFile config = CeConfigFixture.config();

    private ImportReport run() {
        return CeConfigFixture.run(source, categories, config, false);
    }

    private Settings read() {
        try {
            return Settings.read(CeConfigFixture.parse(config.text), "config.yml");
        } catch (Exception failure) {
            throw new AssertionError(config.text, failure);
        }
    }

    /** {@code text} with the line of the shop item {@code id} holding {@code value}. */
    private static String item(String text, String id, String value) {
        String changed = text.replaceAll("(?m)^    " + id + ": .*$",
            Matcher.quoteReplacement("    " + id + ": " + value));
        assertThat(changed).isNotEqualTo(text);
        return changed;
    }

    private static List<String> comments(String text) {
        return text.lines().filter(line -> line.strip().startsWith("#")).toList();
    }

    private static String unsold(String items) {
        return "CrazyEnchantments did not sell " + items + " in its shop. Glintwork does. To match, set enabled: false"
            + " for them under shop.items in config.yml.";
    }

    private static String prices(String items) {
        return "CrazyEnchantments sold " + items + ". Glintwork keeps its own prices for them under shop.items in"
            + " config.yml.";
    }

    @Test
    void everyItemAtItsDefaultIsLeftAloneAndTheDifferencesAreNamed() {
        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(config.writes).isZero();
        assertThat(report.warnings()).containsOnlyOnce(CeConfigFixture.UNSOLD_ITEMS, CeConfigFixture.PRICES)
            .doesNotContain(MONEY, TOP);
    }

    @Test
    void aRaisedCostAloneLeavesTheItemOnSaleWithTheCurrencyOfCrazyEnchantments() {
        source.set(SCRAMBLER_COST, 1500);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("config.yml: shop.items.scrambler {enabled: true, cost: 25,"
            + " currency: xp_levels} to {enabled: true, cost: 1500, currency: money}" + CARRIED);
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).containsOnlyOnce(MONEY).contains(CeConfigFixture.UNSOLD_ITEMS);
        assertThat(read().shop().items().get(ShopItem.SCRAMBLER).price()).isEqualTo(new Price(true, 1500, "money"));
    }

    @Test
    void everyItemKeepsItsSwitchWhenOnlyItsCostIsEdited() {
        Map<ShopItem, String> costs = new EnumMap<>(ShopItem.class);
        costs.put(ShopItem.SUCCESS_DUST, "SuccessDust");
        costs.put(ShopItem.DESTROY_DUST, "DestroyDust");
        costs.put(ShopItem.WHITE_SCROLL, "WhiteScroll");
        costs.put(ShopItem.BLACK_SCROLL, "BlackScroll");
        costs.put(ShopItem.TRANSMOG_SCROLL, "TransmogScroll");
        costs.put(ShopItem.SLOT_CRYSTAL, "Slot_Crystal");
        costs.put(ShopItem.PROTECTION_CRYSTAL, "ProtectionCrystal");
        costs.put(ShopItem.SCRAMBLER, "Scrambler");
        costs.forEach((item, key) -> {
            YamlConfiguration edited = CeConfigFixture.source();
            MemoryFile file = CeConfigFixture.config();
            edited.set("Settings.Costs." + key + ".Cost", 1234);

            ImportReport report = CeConfigFixture.run(edited, CeConfigFixture.categories(), file, false);

            assertThat(report.skipped()).as(item.id()).isEmpty();
            Price price = CeSettingsImport.settings(CeConfigFixture.parse(file.text)).shop().items().get(item).price();
            assertThat(price.enabled()).as(item.id()).isTrue();
            assertThat(price.cost()).as(item.id()).isEqualTo(1234);
        });
    }

    @Test
    void anItemAServerSwitchedOnKeepsThePriceOfGlintwork() {
        config.text = item(SHIPPED, "scrambler", "{enabled: false, cost: 25, currency: xp_levels}");
        source.set("Settings.Scrambler.InGUI", true);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("config.yml: shop.items.scrambler {enabled: false, cost: 25,"
            + " currency: xp_levels} to {enabled: true, cost: 25, currency: xp_levels}");
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).contains(prices("success-dust for 500 money, destroy-dust for 500 money,"
            + " white-scroll for 2000 money, black-scroll for 1000 money, scrambler for 800 money"))
            .doesNotContain(MONEY);
        assertThat(read().shop().items().get(ShopItem.SCRAMBLER))
            .isEqualTo(new ShopItemSettings(new Price(true, 25, "xp_levels"), 0));
    }

    @Test
    void anEditedPriceIsImportedBesideASwitchThatIsNoSwitch() {
        source.set("Settings.Scrambler.InGUI", "maybe");
        source.set(SCRAMBLER_COST, 900);

        ImportReport report = run();

        assertThat(report.skipped()).containsExactly(SOURCE + "Settings.Scrambler.InGUI maybe is not true or false, so"
            + " it is not imported. Set shop.items.scrambler in config.yml by hand.");
        assertThat(report.imported()).containsExactly(SCRAMBLER_LINE);
    }

    @Test
    void anEditedCurrencyTakesTheCostOfCrazyEnchantmentsAndLeavesTheSwitch() {
        source.set("Settings.Costs.Slot_Crystal.Currency", "XP_Total");

        ImportReport crystal = run();

        assertThat(crystal.imported()).containsExactly("config.yml: shop.items.slot-crystal {enabled: true, cost: 50,"
            + " currency: xp_levels} to {enabled: true, cost: 500, currency: xp_points}");
        assertThat(crystal.warnings()).doesNotContain(MONEY)
            .contains(unsold("mystery-dust, transmog-scroll, slot-crystal, protection-crystal, scrambler"));

        source.set("Settings.Costs.WhiteScroll.Cost", 50);

        ImportReport scroll = run();

        assertThat(scroll.imported()).containsExactly("config.yml: shop.items.white-scroll {enabled: true, cost: 30,"
            + " currency: xp_levels} to {enabled: true, cost: 50, currency: money}" + CARRIED);
        assertThat(scroll.warnings()).containsOnlyOnce(MONEY).contains(prices("success-dust for 500 money,"
            + " destroy-dust for 500 money, black-scroll for 1000 money"));
        assertThat(read().shop().items().get(ShopItem.SLOT_CRYSTAL).price())
            .isEqualTo(new Price(true, 500, "xp_points"));
    }

    @Test
    void aMissingKeyHasTheValueCrazyEnchantmentsUses() {
        source.set("Settings.Costs", null);
        source.set("Settings.Scrambler.InGUI", null);

        ImportReport report = run();

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).hasSize(8).first().isEqualTo("config.yml: shop.items.success-dust " + DUST
            + " to {enabled: true, cost: 100, currency: xp_levels, percent: 10}");
        assertThat(report.imported()).last().isEqualTo("config.yml: shop.items.scrambler {enabled: true, cost: 25,"
            + " currency: xp_levels} to {enabled: true, cost: 100, currency: xp_levels}");
        Map<ShopItem, ShopItemSettings> items = read().shop().items();
        for (ShopItem item : ShopItem.CONFIGURED) {
            Price expected = new Price(true, item == ShopItem.MYSTERY_DUST ? 10 : 100, "xp_levels");
            assertThat(items.get(item).price()).as(item.id()).isEqualTo(expected);
        }
        assertThat(report.warnings()).doesNotContain(MONEY)
            .contains(unsold("mystery-dust, transmog-scroll, slot-crystal, protection-crystal"))
            .noneMatch(line -> line.startsWith("CrazyEnchantments sold "));
    }

    @Test
    void aValueGlintworkDoesNotTakeLeavesTheItem() {
        source.set("Settings.Scrambler.InGUI", "maybe");
        source.set("Settings.Costs.WhiteScroll.Cost", -5);
        source.set("Settings.Costs.BlackScroll.Cost", 2_000_000_000);
        source.set("Settings.Costs.Slot_Crystal.Currency", "Gems");
        String whole = " is not a whole number from 0 to 1000000000, so it is not imported. Set shop.items.";

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(
            SOURCE + "Settings.Costs.WhiteScroll.Cost -5" + whole + "white-scroll in config.yml by hand.",
            SOURCE + "Settings.Costs.BlackScroll.Cost 2000000000" + whole + "black-scroll in config.yml by hand.",
            SOURCE + "Settings.Costs.Slot_Crystal.Currency Gems is no currency of CrazyEnchantments, which gave it for"
                + " free. Set shop.items.slot-crystal in config.yml by hand.",
            SOURCE + "Settings.Scrambler.InGUI maybe is not true or false, so it is not imported. Set"
                + " shop.items.scrambler in config.yml by hand.");
        assertThat(report.warnings()).contains(prices("success-dust for 500 money, destroy-dust for 500 money"),
            unsold("mystery-dust, transmog-scroll, slot-crystal, protection-crystal"));
        assertThat(config.writes).isZero();
        assertThat(config.text).isEqualTo(SHIPPED);
    }

    @Test
    void anItemWrittenAsKeysBeneathItIsSetKeyByKey() {
        config.text = SHIPPED.replace(SCRAMBLER,
            "    scrambler:\n      enabled: true\n      cost: 25 # cheap\n      currency: xp_levels\n");
        source.set(SCRAMBLER_COST, 900);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly(SCRAMBLER_LINE);
        assertThat(report.skipped()).isEmpty();
        assertThat(config.text).isEqualTo(SHIPPED.replace(SCRAMBLER,
            "    scrambler:\n      enabled: true\n      cost: 900 # cheap\n      currency: money\n"));
    }

    @Test
    void anItemWrittenAsKeysBeneathItGetsTheKeyItLacks() {
        config.text = SHIPPED.replace(SCRAMBLER, "    scrambler:\n      cost: 25\n      note: kept\n");
        source.set("Settings.Costs.Scrambler.Cost", 900);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly(SCRAMBLER_LINE);
        assertThat(config.text).isEqualTo(SHIPPED.replace(SCRAMBLER, "    scrambler:\n      cost: 900\n"
            + "      note: kept\n      currency: money\n"));
        assertThat(read().shop().items().get(ShopItem.SCRAMBLER).price()).isEqualTo(new Price(true, 900, "money"));
    }

    @Test
    void anItemTheFileLacksIsAdded() {
        config.text = SHIPPED.replace(SCRAMBLER, "");
        source.set("Settings.Costs.Scrambler.Cost", 900);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly(
            "config.yml: shop.items.scrambler none to {enabled: true, cost: 900, currency: money}" + CARRIED);
        assertThat(report.warnings()).containsOnlyOnce(MONEY);
        assertThat(config.text).contains("    protection-crystal: {enabled: true, cost: 40, currency: xp_levels}\n"
            + "    scrambler: {enabled: true, cost: 900, currency: money}\n");
        assertThat(read().shop().items().get(ShopItem.SCRAMBLER).price()).isEqualTo(new Price(true, 900, "money"));
    }

    @Test
    void aFlowMapWithAKeyTheImportDoesNotKnowIsLeft() {
        config.text = item(SHIPPED, "scrambler", "{enabled: true, cost: 25, currency: xp_levels, note: 1}");
        String before = config.text;
        source.set(SCRAMBLER_COST, 900);

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly("config.yml: shop.items.scrambler.cost could not be set to 900"
            + " and shop.items.scrambler.currency to money. The file writes them in a form the import does not change."
            + " Set them by hand.");
        assertThat(report.warnings()).doesNotContain(MONEY);
        assertThat(config.text).isEqualTo(before);
        assertThat(config.writes).isZero();
    }

    @Test
    void aPercentOnAnItemThatHasNoneIsNotDropped() {
        config.text = item(SHIPPED, "scrambler", "{enabled: true, cost: 25, currency: xp_levels, percent: 4}");
        String before = config.text;
        source.set(SCRAMBLER_COST, 900);

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly("config.yml: shop.items.scrambler.cost could not be set to 900"
            + " and shop.items.scrambler.currency to money. The file writes them in a form the import does not change."
            + " Set them by hand.");
        assertThat(config.text).isEqualTo(before);
        assertThat(config.writes).isZero();

        config.text = SHIPPED.replace(SCRAMBLER,
            "    scrambler:\n      enabled: true\n      cost: 25\n      currency: xp_levels\n      percent: 4\n");

        assertThat(run().imported()).containsExactly(SCRAMBLER_LINE);
        assertThat(config.text).isEqualTo(SHIPPED.replace(SCRAMBLER,
            "    scrambler:\n      enabled: true\n      cost: 900\n      currency: money\n      percent: 4\n"));
    }

    @Test
    void anItemThatAlreadyMatchesIsNotWritten() {
        config.text = item(SHIPPED, "scrambler", "{enabled: true, cost: 900, currency: money}");
        source.set(SCRAMBLER_COST, 900);

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).doesNotContain(MONEY);
        assertThat(config.writes).isZero();
    }

    @Test
    void aSecondImportChangesNothing() {
        source.set(SCRAMBLER_COST, 900);
        source.set("Settings.Costs.DestroyDust.Cost", 40);
        source.set(SUCCESS_RANGE + "Min", 30);
        source.set(BLACK + "SuccessChance.Max", 60);
        source.set(TOGGLE + "Success", false);

        ImportReport first = run();
        String after = config.text;
        ImportReport second = run();

        assertThat(first.imported()).hasSize(7);
        assertThat(first.skipped()).isEmpty();
        assertThat(second.imported()).isEmpty();
        assertThat(second.skipped()).isEmpty();
        assertThat(second.warnings()).doesNotContain(MONEY, TOP);
        assertThat(config.text).isEqualTo(after);
        assertThat(config.writes).isEqualTo(1);
        assertThat(comments(after)).isEqualTo(comments(SHIPPED));
    }

    @Test
    void aPreviewReportsWhatARealRunDoesAndWritesNothing() {
        source.set(SCRAMBLER_COST, 900);
        source.set(DESTROY_RANGE + "Max", 20);
        source.set(BLACK + "DestroyChance.Min", 80);
        source.set(TOGGLE + "Failed", false);

        ImportReport preview = CeConfigFixture.run(source, categories, config, true);

        assertThat(config.writes).isZero();
        assertThat(config.text).isEqualTo(SHIPPED);
        ImportReport applied = run();
        assertThat(preview).isEqualTo(applied);
        assertThat(applied.imported()).containsExactly(SCRAMBLER_LINE, "config.yml: dust.mystery.failed 20 to 0");
        assertThat(applied.skipped()).hasSize(2);
        assertThat(config.writes).isEqualTo(1);
    }

    @Test
    void theUnsoldAndPriceWarningsFollowTheFileOfGlintwork() {
        String off = "{enabled: false, cost: 5, currency: xp_levels}";
        config.text = item(item(item(SHIPPED, "transmog-scroll", off), "mystery-dust",
            "{enabled: false, cost: 10, currency: xp_levels, percent: 25}"), "white-scroll",
            "{enabled: true, cost: 2000, currency: money}");

        assertThat(run().warnings()).contains(unsold("slot-crystal, protection-crystal, scrambler"),
            prices("success-dust for 500 money, destroy-dust for 500 money, black-scroll for 1000 money"));

        for (String id : List.of("slot-crystal", "protection-crystal", "scrambler")) {
            config.text = item(config.text, id, off);
        }
        config.text = item(config.text, "black-scroll", "{enabled: true, cost: 1000, currency: money}");
        for (String id : List.of("success-dust", "destroy-dust")) {
            config.text = item(config.text, id, "{enabled: true, cost: 500, currency: money, percent: 10}");
        }

        ImportReport matching = run();

        assertThat(matching.warnings()).noneMatch(line -> line.endsWith("under shop.items in config.yml."));
        assertThat(matching.imported()).isEmpty();
        assertThat(config.writes).isZero();
    }

    @Test
    void aRangeOfOnePercentBecomesThePercentOfTheDust() {
        source.set(SUCCESS_RANGE + "Max", 5);
        source.set(SUCCESS_RANGE + "Min", 5);
        source.set(DESTROY_RANGE + "Max", "6");
        source.set(DESTROY_RANGE + "Min", 5);
        String five = "{enabled: true, cost: 15, currency: xp_levels, percent: 5}";

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("config.yml: shop.items.success-dust " + DUST + " to " + five,
            "config.yml: shop.items.destroy-dust " + DUST + " to " + five);
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).doesNotContain(MONEY).contains(CeConfigFixture.PRICES);
        assertThat(read().shop().items().get(ShopItem.DESTROY_DUST).percent()).isEqualTo(5);

        source.set(SUCCESS_RANGE + "Max", 30);
        source.set(SUCCESS_RANGE + "Min", null);

        assertThat(run().imported()).containsExactly("config.yml: shop.items.success-dust " + five
            + " to {enabled: true, cost: 15, currency: xp_levels, percent: 30}");
        assertThat(read().shop().items().get(ShopItem.SUCCESS_DUST).percent()).isEqualTo(30);
    }

    @Test
    void aWiderRangeIsReported() {
        source.set(SUCCESS_RANGE + "Max", 20);

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(SOURCE + "Settings.Dust.SuccessDust.PercentRange Min 2, Max 20 is"
            + " not imported. CrazyEnchantments sold a dust of a percent from Min to one under Max. Glintwork sells a"
            + " dust of one percent. Set shop.items.success-dust.percent in config.yml by hand.");
        assertThat(config.writes).isZero();
    }

    @Test
    void aRangeThatIsNoPercentIsReported() {
        source.set(SUCCESS_RANGE + "Max", 0);
        source.set(SUCCESS_RANGE + "Min", 0);
        source.set(DESTROY_RANGE + "Max", "many");
        String success = SOURCE + "Settings.Dust.SuccessDust.PercentRange Min ";
        String destroy = SOURCE + "Settings.Dust.DestroyDust.PercentRange Min ";

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(
            success + "0, Max 0" + NO_PERCENT + "success-dust.percent in config.yml by hand.",
            destroy + "2, Max many" + NO_PERCENT + "destroy-dust.percent in config.yml by hand.");

        source.set(SUCCESS_RANGE + "Max", 5);
        source.set(SUCCESS_RANGE + "Min", 9);
        source.set(DESTROY_RANGE + "Max", 150);
        source.set(DESTROY_RANGE + "Min", null);

        assertThat(run().skipped()).containsExactly(
            success + "9, Max 5" + NO_PERCENT + "success-dust.percent in config.yml by hand.",
            destroy + "150, Max 150" + NO_PERCENT + "destroy-dust.percent in config.yml by hand.");
        assertThat(config.writes).isZero();
    }

    @Test
    void aMaxThatIsNoNumberWithNoMinIsReportedWithoutAMin() {
        source.set(SUCCESS_RANGE + "Max", "abc");
        source.set(SUCCESS_RANGE + "Min", null);

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(SOURCE + SUCCESS_RANGE + "Max abc is not a whole number, so it is"
            + " not imported. CrazyEnchantments read it as 100 and, with no Min, sold a dust of 100 percent. Set"
            + " shop.items.success-dust.percent in config.yml by hand.");
        assertThat(config.writes).isZero();
        assertThat(config.text).isEqualTo(SHIPPED);
    }

    @Test
    void anEditedPercentAndAnEditedPriceAreOneWrite() {
        source.set(SUCCESS_RANGE + "Max", 7);
        source.set(SUCCESS_RANGE + "Min", 7);
        source.set("Settings.Costs.SuccessDust.Cost", 60);
        String wanted = "{enabled: true, cost: 60, currency: money, percent: 7}";

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("config.yml: shop.items.success-dust " + DUST + " to " + wanted
            + CARRIED);
        assertThat(report.warnings()).containsOnlyOnce(MONEY);
        assertThat(config.text).isEqualTo(item(SHIPPED, "success-dust", wanted));
    }

    @Test
    void theEditedRangesOfTheBlackScrollCarryOver() {
        source.set(BLACK + "SuccessChance.Max", 60);
        source.set(BLACK + "DestroyChance.Min", "10");

        ImportReport report = run();

        assertThat(report.imported()).containsExactly(
            "config.yml: scrolls.black.success {min: 30, max: 70} to {min: 35, max: 60}",
            "config.yml: scrolls.black.destroy {min: 5, max: 20} to {min: 10, max: 25}");
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).containsOnlyOnce(TOP);
        assertThat(config.text).isEqualTo(SHIPPED
            .replace("    success: {min: 30, max: 70}\n", "    success: {min: 35, max: 60}\n")
            .replace("    destroy: {min: 5, max: 20}\n", "    destroy: {min: 10, max: 25}\n"));
        assertThat(read().scrolls().blackSuccess()).isEqualTo(new IntRange(35, 60));
        assertThat(read().scrolls().blackDestroy()).isEqualTo(new IntRange(10, 25));
    }

    @Test
    void aMissingEndHasTheValueCrazyEnchantmentsUses() {
        source.set(BLACK + "SuccessChance.Max", null);
        source.set(BLACK + "DestroyChance.Min", null);

        assertThat(run().imported()).containsExactly(
            "config.yml: scrolls.black.success {min: 30, max: 70} to {min: 35, max: 100}",
            "config.yml: scrolls.black.destroy {min: 5, max: 20} to {min: 15, max: 25}");
    }

    @Test
    void aRangeGlintworkDoesNotTakeIsReported() {
        source.set(BLACK + "SuccessChance.Min", 80);
        source.set(BLACK + "SuccessChance.Max", 40);
        source.set(BLACK + "DestroyChance.Max", 150);
        String success = SOURCE + "Settings.BlackScroll.SuccessChance Min ";

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(
            success + "80, Max 40" + NO_RANGE + "success in config.yml by hand.",
            SOURCE + "Settings.BlackScroll.DestroyChance Min 5, Max 150" + NO_RANGE
                + "destroy in config.yml by hand.");

        source.set(BLACK + "SuccessChance.Min", "low");
        source.set(BLACK + "SuccessChance.Max", 75);
        source.set(BLACK + "DestroyChance.Max", 25);

        ImportReport text = run();

        assertThat(text.skipped()).containsExactly(success + "low, Max 75" + NO_RANGE
            + "success in config.yml by hand.");
        assertThat(report.warnings()).doesNotContain(TOP);
        assertThat(text.warnings()).doesNotContain(TOP);
        assertThat(config.writes).isZero();
    }

    @Test
    void aRangeWrittenAsOneNumberOrAsKeysIsSet() {
        config.text = SHIPPED.replace("    success: {min: 30, max: 70}\n", "    success: 100 # always\n")
            .replace("    destroy: {min: 5, max: 20}\n", "    destroy:\n      # low\n      min: 5\n      max: 20\n");
        source.set(BLACK + "SuccessChance.Max", 60);
        source.set(BLACK + "DestroyChance.Min", 10);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly(
            "config.yml: scrolls.black.success {min: 100, max: 100} to {min: 35, max: 60}",
            "config.yml: scrolls.black.destroy {min: 5, max: 20} to {min: 10, max: 25}");
        assertThat(config.text).contains("    success: {min: 35, max: 60} # always\n",
            "    destroy:\n      # low\n      min: 10\n      max: 25\n");
        assertThat(read().scrolls().blackDestroy()).isEqualTo(new IntRange(10, 25));
    }

    @Test
    void aRangeTheFileLacksIsAdded() {
        config.text = SHIPPED.replace("    success: {min: 30, max: 70}\n", "");
        source.set(BLACK + "SuccessChance.Max", 60);

        assertThat(run().imported()).containsExactly(
            "config.yml: scrolls.black.success none to {min: 35, max: 60}");
        assertThat(config.text).contains("    destroy: {min: 5, max: 20}\n    success: {min: 35, max: 60}\n");
    }

    @Test
    void aRangeThatAlreadyMatchesIsNotWritten() {
        config.text = SHIPPED.replace("    success: {min: 30, max: 70}\n", "    success: {min: 35, max: 60}\n");
        source.set(BLACK + "SuccessChance.Max", 60);

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.warnings()).doesNotContain(TOP);
        assertThat(config.writes).isZero();
    }

    @Test
    void aDustSwitchedOffGetsTheShareZero() {
        source.set(TOGGLE + "Failed", false);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("config.yml: dust.mystery.failed 20 to 0");
        assertThat(report.skipped()).isEmpty();
        assertThat(config.text).isEqualTo(SHIPPED.replace("    failed: 20\n", "    failed: 0\n"));
    }

    @Test
    void unequalSharesOfTheDustsThatStayBecomeEqual() {
        source.set(TOGGLE + "Success", "false");

        assertThat(run().imported()).containsExactly("config.yml: dust.mystery.success 40 to 0",
            "config.yml: dust.mystery.destroy 40 to 1", "config.yml: dust.mystery.failed 20 to 1");
        assertThat(read().dust()).isEqualTo(new DustSettings(0, 1, 1, 1));

        config.text = SHIPPED.replace("    success: 40\n", "    success: 0\n")
            .replace("    destroy: 40\n", "    destroy: 30\n").replace("    failed: 20\n", "    failed: 30\n");
        String before = config.text;

        assertThat(run().imported()).isEmpty();
        assertThat(config.text).isEqualTo(before);
    }

    @Test
    void aShareTheFileLacksIsAdded() {
        config.text = SHIPPED.replace("    failed: 20\n", "");
        source.set(TOGGLE + "Failed", false);

        assertThat(run().imported()).containsExactly("config.yml: dust.mystery.failed none to 0");
        assertThat(read().dust()).isEqualTo(new DustSettings(40, 40, 0, 1));
    }

    @Test
    void everyDustOffIsReported() {
        for (String dust : List.of("Success", "Destroy", "Failed")) {
            source.set(TOGGLE + dust, false);
        }

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(SOURCE + "Settings.Dust.MysteryDust.Dust-Toggle has Success,"
            + " Destroy and Failed off, so a mystery dust of CrazyEnchantments became no dust. It is not imported. Set"
            + " dust.mystery in config.yml by hand.");
        assertThat(config.writes).isZero();
    }

    @Test
    void aSwitchThatIsNoSwitchIsReported() {
        source.set(TOGGLE + "Success", false);
        source.set(TOGGLE + "Failed", "maybe");

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(SOURCE + "Settings.Dust.MysteryDust.Dust-Toggle.Failed maybe is"
            + " not true or false, so it is not imported. Set dust.mystery.failed in config.yml by hand.");
        assertThat(config.writes).isZero();
    }

    private Map<Dust.Kind, Integer> kinds() {
        DustSettings dust = read().dust();
        Map<Dust.Kind, Integer> kinds = new EnumMap<>(Dust.Kind.class);
        for (int draw = 0; draw < dust.success() + dust.destroy() + dust.failed(); draw++) {
            kinds.merge(MysteryDustOpen.draw(30, dust, ShopFixtures.scripted(draw, 0)).kind(), 1, Integer::sum);
        }
        return kinds;
    }

    @Test
    void theOddsMatchCrazyEnchantments() {
        source.set(TOGGLE + "Failed", false);
        run();

        assertThat(kinds()).containsOnlyKeys(Dust.Kind.SUCCESS, Dust.Kind.DESTROY);
        assertThat(kinds().get(Dust.Kind.SUCCESS)).isEqualTo(kinds().get(Dust.Kind.DESTROY));

        source.set(TOGGLE + "Failed", true);
        source.set(TOGGLE + "Destroy", false);
        run();

        assertThat(kinds()).containsOnlyKeys(Dust.Kind.SUCCESS, Dust.Kind.FAILED);
        assertThat(kinds().get(Dust.Kind.SUCCESS)).isEqualTo(kinds().get(Dust.Kind.FAILED));

        source.set(TOGGLE + "Success", false);
        run();

        assertThat(kinds()).containsOnlyKeys(Dust.Kind.FAILED);
    }

    @Test
    void theOverridesTheCrystalChanceAndTheBlacksmithCostsGetAByHandLine() {
        source.set("Settings.CESuccessOverride", 100);
        source.set("Settings.CEFailureOverride", 0);
        source.set("Settings.ProtectionCrystal.Chance.Toggle", true);
        source.set("Settings.BlackSmith.Transaction.Costs.Power-Up", 7);
        String override = " is not imported. Glintwork has no override: a book rolls the percent it shows. For new"
            + " books, set ";

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(
            SOURCE + "Settings.CESuccessOverride 100" + override + "success of each category in categories.yml and"
                + " scrolls.black.success in config.yml to this number.",
            SOURCE + "Settings.CEFailureOverride 0" + override + "destroy of each category in categories.yml and"
                + " scrolls.black.destroy in config.yml to this number.",
            SOURCE + "Settings.ProtectionCrystal.Chance.Toggle true is not imported. Set protection-crystals.success"
                + " in config.yml by hand. Glintwork rolls it once when the crystal is applied.",
            SOURCE + "Settings.BlackSmith.Transaction.Costs.Power-Up 7 is not imported. Set blacksmith.cost in"
                + " config.yml by hand. Glintwork charges per level.");
        assertThat(config.writes).isZero();
    }
}
