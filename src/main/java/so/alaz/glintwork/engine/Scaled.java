package so.alaz.glintwork.engine;

/**
 * A number that depends on the level of an enchantment. The value at level 1 is {@code base}, each further level
 * adds {@code perLevel}, and the result is kept within {@code lowest} and {@code highest}.
 *
 * @param base the value at level 1
 * @param perLevel what each level above 1 adds, which may be negative
 * @param lowest the least value any level gives
 * @param highest the greatest value any level gives
 */
public record Scaled(double base, double perLevel, double lowest, double highest) {

    /** @throws IllegalArgumentException when {@code lowest} is above {@code highest} or a component is not finite */
    public Scaled {
        if (!Double.isFinite(base) || !Double.isFinite(perLevel) || !Double.isFinite(lowest)
            || !Double.isFinite(highest)) {
            throw new IllegalArgumentException("every component must be finite");
        }
        if (lowest > highest) {
            throw new IllegalArgumentException("lowest " + lowest + " is above highest " + highest);
        }
    }

    /** The same value at every level. */
    public static Scaled constant(double value) {
        return new Scaled(value, 0, value, value);
    }

    /**
     * The value at {@code level}.
     *
     * @throws IllegalArgumentException when {@code level} is below 1
     */
    public double at(int level) {
        if (level < 1) {
            throw new IllegalArgumentException("level " + level + " is below 1");
        }
        return Math.max(lowest, Math.min(highest, base + perLevel * (level - 1)));
    }
}
