package so.alaz.glintwork.config;

/**
 * The rules for putting an enchantment on an item.
 *
 * @param limit the most enchantments one item holds, before the item's own slot adjustment
 * @param countVanilla whether vanilla enchantments take a place under the limit
 * @param requirePermission whether a player needs {@code glintwork.enchant.<id>} to add an enchantment
 * @param grindstoneRemoves whether a grindstone removes the Glintwork enchantments of an item
 */
public record EnchantSettings(int limit, boolean countVanilla, boolean requirePermission,
                              boolean grindstoneRemoves) {

    /** The settings of the shipped {@code config.yml}. */
    public static final EnchantSettings DEFAULTS = new EnchantSettings(10, false, false, false);
}
