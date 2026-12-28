package so.alaz.glintwork.api;

/** How a change of an item ended. */
public enum ChangeStatus {
    /** The item changed. */
    CHANGED,
    /** The item was as asked already: it stores the enchantment at that level, or, for a removal, does not store it. */
    UNCHANGED,
    /** A rule refuses the change; {@link Verdict#refusal()} names it. */
    REFUSED,
    /** A listener cancelled the event of the change. */
    CANCELLED,
    /** The item is empty. */
    NO_ITEM,
    /** The item holds data of a newer Glintwork, which this one never changes. */
    NEWER_DATA,
    /** Glintwork stands by, see {@link Glintwork#standby()}. */
    STANDBY
}
