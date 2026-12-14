package so.alaz.glintwork.engine;

import java.util.Objects;

/**
 * Names one value an activation carries, with its type. Two keys are the same key only when they are the same
 * object.
 *
 * @param <T> the type of the value
 */
public final class ContextKey<T> {

    private final String name;

    private ContextKey(String name) {
        this.name = Objects.requireNonNull(name, "name");
    }

    /** A new key. {@code name} appears in traces and error messages. */
    public static <T> ContextKey<T> of(String name) {
        return new ContextKey<>(name);
    }

    /** The name given at creation. */
    public String name() {
        return name;
    }

    @Override
    public String toString() {
        return name;
    }
}
