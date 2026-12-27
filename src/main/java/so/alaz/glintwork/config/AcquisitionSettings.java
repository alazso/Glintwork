package so.alaz.glintwork.config;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.engine.OptionType;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Suggest;
import so.alaz.taffy.config.ConfigReader;
import so.alaz.taffy.platform.WorldMatcher;

/**
 * The vanilla sources of Glintwork books, from the section {@code acquisition} of {@code config.yml}. Every source
 * is off unless the file turns it on, and a file without the section has the shipped settings.
 *
 * @param table the enchanting table
 */
public record AcquisitionSettings(Table table) {

    /** The key of the section in {@code config.yml}. */
    public static final String SECTION = "acquisition";

    /** A whole chance in hundredths of a percent: 100 percent. */
    public static final int WHOLE = 10_000;

    /** The weights of the shipped file, in its order: common 60, rare 25, legendary 9, mythical 1, glintwork 5. */
    public static final Map<String, Integer> WEIGHTS = shippedWeights();

    /** The settings of the shipped {@code config.yml}, which a file without the section also has. */
    public static final AcquisitionSettings DEFAULTS = new AcquisitionSettings(
        new Table(new Common(false, Gives.ENCHANTMENT, WorldMatcher.of(List.of("*")), WEIGHTS), 500, 30));

    private static final OptionType<Double> CHANCE = OptionTypes.decimal(0, 100);
    private static final OptionType<Integer> WEIGHT = OptionTypes.integer(0, 1_000_000);
    private static final OptionType<Integer> MIN_COST = OptionTypes.integer(1, 1000);
    private static final List<String> TABLE_KEYS =
        List.of("enabled", "chance", "min-cost", "gives", "worlds", "weights");

    /** Checks the sources. */
    public AcquisitionSettings {
        Objects.requireNonNull(table, "table");
    }

    /** What a passed roll gives. */
    public enum Gives {
        /** One Glintwork enchantment on the item at hand; the enchanting table only. */
        ENCHANTMENT("enchantment"),
        /** An enchantment book. */
        BOOK("book"),
        /** A lost book of the category. */
        LOST_BOOK("lost-book");

        private final String id;

        Gives(String id) {
            this.id = id;
        }

        /** The value of {@code gives} in {@code config.yml}. */
        public String id() {
            return id;
        }
    }

    /**
     * What every source has.
     *
     * @param enabled whether the source rolls
     * @param gives what a passed roll gives
     * @param worlds the worlds where the source rolls, by name
     * @param weights the weight of each category id, 0 or more, in the order of the file; a category that is not a
     *     key has weight 0
     */
    public record Common(boolean enabled, Gives gives, WorldMatcher worlds, Map<String, Integer> weights) {

        /**
         * Copies the weights, keeping their order.
         *
         * @throws IllegalArgumentException when a weight is below 0
         */
        public Common {
            Objects.requireNonNull(gives, "gives");
            Objects.requireNonNull(worlds, "worlds");
            weights.forEach((id, weight) -> {
                if (weight < 0) {
                    throw new IllegalArgumentException("the weight of " + id + " is " + weight);
                }
            });
            weights = Collections.unmodifiableMap(new LinkedHashMap<>(weights));
        }
    }

    /**
     * The enchanting table.
     *
     * @param common what every source has
     * @param chance the chance of a roll, in hundredths of a percent, 0 to {@link #WHOLE}
     * @param minCost the least level cost of the third button that rolls, 1 to 1000
     */
    public record Table(Common common, int chance, int minCost) {

        /**
         * Checks the numbers.
         *
         * @throws IllegalArgumentException when the chance or the least cost is outside its range
         */
        public Table {
            Objects.requireNonNull(common, "common");
            if (chance < 0 || chance > WHOLE || minCost < 1 || minCost > 1000) {
                throw new IllegalArgumentException("The chance is 0 to " + WHOLE + " and the least cost 1 to 1000.");
            }
        }
    }

    /** The settings of {@code source}. */
    public Common common(AcquisitionSource source) {
        return switch (source) {
            case ENCHANTING_TABLE -> table.common();
        };
    }

