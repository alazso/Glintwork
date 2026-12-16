package so.alaz.glintwork.config;

/**
 * The rules for putting an enchantment on an item.
 *
 * @param baseLimit the places for enchantments every item has before its own slot value, 0 or more
 * @param limit the most places an item has, whatever its slot value, 0 or more
 * @param countVanilla whether vanilla enchantments take a place under the limit
 * @param requirePermission whether a player needs {@code glintwork.enchant.<id>} to add an enchantment
 * @param grindstoneRemoves whether a grindstone removes the Glintwork enchantments of an item
 */
public record EnchantSettings(int baseLimit, int limit, boolean countVanilla, boolean requirePermission,
                              boolean grindstoneRemoves) {

    /** The settings of the shipped {@code config.yml}. */
    public static final EnchantSettings DEFAULTS = new EnchantSettings(8, 10, false, false, false);

    /**
     * Checks the numbers.
     *
     * @throws IllegalArgumentException when the base or the limit is below 0
     */
    public EnchantSettings {
        if (baseLimit < 0 || limit < 0) {
            throw new IllegalArgumentException("The base limit and the limit are 0 or more.");
        }
    }
}
