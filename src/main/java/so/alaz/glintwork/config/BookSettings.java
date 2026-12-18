package so.alaz.glintwork.config;

/**
 * The rules for enchantment books.
 *
 * @param upgrade whether a book of a higher level raises an enchantment the item already holds
 * @param upgradeBreaksEnchantment whether the destroy outcome of an upgrade removes the enchantment and keeps the item
 * @param failTakesSlot whether a book for a new enchantment that fails without destroying the item takes one place
 *     of the item's limit
 * @param creative whether a player in creative mode may apply a book
 */
public record BookSettings(boolean upgrade, boolean upgradeBreaksEnchantment, boolean failTakesSlot,
                           boolean creative) {

    /** The settings of the shipped {@code config.yml}. */
    public static final BookSettings DEFAULTS = new BookSettings(true, true, true, false);
}
