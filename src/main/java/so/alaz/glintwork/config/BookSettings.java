package so.alaz.glintwork.config;

/**
 * The rules for enchantment books.
 *
 * @param upgrade whether a book of a higher level raises an enchantment the item already holds
 * @param upgradeBreaksEnchantment whether the destroy outcome of an upgrade removes the enchantment and keeps the item
 * @param failTakesSlot whether a book for a new enchantment that fails without destroying the item takes one place
 *     of the item's limit
 * @param creative whether a player in creative mode may apply a book
 * @param chances whether a book has a success percent and a destroy percent. While it is off, every book that is
 *     not refused goes on the item, no percent is shown, and nothing by play makes or changes a percent
 */
public record BookSettings(boolean upgrade, boolean upgradeBreaksEnchantment, boolean failTakesSlot,
                           boolean creative, boolean chances) {

    /** The settings of the shipped {@code config.yml}. */
    public static final BookSettings DEFAULTS = new BookSettings(true, true, true, false, true);

    /** Settings with book chances on. */
    public BookSettings(boolean upgrade, boolean upgradeBreaksEnchantment, boolean failTakesSlot, boolean creative) {
        this(upgrade, upgradeBreaksEnchantment, failTakesSlot, creative, true);
    }
}
