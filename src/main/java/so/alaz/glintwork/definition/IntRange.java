package so.alaz.glintwork.definition;

import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.taffy.config.ConfigReader;

/**
 * A range of whole numbers with both ends included.
 *
 * @param min the least value
 * @param max the greatest value
 */
public record IntRange(int min, int max) {

    /** @throws IllegalArgumentException when {@code min} is above {@code max} */
    public IntRange {
        if (min > max) {
            throw new IllegalArgumentException("min " + min + " is above max " + max);
        }
    }

    /**
     * The range of the one whole number at {@code path}, with that number as both ends: how a key that takes a
     * range reads a value that is no section. A value that is no whole number from {@code lowest} to
     * {@code highest} is reported to {@code reader} as an error naming {@code path}.
     *
     * @return the range, or {@code null} after an error
     */
    public static @Nullable IntRange single(ConfigReader reader, String path, int lowest, int highest) {
        Integer value = OptionTypes.integer(lowest, highest).read(reader, path);
        return value == null ? null : new IntRange(value, value);
    }

    /** Whether {@code value} lies in the range. */
    public boolean contains(int value) {
        return value >= min && value <= max;
    }
}
