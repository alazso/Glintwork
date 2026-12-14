package so.alaz.glintwork.engine;

import java.util.Objects;
import org.jetbrains.annotations.Nullable;

/**
 * One named option of an engine type.
 *
 * @param name the key in a definition file, in lower case with hyphens
 * @param type how the value is read and checked
 * @param required whether a definition must set it
 * @param fallback the value when a definition leaves it out, or {@code null} for none
 * @param description one sentence for the generated reference
 * @param <T> the value
 */
public record Option<T>(String name, OptionType<T> type, boolean required, @Nullable T fallback, String description) {

    /** @throws NullPointerException when {@code name}, {@code type} or {@code description} is {@code null} */
    public Option {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(description, "description");
    }

    /** An option every definition must set. */
    public static <T> Option<T> required(String name, OptionType<T> type, String description) {
        return new Option<>(name, type, true, null, description);
    }

    /** An option that has {@code fallback} when a definition leaves it out. */
    public static <T> Option<T> optional(String name, OptionType<T> type, T fallback, String description) {
        return new Option<>(name, type, false, Objects.requireNonNull(fallback, "fallback"), description);
    }

    /** An option that has no value when a definition leaves it out. */
    public static <T> Option<T> absent(String name, OptionType<T> type, String description) {
        return new Option<>(name, type, false, null, description);
    }
}
