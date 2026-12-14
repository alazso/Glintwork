package so.alaz.glintwork.definition;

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

    /** Whether {@code value} lies in the range. */
    public boolean contains(int value) {
        return value >= min && value <= max;
    }
}
