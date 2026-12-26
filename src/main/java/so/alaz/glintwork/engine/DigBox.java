package so.alaz.glintwork.engine;

/**
 * Whether the first hit of a player on a block breaks it at once, as the effects of the enchantments of one hit ask.
 * The trigger tells the server after all of them ran; the server then breaks the block through its own break event.
 * Not thread-safe: it belongs to the thread of its event.
 */
public final class DigBox {

    private final boolean instant;
    private boolean asked;

    /**
     * @param instant whether the server breaks the block at this hit before any effect asks
     */
    public DigBox(boolean instant) {
        this.instant = instant;
    }

    /** Whether the server breaks the block at this hit before any effect asks. */
    public boolean instant() {
        return instant;
    }

    /** Asks for this hit to break the block at once. */
    public void breakNow() {
        asked = true;
    }

    /** Whether an effect asked for this hit to break the block at once. */
    public boolean asked() {
        return asked;
    }
}
