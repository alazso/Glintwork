package so.alaz.glintwork.ce;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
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
import so.alaz.glintwork.definition.Originals;
import so.alaz.glintwork.definition.Price;
import so.alaz.glintwork.engine.Ids;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.platform.ImportReport;

/**
 * Carries the values a server edited under {@code Categories} of the {@code config.yml} of CrazyEnchantments over
 * to the category of the same name in lower case in {@code categories.yml}: the cost with its currency, the
 * rarity, the success, destroy and level ranges, and the lost book, whose switch is read by itself and whose cost
 * and currency are read as one price. Values that belong together are read as one: when one of them is edited, all
 * of them are compared with the file of Glintwork, and only what differs is written. A category that
 * {@code categories.yml} and the default file of CrazyEnchantments both lack is added with all of these values, each
 * as CrazyEnchantments reads it, and only when every one of them is a value Glintwork takes. A category of the
 * default file of CrazyEnchantments that {@code categories.yml} lacks is not added.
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

    /** The ids of the categories the parsed {@code categories.yml} {@code yaml}, which loads, holds. */
    static Set<String> ids(YamlConfiguration yaml) {
        try {
            return Set.copyOf(Categories.read(yaml, FILE).ids());
        } catch (ConfigLoadException failure) {
            throw new IllegalStateException(failure);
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
        List<String> sold = new ArrayList<>();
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
                if (!defaults.category(CeKeys.CONFIG, name)) {
                    if (add(name, new Entry(category, id, target, notes, report))) {
                        continue;
                    }
                } else if (edited(category)) {
                    report.skipped(label + FILE + " has no category " + id + ", so nothing of it is imported. Add it"
                        + " there, then import again.");
                } else {
                    notes.warning("CrazyEnchantments has the category " + id + ", which " + FILE + " does not have."
                        + " The server did not change it in CrazyEnchantments, so it is not added.");
                }
            } else {
                Entry entry = new Entry(category, id, target, notes, report);
                cost(entry);
                rarity(entry);
                range(entry, "SuccessPercent", "success");
                range(entry, "DestroyPercent", "destroy");
                levels(entry);
                lostBook(entry, sold);
                CeSettingsDefaults.Read shown = read(entry, "LostBook.InGUI");
                if (!shown.edited() && !CeValues.bool(shown.value()).orElse(true)
                    && categories(target).lostBook(id).orElseThrow().enabled()) {
                    unsold.add(id);
                }
                continue;
            }
            whole.add(name);
        }
        for (String id : categories(target).ids()) {
            if (!first.containsKey(id) && !id.equals(Originals.CATEGORY)) {
                notes.warning(FILE + " has the category " + id + ", which CrazyEnchantments does not have. It is"
                    + " kept.");
            }
        }
        if (!unsold.isEmpty()) {
            notes.warning("CrazyEnchantments did not sell the lost books of " + String.join(", ", unsold)
                + ". Glintwork does. To match, add lost-book: {enabled: false} to them in " + FILE + ".");
        }
        if (!sold.isEmpty()) {
            notes.warning("CrazyEnchantments sold the lost books of " + String.join(", ", sold) + ". Glintwork keeps"
                + " its own prices for them: what their book costs, unless lost-book in " + FILE + " says otherwise.");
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

    /** Whether a server changed a key of {@code category} that CrazyEnchantments reads. */
    private boolean edited(ConfigurationSection category) {
        String start = category.getCurrentPath() + ".";
        for (Map.Entry<String, Object> entry : category.getValues(true).entrySet()) {
            CeKeys.Rule rule = CeKeys.rule(CeKeys.CONFIG, start + entry.getKey()).orElse(null);
            if (!(entry.getValue() instanceof ConfigurationSection) && rule != null
                && rule.kind() != CeKeys.Kind.UNREAD
                && defaults.edited(rule, CeKeys.CONFIG, start + entry.getKey(), entry.getValue())) {
                return true;
            }
        }
        for (CeKeys.Rule rule : CeKeys.all(CeKeys.CONFIG)) {
            String path = rule.pattern().replace("*", category.getName());
            if (rule.kind() != CeKeys.Kind.UNREAD && path.startsWith(start) && !category.getRoot().contains(path)
                && defaults.edited(rule, CeKeys.CONFIG, path, null)) {
                return true;
            }
        }
        return false;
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

    /**
     * Adds the category of {@code entry}, which {@code categories.yml} lacks, as one block with every value of a
     * category. A value that is not carried over gets its skipped line, and the category is then not added.
     *
     * @param name the name of the category in the file of CrazyEnchantments
     * @return whether the category is added
     */
    private boolean add(String name, Entry entry) {
        OptionalInt rarity = readRarity(entry);
        Optional<Price> cost = readCost(entry);
        Optional<IntRange> success = readRange(entry, "SuccessPercent", "success");
        Optional<IntRange> destroy = readRange(entry, "DestroyPercent", "destroy");
        Optional<IntRange> levels = readLevels(entry);
        Optional<Price> lostBook = readLostBook(entry);
        String label = "Categories." + name + ": ";
        String id = entry.id();
        if (rarity.isEmpty() || cost.isEmpty() || success.isEmpty() || destroy.isEmpty() || levels.isEmpty()
            || lostBook.isEmpty()) {
            entry.report().skipped(label + FILE + " has no category " + id + ", and it is not added, since the"
                + " values named above are not imported. Add it there by hand, then import again.");
            return false;
        }
        List<YamlTarget.Change> changes = List.of(
            new YamlTarget.Change(entry.key("rarity"), Integer.toString(rarity.getAsInt())),
            new YamlTarget.Change(entry.key("cost"), Integer.toString(cost.get().cost())),
            new YamlTarget.Change(entry.key("currency"), cost.get().currency()),
            new YamlTarget.Change(entry.key("success"), text(success.get())),
            new YamlTarget.Change(entry.key("destroy"), text(destroy.get())),
            new YamlTarget.Change(entry.key("levels"), text(levels.get())),
            new YamlTarget.Change(entry.key(Categories.LOST_BOOK), text(lostBook.get())));
        switch (entry.target().apply(changes)) {
            case YamlTarget.Done done -> {
            }
            case YamlTarget.Form form -> {
                entry.report().skipped(label + "the category " + id + " could not be added to " + FILE
                    + ", which writes its categories in a form the import does not change. Add it there by hand,"
                    + " then import again.");
                return false;
            }
            case YamlTarget.Rejected rejected -> {
                entry.report().skipped(label + "the category " + id + " is not added. " + FILE
                    + " would not load with it: " + rejected.problem());
                return false;
            }
        }
        entry.imported("added with rarity " + rarity.getAsInt() + ", cost " + cost.get().cost() + " "
            + cost.get().currency() + ", success " + text(success.get()) + ", destroy " + text(destroy.get())
            + ", levels " + text(levels.get()) + ", " + Categories.LOST_BOOK + " " + text(lostBook.get()));
        CeConfigImport.Notes notes = entry.notes();
        notes.warning(entry.target(), FILE + ": " + id + " has no color, so its books and enchantment lines are"
            + " white. Set categories." + id + ".color to change that.");
        notes.warning(entry.target(), TOP);
        notes.warning(entry.target(), LEVELS);
        if (cost.get().currency().equals(Categories.MONEY) || lostBook.get().currency().equals(Categories.MONEY)) {
            notes.warning(entry.target(), CeConfigImport.MONEY);
        }
        return true;
    }

    /**
     * The price of a book of {@code entry} as CrazyEnchantments reads it, or empty with a skipped line for each of
     * the cost and the currency that Glintwork does not take.
     */
    private Optional<Price> readCost(Entry entry) {
        CeSettingsDefaults.Read cost = read(entry, "Cost");
        CeSettingsDefaults.Read currency = read(entry, "Currency");
        OptionalInt amount = amount(entry, cost, entry.key("cost"));
        Optional<String> money = CeValues.currency(currency.value());
        if (money.isEmpty()) {
            entry.report().skipped(CeConfigImport.noCurrency(currency, entry.key("cost") + " and currency", FILE));
        }
        if (amount.isEmpty() && money.isPresent() && currency.edited()) {
            entry.report().skipped(CeConfigImport.SOURCE + currency.path() + " " + currency.value()
                + " is not imported without its cost. Set " + entry.key("currency") + " in " + FILE + " by hand.");
        }
        return amount.isEmpty() || money.isEmpty() ? Optional.empty()
            : Optional.of(new Price(true, amount.getAsInt(), money.get()));
    }

    private void cost(Entry entry) {
        if (!read(entry, "Cost").edited() && !read(entry, "Currency").edited()) {
            return;
        }
        Price wanted = readCost(entry).orElse(null);
        if (wanted == null) {
            return;
        }
        Category now = entry.now();
        List<YamlTarget.Change> changes = new ArrayList<>();
        if (wanted.cost() != now.cost()) {
            changes.add(new YamlTarget.Change(entry.key("cost"), Integer.toString(wanted.cost())));
        }
        if (!wanted.currency().equals(now.currency())) {
            changes.add(new YamlTarget.Change(entry.key("currency"), wanted.currency()));
        }
        if (changes.isEmpty() || !CeConfigImport.apply(entry.target(), changes, null, entry.report())) {
            return;
        }
        entry.imported("cost " + now.cost() + " " + now.currency() + " to " + wanted.cost() + " "
            + wanted.currency());
        if (wanted.currency().equals(Categories.MONEY) && !wanted.currency().equals(now.currency())) {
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

    /** The rarity of {@code entry} as CrazyEnchantments reads it, or empty with a skipped line. */
    private OptionalInt readRarity(Entry entry) {
        return amount(entry, read(entry, "Rarity"), entry.key("rarity"));
    }

    private void rarity(Entry entry) {
        if (!read(entry, "Rarity").edited()) {
            return;
        }
        OptionalInt wanted = readRarity(entry);
        int now = entry.now().rarity();
        if (wanted.isEmpty() || wanted.getAsInt() == now || !CeConfigImport.apply(entry.target(), List.of(
            new YamlTarget.Change(entry.key("rarity"), Integer.toString(wanted.getAsInt()))), null,
            entry.report())) {
            return;
        }
        entry.imported("rarity " + now + " to " + wanted.getAsInt());
        entry.notes().warning(entry.target(), RARITY);
    }

    /**
     * The range of percents {@code source} of {@code entry} as CrazyEnchantments reads it, or empty with a skipped
     * line that names {@code key}.
     */
    private Optional<IntRange> readRange(Entry entry, String source, String key) {
        CeSettingsDefaults.Read min = read(entry, "EnchOptions." + source + ".Min");
        CeSettingsDefaults.Read max = read(entry, "EnchOptions." + source + ".Max");
        OptionalInt low = CeValues.whole(min.value());
        OptionalInt high = CeValues.whole(max.value());
        if (low.isEmpty() || high.isEmpty() || low.getAsInt() < 0 || high.getAsInt() > 100
            || low.getAsInt() > high.getAsInt()) {
            entry.report().skipped(noRange(entry, source, min, max, "0 to 100", key));
            return Optional.empty();
        }
        return Optional.of(new IntRange(low.getAsInt(), high.getAsInt()));
    }

    private void range(Entry entry, String source, String key) {
        if (!read(entry, "EnchOptions." + source + ".Min").edited()
            && !read(entry, "EnchOptions." + source + ".Max").edited()) {
            return;
        }
        IntRange wanted = readRange(entry, source, key).orElse(null);
        if (wanted == null) {
            return;
        }
        Category now = entry.now();
        if (write(entry, key, key.equals("success") ? now.success() : now.destroy(), wanted)) {
            entry.notes().warning(entry.target(), TOP);
        }
    }

    /** The range of levels of {@code entry} as CrazyEnchantments reads it, or empty with a skipped line. */
    private Optional<IntRange> readLevels(Entry entry) {
        CeSettingsDefaults.Read toggle = read(entry, "EnchOptions.MaxLvlToggle");
        CeSettingsDefaults.Read min = read(entry, "EnchOptions.LvlRange.Min");
        CeSettingsDefaults.Read max = read(entry, "EnchOptions.LvlRange.Max");
        Optional<Boolean> capped = CeValues.bool(toggle.value());
        if (capped.isEmpty()) {
            entry.report().skipped(CeConfigImport.notSwitch(toggle, entry.key("levels"), FILE));
            return Optional.empty();
        }
        if (!capped.get()) {
            return Optional.of(new IntRange(1, HIGHEST_LEVEL));
        }
        OptionalInt low = CeValues.whole(min.value());
        OptionalInt high = CeValues.whole(max.value());
        if (low.isEmpty() || high.isEmpty() || high.getAsInt() < 1 || high.getAsInt() > HIGHEST_LEVEL
            || high.getAsInt() < low.getAsInt()) {
            entry.report().skipped(noRange(entry, "LvlRange", min, max, "1 to " + HIGHEST_LEVEL, "levels"));
            return Optional.empty();
        }
        return Optional.of(new IntRange(Math.max(1, low.getAsInt()), high.getAsInt()));
    }

    private void levels(Entry entry) {
        if (!read(entry, "EnchOptions.MaxLvlToggle").edited() && !read(entry, "EnchOptions.LvlRange.Min").edited()
            && !read(entry, "EnchOptions.LvlRange.Max").edited()) {
            return;
        }
        IntRange wanted = readLevels(entry).orElse(null);
        if (wanted != null && write(entry, "levels", entry.now().levels(), wanted)) {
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

    /**
     * The lost book of {@code entry} as CrazyEnchantments reads it, or empty with a skipped line for each of its
     * three values that Glintwork does not take.
     */
    private Optional<Price> readLostBook(Entry entry) {
        CeSettingsDefaults.Read inGui = read(entry, "LostBook.InGUI");
        CeSettingsDefaults.Read cost = read(entry, "LostBook.Cost");
        CeSettingsDefaults.Read currency = read(entry, "LostBook.Currency");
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
        return enabled.isEmpty() || amount.isEmpty() || money.isEmpty() ? Optional.empty()
            : Optional.of(new Price(enabled.get(), amount.getAsInt(), money.get()));
    }

    /**
     * Imports the lost book of {@code entry}: its switch when {@code LostBook.InGUI} is edited, its price when
     * {@code LostBook.Cost} or {@code LostBook.Currency} is. A lost book CrazyEnchantments sold at its unedited price,
     * which Glintwork does not ask, is added to {@code sold} as its id and that price.
     */
    private void lostBook(Entry entry, List<String> sold) {
        CeSettingsDefaults.Read inGui = read(entry, "LostBook.InGUI");
        CeSettingsDefaults.Read cost = read(entry, "LostBook.Cost");
        CeSettingsDefaults.Read currency = read(entry, "LostBook.Currency");
        String key = entry.key(Categories.LOST_BOOK);
        Price now = categories(entry.target()).lostBook(entry.id()).orElseThrow();
        boolean enabled = now.enabled();
        int amount = now.cost();
        String money = now.currency();
        boolean priced = false;
        boolean shownOn = false;
        String carried = null;
        if (inGui.edited()) {
            Optional<Boolean> shown = CeValues.bool(inGui.value());
            if (shown.isPresent()) {
                enabled = shown.get();
                shownOn = enabled;
            } else {
                entry.report().skipped(CeConfigImport.notSwitch(inGui, key, FILE));
            }
        }
        if (cost.edited() || currency.edited()) {
            OptionalInt whole = amount(entry, cost, key);
            Optional<String> charged = CeValues.currency(currency.value());
            if (charged.isEmpty()) {
                entry.report().skipped(CeConfigImport.noCurrency(currency, key, FILE));
            }
            if (whole.isPresent() && charged.isPresent()) {
                amount = whole.getAsInt();
                money = charged.get();
                priced = true;
                carried = !currency.edited() && !money.equals(now.currency()) ? money : null;
            }
        } else if (shownOn) {
            OptionalInt charged = CeValues.whole(cost.value());
            Optional<String> in = CeValues.currency(currency.value());
            if (charged.isPresent() && in.isPresent()
                && (charged.getAsInt() != now.cost() || !in.get().equals(now.currency()))) {
                sold.add(entry.id() + " for " + charged.getAsInt() + " " + in.get());
            }
        }
        Price wanted = new Price(enabled, amount, money);
        if (wanted.equals(now)) {
            return;
        }
        List<YamlTarget.Change> parts = new ArrayList<>();
        if (wanted.enabled() != now.enabled()) {
            parts.add(new YamlTarget.Change(key + ".enabled", Boolean.toString(wanted.enabled())));
        }
        if (priced && (wanted.cost() != now.cost() || !wanted.currency().equals(now.currency()))) {
            parts.add(new YamlTarget.Change(key + ".cost", Integer.toString(wanted.cost())));
            parts.add(new YamlTarget.Change(key + ".currency", wanted.currency()));
        }
        String old = entry.target().yaml().contains(key) ? text(now) : "none";
        if (!CeConfigImport.apply(entry.target(), List.of(new YamlTarget.Change(key, flow(entry, key, wanted, parts))),
            parts, entry.report())) {
            return;
        }
        entry.imported(Categories.LOST_BOOK + " " + old + " to " + text(wanted)
            + (carried == null ? "" : CeConfigImport.carried(carried)));
        if (priced) {
            entry.notes().warning(entry.target(), LOST_PRICE);
            if (wanted.currency().equals(Categories.MONEY)) {
                entry.notes().warning(entry.target(), CeConfigImport.MONEY);
            }
        }
    }

    /**
     * The lost book {@code key} of {@code entry} as one flow map: {@code wanted} whole when the file has no lost book,
     * otherwise the keys the file holds beneath it, in its order, with {@code parts} set and the parts it lacks after
     * them.
     */
    private static String flow(Entry entry, String key, Price wanted, List<YamlTarget.Change> parts) {
        ConfigurationSection held = entry.target().yaml().getConfigurationSection(key);
        if (held == null) {
            return text(wanted);
        }
        Map<String, String> values = new LinkedHashMap<>();
        for (String name : held.getKeys(false)) {
            values.put(name, String.valueOf(held.get(name)));
        }
        for (YamlTarget.Change part : parts) {
            values.put(part.path().substring(key.length() + 1), part.value());
        }
        List<String> pairs = new ArrayList<>();
        values.forEach((name, value) -> pairs.add(name + ": " + value));
        return "{" + String.join(", ", pairs) + "}";
    }
}
