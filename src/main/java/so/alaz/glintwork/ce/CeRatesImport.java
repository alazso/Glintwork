package so.alaz.glintwork.ce;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Function;
import org.bukkit.configuration.ConfigurationSection;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.DustSettings;
import so.alaz.glintwork.config.ScrollSettings;
import so.alaz.glintwork.config.ShopItem;
import so.alaz.glintwork.config.ShopItemSettings;
import so.alaz.glintwork.config.ShopSettings;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.IntRange;
import so.alaz.glintwork.definition.Price;
import so.alaz.taffy.platform.ImportReport;

/**
 * Carries the shop items and rates a server edited under {@code Settings} of the {@code config.yml} of
 * CrazyEnchantments over to the {@code config.yml} of Glintwork: for each item the shop sells its switch, and its
 * cost with its currency, read as one price, the percent of success and destroy dust when CrazyEnchantments sold
 * one percent, the two ranges of the book a black scroll gives, and the shares of the dusts a mystery dust becomes.
 * A value is written only when it differs from what the file of Glintwork has.
 */
final class CeRatesImport {

    private static final String FILE = "config.yml";
    private static final int MOST = 1_000_000_000;
    private static final String ITEMS = String.join(".", "shop", "items");
    private static final String TOGGLES = "Dust.MysteryDust.Dust-Toggle";
    private static final List<String> DUSTS = List.of("Success", "Destroy", "Failed");
    private static final Set<String> KEYS = Set.of("enabled", "cost", "currency");

    private static final List<Sold> SOLD = List.of(
        new Sold("Dust.SuccessDust", "SuccessDust", ShopItem.SUCCESS_DUST),
        new Sold("Dust.DestroyDust", "DestroyDust", ShopItem.DESTROY_DUST),
        new Sold("WhiteScroll", "WhiteScroll", ShopItem.WHITE_SCROLL),
        new Sold("BlackScroll", "BlackScroll", ShopItem.BLACK_SCROLL),
        new Sold("TransmogScroll", "TransmogScroll", ShopItem.TRANSMOG_SCROLL),
        new Sold("Slot_Crystal", "Slot_Crystal", ShopItem.SLOT_CRYSTAL),
        new Sold("ProtectionCrystal", "ProtectionCrystal", ShopItem.PROTECTION_CRYSTAL),
        new Sold("Scrambler", "Scrambler", ShopItem.SCRAMBLER));

    private final CeSettingsDefaults defaults;

    /** @param defaults the default values of CrazyEnchantments */
    CeRatesImport(CeSettingsDefaults defaults) {
        this.defaults = Objects.requireNonNull(defaults, "defaults");
    }

    /**
     * An item the shop of CrazyEnchantments sells.
     *
     * @param item the key of the item beneath {@code Settings}
     * @param costs the key of its price beneath {@code Settings.Costs}
     * @param target the item of Glintwork it stands for
     */
    private record Sold(String item, String costs, ShopItem target) {

        String inGui() {
            return item + ".InGUI";
        }

        String cost() {
            return "Costs." + costs + ".Cost";
        }

        String currency() {
            return "Costs." + costs + ".Currency";
        }
    }

    /**
     * Imports the shop items and rates of {@code settings}, the {@code Settings} section of the file.
     *
     * @param config the {@code config.yml} of Glintwork
     * @param notes receives the imported lines and the warnings
     * @param report receives a skipped line for each value that is not carried over
     */
    void run(ConfigurationSection settings, YamlTarget config, CeConfigImport.Notes notes,
             ImportReport.Builder report) {
        Set<ShopItem> switched = EnumSet.noneOf(ShopItem.class);
        Set<ShopItem> priced = EnumSet.noneOf(ShopItem.class);
        for (Sold sold : SOLD) {
            item(sold, settings, config, switched, priced, notes, report);
        }
        range(settings, "SuccessChance", "success", ScrollSettings::blackSuccess, config, notes, report);
        range(settings, "DestroyChance", "destroy", ScrollSettings::blackDestroy, config, notes, report);
        mystery(settings, config, notes, report);
        differences(settings, switched, priced, CeSettingsImport.settings(config.yaml()).shop(), notes);
    }

