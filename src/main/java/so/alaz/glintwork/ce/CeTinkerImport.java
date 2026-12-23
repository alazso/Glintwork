package so.alaz.glintwork.ce;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.regex.Pattern;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.TinkererFile;
import so.alaz.glintwork.definition.Categories;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.platform.ImportReport;

/**
 * Carries the tinkerer amounts a server edited in the {@code Tinker.yml} of CrazyEnchantments over to
 * {@code items.enchantments} of {@code tinkerer.yml}: the amounts under {@code Vanilla-Enchantments} and the
 * {@code Items} amount of each enchantment under {@code Crazy-Enchantments}. An edited {@code Settings.Currency} of
 * {@code Vault} or {@code XP_Level} sets {@code currency} and {@code items.reward}. The edited texts that Glintwork
 * shows in the same place go to a language file. The {@code Book} amounts and the other settings are not imported,
 * and an edited one gets a skipped line. {@code tinkerer.yml} is written once, and its imported lines are reported
 * only when it was written or the run is a dry run.
 */
final class CeTinkerImport {

    /** The warning for a payout in money. */
    static final String MONEY = "A payout in money needs an economy plugin. See economy.provider in config.yml.";
    /** The warning for a payout in levels. */
    static final String LEVELS = "CrazyEnchantments paid items with a bottle that gave levels. Glintwork gives the"
        + " levels at the sale.";

    private static final String FILE = TinkererFile.NAME;
    private static final String SOURCE = "Tinker.yml of CrazyEnchantments: ";
    private static final String SECTION = "Tinker";
    private static final String VANILLA = SECTION + ".Vanilla-Enchantments";
    private static final String CRAZY = SECTION + ".Crazy-Enchantments";
    private static final String ITEMS = "Items";
    private static final String BOOK = "Book";
    private static final String CURRENCY = "currency";
    private static final String REWARD = "items.reward";
    private static final String ENTRIES = "items.enchantments";
    private static final String MINECRAFT = "minecraft:";
    private static final int SHOWN = 10;
    private static final Pattern WHOLE = Pattern.compile("[0-9]{1,10}");

    /** The path of the key of each vanilla enchantment CrazyEnchantments 2.9.0 reads by an old name. */
    private static final Map<String, String> LEGACY = Map.ofEntries(
        Map.entry("PROTECTION_ENVIRONMENTAL", "protection"), Map.entry("PROTECTION_FIRE", "fire_protection"),
        Map.entry("PROTECTION_FALL", "feather_falling"), Map.entry("PROTECTION_EXPLOSIONS", "blast_protection"),
        Map.entry("PROTECTION_PROJECTILE", "projectile_protection"), Map.entry("OXYGEN", "respiration"),
        Map.entry("WATER_WORKER", "aqua_affinity"), Map.entry("DAMAGE_ALL", "sharpness"),
        Map.entry("DAMAGE_UNDEAD", "smite"), Map.entry("DAMAGE_ARTHROPODS", "bane_of_arthropods"),
        Map.entry("LOOT_BONUS_MOBS", "looting"), Map.entry("DIG_SPEED", "efficiency"),
        Map.entry("DURABILITY", "unbreaking"), Map.entry("LOOT_BONUS_BLOCKS", "fortune"),
        Map.entry("ARROW_DAMAGE", "power"), Map.entry("ARROW_KNOCKBACK", "punch"), Map.entry("ARROW_FIRE", "flame"),
        Map.entry("ARROW_INFINITE", "infinity"), Map.entry("LUCK", "luck_of_the_sea"));

    private final CeSettingsDefaults defaults;
    private final CeAliases aliases;
    private final Supplier<Set<String>> catalog;
    private final Set<String> server;
    private final CeLangImport langImport;

    /**
     * @param defaults the default values of CrazyEnchantments
     * @param aliases the Glintwork id of each enchantment of CrazyEnchantments
     * @param catalog gives the ids of the Glintwork enchantments
     * @param server the keys of the enchantments of the server, such as {@code minecraft:sharpness}
     */
    CeTinkerImport(CeSettingsDefaults defaults, CeAliases aliases, Supplier<Set<String>> catalog,
                   Set<String> server) {
        this.defaults = Objects.requireNonNull(defaults, "defaults");
        this.aliases = Objects.requireNonNull(aliases, "aliases");
        this.catalog = Objects.requireNonNull(catalog, "catalog");
        this.server = Set.copyOf(server);
        this.langImport = new CeLangImport(defaults);
    }

