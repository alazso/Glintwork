package so.alaz.glintwork.ce;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.LostBookSettings;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.IntRange;
import so.alaz.glintwork.definition.Price;
import so.alaz.glintwork.engine.Ids;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.platform.ImportReport;

/**
 * Carries the values a server edited under {@code Categories} of the {@code config.yml} of CrazyEnchantments over
 * to the category of the same name in lower case in {@code categories.yml}: the cost with its currency, the
 * rarity, the success, destroy and level ranges, and the lost book. Values that belong together are read as one:
 * when one of them is edited, all of them are compared with the file of Glintwork, and only what differs is
 * written. A category {@code categories.yml} lacks is not added.
 */
final class CeCategoryImport {

    private static final String FILE = "categories.yml";
    private static final int MOST = 1_000_000_000;
    private static final int HIGHEST_LEVEL = 255;
    /** The warning for an imported range of percents. */
    static final String TOP = "CrazyEnchantments never drew the top number of a range. Glintwork does.";
    private static final String LEVELS = "CrazyEnchantments drew low levels more often. Glintwork draws every level"
        + " of the range equally.";
    private static final String RARITY = "Rarity also orders and colours the enchantment lines of items in"
        + " Glintwork. Check an item after the import.";
    private static final String LOST_PRICE = "A lost book of Glintwork costs what its book costs unless lost-book"
        + " says otherwise. The imported lost-book keys now set its price.";

    private final CeSettingsDefaults defaults;

    /** @param defaults the default values of CrazyEnchantments */
    CeCategoryImport(CeSettingsDefaults defaults) {
        this.defaults = Objects.requireNonNull(defaults, "defaults");
    }

    /** The problem that keeps the parsed {@code categories.yml} {@code yaml} from loading, or empty. */
    static Optional<String> problem(YamlConfiguration yaml) {
        try {
            Categories.read(yaml, FILE);
            return Optional.empty();
        } catch (ConfigLoadException failure) {
            return Optional.of(String.valueOf(failure.getMessage()));
        }
    }

    /**
     * Imports every category of {@code categories}, the {@code Categories} section of the file.
     *
     * @param target the {@code categories.yml} of Glintwork, or {@code null} when it cannot be edited
     * @param notes receives the imported lines and the warnings
     * @param report receives a skipped line for each category and each value that is not carried over
     * @return the names of the categories of which nothing is imported and no key is looked at
     */
    Set<String> run(ConfigurationSection categories, @Nullable YamlTarget target, CeConfigImport.Notes notes,
                    ImportReport.Builder report) {
        if (target == null) {
            return categories.getKeys(false);
        }
        Set<String> whole = new LinkedHashSet<>();
        Map<String, String> first = new HashMap<>();
        List<String> unsold = new ArrayList<>();
        for (String name : categories.getKeys(false)) {
            String id = name.toLowerCase(Locale.ROOT);
            String label = "Categories." + name + ": ";
            ConfigurationSection category = categories.getConfigurationSection(name);
            String earlier = Ids.valid(id) ? first.putIfAbsent(id, name) : null;
            if (!Ids.valid(id)) {
                report.skipped(label + "the name is not a category id of Glintwork (lower case letters, digits and"
                    + " underscores, starting with a letter), so nothing of it is imported.");
            } else if (earlier != null) {
                report.skipped(label + earlier + " already stands for the category " + id + ", so nothing of it is"
                    + " imported.");
            } else if (category == null) {
                report.skipped(label + "it holds no keys, so nothing of it is imported.");
            } else if (!categories(target).ids().contains(id)) {
                report.skipped(label + FILE + " has no category " + id + ", so nothing of it is imported. Add it"
                    + " there, then import again.");
            } else {
                Entry entry = new Entry(category, id, target, notes, report);
                cost(entry);
                rarity(entry);
                range(entry, "SuccessPercent", "success");
                range(entry, "DestroyPercent", "destroy");
                levels(entry);
                if (!lostBook(entry) && categories(target).lostBook(id).orElseThrow().enabled()) {
                    unsold.add(id);
                }
                continue;
            }
            whole.add(name);
        }
        for (String id : categories(target).ids()) {
            if (!first.containsKey(id)) {
                notes.warning(FILE + " has the category " + id + ", which CrazyEnchantments does not have. It is"
                    + " kept.");
            }
        }
        if (!unsold.isEmpty()) {
            notes.warning("CrazyEnchantments did not sell the lost books of " + String.join(", ", unsold)
                + ". Glintwork does. To match, add lost-book: {enabled: false} to them in " + FILE + ".");
        }
        return whole;
    }

