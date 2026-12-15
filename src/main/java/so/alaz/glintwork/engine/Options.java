package so.alaz.glintwork.engine;

import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Optional;
import java.util.Set;

/** The option values of one use of an engine type, as a definition file set them. Immutable. */
public final class Options {

    /** No option values. */
    public static final Options NONE = new Options(Map.of());

    private final Map<String, Object> values;

    Options(Map<String, Object> values) {
        this.values = Map.copyOf(values);
    }

    /**
     * The value of {@code option}: the one the definition set, or its fallback.
     *
     * @throws NoSuchElementException when the definition left it out and it has no fallback
     */
    public <T> T get(Option<T> option) {
        return find(option).orElseThrow(() -> new NoSuchElementException("no value for " + option.name()));
    }

    /** The value of {@code option}, or empty when the definition left it out and it has no fallback. */
    @SuppressWarnings("unchecked")
    public <T> Optional<T> find(Option<T> option) {
        Object value = values.get(option.name());
        return Optional.ofNullable(value == null ? option.fallback() : (T) value);
    }

    /** The names of the options the definition set. */
    public Set<String> names() {
        return values.keySet();
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Options options && values.equals(options.values);
    }

    @Override
    public int hashCode() {
        return values.hashCode();
    }

    @Override
    public String toString() {
        return values.toString();
    }
}