    /**
     * Imports the item {@code sold}: its switch when {@code InGUI} is edited, its price when its cost or its currency
     * is, and adds it to {@code switched} and {@code priced} for those.
     */
    private void item(Sold sold, ConfigurationSection settings, YamlTarget config, Set<ShopItem> switched,
                      Set<ShopItem> priced, CeConfigImport.Notes notes, ImportReport.Builder report) {
        ShopItem target = sold.target();
        String key = ITEMS + "." + target.id();
        CeSettingsDefaults.Read inGui = defaults.read(FILE, settings, sold.inGui());
        CeSettingsDefaults.Read cost = defaults.read(FILE, settings, sold.cost());
        CeSettingsDefaults.Read currency = defaults.read(FILE, settings, sold.currency());
        ShopItemSettings now = CeSettingsImport.settings(config.yaml()).shop().items().get(target);
        boolean enabled = now.price().enabled();
        int amount = now.price().cost();
        String money = now.price().currency();
        String carried = null;
        if (inGui.edited()) {
            switched.add(target);
            Optional<Boolean> shown = CeValues.bool(inGui.value());
            if (shown.isPresent()) {
                enabled = shown.get();
            } else {
                report.skipped(CeConfigImport.notSwitch(inGui, key, FILE));
            }
        }
        if (cost.edited() || currency.edited()) {
            priced.add(target);
            OptionalInt whole = CeValues.whole(cost.value());
            if (whole.isPresent() && (whole.getAsInt() < 0 || whole.getAsInt() > MOST)) {
                whole = OptionalInt.empty();
            }
            if (whole.isEmpty()) {
                report.skipped(CeConfigImport.notWhole(cost, 0, MOST, key, FILE));
            }
            Optional<String> charged = CeValues.currency(currency.value());
            if (charged.isEmpty()) {
                report.skipped(CeConfigImport.noCurrency(currency, key, FILE));
            }
            if (whole.isPresent() && charged.isPresent()) {
                amount = whole.getAsInt();
                money = charged.get();
                carried = !currency.edited() && !money.equals(now.price().currency()) ? money : null;
            }
        }
        int percent = target.hasPercent() ? percent(sold, settings, report).orElse(now.percent()) : now.percent();
        write(target, now, new ShopItemSettings(new Price(enabled, amount, money), percent), carried, config, notes,
            report);
    }

    /**
     * Sets the item {@code target} to {@code wanted} when it is not {@code now}.
     *
     * @param carried the currency of CrazyEnchantments the cost brought along, which the imported line names, or
     *     {@code null}
     */
    private static void write(ShopItem target, ShopItemSettings now, ShopItemSettings wanted,
                              @Nullable String carried, YamlTarget config, CeConfigImport.Notes notes,
                              ImportReport.Builder report) {
        if (wanted.equals(now)) {
            return;
        }
        String key = ITEMS + "." + target.id();
        String old = config.yaml().contains(key) ? text(target, now) : "none";
        List<YamlTarget.Change> parts = new ArrayList<>();
        if (wanted.price().enabled() != now.price().enabled()) {
            parts.add(new YamlTarget.Change(key + ".enabled", Boolean.toString(wanted.price().enabled())));
        }
        if (wanted.price().cost() != now.price().cost()) {
            parts.add(new YamlTarget.Change(key + ".cost", Integer.toString(wanted.price().cost())));
        }
        if (!wanted.price().currency().equals(now.price().currency())) {
            parts.add(new YamlTarget.Change(key + ".currency", wanted.price().currency()));
        }
        if (wanted.percent() != now.percent()) {
            parts.add(new YamlTarget.Change(key + ".percent", Integer.toString(wanted.percent())));
        }
        ConfigurationSection written = config.yaml().getConfigurationSection(key);
        boolean other = written != null && written.getKeys(false).stream()
            .anyMatch(name -> !KEYS.contains(name) && !(target.hasPercent() && name.equals("percent")));
        List<YamlTarget.Change> whole = List.of(new YamlTarget.Change(key, text(target, wanted)));
        if (!CeConfigImport.apply(config, other ? parts : whole, other ? null : parts, report)) {
            return;
        }
        notes.imported(config, FILE + ": " + key + " " + old + " to " + text(target, wanted)
            + (carried == null ? "" : CeConfigImport.carried(carried)));
        Price price = wanted.price();
        if (price.enabled() && price.cost() > 0 && price.currency().equals(Categories.MONEY)) {
            notes.warning(config, CeConfigImport.MONEY);
        }
    }

