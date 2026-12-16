package so.alaz.glintwork.hook;

/** How an exchange ended. */
public enum ExchangeOutcome {
    /** The price was taken and the goods changed hands, or the goods changed hands and the payout was made. */
    SUCCESS,
    /** A check said no before anything was touched. */
    REFUSED,
    /**
     * The source of the price declined, and nothing was taken. For a payout: the source declined the payout, and
     * the goods are back.
     */
    PAYMENT_FAILED,
    /** The goods did not change hands, and what was taken is back. */
    REVERTED,
    /**
     * The source of the price threw during the withdrawal, so whether it charged is unknown. Nothing was given. For
     * a payout: the source threw during the payout, so whether it paid is unknown, and the goods stay taken.
     */
    PAYMENT_UNKNOWN,
    /** The goods did not change hands, and not everything that was taken is back. */
    NEEDS_REVIEW;

    /** Whether an exchange that ended this way is listed for an admin. */
    public boolean listed() {
        return this == PAYMENT_UNKNOWN || this == NEEDS_REVIEW;
    }
}
