package so.alaz.glintwork.config;

/**
 * How enchantments are shown on an item.
 *
 * @param top whether a new block of enchantment lines goes above the lore an item has, not below it
 * @param hideLevelAtMaxOne whether the level is left out for an enchantment whose highest level is 1
 * @param colorByCategory whether a line takes the color of the rarest category that offers the enchantment
 * @param sort the order of the lines
 * @param glint whether an item that holds an enchantment gets the enchanted glint
 */
public record LoreSettings(boolean top, boolean hideLevelAtMaxOne, boolean colorByCategory, Sort sort,
                           boolean glint) {

    /** The settings of the shipped {@code config.yml}. */
    public static final LoreSettings DEFAULTS = new LoreSettings(true, true, true, Sort.CATEGORY, true);

    /** The order of the enchantment lines. */
    public enum Sort {
        /** Rarest category first, then by name. */
        CATEGORY,
        /** By display name. */
        NAME,
        /** By id. */
        ID
    }
}