    /**
     * Reads the section {@code acquisition}; a missing key has its shipped value. Each problem goes to
     * {@code reader} with its path.
     *
     * @return the settings, with the shipped value at each key that had an error
     */
    static AcquisitionSettings read(ConfigReader reader) {
        if (reader.value(SECTION) != null && !reader.isSection(SECTION)) {
            reader.error(SECTION, "is " + ConfigReader.describe(reader.value(SECTION)) + ", which is not a section",
                "write the sources beneath it");
            return DEFAULTS;
        }
        if (reader.isSection(SECTION)) {
            List<String> known = Arrays.stream(AcquisitionSource.values()).map(AcquisitionSource::id).toList();
            for (String id : reader.children(SECTION)) {
                if (AcquisitionSource.of(id).isEmpty()) {
                    reader.warn(SECTION + "." + id, "is not a source, so it is left out", rename(id, known));
                }
            }
        }
        return new AcquisitionSettings(table(reader, DEFAULTS.table()));
    }

    /**
     * The warnings of the sources that are on, against what the server has: a weight for a category that
     * {@code categories.yml} does not define, a weighted category without an enabled enchantment, and weights that
     * leave no category. Each is one line in the form of the other {@code config.yml} warnings. A source that is
     * off gets none.
     *
     * @param categories the category ids of {@code categories.yml}
     * @param offers whether a category id has an enabled enchantment, judged from the same view as
     *     {@code categories}
     */
    public List<String> warnings(Set<String> categories, Predicate<String> offers) {
        List<String> lines = new ArrayList<>();
        for (AcquisitionSource source : AcquisitionSource.values()) {
            Common common = common(source);
            if (!common.enabled()) {
                continue;
            }
            String path = source.path() + ".weights";
            boolean left = false;
            for (Map.Entry<String, Integer> weight : common.weights().entrySet()) {
                String id = weight.getKey();
                if (!categories.contains(id)) {
                    lines.add(line(path + "." + id, "names no category of categories.yml, so it is left out",
                        rename(id, categories)));
                } else if (weight.getValue() > 0 && !offers.test(id)) {
                    lines.add(line(path + "." + id, "names a category with no enabled enchantment, so it is left out"
                        + " and the others keep their shares", "enable an enchantment of " + id
                        + ", or set its weight to 0"));
                } else if (weight.getValue() > 0) {
                    left = true;
                }
            }
            if (!left) {
                lines.add(line(path, "leaves no category with a weight above 0 and an enabled enchantment, so "
                    + source.id() + " gives nothing", "give such a category a weight above 0"));
            }
        }
        return List.copyOf(lines);
    }

    private static Table table(ConfigReader reader, Table fallback) {
        AcquisitionSource source = AcquisitionSource.ENCHANTING_TABLE;
        String path = source.path();
        if (!section(reader, source, TABLE_KEYS)) {
            return fallback;
        }
        Boolean enabled = Settings.or(reader, path + ".enabled", OptionTypes.bool(), fallback.common().enabled());
        int chance = chance(reader, path + ".chance", fallback.chance());
        Integer minCost = Settings.or(reader, path + ".min-cost", MIN_COST, fallback.minCost());
        Common common = common(reader, source, enabled, List.of(Gives.values()), fallback.common());
        if (common.enabled() && chance == 0) {
            reader.warn(path + ".chance", "is 0 while enabled is true, so " + source.id() + " never gives anything",
                "set a chance above 0, or set enabled to false");
        }
        return new Table(common, chance, minCost == null ? fallback.minCost() : minCost);
    }

    /**
     * Whether the source is a section to read: an error when it holds a value that is not one, and a warning for
     * each key beneath it that is not one of {@code keys}.
     */
    private static boolean section(ConfigReader reader, AcquisitionSource source, List<String> keys) {
        String path = source.path();
        if (reader.value(path) == null) {
            return true;
        }
        if (!reader.isSection(path)) {
            reader.error(path, "is " + ConfigReader.describe(reader.value(path)) + ", which is not a section",
                "write enabled and the other keys beneath it");
            return false;
        }
        for (String key : reader.children(path)) {
            if (!keys.contains(key)) {
                reader.warn(path + "." + key, "is not a key of " + source.id() + ", so it is left out",
                    rename(key, keys));
            }
        }
        return true;
    }

