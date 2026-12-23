package so.alaz.glintwork.definition;

import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Pattern;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.TextColor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.Ids;
import so.alaz.glintwork.engine.OptionType;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Suggest;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigReader;

/** The categories of {@code categories.yml}, by id. Immutable. */
public final class Categories {

    /** The key that holds the layout version of {@code categories.yml}. */
    public static final String VERSION_KEY = "config-version";

    /** The id of the experience levels of a player. */
    public static final String XP_LEVELS = "xp_levels";

    /** The id of the experience points of a player. */
    public static final String XP_POINTS = "xp_points";

    /** The id of the balance a player has with the economy plugin. */
    public static final String MONEY = "money";

    /** The ids of the currencies a category can name. */
    public static final List<String> CURRENCIES = List.of(XP_LEVELS, XP_POINTS, MONEY);

    /**
     * Orders categories from the most common to the rarest. Of two with equal rarity, the one with the smaller id
     * counts as the rarer, so {@code max} with this order gives the category {@link #rarest} gives.
     */
    public static final Comparator<Category> RARITY = Comparator.comparingInt(Category::rarity)
        .thenComparing(Category::id, Comparator.reverseOrder());

    /** The key beneath a category that holds the price of its lost book in the shop. */
    public static final String LOST_BOOK = "lost-book";

    private static final List<String> KEYS = List.of(VERSION_KEY, "categories", "rarity", "cost", "currency",
        "success", "destroy", "levels", "color", "min", "max", LOST_BOOK, "enabled");
    private static final Pattern HEX = Pattern.compile("#[0-9a-f]{6}");
    private static final OptionType<Integer> AMOUNT = OptionTypes.integer(0, 1_000_000_000);
    private static final OptionType<String> CURRENCY = OptionTypes.choice("a currency", () -> CURRENCIES);

    private final Map<String, Category> categories;
    private final Map<String, Price> lostBooks;

    private Categories(Map<String, Category> categories, Map<String, Price> lostBooks) {
        this.categories = Collections.unmodifiableMap(categories);
        this.lostBooks = Map.copyOf(lostBooks);
    }

    /**
     * Reads the categories of a parsed {@code categories.yml}.
     *
     * @param fileName the name of the file, for the problems
     * @throws ConfigLoadException when the file has an error, with every error as a problem that names its path
     */
    public static Categories read(YamlConfiguration yaml, String fileName) throws ConfigLoadException {
        return read(yaml, fileName, null);
    }

    /**
     * Reads the categories as {@link #read(YamlConfiguration, String)} does, after copying the category
     * {@link Originals#CATEGORY} of {@code defaults} into {@code yaml} when {@code yaml} holds at least one category
     * and not that one. The file on disk is not changed; {@code yaml} is.
     *
     * @param fileName the name of the file, for the problems
     * @param defaults the parsed {@code categories.yml} of the plugin jar, or {@code null} to copy nothing
     * @throws ConfigLoadException when the file has an error, with every error as a problem that names its path
     */
    public static Categories read(YamlConfiguration yaml, String fileName, @Nullable YamlConfiguration defaults)
        throws ConfigLoadException {
        if (defaults != null) {
            fill(yaml, defaults);
        }
        ConfigReader reader = new ConfigReader(yaml, fileName, line -> { });
        reader.value(VERSION_KEY);
        Set<String> names = reader.children("categories");
        if (names.isEmpty()) {
            reader.error("categories", "holds no category", "add at least one category");
        }
        Map<String, Category> categories = new LinkedHashMap<>();
        Map<String, Price> lostBooks = new LinkedHashMap<>();
        for (String name : names) {
            String path = "categories." + name;
            if (!Ids.valid(name)) {
                reader.error(path, "is not a category id", "rename it to " + Ids.EXPECTED);
                continue;
            }
            if (!reader.isSection(path)) {
                reader.error(path, "is " + ConfigReader.describe(reader.value(path))
                    + ", which is not a group of keys", "put rarity, cost and the other keys of a category beneath it");
                continue;
            }
            Integer rarity = required(reader, path + ".rarity", AMOUNT);
            Integer cost = required(reader, path + ".cost", AMOUNT);
            String currency = required(reader, path + ".currency", CURRENCY);
            IntRange success = range(reader, path + ".success", 0, 100);
            IntRange destroy = range(reader, path + ".destroy", 0, 100);
            IntRange levels = range(reader, path + ".levels", 1, 255);
            TextColor color = color(reader, path + ".color");
            Price lostBook = lostBook(reader, path + "." + LOST_BOOK, cost, currency);
            if (rarity != null && cost != null && currency != null && success != null && destroy != null
                && levels != null && color != null && lostBook != null) {
                categories.put(name, new Category(name, rarity, cost, currency, success, destroy, levels, color));
                lostBooks.put(name, lostBook);
            }
        }
        Strict.rejectUnreadKeys(reader, KEYS);
        Strict.requireClean(reader);
        return new Categories(categories, lostBooks);
    }

