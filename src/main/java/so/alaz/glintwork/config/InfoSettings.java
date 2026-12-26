package so.alaz.glintwork.config;

/**
 * The settings of the enchantment info.
 *
 * @param bookRightClick whether a right click with an enchantment book in the hand tells what its enchantment does
 * @param openOnHeldItem whether the info opens on the item in the main hand when it holds Glintwork enchantments or
 *     an enabled enchantment fits it
 */
public record InfoSettings(boolean bookRightClick, boolean openOnHeldItem) {

    /** The settings of the shipped {@code config.yml}. */
    public static final InfoSettings DEFAULTS = new InfoSettings(true, true);
}
