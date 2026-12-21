package so.alaz.glintwork.engine;

import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import org.bukkit.configuration.ConfigurationSection;
import org.jetbrains.annotations.Nullable;
import so.alaz.taffy.config.ConfigReader;
import so.alaz.taffy.platform.Durations;

/** The option value types the built-in engine types use. */
public final class OptionTypes {

    /** The keys of a scaled number written as a group of keys. */
    public static final Set<String> SCALED_KEYS = Set.of("base", "per-level", "max");

    private OptionTypes() {
    }

    /** A whole number from {@code min} to {@code max}. */
    public static OptionType<Integer> integer(int min, int max) {
        String expected = "a whole number from " + min + " to " + max;
        return new Simple<>(expected, value -> {
            if ((value instanceof Integer || value instanceof Long)
                && ((Number) value).longValue() >= min && ((Number) value).longValue() <= max) {
                return ((Number) value).intValue();
            }
            return null;
        });
    }

    /** A number from {@code min} to {@code max}. */
    public static OptionType<Double> decimal(double min, double max) {
        String expected = "a number from " + plain(min) + " to " + plain(max);
        return new Simple<>(expected, value -> number(value, min, max));
    }

    /**
     * A number from {@code min} to {@code max} that may grow with the level: a plain number, or a group of the
     * keys {@code base}, {@code per-level} and {@code max}. Every level gives a value from {@code min} to
     * {@code max}.
     */
    public static OptionType<Scaled> scaled(double min, double max) {
        String range = "a number from " + plain(min) + " to " + plain(max);
        String expected = range + ", or base, per-level and max beneath it";
        return new OptionType<>() {
            @Override
            public String expected() {
                return expected;
            }

            @Override
            public @Nullable Scaled read(ConfigReader reader, String path) {
                if (!reader.isSection(path)) {
                    Object value = reader.value(path);
                    Double constant = number(value, min, max);
                    if (constant == null) {
                        reject(reader, path, value, expected);
                        return null;
                    }
                    return Scaled.constant(constant);
                }
                Double base = part(reader, path + ".base", min, max, null, range);
                Double perLevel = part(reader, path + ".per-level", -Double.MAX_VALUE, Double.MAX_VALUE, 0.0,
                    "a number");
                Double highest = part(reader, path + ".max", min, max, max, range);
                if (base == null || perLevel == null || highest == null) {
                    return null;
                }
                if (highest < base) {
                    reader.error(path + ".max", "is below base", "set it to " + plain(base) + " or more");
                    return null;
                }
                return new Scaled(base, perLevel, min, highest);
            }
        };
    }

    /** A length of time, as {@link Durations} reads it. */
    public static OptionType<Duration> duration() {
        return new Simple<>(Durations.EXPECTED, OptionTypes::length);
    }

    /** A length of time of {@code longest} at most. */
    public static OptionType<Duration> duration(Duration longest) {
        return new Simple<>(Durations.EXPECTED + ", " + Durations.format(longest) + " at most", value -> {
            Duration read = length(value);
            return read != null && read.compareTo(longest) <= 0 ? read : null;
        });
    }

    /** A length of time from {@code shortest} to {@code longest}, both included. */
    public static OptionType<Duration> duration(Duration shortest, Duration longest) {
        String expected = Durations.EXPECTED + ", from " + Durations.format(shortest) + " to "
            + Durations.format(longest);
        return new Simple<>(expected, value -> {
            Duration read = length(value);
            return read != null && read.compareTo(shortest) >= 0 && read.compareTo(longest) <= 0 ? read : null;
        });
    }

    /** {@code value} read as a length of time, or {@code null} when it is none. */
    private static @Nullable Duration length(@Nullable Object value) {
        return value instanceof String || value instanceof Number ? Durations.parseOrNull(value) : null;
    }

    /** {@code true} or {@code false}. */
    public static OptionType<Boolean> bool() {
        return new Simple<>("true or false", value -> value instanceof Boolean flag ? flag : null);
    }

    /** A text that is not blank. */
    public static OptionType<String> text() {
        return new Simple<>("a text", OptionTypes::text);
    }

    /** A list of texts, none blank. A single text counts as a list of one. */
    public static OptionType<List<String>> texts() {
        return new OptionType<>() {
            @Override
            public String expected() {
                return "a list of texts";
            }

            @Override
            public @Nullable List<String> read(ConfigReader reader, String path) {
                return list(reader, path, expected());
            }
        };
    }

