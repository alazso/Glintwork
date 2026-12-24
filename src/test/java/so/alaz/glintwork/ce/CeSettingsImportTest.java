package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.Settings;
import so.alaz.taffy.platform.ImportReport;

class CeSettingsImportTest {

    private static final String SHIPPED = CeConfigFixture.shipped("/config.yml");
    private static final String SOURCE = "config.yml of CrazyEnchantments: ";
    private static final String OPTIONS = "Settings.EnchantmentOptions.";
    private static final String LIMIT = OPTIONS + "Limit.Default-Limit";
    private static final String BASE = OPTIONS + "Limit.Default-Base-Limit";
    private static final String PERMISSIONS = "The permissions crazyenchantments.limit.<n> and"
        + " crazyenchantments.base-limit.<n> are not read. Grant glintwork.limit.<n> and glintwork.base-limit.<n>.";
    private static final String LIMIT_KEPT = "CrazyEnchantments allowed 3 enchantments on an item, whatever its base."
        + " Glintwork has enchanting.limit 10 in config.yml.";
    private static final String MONEY = "A price in money needs an economy plugin. See economy.provider in config.yml.";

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

    @Test
    void everySettingAtItsDefaultIsLeftAlone() {
        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(config.writes).isZero();
        assertThat(config.text).isEqualTo(SHIPPED);
    }