    /**
     * One amount of {@code Tinker.yml}.
     *
     * @param base what an item is paid for holding the enchantment
     * @param perLevel what it is paid for each level of the enchantment
     */
    record Amount(int base, int perLevel) {

        /** The amount as an entry of {@code tinkerer.yml} writes it on one line. */
        String yaml() {
            return base == 0 ? Integer.toString(perLevel) : "{base: " + base + ", per-level: " + perLevel + "}";
        }
    }

    /**
     * The amount {@code value} stands for: a whole number, or a text that, without its spaces and split on commas,
     * starts with one or two whole numbers. Each number is from 0 to {@link TinkererFile#MOST}, the first is the
     * base and the second, 0 when there is none, the amount per level. Further parts do not count.
     */
    static Optional<Amount> amount(@Nullable Object value) {
        if (value instanceof Integer || value instanceof Long) {
            long number = ((Number) value).longValue();
            return number < 0 || number > TinkererFile.MOST ? Optional.empty()
                : Optional.of(new Amount((int) number, 0));
        }
        if (!(value instanceof String text)) {
            return Optional.empty();
        }
        String[] parts = text.replace(" ", "").split(",");
        int[] numbers = new int[2];
        for (int index = 0; index < Math.min(parts.length, numbers.length); index++) {
            if (!WHOLE.matcher(parts[index]).matches() || Long.parseLong(parts[index]) > TinkererFile.MOST) {
                return Optional.empty();
            }
            numbers[index] = Integer.parseInt(parts[index]);
        }
        return Optional.of(new Amount(numbers[0], numbers[1]));
    }

    /** The problem that keeps the parsed {@code tinkerer.yml} {@code yaml} from loading, or empty. */
    static Optional<String> problem(YamlConfiguration yaml) {
        try {
            TinkererFile.read(yaml, FILE);
            return Optional.empty();
        } catch (ConfigLoadException failure) {
            return Optional.of(String.valueOf(failure.getMessage()));
        }
    }

    private static TinkererFile rates(YamlTarget target) {
        try {
            return TinkererFile.read(target.yaml(), FILE);
        } catch (ConfigLoadException failure) {
            throw new IllegalStateException(failure);
        }
    }

    /** What one run collects until the file is written. */
    private static final class Draft {

        private final List<String> imported = new ArrayList<>();
        private final Set<String> written = new LinkedHashSet<>();
        private final List<YamlTarget.Change> pending = new ArrayList<>();
        private final List<YamlTarget.Change> manual = new ArrayList<>();
    }

    /**
     * Imports the parsed {@code Tinker.yml} {@code source}.
     *
     * @param latin1 whether the file was read as Latin-1, so that a letter outside ASCII may be wrong
     * @param tinkerer the {@code tinkerer.yml} of Glintwork
     * @param lang where the texts go, or {@code null} when no text is imported
     * @param dryRun whether nothing is written
     * @param report receives one read for each value of the file, one imported line for each value set or to set,
     *     and a skipped line or a warning for what is not carried over. The imported lines of the texts go to the
     *     report of {@code lang}
     * @throws IOException when {@code tinkerer} cannot be read or written
     */
    void run(YamlConfiguration source, boolean latin1, ImportFile tinkerer, CeLangImport.@Nullable Lang lang,
             boolean dryRun, ImportReport.Builder report) throws IOException {
        YamlTarget target = YamlTarget.open(tinkerer, CeTinkerImport::problem, "no tinkerer amount", report);
        Draft draft = new Draft();
        ConfigurationSection settings = source.getConfigurationSection("Settings");
        if (settings != null) {
            currency(settings, target, draft, report);
        }
        ConfigurationSection vanilla = source.getConfigurationSection(VANILLA);
        ConfigurationSection crazy = source.getConfigurationSection(CRAZY);
        if (vanilla != null) {
            vanilla(vanilla, target, draft, report);
        }
        if (crazy != null) {
            crazy(crazy, target, draft, report);
        }
        if (target != null) {
            retry(target, draft, report);
        }
        if (crazy != null) {
            books(crazy, report);
        }
        List<String> warnings = new ArrayList<>();
        if (!source.isConfigurationSection(SECTION)) {
            warnings.add("Tinker.yml of CrazyEnchantments has no " + SECTION + " section.");
        } else if (target != null) {
            missing(source, rates(target), warnings);
        }
        if (lang != null) {
            langImport.tinker(source, latin1, lang, dryRun, report);
        }
        List<String> unread = walk(source, report);
        if (target != null && target.changed()) {
            if (target.write(dryRun)) {
                draft.imported.forEach(report::imported);
                draft.written.forEach(report::warning);
            } else {
                report.skipped(FILE + " changed while the import ran, so nothing was written to it. Import again.");
            }
        }
        warnings.forEach(report::warning);
        if (!unread.isEmpty()) {
            report.warning("CrazyEnchantments 2.9.0 does not read these keys of " + CeKeys.TINKER + ": "
                + String.join(", ", unread) + ".");
        }
    }

