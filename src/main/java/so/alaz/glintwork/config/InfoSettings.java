package so.alaz.glintwork.config;

/**
 * The settings of the enchantment info.
 *
 * @param bookRightClick whether a right click with an enchantment book in the hand tells what its enchantment does
 */
public record InfoSettings(boolean bookRightClick) {

    /** The settings of the shipped {@code config.yml}. */
    public static final InfoSettings DEFAULTS = new InfoSettings(true);
}
