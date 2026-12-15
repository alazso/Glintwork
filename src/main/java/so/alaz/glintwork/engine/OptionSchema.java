package so.alaz.glintwork.engine;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import so.alaz.taffy.config.ConfigReader;

/**
 * The options an engine type takes.
 *
 * @param options the options, in the order the generated reference lists them
 */
public record OptionSchema(List<Option<?>> options) {

    /** A type without options. */
    public static final OptionSchema NONE = new OptionSchema(List.of());

    /** @throws IllegalArgumentException when two options share a name */
    public OptionSchema {
        options = List.copyOf(options);
        Set<String> names = new HashSet<>();
        for (Option<?> option : options) {
            if (!names.add(option.name())) {
                throw new IllegalArgumentException("two options are named " + option.name());
            }
        }
    }

    /** A schema of {@code options}. */
    public static OptionSchema of(Option<?>... options) {
        return new OptionSchema(List.of(options));
    }

    /** The names of the options. */
    public List<String> names() {
        return options.stream().map(Option::name).toList();
    }

    /**
     * Reads every option from {@code reader}. A value that is not accepted and a required option that is missing
     * are reported as errors of the reader, and the returned values then lack that option.
     *
     * @param prefix what comes before each option name in a path, such as {@code mechanic.}, or an empty text
     */
    public Options read(ConfigReader reader, String prefix) {
        Map<String, Object> values = new HashMap<>();
        for (Option<?> option : options) {
            String path = prefix + option.name();
            if (reader.value(path) == null) {
                if (option.required()) {
                    reader.error(path, "is missing", "add " + option.type().expected());
                }
                continue;
            }
            Object value = option.type().read(reader, path);
            if (value != null) {
                values.put(option.name(), value);
            }
        }
        return new Options(values);
    }
}