    private void currency(ConfigurationSection settings, @Nullable YamlTarget target, Draft draft,
                          ImportReport.Builder report) {
        CeSettingsDefaults.Read read = defaults.read(CeKeys.TINKER, settings, "Currency");
        if (!read.edited()) {
            return;
        }
        String shown = SOURCE + read.path() + " " + read.value();
        Optional<String> wanted = CeValues.currency(read.value());
        if (wanted.isEmpty()) {
            report.skipped(shown + " is no currency of CrazyEnchantments, whose bottles then gave nothing. It is not"
                + " imported. Set " + CURRENCY + " and " + REWARD + " in " + FILE + " by hand.");
            return;
        }
        if (target == null) {
            return;
        }
        TinkererFile now = rates(target);
        boolean other = !now.currency().equals(wanted.get());
        if (other && now.books().reward() == TinkererFile.Reward.CURRENCY) {
            report.skipped(shown + " is not imported, because books are paid in " + CURRENCY + " of " + FILE
                + " too. Set " + CURRENCY + " and " + REWARD + " by hand.");
            return;
        }
        List<YamlTarget.Change> changes = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        if (other) {
            changes.add(new YamlTarget.Change(CURRENCY, wanted.get()));
            lines.add(FILE + ": " + CURRENCY + " " + now.currency() + " to " + wanted.get());
        }
        if (now.items().reward() != TinkererFile.Reward.CURRENCY) {
            String reward = TinkererFile.Reward.CURRENCY.id();
            changes.add(new YamlTarget.Change(REWARD, reward));
            lines.add(FILE + ": " + REWARD + " " + now.items().reward().id() + " to " + reward);
        }
        if (changes.isEmpty() || !CeConfigImport.apply(target, changes, null, report)) {
            return;
        }
        draft.imported.addAll(lines);
        if (wanted.get().equals(Categories.MONEY)) {
            draft.written.add(MONEY);
        } else if (wanted.get().equals(Categories.XP_LEVELS)) {
            draft.written.add(LEVELS);
        }
    }

    /** Whether a server changed the amount {@code value} of the key {@code path}. */
    private boolean edited(String path, Object value) {
        Optional<String> stored = defaults.of(CeKeys.TINKER, path);
        return stored.isEmpty() || !amount(value).equals(amount(stored.get()));
    }

    /** The name CrazyEnchantments 2.9.0 reads for the vanilla enchantment with the key path {@code path}. */
    private static String vanillaName(String path) {
        return LEGACY.entrySet().stream().filter(entry -> entry.getValue().equals(path)).map(Map.Entry::getKey)
            .findFirst().orElse(path.toUpperCase(Locale.ROOT));
    }

    private void vanilla(ConfigurationSection vanilla, @Nullable YamlTarget target, Draft draft,
                         ImportReport.Builder report) {
        for (String key : vanilla.getKeys(false)) {
            Object value = vanilla.get(key);
            String path = VANILLA + "." + key;
            if (value == null || value instanceof ConfigurationSection || !edited(path, value)) {
                continue;
            }
            String id = LEGACY.getOrDefault(key.toUpperCase(Locale.ROOT), key.toLowerCase(Locale.ROOT));
            List<String> keys = server.stream().filter(known -> known.endsWith(":" + id))
                .sorted(Comparator.comparing((String known) -> !known.startsWith(MINECRAFT))
                    .thenComparing(Comparator.naturalOrder())).toList();
            if (keys.isEmpty()) {
                report.skipped(SOURCE + path + " names no enchantment of this server, so it is not imported.");
            } else if (!vanillaName(id).equals(key)) {
                report.skipped(SOURCE + path + " is not imported. CrazyEnchantments reads " + vanillaName(id) + " for "
                    + keys.getFirst() + ", so this key paid nothing. Set " + ENTRIES + "." + keys.getFirst() + " in "
                    + FILE + " by hand.");
            } else {
                set(path, value, keys, target, draft, report);
            }
        }
    }