    /**
     * The keys every source has but {@code enabled}, read after it.
     *
     * @param enabled the value read at {@code enabled}, or {@code null} after an error
     * @param gives what the source may give
     */
    private static Common common(ConfigReader reader, AcquisitionSource source, @Nullable Boolean enabled,
                                 List<Gives> gives, Common fallback) {
        String path = source.path();
        OptionType<String> given = OptionTypes.choice("what " + source.id() + " gives",
            () -> gives.stream().map(Gives::id).toList());
        String id = Settings.or(reader, path + ".gives", given, fallback.gives().id());
        WorldMatcher worlds = worlds(reader, source, fallback.worlds());
        Map<String, Integer> weights = weights(reader, path + ".weights", fallback.weights());
        return new Common(enabled == null ? fallback.enabled() : enabled,
            gives.stream().filter(option -> option.id().equals(id)).findFirst().orElse(fallback.gives()), worlds,
            weights);
    }

    /**
     * The chance at {@code path} in hundredths of a percent, rounded half up to two decimals with a warning when
     * the file has more.
     */
    private static int chance(ConfigReader reader, String path, int fallback) {
        if (reader.value(path) == null) {
            return fallback;
        }
        Double percent = CHANCE.read(reader, path);
        if (percent == null) {
            return fallback;
        }
        // Double.toString gives the shortest decimal that reads back as the same double, so a number the file
        // writes with two decimals has a scale of 2 or less here, which percent * 100 in binary does not keep.
        BigDecimal exact = new BigDecimal(Double.toString(percent));
        BigDecimal counted = exact.setScale(2, RoundingMode.HALF_UP);
        if (exact.scale() > 2) {
            reader.warn(path, "is " + ConfigReader.describe(reader.value(path)) + ", which has more than two"
                + " decimals, so it counts as " + counted.stripTrailingZeros().toPlainString(),
                "write at most two decimals");
        }
        return counted.movePointRight(2).intValueExact();
    }

    private static WorldMatcher worlds(ConfigReader reader, AcquisitionSource source, WorldMatcher fallback) {
        String path = source.path() + ".worlds";
        if (reader.value(path) == null) {
            return fallback;
        }
        List<String> names = OptionTypes.texts().read(reader, path);
        if (names == null) {
            return fallback;
        }
        if (names.isEmpty()) {
            reader.error(path, "is empty, so " + source.id() + " works in no world",
                "write \"*\" for every world, or the names of the worlds where it works");
            return fallback;
        }
        try {
            return WorldMatcher.of(names);
        } catch (IllegalArgumentException failure) {
            reader.error(path, "is not a list of world patterns: " + failure.getMessage(),
                "write world names, where * stands for any run of characters");
            return fallback;
        }
    }

    private static Map<String, Integer> weights(ConfigReader reader, String path, Map<String, Integer> fallback) {
        if (reader.value(path) == null) {
            return fallback;
        }
        if (!reader.isSection(path)) {
            reader.error(path, "is " + ConfigReader.describe(reader.value(path)) + ", which is not a section",
                "write a weight for each category beneath it");
            return fallback;
        }
        Map<String, Integer> weights = new LinkedHashMap<>();
        for (String id : reader.children(path)) {
            Integer weight = WEIGHT.read(reader, path + "." + id);
            if (weight != null) {
                weights.put(id, weight);
            }
        }
        return weights;
    }

    private static String rename(String given, Collection<String> known) {
        String closest = Suggest.closest(given, known);
        return closest == null ? "remove it" : "rename it to " + closest + ", or remove it";
    }

    /** A line in the form of the warnings of {@link ConfigReader#warn(String, String, String)}. */
    private static String line(String path, String message, String fix) {
        return path + " " + message + "; " + fix + ".";
    }

    private static Map<String, Integer> shippedWeights() {
        Map<String, Integer> weights = new LinkedHashMap<>();
        weights.put("common", 60);
        weights.put("rare", 25);
        weights.put("legendary", 9);
        weights.put("mythical", 1);
        weights.put("glintwork", 5);
        return Collections.unmodifiableMap(weights);
    }
}