    /**
     * Copies the category {@link Originals#CATEGORY} of {@code defaults} into {@code yaml}, after the categories
     * {@code yaml} holds, when {@code yaml} holds at least one category and not that one.
     */
    private static void fill(YamlConfiguration yaml, YamlConfiguration defaults) {
        String path = "categories." + Originals.CATEGORY;
        ConfigurationSection shipped = defaults.getConfigurationSection(path);
        ConfigurationSection own = yaml.getConfigurationSection("categories");
        if (shipped == null || own == null || own.getKeys(false).isEmpty() || yaml.contains(path)) {
            return;
        }
        for (Map.Entry<String, Object> entry : shipped.getValues(true).entrySet()) {
            if (!(entry.getValue() instanceof ConfigurationSection)) {
                yaml.set(path + "." + entry.getKey(), entry.getValue());
            }
        }
    }

    /** The ids of the categories, in file order. */
    public Set<String> ids() {
        return categories.keySet();
    }

    /** The category with the id {@code id}. */
    public Optional<Category> find(String id) {
        return Optional.ofNullable(categories.get(id));
    }

    /** Every category, in file order. */
    public Collection<Category> all() {
        return categories.values();
    }

    /**
     * What the shop asks for one lost book of the category {@code id}: the {@code lost-book} section of the
     * category, where each key it lacks has the value of the category itself and {@code enabled} is {@code true}.
     * Empty when there is no such category.
     */
    public Optional<Price> lostBook(String id) {
        return Optional.ofNullable(lostBooks.get(id));
    }

    /**
     * The rarest category of {@code ids}, the one with the smallest id among those of equal rarity, or empty when
     * none of them is a category. Ids that are no category are skipped.
     */
    public Optional<Category> rarest(Collection<String> ids) {
        return ids.stream().map(categories::get).filter(Objects::nonNull).max(RARITY);
    }

    private static <T> @Nullable T required(ConfigReader reader, String path, OptionType<T> type) {
        if (reader.value(path) == null) {
            reader.error(path, "is missing", "add " + type.expected());
            return null;
        }
        return type.read(reader, path);
    }

    /**
     * The price of the lost book at {@code path}, each key it lacks taken from {@code cost} and {@code currency}.
     *
     * @return the price, or {@code null} after an error or when the category has no cost or currency
     */
    private static @Nullable Price lostBook(ConfigReader reader, String path, @Nullable Integer cost,
                                            @Nullable String currency) {
        if (reader.value(path) != null && !reader.isSection(path)) {
            reader.error(path, "is " + ConfigReader.describe(reader.value(path)) + ", which is not a group of keys",
                "put enabled, cost and currency beneath it, or remove it");
            return null;
        }
        Boolean enabled = reader.value(path + ".enabled") == null ? Boolean.TRUE
            : OptionTypes.bool().read(reader, path + ".enabled");
        Integer price = reader.value(path + ".cost") == null ? cost : AMOUNT.read(reader, path + ".cost");
        String money = reader.value(path + ".currency") == null ? currency
            : CURRENCY.read(reader, path + ".currency");
        return enabled == null || price == null || money == null ? null : new Price(enabled, price, money);
    }

    /** A whole number, or {@code min} and {@code max} beneath the key, each from {@code lowest} to {@code highest}. */
    private static @Nullable IntRange range(ConfigReader reader, String path, int lowest, int highest) {
        OptionType<Integer> bound = OptionTypes.integer(lowest, highest);
        if (!reader.isSection(path)) {
            return required(reader, path, bound) == null ? null : IntRange.single(reader, path, lowest, highest);
        }
        Integer min = required(reader, path + ".min", bound);
        Integer max = required(reader, path + ".max", bound);
        if (min == null || max == null) {
            return null;
        }
        if (min > max) {
            reader.error(path + ".max", "is below min", "set it to " + min + " or more");
            return null;
        }
        return new IntRange(min, max);
    }

    private static @Nullable TextColor color(ConfigReader reader, String path) {
        Object value = reader.value(path);
        if (value == null) {
            return NamedTextColor.WHITE;
        }
        String text = String.valueOf(value).toLowerCase(Locale.ROOT);
        TextColor color = text.startsWith("#")
            ? (HEX.matcher(text).matches() ? TextColor.fromHexString(text) : null)
            : NamedTextColor.NAMES.value(text);
        if (color == null) {
            String closest = Suggest.closest(text, NamedTextColor.NAMES.keys());
            reader.error(path, "is " + ConfigReader.describe(value) + ", which is not a color",
                closest != null ? "use " + closest : "use a color name such as gold, or \"#RRGGBB\" in quotes");
        }
        return color;
    }
}
