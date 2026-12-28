package so.alaz.glintwork.api.event;

/** What changes an enchantment on an item. */
public enum ChangeCause {
    /** A player clicked an enchantment book onto the item. */
    BOOK,
    /** A player combined two items at the blacksmith. */
    BLACKSMITH,
    /** The enchanting table added a Glintwork enchantment to a vanilla enchant. */
    ENCHANTING_TABLE,
    /** {@code /glintwork add}. */
    COMMAND,
    /** A plugin, through {@link so.alaz.glintwork.api.Glintwork#apply}. */
    PLUGIN
}
