package so.alaz.glintwork.engine;

import org.jetbrains.annotations.Nullable;
import so.alaz.taffy.config.ConfigReader;

/**
 * How one kind of option value is read from a definition file and checked.
 *
 * @param <T> the value
 */
public interface OptionType<T> {

    /** The accepted form, without a full stop, as it reads after {@code expected}: {@code a whole number from 1 to 5}. */
    String expected();

    /**
     * Reads the value at {@code path}, which holds a value. A value that is not accepted is reported through
     * {@link ConfigReader#error(String, String, String)} on {@code path} or on a key beneath it.
     *
     * @return the value, or {@code null} after reporting at least one error
     */
    @Nullable T read(ConfigReader reader, String path);
}