    /**
     * The one percent the dust {@code sold} had in the shop of CrazyEnchantments, or empty for an unedited range
     * and, with a skipped line, for a range of more than one percent and for one that holds no percent.
     */
    private OptionalInt percent(Sold sold, ConfigurationSection settings, ImportReport.Builder report) {
        String source = sold.item() + ".PercentRange";
        CeSettingsDefaults.Read max = defaults.read(FILE, settings, source + ".Max");
        CeSettingsDefaults.Read min = defaults.read(FILE, settings, source + ".Min");
        if (!max.edited() && !min.edited() && min.value() != null) {
            return OptionalInt.empty();
        }
        String hand = " Set " + ITEMS + "." + sold.target().id() + ".percent in " + FILE + " by hand.";
        OptionalInt high = CeValues.whole(max.value());
        if (min.value() == null && high.isEmpty()) {
            report.skipped(CeConfigImport.SOURCE + max.path() + " " + max.value() + " is not a whole number, so it is"
                + " not imported. CrazyEnchantments read it as 100 and, with no Min, sold a dust of 100 percent."
                + hand);
            return OptionalInt.empty();
        }
        Object least = min.value() != null ? min.value() : max.value();
        String start = CeConfigImport.SOURCE + settings.getCurrentPath() + "." + source + " Min " + least + ", Max "
            + max.value();
        OptionalInt low = CeValues.whole(least);
        boolean ordered = high.isPresent() && low.isPresent() && high.getAsInt() >= low.getAsInt();
        if (ordered && (long) high.getAsInt() - low.getAsInt() > 1) {
            report.skipped(start + " is not imported. CrazyEnchantments sold a dust of a percent from Min to one under"
                + " Max. Glintwork sells a dust of one percent." + hand);
            return OptionalInt.empty();
        }
        if (!ordered || low.getAsInt() < 1 || low.getAsInt() > 100) {
            report.skipped(start + " is not a percent Glintwork takes (whole numbers from 1 to 100, Min not above"
                + " Max), so it is not imported." + hand);
            return OptionalInt.empty();
        }
        return low;
    }

    private void range(ConfigurationSection settings, String source, String name,
                       Function<ScrollSettings, IntRange> held, YamlTarget config, CeConfigImport.Notes notes,
                       ImportReport.Builder report) {
        CeSettingsDefaults.Read min = defaults.read(FILE, settings, "BlackScroll." + source + ".Min");
        CeSettingsDefaults.Read max = defaults.read(FILE, settings, "BlackScroll." + source + ".Max");
        if (!min.edited() && !max.edited()) {
            return;
        }
        String key = "scrolls.black." + name;
        OptionalInt low = CeValues.whole(min.value());
        OptionalInt high = CeValues.whole(max.value());
        if (low.isEmpty() || high.isEmpty() || low.getAsInt() < 0 || high.getAsInt() > 100
            || low.getAsInt() > high.getAsInt()) {
            report.skipped(CeConfigImport.SOURCE + settings.getCurrentPath() + ".BlackScroll." + source + " Min "
                + min.value() + ", Max " + max.value() + " is not a range Glintwork takes (0 to 100, Min not above"
                + " Max), so it is not imported. Set " + key + " in " + FILE + " by hand.");
            return;
        }
        IntRange wanted = new IntRange(low.getAsInt(), high.getAsInt());
        IntRange now = held.apply(CeSettingsImport.settings(config.yaml()).scrolls());
        if (wanted.equals(now)) {
            return;
        }
        String old = config.yaml().contains(key) ? text(now) : "none";
        if (!CeConfigImport.apply(config, List.of(new YamlTarget.Change(key, text(wanted))),
            List.of(new YamlTarget.Change(key + ".min", Integer.toString(wanted.min())),
                new YamlTarget.Change(key + ".max", Integer.toString(wanted.max()))), report)) {
            return;
        }
        notes.imported(config, FILE + ": " + key + " " + old + " to " + text(wanted));
        notes.warning(config, CeCategoryImport.TOP);
    }

