package so.alaz.glintwork.config;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.Set;
import java.util.function.Predicate;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.Strict;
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
 * @param loot loot chests, chest minecarts and trial chamber vaults
 * @param fishing fishing
 * @param trades librarian trades
 */
public record AcquisitionSettings(Table table, Loot loot, Fishing fishing, Trades trades) {

    /** The key of the section in {@code config.yml}. */
    public static final String SECTION = "acquisition";

    /** A whole chance in hundredths of a percent: 100 percent. */
    public static final int WHOLE = 10_000;

    /** The weights of the shipped file, in its order: common 60, rare 25, legendary 9, mythical 1, glintwork 5. */
    public static final Map<String, Integer> WEIGHTS = shippedWeights();

    /** The settings of the shipped {@code config.yml}, which a file without the section also has. */
    public static final AcquisitionSettings DEFAULTS = new AcquisitionSettings(
        new Table(new Common(false, Gives.ENCHANTMENT, WorldMatcher.of(List.of("*")), WEIGHTS), 500, 30),
        new Loot(new Common(false, Gives.BOOK, WorldMatcher.of(List.of("*")), WEIGHTS), false, false,
            List.of(LootLine.of("minecraft:chests/village/*", 0),
                LootLine.of("minecraft:chests/jungle_temple_dispenser", 0), LootLine.of("minecraft:chests/*", 500))),
        new Fishing(new Common(false, Gives.BOOK, WorldMatcher.of(List.of("*")), WEIGHTS), 50, true,
            Duration.ofMinutes(5), List.of("cod", "salmon", "pufferfish", "tropical_fish")),
        new Trades(new Common(false, Gives.LOST_BOOK, WorldMatcher.of(List.of("*")), WEIGHTS), 1000, 2, 4, false));

    private static final OptionType<Double> CHANCE = OptionTypes.decimal(0, 100);
    private static final OptionType<Integer> WEIGHT = OptionTypes.integer(0, 1_000_000);
    private static final OptionType<Integer> MIN_COST = OptionTypes.integer(1, 1000);
    private static final OptionType<Integer> MIN_LEVEL = OptionTypes.integer(1, 5);
    private static final OptionType<Integer> MAX_USES = OptionTypes.integer(1, 64);
    private static final OptionType<Duration> TURNED_WITHIN = OptionTypes.duration(Duration.ZERO,
        Duration.ofHours(1));
    private static final List<String> TABLE_KEYS =
        List.of("enabled", "chance", "min-cost", "gives", "worlds", "weights");
    private static final List<String> LOOT_KEYS =
        List.of("enabled", "gives", "refills", "plugin-fills", "worlds", "tables", "weights");
    private static final List<String> FISHING_KEYS = List.of("enabled", "chance", "gives", "open-water-only",
        "turned-within", "replaces", "worlds", "weights");
    private static final List<String> TRADES_KEYS =
        List.of("enabled", "chance", "min-level", "gives", "max-uses", "discounts", "worlds", "weights");
    private static final List<String> LINE_KEYS = List.of("table", "chance");
    private static final List<Gives> BOOKS = List.of(Gives.BOOK, Gives.LOST_BOOK);