    /**
     * One of the names {@code names} gives when a file is read.
     *
     * @param noun what a name is, with its article, such as {@code a target}
     */
    public static OptionType<String> choice(String noun, Supplier<? extends Collection<String>> names) {
        return new OptionType<>() {
            @Override
            public String expected() {
                return noun;
            }

            @Override
            public @Nullable String read(ConfigReader reader, String path) {
                Object value = reader.value(path);
                String name = text(value);
                Collection<String> known = names.get();
                if (name != null && known.contains(name)) {
                    return name;
                }
                reader.error(path, "is " + ConfigReader.describe(value) + ", which is not " + noun,
                    Suggest.fix(name == null ? "" : name, known));
                return null;
            }
        };
    }

    /**
     * A list of the names {@code names} gives when a file is read, with one entry at least. A single name counts
     * as a list of one.
     *
     * @param noun what a name is, with its article, such as {@code a potion effect}
     */
    public static OptionType<List<String>> choices(String noun, Supplier<? extends Collection<String>> names) {
        return new OptionType<>() {
            @Override
            public String expected() {
                return "a list in which every entry is " + noun;
            }

            @Override
            public @Nullable List<String> read(ConfigReader reader, String path) {
                List<String> entries = list(reader, path, expected());
                if (entries == null) {
                    return null;
                }
                if (entries.isEmpty()) {
                    reader.error(path, "has no entry", "add " + noun);
                    return null;
                }
                Collection<String> known = names.get();
                boolean listed = reader.value(path) instanceof List<?>;
                boolean failed = false;
                for (int index = 0; index < entries.size(); index++) {
                    String entry = entries.get(index);
                    if (!known.contains(entry)) {
                        reader.error(listed ? path + "[" + index + "]" : path,
                            "is " + ConfigReader.describe(entry) + ", which is not " + noun,
                            Suggest.fix(entry, known));
                        failed = true;
                    }
                }
                return failed ? null : entries;
            }
        };
    }

    /**
     * The texts of the list at {@code path}, or of the single text there. An absent key gives an empty list.
     *
     * @param expected the accepted form of the whole value, as it reads after {@code which is not}
     * @return the texts, or {@code null} after reporting at least one error
     */
    public static @Nullable List<String> list(ConfigReader reader, String path, String expected) {
        Object value = reader.value(path);
        if (value instanceof ConfigurationSection) {
            reject(reader, path, value, expected);
            return null;
        }
        List<?> entries = value instanceof List<?> list ? list : value == null ? List.of() : List.of(value);
        List<String> texts = new ArrayList<>();
        boolean failed = false;
        for (int index = 0; index < entries.size(); index++) {
            String text = text(entries.get(index));
            if (text == null) {
                String at = value instanceof List<?> ? path + "[" + index + "]" : path;
                reject(reader, at, entries.get(index), "a text");
                failed = true;
            } else {
                texts.add(text);
            }
        }
        return failed ? null : List.copyOf(texts);
    }

    static void reject(ConfigReader reader, String path, @Nullable Object value, String expected) {
        reader.error(path, "is " + ConfigReader.describe(value) + ", which is not " + expected,
            "set it to " + expected);
    }

    /** {@code value} without a trailing {@code .0}. */
    public static String plain(double value) {
        return value == Math.rint(value) && Math.abs(value) < 1e15 ? Long.toString((long) value)
            : Double.toString(value);
    }

    private static @Nullable Double part(ConfigReader reader, String path, double min, double max,
                                         @Nullable Double fallback, String expected) {
        Object value = reader.value(path);
        if (value == null) {
            if (fallback == null) {
                reader.error(path, "is missing", "add " + expected);
            }
            return fallback;
        }
        Double number = number(value, min, max);
        if (number == null) {
            reject(reader, path, value, expected);
        }
        return number;
    }

    private static @Nullable Double number(@Nullable Object value, double min, double max) {
        if (!(value instanceof Number number)) {
            return null;
        }
        double read = number.doubleValue();
        return Double.isFinite(read) && read >= min && read <= max ? read : null;
    }

    private static @Nullable String text(@Nullable Object value) {
        if (value instanceof String text) {
            return text.isBlank() ? null : text;
        }
        return value instanceof Number number ? number.toString() : null;
    }

    private interface Parse<T> {
        @Nullable T parse(@Nullable Object value);
    }

    private record Simple<T>(String expected, Parse<T> parse) implements OptionType<T> {

        @Override
        public @Nullable T read(ConfigReader reader, String path) {
            Object value = reader.value(path);
            T parsed = parse.parse(value);
            if (parsed == null) {
                reject(reader, path, value, expected);
            }
            return parsed;
        }
    }
}