    private void crazy(ConfigurationSection crazy, @Nullable YamlTarget target, Draft draft,
                       ImportReport.Builder report) {
        for (String name : crazy.getKeys(false)) {
            ConfigurationSection entry = crazy.getConfigurationSection(name);
            if (entry == null) {
                continue;
            }
            Optional<String> id = aliases.id(name);
            if (id.isEmpty()) {
                report.skipped(SOURCE + CRAZY + "." + name + " is no enchantment of CrazyEnchantments 2.9.0, so it is"
                    + " not imported.");
                continue;
            }
            Object value = entry.get(ITEMS);
            String path = CRAZY + "." + name + "." + ITEMS;
            if (value == null || value instanceof ConfigurationSection || !edited(path, value)) {
                continue;
            }
            String read = aliases.key(id.get()).orElse(name);
            if (!read.equals(name)) {
                report.skipped(SOURCE + path + " is not imported. CrazyEnchantments reads " + read + " for this"
                    + " enchantment, so this key paid nothing. Set " + ENTRIES + "." + id.get() + " in " + FILE
                    + " by hand.");
            } else if (!catalog.get().contains(id.get())) {
                report.skipped(SOURCE + path + " is not imported, because Glintwork has no enchantment " + id.get()
                    + ".");
            } else {
                set(path, value, List.of(id.get()), target, draft, report);
            }
        }
    }

    /** Sets the entry of each of {@code keys} to the amount {@code value} of the key {@code path}. */
    private static void set(String path, Object value, List<String> keys, @Nullable YamlTarget target, Draft draft,
                            ImportReport.Builder report) {
        Optional<Amount> amount = amount(value);
        if (amount.isEmpty()) {
            report.skipped(SOURCE + path + " " + value + " is not one or two whole numbers from 0 to "
                + TinkererFile.MOST + ", so it is not imported. Set "
                + String.join(" and ", keys.stream().map(key -> ENTRIES + "." + key).toList()) + " in " + FILE
                + " by hand.");
            return;
        }
        if (target == null) {
            return;
        }
        for (String key : keys) {
            TinkererFile.Rates items = rates(target).items();
            boolean held = items.enchantments().containsKey(key);
            Amount old = new Amount(items.baseOf(key), items.perLevel(key));
            if (held && old.equals(amount.get())) {
                continue;
            }
            YamlTarget.Change change = new YamlTarget.Change(ENTRIES + "." + key, amount.get().yaml());
            if (key.indexOf('.') >= 0) {
                draft.manual.add(change);
                continue;
            }
            switch (target.apply(List.of(change))) {
                case YamlTarget.Done done -> draft.imported.add(line(key, held ? old : null, amount.get()));
                case YamlTarget.Form form -> draft.pending.add(change);
                case YamlTarget.Rejected rejected -> report.skipped(FILE + ": " + change.path() + " "
                    + change.value() + " is not imported. The file would not load with it: " + rejected.problem());
            }
        }
    }

    private static String line(String key, @Nullable Amount old, Amount amount) {
        return FILE + ": " + ENTRIES + "." + key + " " + (old == null ? "none" : old.yaml()) + " to " + amount.yaml();
    }

    /**
     * Sets the entries the lines of their keys could not take as one map in braces on the line of
     * {@code items.enchantments}, with the entries the file holds first, and reports those that cannot be set.
     */
    private static void retry(YamlTarget target, Draft draft, ImportReport.Builder report) {
        if (!draft.pending.isEmpty()) {
            TinkererFile.Rates items = rates(target).items();
            Map<String, String> entries = new LinkedHashMap<>();
            for (String key : items.enchantments().keySet()) {
                entries.put(key, new Amount(items.baseOf(key), items.perLevel(key)).yaml());
            }
            List<String> lines = new ArrayList<>();
            for (YamlTarget.Change change : draft.pending) {
                String key = change.path().substring(ENTRIES.length() + 1);
                String old = entries.put(key, change.value());
                lines.add(FILE + ": " + change.path() + " " + (old == null ? "none" : old) + " to " + change.value());
            }
            String map = "{" + String.join(", ", entries.entrySet().stream()
                .map(entry -> entry.getKey() + ": " + entry.getValue()).toList()) + "}";
            if (target.apply(List.of(new YamlTarget.Change(ENTRIES, map))) instanceof YamlTarget.Done) {
                draft.imported.addAll(lines);
            } else {
                draft.manual.addAll(draft.pending);
            }
        }
        if (!draft.manual.isEmpty()) {
            report.skipped(FILE + ": these amounts could not be set, because the file writes " + ENTRIES + " or one of"
                + " its keys in a form the import does not change. Set them by hand: "
                + String.join(", ", draft.manual.stream().map(change ->
                    change.path().substring(ENTRIES.length() + 1) + ": " + change.value()).toList()) + ".");
        }
    }

