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

    /** The ids of the currencies a category can name. */
    public static final List<String> CURRENCIES = List.of("xp_levels", "xp_points", "money");

    /**
     * Orders categories from the most common to the rarest. Of two with equal rarity, the one with the smaller id
     * counts as the rarer, so {@code max} with this order gives the category {@link #rarest} gives.
     */
    public static final Comparator<Category> RARITY = Comparator.comparingInt(Category::rarity)
        .thenComparing(Category::id, Comparator.reverseOrder());

    private static final List<String> KEYS = List.of(VERSION_KEY, "categories", "rarity", "cost", "currency",
        "success", "destroy", "levels", "color", "min", "max");
    private static final Pattern HEX = Pattern.compile("#[0-9a-f]{6}");
    private static final OptionType<Integer> AMOUNT = OptionTypes.integer(0, 1_000_000_000);

    private final Map<String, Category> categories;

    private Categories(Map<String, Category> categories) {
        this.categories = Collections.unmodifiableMap(categories);
    }

    /**
     * Reads the categories of a parsed {@code categories.yml}.
     *
     * @param fileName the name of the file, for the problems
     * @throws ConfigLoadException when the file has an error, with every error as a problem that names its path
     */
    public static Categories read(YamlConfiguration yaml, String fileName) throws ConfigLoadException {
        ConfigReader reader = new ConfigReader(yaml, fileName, line -> { });
        reader.value(VERSION_KEY);
        Set<String> names = reader.children("categories");
        if (names.isEmpty()) {
            reader.error("categories", "holds no category", "add at least one category");
        }
        Map<String, Category> categories = new LinkedHashMap<>();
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
            String currency = required(reader, path + ".currency", OptionTypes.choice("a currency", () -> CURRENCIES));
            IntRange success = range(reader, path + ".success", 0, 100);
            IntRange destroy = range(reader, path + ".destroy", 0, 100);
            IntRange levels = range(reader, path + ".levels", 1, 255);
            TextColor color = color(reader, path + ".color");
            if (rarity != null && cost != null && currency != null && success != null && destroy != null
                && levels != null && color != null) {
                categories.put(name, new Category(name, rarity, cost, currency, success, destroy, levels, color));
            }
        }
        Strict.rejectUnreadKeys(reader, KEYS);
        Strict.requireClean(reader);
        return new Categories(categories);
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
