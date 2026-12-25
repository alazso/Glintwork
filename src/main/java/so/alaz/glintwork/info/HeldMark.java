package so.alaz.glintwork.info;

import java.util.Locale;

/**
 * What one enchantment is to the held item, by the rules books and the blacksmith follow. Each mark is in one part,
 * and the list shows the marks in this order.
 */
public enum HeldMark {
    /** On the item below its highest level, and a book or the blacksmith raises it. */
    RAISE,
    /** On the item below its highest level, and an enchantment on the item is in the way of a raise. */
    STUCK_CONFLICT,
    /** On the item, which is in none of its item groups, so nothing raises it. */
    STUCK_ITEM,
    /** On the item below its highest level, and the viewer lacks the permission for it. */
    STUCK_PERMISSION,
    /** On the item while books do not raise an enchantment the item holds. */
    NO_RAISE,
    /** On the item at or above its highest level. */
    HIGHEST,
    /** On the item and switched off. */
    DISABLED,
    /** On the item, and no file has it. */
    UNKNOWN,
    /** Not on the item, and it can go on now. */
    READY,
    /** Not on the item and fits it, but the item has no free place. */
    FULL,
    /** Not on the item and fits it, but the viewer lacks the permission for it. */
    DENIED,
    /** Not on the item, and an enchantment on the item cannot share the item with it. */
    CONFLICT,
    /** Not on the item, which is in none of its item groups. */
    NO_FIT;

    /** The start of the key of the first line of an entry with the mark, followed by the id of the mark. */
    public static final String LINE = "gui.info.held.line.";

    /** The part of the list the mark is in. */
    public HeldPart part() {
        return switch (this) {
            case RAISE, STUCK_CONFLICT, STUCK_ITEM, STUCK_PERMISSION, NO_RAISE, HIGHEST, DISABLED, UNKNOWN ->
                HeldPart.ON_ITEM;
            case READY, FULL, DENIED -> HeldPart.FITS;
            case CONFLICT -> HeldPart.CONFLICTS;
            case NO_FIT -> HeldPart.NO_FIT;
        };
    }

    /** Whether the mark is {@link #DISABLED} or {@link #UNKNOWN}: on the item, doing nothing. */
    public boolean inactive() {
        return this == DISABLED || this == UNKNOWN;
    }

    /** The key of the first line of an entry with the mark: {@link #LINE} followed by its id, such as no-fit. */
    public String key() {
        return LINE + name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
