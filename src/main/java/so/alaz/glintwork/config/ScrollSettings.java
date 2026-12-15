package so.alaz.glintwork.config;

import java.util.Objects;
import so.alaz.glintwork.definition.IntRange;

/**
 * The settings of scrolls.
 *
 * @param blackSuccess the range the success percent of the book a black scroll gives is drawn from, within 0 to 100
 * @param blackDestroy the range the destroy percent of that book is drawn from, within 0 to 100
 */
public record ScrollSettings(IntRange blackSuccess, IntRange blackDestroy) {

    /** The settings of the shipped {@code config.yml}. */
    public static final ScrollSettings DEFAULTS = new ScrollSettings(new IntRange(30, 70), new IntRange(5, 20));

    /**
     * Checks the ranges.
     *
     * @throws IllegalArgumentException when a range reaches outside 0 to 100
     */
    public ScrollSettings {
        Objects.requireNonNull(blackSuccess, "blackSuccess");
        Objects.requireNonNull(blackDestroy, "blackDestroy");
        if (blackSuccess.min() < 0 || blackSuccess.max() > 100 || blackDestroy.min() < 0
            || blackDestroy.max() > 100) {
            throw new IllegalArgumentException("The ranges of the black scroll lie within 0 to 100.");
        }
    }
}
