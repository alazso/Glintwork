package so.alaz.glintwork.ce;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import so.alaz.glintwork.config.Settings;
import so.alaz.glintwork.definition.Categories;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.platform.ImportReport;

/**
 * Carries the settings a server edited under {@code Settings} of the {@code config.yml} of CrazyEnchantments over
 * to the {@code config.yml} of Glintwork, for the settings that mean the same in both: the limit and the base
 * limit of enchantments on an item, nine switches, the loss of a failed upgrade and the currency of the
 * blacksmith. A value is written only when it differs from what the file of Glintwork has.
 */
final class CeSettingsImport {

    private static final String FILE = "config.yml";
    private static final String OPTIONS = "EnchantmentOptions.";
    private static final String LIMIT = "enchanting.limit";
    private static final String BASE = "enchanting.base-limit";
    private static final int MOST = 1000;
    private static final int CE_LIMIT = 3;
    private static final String METRICS = "metrics.enabled";
    private static final String UPGRADE = "books.upgrade";
    private static final String PERMISSIONS = "The permissions crazyenchantments.limit.<n> and"
        + " crazyenchantments.base-limit.<n> are not read. Grant glintwork.limit.<n> and glintwork.base-limit.<n>.";

    private static final List<Switch> SWITCHES = List.of(
        new Switch(OPTIONS + "Limit.Change-On-Fail", key("books", "fail-takes-slot"), "true", "false",
            settings -> settings.books().failTakesSlot()),
        new Switch(OPTIONS + "IncludeVanillaEnchantments", key("enchanting", "count-vanilla"), "true", "false",
            settings -> settings.enchant().countVanilla()),
        new Switch(OPTIONS + "Armor-Upgrade.Toggle", UPGRADE, "true", "false",
            settings -> settings.books().upgrade()),
        new Switch(OPTIONS + "Armor-Upgrade.Enchantment-Break", key("books", "upgrade-destroy"), "enchantment",
            "item", settings -> settings.books().upgradeBreaksEnchantment()),
        new Switch(OPTIONS + "Right-Click-Book-Description", key("info", "book-right-click"), "true", "false",
            settings -> settings.info().bookRightClick()),
        new Switch(OPTIONS + "Right-Click-Enchantment-Table", key("shop", "enchanting-table"), "true", "false",
            settings -> settings.shop().enchantingTable()),
        new Switch("Scrambler.GUI.Toggle", key("scrambler", "animation"), "true", "false",
            settings -> settings.scrambler().animation()),
        new Switch("ProtectionCrystal.Lose-Protection-On-Death",
            key("protection-crystals", "lose-protection-on-death"), "true", "false",
            settings -> settings.protectionCrystals().loseOnDeath()),
        new Switch("GKitz.Enabled", key("kits", "enabled"), "true", "false", Settings::kits),
        new Switch("Toggle-Metrics", METRICS, "true", "false", Settings::metrics));

    private final CeSettingsDefaults defaults;

    /** @param defaults the default values of CrazyEnchantments */
    CeSettingsImport(CeSettingsDefaults defaults) {
        this.defaults = Objects.requireNonNull(defaults, "defaults");
    }

    /**
     * A switch of CrazyEnchantments that a key of Glintwork stands for.
     *
     * @param source the key beneath {@code Settings}
     * @param key the key of Glintwork
     * @param on what the key of Glintwork holds for {@code true}
     * @param off what it holds for {@code false}
     * @param now reads the switch from the settings of Glintwork
     */
    private record Switch(String source, String key, String on, String off, Predicate<Settings> now) {
    }

    /** The key {@code name} of the section {@code section} of the {@code config.yml} of Glintwork. */
    private static String key(String section, String name) {
        return section + "." + name;
    }

