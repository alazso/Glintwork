package so.alaz.glintwork.config;

/**
 * The settings of the shop.
 *
 * @param enchantingTable whether a right click on an enchanting table opens the shop in place of the table
 */
public record ShopSettings(boolean enchantingTable) {

    /** The settings of the shipped {@code config.yml}. */
    public static final ShopSettings DEFAULTS = new ShopSettings(false);
}