    /**
     * Notes one warning for each of the two switches of a lost book that a category of {@code categories} has
     * another way than {@code glintwork}.
     *
     * @param whole the names of the categories that are not looked at
     */
    void switches(ConfigurationSection categories, Set<String> whole, LostBookSettings glintwork,
                  CeConfigImport.Notes notes) {
        differing(categories, whole, "FireworkToggle", glintwork.firework(), "set off a firework",
            "set off no firework", "lost-books.firework", notes);
        differing(categories, whole, "Sound-Toggle", glintwork.sound(), "played a sound", "played no sound",
            "lost-books.sound", notes);
    }

    private void differing(ConfigurationSection categories, Set<String> whole, String key, boolean glintwork,
                           String on, String off, String setting, CeConfigImport.Notes notes) {
        List<String> ids = new ArrayList<>();
        for (String name : categories.getKeys(false)) {
            ConfigurationSection category = categories.getConfigurationSection(name);
            if (category != null && !whole.contains(name) && CeValues.bool(defaults.read(CeKeys.CONFIG, category,
                "LostBook." + key).value()).orElse(false) != glintwork) {
                ids.add(name.toLowerCase(Locale.ROOT));
            }
        }
        if (!ids.isEmpty()) {
            notes.warning("Opening a lost book " + (glintwork ? off : on) + " in CrazyEnchantments ("
                + String.join(", ", ids) + "). Glintwork has " + setting + " " + glintwork + " in config.yml.");
        }
    }

    /**
     * One category while it is imported.
     *
     * @param section its section in the file of CrazyEnchantments
     * @param id its id in Glintwork
     */
    private record Entry(ConfigurationSection section, String id, YamlTarget target, CeConfigImport.Notes notes,
                         ImportReport.Builder report) {

        String key(String key) {
            return "categories." + id + "." + key;
        }

        Category now() {
            return categories(target).find(id).orElseThrow();
        }

        void imported(String line) {
            notes.imported(target, FILE + ": " + id + " " + line);
        }
    }

