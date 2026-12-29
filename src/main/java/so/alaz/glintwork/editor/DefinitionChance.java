package so.alaz.glintwork.editor;

import java.math.BigDecimal;
import org.jetbrains.annotations.Nullable;

/**
 * The chance of one trigger entry to activate, in percent, as a definition file writes it.
 *
 * @param base the percent at level 1, from 0 to 100
 * @param perLevel the percent each level above 1 adds, which may be below 0
 * @param max the highest percent, from {@code base} to 100, or {@code null} when the file sets none
 */
public record DefinitionChance(double base, double perLevel, @Nullable Double max) {

    /** The chance of an entry that holds none: 100, at every level. */
    public static final DefinitionChance ALWAYS = new DefinitionChance(100, 0, null);
    /** The furthest {@link #perLevel} the editor moves to, either way. */
    public static final double PER_LEVEL_LIMIT = 100;

    /** Checks that base is from 0 to 100, per-level finite, and max from base to 100; turns -0 into 0. */
    public DefinitionChance {
        if (!(base >= 0 && base <= 100)) {
            throw new IllegalArgumentException("base " + base + " is not from 0 to 100");
        }
        if (!Double.isFinite(perLevel)) {
            throw new IllegalArgumentException("per-level " + perLevel + " is not a number");
        }
        if (max != null && !(max >= base && max <= 100)) {
            throw new IllegalArgumentException("max " + max + " is not from " + base + " to 100");
        }
        base = base == 0 ? 0 : base;
        perLevel = perLevel == 0 ? 0 : perLevel;
        max = max != null && max == 0 ? Double.valueOf(0) : max;
    }

    /** The highest percent: {@link #max}, or 100 when the file sets none. */
    public double highest() {
        return max == null ? 100 : max;
    }

    /** The percent at {@code level}, as a load reads it: base and per-level, kept from 0 to {@link #highest}. */
    public double at(int level) {
        return Math.max(0, Math.min(highest(), base + perLevel * (level - 1)));
    }

    /** The same chance with the base moved by {@code by}, kept from 0 to {@link #highest}. */
    public DefinitionChance baseMoved(int by) {
        return new DefinitionChance(Math.clamp(step(base, by), 0, highest()), perLevel, max);
    }

    /** The same chance with the per-level moved by {@code by}, kept within {@link #PER_LEVEL_LIMIT} either way. */
    public DefinitionChance perLevelMoved(int by) {
        return new DefinitionChance(base, Math.clamp(step(perLevel, by), -PER_LEVEL_LIMIT, PER_LEVEL_LIMIT), max);
    }

    /**
     * The value as YAML writes it on one line: the base alone when {@code scalar} is asked, per-level is 0 and no
     * max is set, else {@code {base: B, per-level: P}} with {@code max: M} after them when a max is set.
     */
    public String written(boolean scalar) {
        if (scalar && perLevel == 0 && max == null) {
            return number(base);
        }
        return "{base: " + number(base) + ", per-level: " + number(perLevel)
            + (max == null ? "" : ", max: " + number(max)) + "}";
    }

    /** {@code value} as the editor writes and shows it: without a fraction when it is whole, and never in E form. */
    public static String number(double value) {
        if (value == 0) {
            return "0";
        }
        return BigDecimal.valueOf(value).stripTrailingZeros().toPlainString();
    }

    /** {@code value} moved by {@code by} in decimal steps, so 2.5 moved by 1 is 3.5 and 0.1 moved by 1 is 1.1. */
    private static double step(double value, int by) {
        return BigDecimal.valueOf(value).add(BigDecimal.valueOf(by)).doubleValue();
    }
}