    /** The problem that keeps the parsed {@code config.yml} {@code yaml} from loading, or empty. */
    static Optional<String> problem(YamlConfiguration yaml) {
        try {
            Settings.read(yaml, FILE);
            return Optional.empty();
        } catch (ConfigLoadException failure) {
            return Optional.of(String.valueOf(failure.getMessage()));
        }
    }

    /** The settings of the parsed {@code config.yml} {@code yaml}, which loads. */
    static Settings settings(YamlConfiguration yaml) {
        return settings(yaml, line -> { });
    }

    /** The settings of the parsed {@code config.yml} {@code yaml}, which loads, with its warnings. */
    static Settings settings(YamlConfiguration yaml, Consumer<String> warnings) {
        try {
            return Settings.read(yaml, FILE, warnings);
        } catch (ConfigLoadException failure) {
            throw new IllegalStateException(failure);
        }
    }

    /**
     * Imports the settings of {@code settings}, the {@code Settings} section of the file.
     *
     * @param config the {@code config.yml} of Glintwork
     * @param notes receives the imported lines and the warnings
     * @param report receives a skipped line for each value that is not carried over
     */
    void run(ConfigurationSection settings, YamlTarget config, CeConfigImport.Notes notes,
             ImportReport.Builder report) {
        limits(settings, config, notes, report);
        for (Switch toggle : SWITCHES) {
            toggle(toggle, settings, config, notes, report);
        }
        CeSettingsDefaults.Read currency = defaults.read(FILE, settings, "BlackSmith.Transaction.Currency");
        if (!currency.edited()) {
            return;
        }
        String key = "blacksmith.currency";
        Optional<String> money = CeValues.currency(currency.value());
        if (money.isEmpty()) {
            report.skipped(CeConfigImport.noCurrency(currency, key, FILE));
        } else if (!money.get().equals(settings(config.yaml()).blacksmith().currency())
            && set(config, key, money.get(), notes, report) && money.get().equals(Categories.MONEY)) {
            notes.warning(config, CeConfigImport.MONEY);
        }
    }

    private void toggle(Switch toggle, ConfigurationSection settings, YamlTarget config, CeConfigImport.Notes notes,
                        ImportReport.Builder report) {
        CeSettingsDefaults.Read read = defaults.read(FILE, settings, toggle.source());
        if (!read.edited()) {
            return;
        }
        Optional<Boolean> value = CeValues.bool(read.value());
        if (value.isEmpty()) {
            report.skipped(CeConfigImport.notSwitch(read, toggle.key(), FILE));
            return;
        }
        boolean on = value.get();
        if (on == toggle.now().test(settings(config.yaml())) || on && toggle.key().equals(METRICS)) {
            return;
        }
        if (set(config, toggle.key(), on ? toggle.on() : toggle.off(), notes, report) && !on
            && toggle.key().equals(UPGRADE)) {
            notes.warning(config, UPGRADE + " false also stops the blacksmith from raising levels in Glintwork.");
        }
    }

    /** Sets {@code key} to {@code value} and notes the imported line. */
    private static boolean set(YamlTarget config, String key, String value, CeConfigImport.Notes notes,
                               ImportReport.Builder report) {
        String old = old(config, key);
        if (!CeConfigImport.apply(config, List.of(new YamlTarget.Change(key, value)), null, report)) {
            return false;
        }
        notes.imported(config, FILE + ": " + key + " " + old + " to " + value);
        return true;
    }

    private static String old(YamlTarget config, String key) {
        return config.yaml().contains(key) ? String.valueOf(config.yaml().get(key)) : "none";
    }