    private void books(ConfigurationSection crazy, ImportReport.Builder report) {
        List<String> names = new ArrayList<>();
        for (String name : crazy.getKeys(false)) {
            Object value = crazy.get(name + "." + BOOK);
            if (value != null && !(value instanceof ConfigurationSection) && aliases.id(name).isPresent()
                && edited(CRAZY + "." + name + "." + BOOK, value)) {
                names.add(name);
            }
        }
        if (!names.isEmpty()) {
            report.skipped(SOURCE + "the " + BOOK + " amounts of " + some(names) + " are not imported."
                + " CrazyEnchantments paid a book one mystery dust of that percent. Glintwork pays a book what books"
                + " of " + FILE + " says: set books.reward, books.base, books.per-level and mystery-dust-percent by"
                + " hand.");
        }
    }

    /** The first ten of {@code names}, and how many more there are. */
    private static String some(List<String> names) {
        String shown = String.join(", ", names.subList(0, Math.min(SHOWN, names.size())));
        return names.size() <= SHOWN ? shown : shown + " and " + (names.size() - SHOWN) + " more";
    }

    /**
     * Notes the enchantments whose amount the default file holds and {@code source} lacks, and that
     * {@code tinkerer.yml} pays by {@code items.per-level}.
     */
    private void missing(YamlConfiguration source, TinkererFile now, List<String> warnings) {
        TinkererFile.Rates items = now.items();
        if (items.perLevel() == 0) {
            return;
        }
        Set<String> known = catalog.get();
        List<String> keys = new ArrayList<>();
        for (String path : defaults.paths(CeKeys.TINKER)) {
            if (source.get(path) != null) {
                continue;
            }
            String[] parts = path.split("\\.");
            if (path.startsWith(VANILLA + ".")) {
                String id = LEGACY.getOrDefault(parts[2], parts[2].toLowerCase(Locale.ROOT));
                server.stream().filter(key -> key.endsWith(":" + id)).sorted().forEach(keys::add);
            } else if (path.startsWith(CRAZY + ".") && path.endsWith("." + ITEMS)) {
                aliases.id(parts[2]).filter(known::contains).ifPresent(keys::add);
            }
        }
        keys.removeIf(key -> items.enchantments().containsKey(key));
        if (!keys.isEmpty()) {
            warnings.add("Tinker.yml of CrazyEnchantments has no amount for " + some(keys) + ", so CrazyEnchantments"
                + " paid nothing for them. Glintwork pays items.per-level " + items.perLevel() + " of " + FILE
                + ". To pay nothing, set them to 0 under " + ENTRIES + ".");
        }
    }

    /**
     * Counts every value of {@code source} as read and reports the edited ones that have a note.
     *
     * @return the keys CrazyEnchantments does not read
     */
    private List<String> walk(YamlConfiguration source, ImportReport.Builder report) {
        List<String> unread = new ArrayList<>();
        for (Map.Entry<String, Object> entry : source.getValues(true).entrySet()) {
            Object value = entry.getValue();
            if (value instanceof ConfigurationSection) {
                continue;
            }
            report.read(1);
            String path = entry.getKey();
            CeKeys.Rule rule = CeKeys.rule(CeKeys.TINKER, path).orElse(null);
            if (rule == null) {
                unread.add(path);
            } else if (rule.kind() == CeKeys.Kind.NOTED && defaults.edited(rule, CeKeys.TINKER, path, value)) {
                report.skipped(CeConfigImport.noted(SOURCE, rule, path, value));
            }
        }
        return unread;
    }
}
