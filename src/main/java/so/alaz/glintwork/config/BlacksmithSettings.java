package so.alaz.glintwork.config;

import java.util.Objects;

/**
 * The prices of the blacksmith. A combination costs the sum of the prices of its changes; one that costs 0 is free.
 *
 * @param currency the id of the currency of every price
 * @param level the price of each level an enchantment rises, from 0 to {@link #MOST}
 * @param enchantment the price of each enchantment the first item gains, from 0 to {@link #MOST}; {@code level}
 *     is added to it for each level of the gained enchantment above I
 */
public record BlacksmithSettings(String currency, int level, int enchantment) {

    /** The highest price of one change. */
    public static final int MOST = 1_000_000;
    /** The settings of the shipped {@code config.yml}. */
    public static final BlacksmithSettings DEFAULTS = new BlacksmithSettings("xp_levels", 2, 5);

    /**
     * Checks the prices.
     *
     * @throws IllegalArgumentException when a price is outside 0 to {@link #MOST}
     */
    public BlacksmithSettings {
        Objects.requireNonNull(currency, "currency");
        if (level < 0 || level > MOST || enchantment < 0 || enchantment > MOST) {
            throw new IllegalArgumentException("A price of the blacksmith is from 0 to " + MOST + ".");
        }
    }
}