    private void limits(ConfigurationSection settings, YamlTarget config, CeConfigImport.Notes notes,
                        ImportReport.Builder report) {
        CeSettingsDefaults.Read toggle = defaults.read(FILE, settings, OPTIONS + "MaxAmountOfEnchantmentsToggle");
        if (toggle.edited()) {
            Optional<Boolean> limited = CeValues.bool(toggle.value());
            if (limited.isEmpty()) {
                report.skipped(CeConfigImport.notSwitch(toggle, LIMIT, FILE));
            } else if (!limited.get()) {
                report.skipped(CeConfigImport.SOURCE + "MaxAmountOfEnchantmentsToggle false is not imported, and"
                    + " neither are the limits. Glintwork has no switch for the limit: for no limit, set " + LIMIT
                    + " and " + BASE + " to " + MOST + " in " + FILE + ".");
                return;
            }
        }
        CeSettingsDefaults.Read limitRead = defaults.read(FILE, settings, OPTIONS + "Limit.Default-Limit");
        CeSettingsDefaults.Read baseRead = defaults.read(FILE, settings, OPTIONS + "Limit.Default-Base-Limit");
        OptionalInt limit = number(limitRead, LIMIT, report);
        OptionalInt base = number(baseRead, BASE, report);
        Settings now = settings(config.yaml());
        int oldLimit = now.enchant().limit();
        int oldBase = now.enchant().baseLimit();
        if (limit.isEmpty() && base.isEmpty()) {
            if (oldLimit != CE_LIMIT || oldBase != 0) {
                notes.warning("CrazyEnchantments allowed " + CE_LIMIT + " enchantments on an item and gave it 0"
                    + " places before permissions and slot crystals. Glintwork keeps " + LIMIT + " " + oldLimit
                    + " and " + BASE + " " + oldBase + " of " + FILE + ".");
            }
            return;
        }
        int newLimit = limit.orElse(oldLimit);
        int newBase = Math.min(base.orElse(oldBase), newLimit);
        List<YamlTarget.Change> changes = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        if (newLimit != oldLimit) {
            changes.add(new YamlTarget.Change(LIMIT, Integer.toString(newLimit)));
            lines.add(FILE + ": " + LIMIT + " " + old(config, LIMIT) + " to " + newLimit);
        }
        boolean unwritten = !config.yaml().contains(BASE) && newLimit != oldLimit && newBase != newLimit;
        if (newBase != oldBase) {
            changes.add(new YamlTarget.Change(BASE, Integer.toString(newBase)));
            lines.add(FILE + ": " + BASE + " " + old(config, BASE) + " to " + newBase
                + (base.isPresent() ? "" : ", so that " + LIMIT + " " + newLimit + " holds"));
        } else if (unwritten) {
            changes.add(new YamlTarget.Change(BASE, Integer.toString(newBase)));
            lines.add(FILE + ": " + BASE + " none to " + newBase + ", which it was without the key");
        }
        if (!changes.isEmpty() && CeConfigImport.apply(config, changes, null, report)) {
            lines.forEach(line -> notes.imported(config, line));
            notes.warning(config, PERMISSIONS);
        }
        Settings after = settings(config.yaml());
        if (!limitRead.edited() && after.enchant().limit() != CE_LIMIT) {
            notes.warning("CrazyEnchantments allowed " + CE_LIMIT + " enchantments on an item, whatever its base."
                + " Glintwork has " + LIMIT + " " + after.enchant().limit() + " in " + FILE + ".");
        }
        if (!baseRead.edited() && after.enchant().baseLimit() != 0) {
            notes.warning("CrazyEnchantments gave an item 0 places before permissions and slot crystals. Glintwork"
                + " has " + BASE + " " + after.enchant().baseLimit() + " in " + FILE + ".");
        }
    }

    /** The limit an edited {@code read} holds, or empty for an unedited one and, with a skipped line, a bad one. */
    private static OptionalInt number(CeSettingsDefaults.Read read, String key, ImportReport.Builder report) {
        if (!read.edited()) {
            return OptionalInt.empty();
        }
        OptionalInt number = CeValues.whole(read.value());
        if (number.isEmpty() || number.getAsInt() < 0 || number.getAsInt() > MOST) {
            report.skipped(CeConfigImport.notWhole(read, 0, MOST, key, FILE));
            return OptionalInt.empty();
        }
        return number;
    }
}
