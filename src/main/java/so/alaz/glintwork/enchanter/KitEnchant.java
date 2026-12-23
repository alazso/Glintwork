package so.alaz.glintwork.enchanter;

import java.util.Objects;

/**
 * One enchantment of a kit item, with the range its level is drawn from at each claim. A drawn level of 0 adds
 * nothing.
 *
 * @param key the id of a Glintwork enchantment, such as {@code overload}, or the key of a vanilla one with its
 *     namespace, such as {@code minecraft:protection}
 * @param vanilla whether {@code key} names a vanilla enchantment
 * @param min the lowest level, 0 to {@code max}
 * @param max the highest level, 1 to {@link #HIGHEST}
 */
public record KitEnchant(String key, boolean vanilla, int min, int max) {

    /** The highest level a kit file names. */
    public static final int HIGHEST = 255;

    /**
     * Checks the range.
     *
     * @throws IllegalArgumentException when the range is not one the description allows
     */
    public KitEnchant {
        Objects.requireNonNull(key, "key");
        if (min < 0 || min > max || max < 1 || max > HIGHEST) {
            throw new IllegalArgumentException("the levels of " + key + " are " + min + " to " + max);
        }
    }
}
