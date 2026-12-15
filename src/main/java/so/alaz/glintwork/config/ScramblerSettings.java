package so.alaz.glintwork.config;

/**
 * The settings of the scrambler.
 *
 * @param animation whether a menu shows a few drawn rates before the new ones once a scrambler changed a book
 * @param animationTicks how long that animation runs, in ticks, from {@link #LEAST_TICKS} to {@link #MOST_TICKS}
 */
public record ScramblerSettings(boolean animation, int animationTicks) {

    /** The shortest animation, in ticks. */
    public static final int LEAST_TICKS = 2;
    /** The longest animation, in ticks. */
    public static final int MOST_TICKS = 200;
    /** The settings of the shipped {@code config.yml}. */
    public static final ScramblerSettings DEFAULTS = new ScramblerSettings(true, 30);

    /**
     * Checks the length.
     *
     * @throws IllegalArgumentException when the length is outside {@link #LEAST_TICKS} to {@link #MOST_TICKS}
     */
    public ScramblerSettings {
        if (animationTicks < LEAST_TICKS || animationTicks > MOST_TICKS) {
            throw new IllegalArgumentException("The animation of the scrambler runs from " + LEAST_TICKS + " to "
                + MOST_TICKS + " ticks.");
        }
    }
}