    private static Categories categories(YamlTarget target) {
        try {
            return Categories.read(target.yaml(), FILE);
        } catch (ConfigLoadException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private CeSettingsDefaults.Read read(Entry entry, String key) {
        return defaults.read(CeKeys.CONFIG, entry.section(), key);
    }

    private void cost(Entry entry) {
        CeSettingsDefaults.Read cost = read(entry, "Cost");
        CeSettingsDefaults.Read currency = read(entry, "Currency");
        if (!cost.edited() && !currency.edited()) {
            return;
        }
        OptionalInt amount = amount(entry, cost, entry.key("cost"));
        Optional<String> money = CeValues.currency(currency.value());
        if (money.isEmpty()) {
            entry.report().skipped(CeConfigImport.noCurrency(currency, entry.key("cost") + " and currency", FILE));
        }
        if (amount.isEmpty() && money.isPresent() && currency.edited()) {
            entry.report().skipped(CeConfigImport.SOURCE + currency.path() + " " + currency.value()
                + " is not imported without its cost. Set " + entry.key("currency") + " in " + FILE + " by hand.");
        }
        if (amount.isEmpty() || money.isEmpty()) {
            return;
        }
        Category now = entry.now();
        List<YamlTarget.Change> changes = new ArrayList<>();
        if (amount.getAsInt() != now.cost()) {
            changes.add(new YamlTarget.Change(entry.key("cost"), Integer.toString(amount.getAsInt())));
        }
        if (!money.get().equals(now.currency())) {
            changes.add(new YamlTarget.Change(entry.key("currency"), money.get()));
        }
        if (changes.isEmpty() || !CeConfigImport.apply(entry.target(), changes, null, entry.report())) {
            return;
        }
        entry.imported("cost " + now.cost() + " " + now.currency() + " to " + amount.getAsInt() + " "
            + money.get());
        if (money.get().equals(Categories.MONEY) && !money.get().equals(now.currency())) {
            entry.notes().warning(entry.target(), CeConfigImport.MONEY);
        }
    }

    /** The amount {@code read} holds, or empty with a skipped line when it is none from 0 to {@link #MOST}. */
    private static OptionalInt amount(Entry entry, CeSettingsDefaults.Read read, String key) {
        OptionalInt amount = CeValues.whole(read.value());
        if (amount.isEmpty() || amount.getAsInt() < 0 || amount.getAsInt() > MOST) {
            entry.report().skipped(CeConfigImport.notWhole(read, 0, MOST, key, FILE));
            return OptionalInt.empty();
        }
        return amount;
    }

    private void rarity(Entry entry) {
        CeSettingsDefaults.Read rarity = read(entry, "Rarity");
        if (!rarity.edited()) {
            return;
        }
        OptionalInt wanted = amount(entry, rarity, entry.key("rarity"));
        int now = entry.now().rarity();
        if (wanted.isEmpty() || wanted.getAsInt() == now || !CeConfigImport.apply(entry.target(), List.of(
            new YamlTarget.Change(entry.key("rarity"), Integer.toString(wanted.getAsInt()))), null,
            entry.report())) {
            return;
        }
        entry.imported("rarity " + now + " to " + wanted.getAsInt());
        entry.notes().warning(entry.target(), RARITY);
    }

    private void range(Entry entry, String source, String key) {
        CeSettingsDefaults.Read min = read(entry, "EnchOptions." + source + ".Min");
        CeSettingsDefaults.Read max = read(entry, "EnchOptions." + source + ".Max");
        if (!min.edited() && !max.edited()) {
            return;
        }
        OptionalInt low = CeValues.whole(min.value());
        OptionalInt high = CeValues.whole(max.value());
        if (low.isEmpty() || high.isEmpty() || low.getAsInt() < 0 || high.getAsInt() > 100
            || low.getAsInt() > high.getAsInt()) {
            entry.report().skipped(noRange(entry, source, min, max, "0 to 100", key));
            return;
        }
        Category now = entry.now();
        if (write(entry, key, key.equals("success") ? now.success() : now.destroy(),
            new IntRange(low.getAsInt(), high.getAsInt()))) {
            entry.notes().warning(entry.target(), TOP);
        }
    }

    private void levels(Entry entry) {
        CeSettingsDefaults.Read toggle = read(entry, "EnchOptions.MaxLvlToggle");
        CeSettingsDefaults.Read min = read(entry, "EnchOptions.LvlRange.Min");
        CeSettingsDefaults.Read max = read(entry, "EnchOptions.LvlRange.Max");
        if (!toggle.edited() && !min.edited() && !max.edited()) {
            return;
        }
        Optional<Boolean> capped = CeValues.bool(toggle.value());
        if (capped.isEmpty()) {
            entry.report().skipped(CeConfigImport.notSwitch(toggle, entry.key("levels"), FILE));
            return;
        }
        IntRange wanted = new IntRange(1, HIGHEST_LEVEL);
        if (capped.get()) {
            OptionalInt low = CeValues.whole(min.value());
            OptionalInt high = CeValues.whole(max.value());
            if (low.isEmpty() || high.isEmpty() || high.getAsInt() < 1 || high.getAsInt() > HIGHEST_LEVEL
                || high.getAsInt() < low.getAsInt()) {
                entry.report().skipped(noRange(entry, "LvlRange", min, max, "1 to " + HIGHEST_LEVEL, "levels"));
                return;
            }
            wanted = new IntRange(Math.max(1, low.getAsInt()), high.getAsInt());
        }
        if (write(entry, "levels", entry.now().levels(), wanted)) {
            entry.notes().warning(entry.target(), LEVELS);
        }
    }

    private static String noRange(Entry entry, String source, CeSettingsDefaults.Read min,
                                  CeSettingsDefaults.Read max, String bounds, String key) {
        return CeConfigImport.SOURCE + entry.section().getCurrentPath() + ".EnchOptions." + source + " Min "
            + min.value() + ", Max " + max.value() + " is not a range Glintwork takes (" + bounds
            + ", Min not above Max), so it is not imported. Set " + entry.key(key) + " in " + FILE + " by hand.";
    }

    /** Writes the range {@code wanted} to {@code key} when it is not {@code now}, and tells whether it did. */
    private static boolean write(Entry entry, String key, IntRange now, IntRange wanted) {
        if (wanted.equals(now)) {
            return false;
        }
        String path = entry.key(key);
        if (!CeConfigImport.apply(entry.target(), List.of(new YamlTarget.Change(path, text(wanted))),
            List.of(new YamlTarget.Change(path + ".min", Integer.toString(wanted.min())),
                new YamlTarget.Change(path + ".max", Integer.toString(wanted.max()))), entry.report())) {
            return false;
        }
        entry.imported(key + " " + text(now) + " to " + text(wanted));
        return true;
    }

    private static String text(IntRange range) {
        return "{min: " + range.min() + ", max: " + range.max() + "}";
    }

    private static String text(Price price) {
        return "{enabled: " + price.enabled() + ", cost: " + price.cost() + ", currency: " + price.currency() + "}";
    }

    /** Imports the lost book of {@code entry}, and tells whether one of its three values is edited. */
    private boolean lostBook(Entry entry) {
        CeSettingsDefaults.Read inGui = read(entry, "LostBook.InGUI");
        CeSettingsDefaults.Read cost = read(entry, "LostBook.Cost");
        CeSettingsDefaults.Read currency = read(entry, "LostBook.Currency");
        if (!inGui.edited() && !cost.edited() && !currency.edited()) {
            return false;
        }
        String key = entry.key(Categories.LOST_BOOK);
        Optional<Boolean> enabled = CeValues.bool(inGui.value());
        if (enabled.isEmpty()) {
            entry.report().skipped(CeConfigImport.notSwitch(inGui, key, FILE));
        }
        OptionalInt amount = amount(entry, cost, key);
        Optional<String> money = CeValues.currency(currency.value());
        if (money.isEmpty()) {
            entry.report().skipped(CeConfigImport.noCurrency(currency, key, FILE));
        }
        if (enabled.isEmpty() || amount.isEmpty() || money.isEmpty()) {
            return true;
        }
        Price wanted = new Price(enabled.get(), amount.getAsInt(), money.get());
        Price now = categories(entry.target()).lostBook(entry.id()).orElseThrow();
        if (wanted.equals(now)) {
            return true;
        }
        String old = entry.target().yaml().contains(key) ? text(now) : "none";
        if (!CeConfigImport.apply(entry.target(), List.of(new YamlTarget.Change(key, text(wanted))), List.of(
            new YamlTarget.Change(key + ".enabled", Boolean.toString(wanted.enabled())),
            new YamlTarget.Change(key + ".cost", Integer.toString(wanted.cost())),
            new YamlTarget.Change(key + ".currency", wanted.currency())), entry.report())) {
            return true;
        }
        entry.imported(Categories.LOST_BOOK + " " + old + " to " + text(wanted));
        entry.notes().warning(entry.target(), LOST_PRICE);
        if (wanted.currency().equals(Categories.MONEY)) {
            entry.notes().warning(entry.target(), CeConfigImport.MONEY);
        }
        return true;
    }
}
