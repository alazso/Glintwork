package so.alaz.glintwork.api.event;

/** What a failed book is about to cost the item. */
public enum DestroyLoss {
    /** The item is gone. */
    ITEM,
    /** The enchantment the book was to raise comes off the item. */
    ENCHANTMENT,
    /**
     * The item loses one place of its enchantment limit: a failed book of an enchantment the item does not store,
     * while {@code books.fail-takes-slot} is on.
     */
    SLOT,
    /**
     * A white scroll protects the item and is used up in place of {@link #ITEM} or {@link #ENCHANTMENT};
     * {@link EnchantmentDestroyEvent#getProtectedLoss()} says which.
     */
    WHITE_SCROLL
}