    private void mystery(ConfigurationSection settings, YamlTarget config, CeConfigImport.Notes notes,
                         ImportReport.Builder report) {
        List<CeSettingsDefaults.Read> reads = DUSTS.stream()
            .map(dust -> defaults.read(FILE, settings, TOGGLES + "." + dust)).toList();
        if (reads.stream().noneMatch(CeSettingsDefaults.Read::edited)) {
            return;
        }
        List<String> keys = DUSTS.stream().map(dust -> "dust.mystery." + dust.toLowerCase(Locale.ROOT)).toList();
        List<Boolean> on = new ArrayList<>();
        for (int index = 0; index < reads.size(); index++) {
            Optional<Boolean> value = CeValues.bool(reads.get(index).value());
            if (value.isEmpty()) {
                report.skipped(CeConfigImport.notSwitch(reads.get(index), keys.get(index), FILE));
            } else {
                on.add(value.get());
            }
        }
        if (on.size() < reads.size()) {
            return;
        }
        if (!on.contains(true)) {
            report.skipped(CeConfigImport.SOURCE + settings.getCurrentPath() + "." + TOGGLES + " has Success,"
                + " Destroy and Failed off, so a mystery dust of CrazyEnchantments became no dust. It is not"
                + " imported. Set dust.mystery in " + FILE + " by hand.");
            return;
        }
        DustSettings now = CeSettingsImport.settings(config.yaml()).dust();
        List<Integer> shares = List.of(now.success(), now.destroy(), now.failed());
        List<Integer> kept = new ArrayList<>();
        for (int index = 0; index < shares.size(); index++) {
            if (on.get(index)) {
                kept.add(shares.get(index));
            }
        }
        boolean equal = kept.getFirst() > 0 && kept.stream().distinct().count() == 1;
        List<YamlTarget.Change> changes = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        for (int index = 0; index < shares.size(); index++) {
            int wanted = !on.get(index) ? 0 : equal ? shares.get(index) : 1;
            if (wanted != shares.get(index)) {
                String key = keys.get(index);
                changes.add(new YamlTarget.Change(key, Integer.toString(wanted)));
                lines.add(FILE + ": " + key + " " + (config.yaml().contains(key) ? config.yaml().get(key) : "none")
                    + " to " + wanted);
            }
        }
        if (!changes.isEmpty() && CeConfigImport.apply(config, changes, null, report)) {
            lines.forEach(line -> notes.imported(config, line));
        }
    }

    /**
     * Notes one warning for the items {@code after} sells that CrazyEnchantments did not sell, and one for the
     * items both sell at another price. An item of {@code switched} is not in the first, and an item of
     * {@code priced} not in the second.
     */
    private void differences(ConfigurationSection settings, Set<ShopItem> switched, Set<ShopItem> priced,
                             ShopSettings after, CeConfigImport.Notes notes) {
        List<String> unsold = new ArrayList<>();
        List<String> prices = new ArrayList<>();
        for (ShopItem item : ShopItem.CONFIGURED) {
            Price price = after.items().get(item).price();
            if (!price.enabled()) {
                continue;
            }
            Optional<Sold> sold = SOLD.stream().filter(entry -> entry.target() == item).findFirst();
            if (sold.isEmpty()) {
                unsold.add(item.id());
                continue;
            }
            boolean edited = switched.contains(item);
            boolean shown = CeValues.bool(defaults.read(FILE, settings, sold.get().inGui()).value()).orElse(!edited);
            if (!shown && !edited) {
                unsold.add(item.id());
            }
            if (!shown || priced.contains(item)) {
                continue;
            }
            OptionalInt cost = CeValues.whole(defaults.read(FILE, settings, sold.get().cost()).value());
            Optional<String> currency = CeValues.currency(defaults.read(FILE, settings, sold.get().currency())
                .value());
            if (cost.isPresent() && currency.isPresent()
                && (cost.getAsInt() != price.cost() || !currency.get().equals(price.currency()))) {
                prices.add(item.id() + " for " + cost.getAsInt() + " " + currency.get());
            }
        }
        if (!unsold.isEmpty()) {
            notes.warning("CrazyEnchantments did not sell " + String.join(", ", unsold) + " in its shop. Glintwork"
                + " does. To match, set enabled: false for them under " + ITEMS + " in " + FILE + ".");
        }
        if (!prices.isEmpty()) {
            notes.warning("CrazyEnchantments sold " + String.join(", ", prices) + ". Glintwork keeps its own prices"
                + " for them under " + ITEMS + " in " + FILE + ".");
        }
    }

    private static String text(ShopItem item, ShopItemSettings sold) {
        Price price = sold.price();
        return "{enabled: " + price.enabled() + ", cost: " + price.cost() + ", currency: " + price.currency()
            + (item.hasPercent() ? ", percent: " + sold.percent() : "") + "}";
    }

    private static String text(IntRange range) {
        return "{min: " + range.min() + ", max: " + range.max() + "}";
    }
}