    /** Checks the sources. */
    public AcquisitionSettings {
        Objects.requireNonNull(table, "table");
        Objects.requireNonNull(loot, "loot");
        Objects.requireNonNull(fishing, "fishing");
        Objects.requireNonNull(trades, "trades");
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

    /**
     * One line of {@code acquisition.loot.tables}.
     *
     * @param table the pattern as written, with {@code minecraft:} in front when it had no namespace
     * @param matcher the pattern, matched against a whole loot table key without regard to case
     * @param chance the chance of a roll, in hundredths of a percent, 0 to {@link #WHOLE}
     */
    public record LootLine(String table, WorldMatcher matcher, int chance) {

        /**
         * Checks the chance.
         *
         * @throws IllegalArgumentException when the chance is outside its range
         */
        public LootLine {
            Objects.requireNonNull(table, "table");
            Objects.requireNonNull(matcher, "matcher");
            if (chance < 0 || chance > WHOLE) {
                throw new IllegalArgumentException("The chance is 0 to " + WHOLE + ".");
            }
        }

        /**
         * The line of the pattern {@code table} at {@code chance}.
         *
         * @throws IllegalArgumentException when {@code table} is no pattern, or the chance is outside its range
         */
        public static LootLine of(String table, int chance) {
            return new LootLine(table, WorldMatcher.of(List.of(table)), chance);
        }
    }

    /**
     * Loot chests, chest minecarts and trial chamber vaults.
     *
     * @param common what every source has
     * @param refills whether a container the source rolled for rolls again when it fills anew from a loot table
     * @param pluginFills whether a fill that a plugin runs through {@code LootTable.fillInventory} rolls; a fill at
     *     a player's opening of a container that a plugin gave a loot table is not one
     * @param tables the lines, in the order of the file
     */
    public record Loot(Common common, boolean refills, boolean pluginFills, List<LootLine> tables) {

        /** Copies the lines. */
        public Loot {
            Objects.requireNonNull(common, "common");
            tables = List.copyOf(tables);
        }

        /**
         * The chance of the first line whose pattern matches {@code key}, such as
         * {@code minecraft:chests/simple_dungeon}, or empty when no line does.
         */
        public OptionalInt chance(String key) {
            for (LootLine line : tables) {
                if (line.matcher().matches(key)) {
                    return OptionalInt.of(line.chance());
                }
            }
            return OptionalInt.empty();
        }
    }

    /**
     * Fishing.
     *
     * @param common what every source has
     * @param chance the chance of a roll, in hundredths of a percent, 0 to {@link #WHOLE}
     * @param openWaterOnly whether only a catch from open water rolls
     * @param turnedWithin how recently the player must have turned the view; zero turns the check off
     * @param replaces the item ids whose plain catch rolls, in lower case
     */
    public record Fishing(Common common, int chance, boolean openWaterOnly, Duration turnedWithin,
                          List<String> replaces) {

        /**
         * Checks the numbers and copies the items.
         *
         * @throws IllegalArgumentException when the chance is outside its range or the time is below zero
         */
        public Fishing {
            Objects.requireNonNull(common, "common");
            Objects.requireNonNull(turnedWithin, "turnedWithin");
            if (chance < 0 || chance > WHOLE || turnedWithin.isNegative()) {
                throw new IllegalArgumentException("The chance is 0 to " + WHOLE + " and the time 0 or more.");
            }
            replaces = List.copyOf(replaces);
        }
    }

    /**
     * Librarian trades.
     *
     * @param common what every source has
     * @param chance the chance of a roll, in hundredths of a percent, 0 to {@link #WHOLE}
     * @param minLevel the least villager level whose new trade rolls, 1 to 5
     * @param maxUses how many times the new trade sells before a restock, 1 to 64
     * @param discounts whether reputation and Hero of the Village lower the price of the new trade
     */
    public record Trades(Common common, int chance, int minLevel, int maxUses, boolean discounts) {

        /**
         * Checks the numbers.
         *
         * @throws IllegalArgumentException when the chance, the least level or the uses are outside their range
         */
        public Trades {
            Objects.requireNonNull(common, "common");
            if (chance < 0 || chance > WHOLE || minLevel < 1 || minLevel > 5 || maxUses < 1 || maxUses > 64) {
                throw new IllegalArgumentException("The chance is 0 to " + WHOLE + ", the least level 1 to 5 and the"
                    + " uses 1 to 64.");
            }
        }
    }

    /** The settings of {@code source}. */
    public Common common(AcquisitionSource source) {
        return switch (source) {
            case ENCHANTING_TABLE -> table.common();
            case LOOT -> loot.common();
            case FISHING -> fishing.common();
            case TRADES -> trades.common();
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
        return new AcquisitionSettings(table(reader, DEFAULTS.table()), loot(reader, DEFAULTS.loot()),
            fishing(reader, DEFAULTS.fishing()), trades(reader, DEFAULTS.trades()));
    }

    /**
     * The warnings of the sources that are on, against what the server has: a weight for a category that
     * {@code categories.yml} does not define, a weighted category without an enabled enchantment, weights that
     * leave no category, and an item of {@code fishing.replaces} the server does not know. Each is one line in the
     * form of the other {@code config.yml} warnings. A source that is off gets none.
     *
     * @param categories the category ids of {@code categories.yml}
     * @param offers whether a category id has an enabled enchantment, judged from the same view as
     *     {@code categories}
     * @param items the item ids of the server
     */
    public List<String> warnings(Set<String> categories, Predicate<String> offers, Collection<String> items) {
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
        if (fishing.common().enabled()) {
            for (String item : fishing.replaces()) {
                if (!items.contains(item)) {
                    lines.add(line(AcquisitionSource.FISHING.path() + ".replaces", "names " + item
                        + ", which is no item, so it never matches", rename(item, items)));
                }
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
        warnZero(reader, source, common, chance);
        return new Table(common, chance, minCost == null ? fallback.minCost() : minCost);
    }

    private static Loot loot(ConfigReader reader, Loot fallback) {
        AcquisitionSource source = AcquisitionSource.LOOT;
        String path = source.path();
        if (!section(reader, source, LOOT_KEYS)) {
            return fallback;
        }
        Boolean enabled = Settings.or(reader, path + ".enabled", OptionTypes.bool(), fallback.common().enabled());
        Boolean refills = Settings.or(reader, path + ".refills", OptionTypes.bool(), fallback.refills());
        Boolean pluginFills = Settings.or(reader, path + ".plugin-fills", OptionTypes.bool(), fallback.pluginFills());
        List<LootLine> tables = tables(reader, path + ".tables", fallback.tables());
        Common common = common(reader, source, enabled, BOOKS, fallback.common());
        if (common.enabled() && tables.stream().allMatch(line -> line.chance() == 0)) {
            reader.warn(path + ".tables", "gives every loot table a chance of 0 while enabled is true, so "
                + source.id() + " never gives anything", "give a line a chance above 0, or set enabled to false");
        }
        return new Loot(common, refills == null ? fallback.refills() : refills,
            pluginFills == null ? fallback.pluginFills() : pluginFills, tables);
    }

    /** The lines of {@code acquisition.loot.tables}, or {@code fallback} when one of them has an error. */
    private static List<LootLine> tables(ConfigReader reader, String path, List<LootLine> fallback) {
        Object value = reader.value(path);
        if (value == null) {
            return fallback;
        }
        if (!(value instanceof List<?>)) {
            reader.error(path, "is " + ConfigReader.describe(value) + ", which is not a list",
                "write one {table, chance} line for each loot table");
            return fallback;
        }
        for (Strict.LostKey lost : Strict.lostKeys(value, path)) {
            reader.warn(lost.path(), lost.message() + ", so it is left out", lost.fix());
        }
        List<LootLine> lines = new ArrayList<>();
        boolean failed = false;
        for (ConfigReader entry : reader.sections(path)) {
            for (String key : entry.root().getKeys(false)) {
                if (!LINE_KEYS.contains(key)) {
                    entry.warn(key, "is not a key of a table line, so it is left out", rename(key, LINE_KEYS));
                }
            }
            String table = pattern(entry);
            Integer chance = lineChance(entry);
            if (table == null || chance == null) {
                failed = true;
            } else {
                lines.add(LootLine.of(table, chance));
            }
        }
        return failed ? fallback : lines;
    }

    /** The loot table pattern of one line, with {@code minecraft:} in front when it has no namespace. */
    private static @Nullable String pattern(ConfigReader entry) {
        if (entry.value("table") == null) {
            entry.error("table", "is missing", "add the loot table, such as minecraft:chests/*");
            return null;
        }
        String text = OptionTypes.text().read(entry, "table");
        if (text == null) {
            return null;
        }
        try {
            WorldMatcher.of(List.of(text));
            return text.indexOf(':') < 0 ? "minecraft:" + text : text;
        } catch (IllegalArgumentException failure) {
            entry.error("table", "is not a loot table pattern: " + failure.getMessage(),
                "write a loot table such as minecraft:chests/simple_dungeon, where * stands for any run of"
                    + " characters");
            return null;
        }
    }

    private static @Nullable Integer lineChance(ConfigReader entry) {
        if (entry.value("chance") == null) {
            entry.error("chance", "is missing", "add a number from 0 to 100");
            return null;
        }
        return hundredths(entry, "chance");
    }

    private static Fishing fishing(ConfigReader reader, Fishing fallback) {
        AcquisitionSource source = AcquisitionSource.FISHING;
        String path = source.path();
        if (!section(reader, source, FISHING_KEYS)) {
            return fallback;
        }
        Boolean enabled = Settings.or(reader, path + ".enabled", OptionTypes.bool(), fallback.common().enabled());
        int chance = chance(reader, path + ".chance", fallback.chance());
        Boolean openWaterOnly = Settings.or(reader, path + ".open-water-only", OptionTypes.bool(),
            fallback.openWaterOnly());
        Duration turnedWithin = Settings.or(reader, path + ".turned-within", TURNED_WITHIN, fallback.turnedWithin());
        List<String> replaces = Settings.or(reader, path + ".replaces", OptionTypes.texts(), fallback.replaces());
        Common common = common(reader, source, enabled, BOOKS, fallback.common());
        warnZero(reader, source, common, chance);
        return new Fishing(common, chance, openWaterOnly == null ? fallback.openWaterOnly() : openWaterOnly,
            turnedWithin == null ? fallback.turnedWithin() : turnedWithin, replaces == null ? fallback.replaces()
                : replaces.stream().map(AcquisitionSettings::itemId).toList());
    }

    private static Trades trades(ConfigReader reader, Trades fallback) {
        AcquisitionSource source = AcquisitionSource.TRADES;
        String path = source.path();
        if (!section(reader, source, TRADES_KEYS)) {
            return fallback;
        }
        Boolean enabled = Settings.or(reader, path + ".enabled", OptionTypes.bool(), fallback.common().enabled());
        int chance = chance(reader, path + ".chance", fallback.chance());
        Integer minLevel = Settings.or(reader, path + ".min-level", MIN_LEVEL, fallback.minLevel());
        Integer maxUses = Settings.or(reader, path + ".max-uses", MAX_USES, fallback.maxUses());
        Boolean discounts = Settings.or(reader, path + ".discounts", OptionTypes.bool(), fallback.discounts());
        Common common = common(reader, source, enabled, BOOKS, fallback.common());
        warnZero(reader, source, common, chance);
        return new Trades(common, chance, minLevel == null ? fallback.minLevel() : minLevel,
            maxUses == null ? fallback.maxUses() : maxUses, discounts == null ? fallback.discounts() : discounts);
    }

    /** The item id in lower case, without a {@code minecraft:} namespace. */
    private static String itemId(String item) {
        String lower = item.toLowerCase(Locale.ROOT);
        return lower.startsWith("minecraft:") ? lower.substring("minecraft:".length()) : lower;
    }

    private static void warnZero(ConfigReader reader, AcquisitionSource source, Common common, int chance) {
        if (common.enabled() && chance == 0) {
            reader.warn(source.path() + ".chance", "is 0 while enabled is true, so " + source.id()
                + " never gives anything", "set a chance above 0, or set enabled to false");
        }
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
        Integer hundredths = hundredths(reader, path);
        return hundredths == null ? fallback : hundredths;
    }

    /**
     * The chance at {@code path}, which holds a value, in hundredths of a percent, or {@code null} after an error.
     */
    private static @Nullable Integer hundredths(ConfigReader reader, String path) {
        Double percent = CHANCE.read(reader, path);
        if (percent == null) {
            return null;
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