    @Test
    void theEditedSwitchesAndTheCurrencyOfTheBlacksmithCarryOver() {
        source.set(OPTIONS + "Limit.Change-On-Fail", false);
        source.set(OPTIONS + "IncludeVanillaEnchantments", "true");
        source.set(OPTIONS + "Armor-Upgrade.Toggle", false);
        source.set(OPTIONS + "Armor-Upgrade.Enchantment-Break", false);
        source.set(OPTIONS + "Right-Click-Book-Description", false);
        source.set(OPTIONS + "Right-Click-Enchantment-Table", true);
        source.set("Settings.Scrambler.GUI.Toggle", false);
        source.set("Settings.ProtectionCrystal.Lose-Protection-On-Death", false);
        source.set("Settings.Toggle-Metrics", false);
        source.set("Settings.BlackSmith.Transaction.Currency", "Vault");

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("config.yml: books.fail-takes-slot true to false",
            "config.yml: enchanting.count-vanilla false to true", "config.yml: books.upgrade true to false",
            "config.yml: books.upgrade-destroy enchantment to item", "config.yml: info.book-right-click true to false",
            "config.yml: shop.enchanting-table false to true", "config.yml: scrambler.animation true to false",
            "config.yml: protection-crystals.lose-protection-on-death true to false",
            "config.yml: metrics.enabled true to false", "config.yml: blacksmith.currency xp_levels to money");
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).containsOnlyOnce(MONEY)
            .contains("books.upgrade false also stops the blacksmith from raising levels in Glintwork.");
        Settings settings = read();
        assertThat(settings.books().failTakesSlot()).isFalse();
        assertThat(settings.enchant().countVanilla()).isTrue();
        assertThat(settings.books().upgrade()).isFalse();
        assertThat(settings.books().upgradeBreaksEnchantment()).isFalse();
        assertThat(settings.info().bookRightClick()).isFalse();
        assertThat(settings.shop().enchantingTable()).isTrue();
        assertThat(settings.scrambler().animation()).isFalse();
        assertThat(settings.protectionCrystals().loseOnDeath()).isFalse();
        assertThat(settings.metrics()).isFalse();
        assertThat(settings.blacksmith().currency()).isEqualTo("money");
        assertThat(config.writes).isEqualTo(1);
        assertThat(config.text.lines().filter(line -> line.strip().startsWith("#")).toList())
            .isEqualTo(SHIPPED.lines().filter(line -> line.strip().startsWith("#")).toList());
        assertThat(run().imported()).isEmpty();
    }

    @Test
    void theKitsSwitchCarriesOverToKitsEnabled() {
        source.set("Settings.GKitz.Enabled", true);
        assertThat(run().imported()).isEmpty();

        source.set("Settings.GKitz.Enabled", false);
        ImportReport report = run();

        assertThat(report.imported()).containsExactly("config.yml: kits.enabled true to false");
        assertThat(report.skipped()).isEmpty();
        assertThat(read().kits()).isFalse();
        assertThat(config.text).isEqualTo(SHIPPED.replace("  enabled: true\n\n# The command names",
            "  enabled: false\n\n# The command names"));
        source.set("Settings.GKitz.Enabled", null);
        assertThat(run().imported()).isEmpty();
    }

    @Test
    void anEditedLimitLowersTheBaseToIt() {
        source.set(LIMIT, 5);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("config.yml: enchanting.limit 10 to 5",
            "config.yml: enchanting.base-limit 8 to 5, so that enchanting.limit 5 holds");
        assertThat(report.warnings()).containsOnlyOnce(PERMISSIONS).doesNotContain(CeConfigFixture.LIMITS);
        assertThat(config.text).isEqualTo(SHIPPED.replace("  base-limit: 8\n", "  base-limit: 5\n")
            .replace("  limit: 10\n", "  limit: 5\n"));
    }

    @Test
    void aHigherLimitLeavesTheBase() {
        source.set(LIMIT, "20");

        assertThat(run().imported()).containsExactly("config.yml: enchanting.limit 10 to 20");
        assertThat(read().enchant().baseLimit()).isEqualTo(8);
    }

    @Test
    void anEditedBaseIsWrittenUpToTheLimit() {
        source.set(BASE, 2);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("config.yml: enchanting.base-limit 8 to 2");
        assertThat(report.warnings()).contains(PERMISSIONS).doesNotContain(CeConfigFixture.LIMITS);
        assertThat(read().enchant().limit()).isEqualTo(10);
    }

    @Test
    void aBaseAboveTheLimitIsWrittenAsTheLimit() {
        source.set(LIMIT, 5);
        source.set(BASE, 20);

        assertThat(run().imported()).containsExactly("config.yml: enchanting.limit 10 to 5",
            "config.yml: enchanting.base-limit 8 to 5");
        assertThat(read().enchant().baseLimit()).isEqualTo(5);
    }

    @Test
    void aBaseTheFileLacksIsAdded() {
        config.text = SHIPPED.replace("  base-limit: 8\n", "");
        source.set(LIMIT, 5);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("config.yml: enchanting.limit 10 to 5",
            "config.yml: enchanting.base-limit none to 5, so that enchanting.limit 5 holds");
        assertThat(report.warnings()).noneMatch(line -> line.startsWith("config.yml: "));
        assertThat(config.text).contains("  grindstone-removes: false\n  base-limit: 5\n");
        assertThat(read().enchant().baseLimit()).isEqualTo(5);
    }

    @Test
    void withoutTheSwitchOfTheLimitNoLimitIsImported() {
        source.set(OPTIONS + "MaxAmountOfEnchantmentsToggle", false);
        source.set(LIMIT, 5);

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(SOURCE + "MaxAmountOfEnchantmentsToggle false is not imported,"
            + " and neither are the limits. Glintwork has no switch for the limit: for no limit, set"
            + " enchanting.limit and enchanting.base-limit to 1000 in config.yml.");
        assertThat(report.warnings()).doesNotContain(CeConfigFixture.LIMITS, PERMISSIONS);
    }

    @Test
    void aLimitThatIsNoNumberFromZeroToAThousandIsSkipped() {
        source.set(LIMIT, 5000);
        source.set(BASE, "many");
        source.set(OPTIONS + "MaxAmountOfEnchantmentsToggle", "maybe");
        String rest = " is not a whole number from 0 to 1000, so it is not imported. Set enchanting.";

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(
            SOURCE + OPTIONS + "MaxAmountOfEnchantmentsToggle maybe is not true or false, so it is not imported. Set"
                + " enchanting.limit in config.yml by hand.",
            SOURCE + LIMIT + " 5000" + rest + "limit in config.yml by hand.",
            SOURCE + BASE + " many" + rest + "base-limit in config.yml by hand.");
        assertThat(report.warnings()).contains(CeConfigFixture.LIMITS);
    }

    @Test
    void aDeletedLimitIsTheZeroCrazyEnchantmentsUses() {
        source.set(LIMIT, null);

        assertThat(run().imported()).containsExactly("config.yml: enchanting.limit 10 to 0",
            "config.yml: enchanting.base-limit 8 to 0, so that enchanting.limit 0 holds");
    }

    @Test
    void theLimitsOfCrazyEnchantmentsAreNamedOnlyWhileGlintworkHasOthers() {
        assertThat(run().warnings()).contains(CeConfigFixture.LIMITS);

        config.text = SHIPPED.replace("  base-limit: 8\n", "  base-limit: 0\n")
            .replace("  limit: 10\n", "  limit: 3\n");

        assertThat(run().warnings()).containsExactly(CeConfigFixture.UNSOLD, CeConfigFixture.UNSOLD_ITEMS,
            CeConfigFixture.PRICES, CeConfigFixture.FIREWORK, CeConfigFixture.SOUND);
    }

    @Test
    void onlyAnOptOutOfMetricsCarriesOver() {
        config.text = SHIPPED.replace("metrics:\n  enabled: true", "metrics:\n  enabled: false");

        assertThat(run().imported()).isEmpty();
        source.set("Settings.Toggle-Metrics", null);
        assertThat(run().imported()).isEmpty();
        assertThat(config.writes).isZero();

        config.text = SHIPPED;
        assertThat(run().imported()).containsExactly("config.yml: metrics.enabled true to false");
    }

    @Test
    void aSwitchThatIsNoSwitchAndAnUnknownCurrencyAreSkipped() {
        source.set(OPTIONS + "Limit.Change-On-Fail", "maybe");
        source.set("Settings.BlackSmith.Transaction.Currency", "Gems");

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(
            SOURCE + OPTIONS + "Limit.Change-On-Fail maybe is not true or false, so it is not imported. Set"
                + " books.fail-takes-slot in config.yml by hand.",
            SOURCE + "Settings.BlackSmith.Transaction.Currency Gems is no currency of CrazyEnchantments, which gave"
                + " it for free. Set blacksmith.currency in config.yml by hand.");
    }

    @Test
    void aSectionTheFileLacksIsAdded() {
        config.text = SHIPPED.replace("metrics:\n  enabled: true\n", "");
        assertThat(read().metrics()).isTrue();
        source.set("Settings.Toggle-Metrics", false);
        source.set(OPTIONS + "Limit.Change-On-Fail", false);

        ImportReport report = run();

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly("config.yml: books.fail-takes-slot true to false",
            "config.yml: metrics.enabled none to false");
        assertThat(config.text).contains("\nmetrics:\n  enabled: false\n");
        assertThat(read().metrics()).isFalse();
    }

    @Test
    void aKeyWithSpaceBeforeItsColonIsSetOnItsLine() {
        config.text = SHIPPED.replace("  limit: 10\n", "  limit : 10\n");
        source.set(LIMIT, 5);
        source.set(BASE, 5);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("config.yml: enchanting.limit 10 to 5",
            "config.yml: enchanting.base-limit 8 to 5");
        assertThat(config.text).isEqualTo(SHIPPED.replace("  base-limit: 8\n", "  base-limit: 5\n")
            .replace("  limit: 10\n", "  limit : 5\n"));
    }

    @Test
    void anEditedBaseAloneNamesTheLimitCrazyEnchantmentsHad() {
        source.set(BASE, 5);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("config.yml: enchanting.base-limit 8 to 5");
        assertThat(report.warnings()).containsOnlyOnce(PERMISSIONS, LIMIT_KEPT).doesNotContain(CeConfigFixture.LIMITS)
            .noneMatch(line -> line.contains("0 places"));

        config.text = SHIPPED.replace("  base-limit: 8\n", "  base-limit: 3\n")
            .replace("  limit: 10\n", "  limit: 3\n");
        source.set(BASE, 2);

        assertThat(run().warnings()).noneMatch(line -> line.startsWith("CrazyEnchantments allowed"));
    }

    @Test
    void anEditedLimitAloneNamesTheBaseCrazyEnchantmentsHad() {
        source.set(LIMIT, 5);

        assertThat(run().warnings()).containsOnlyOnce("CrazyEnchantments gave an item 0 places before permissions and"
            + " slot crystals. Glintwork has enchanting.base-limit 5 in config.yml.")
            .noneMatch(line -> line.startsWith("CrazyEnchantments allowed"));

        source.set(LIMIT, null);

        assertThat(run().warnings()).noneMatch(line -> line.contains("0 places"));
    }

    @Test
    void aHigherLimitWritesTheBaseTheFileLacks() {
        config.text = SHIPPED.replace("  base-limit: 8\n", "");
        assertThat(read().enchant().baseLimit()).isEqualTo(10);
        source.set(LIMIT, 20);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("config.yml: enchanting.limit 10 to 20",
            "config.yml: enchanting.base-limit none to 10, which it was without the key");
        assertThat(report.warnings()).noneMatch(line -> line.startsWith("config.yml: "));
        assertThat(read().enchant().limit()).isEqualTo(20);
        assertThat(read().enchant().baseLimit()).isEqualTo(10);
        assertThat(run().imported()).isEmpty();
    }

    @Test
    void aLimitInAFormTheImportDoesNotChangeLeavesBothLimits() {
        config.text = SHIPPED.replace("  limit: 10\n", "  limit: &max 10\n");
        source.set(LIMIT, 5);
        source.set("Settings.BlackSmith.Transaction.Currency", "Vault");

        ImportReport report = run();

        assertThat(report.skipped()).containsExactly("config.yml: enchanting.limit could not be set to 5 and"
            + " enchanting.base-limit to 5. The file writes them in a form the import does not change. Set them by"
            + " hand.");
        assertThat(report.imported()).containsExactly("config.yml: blacksmith.currency xp_levels to money");
        assertThat(read().enchant().limit()).isEqualTo(10);
    }

    @Test
    void aFileThatCannotBeEditedImportsNoSetting() {
        config.text = SHIPPED.replace("  limit: 10\n", "  limit: ten\n");
        source.set(LIMIT, 5);
        source.set("Categories.Common.Cost", 35);

        ImportReport report = run();

        assertThat(report.skipped()).containsExactly("config.yml has errors or is not UTF-8, so no setting is imported."
            + " Fix it, then import again.");
        assertThat(report.imported()).containsExactly("categories.yml: common cost 20 xp_levels to 35 xp_levels");
        assertThat(report.warnings()).containsExactly(CeConfigFixture.UNSOLD);
    }
}
