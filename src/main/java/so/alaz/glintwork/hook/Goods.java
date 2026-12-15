package so.alaz.glintwork.hook;

import java.util.Optional;

/**
 * The side of an exchange that is not the price: what is taken from the player other than the price, and what the
 * player gets. Every method is called on the thread of the player.
 */
public interface Goods {

    /** Why the goods cannot change hands now, or empty when they can. Changes nothing. */
    Optional<Refusal> check();

    /** Takes and gives everything in one call. A throw means the goods did not all change hands. */
    void commit();

    /**
     * Undoes a {@link #commit} that threw. Called once, right after it, in the same task.
     *
     * @return whether everything is as it was before the commit
     */
    boolean rollback();

    /** The goods in one line, for the log. */
    String describe();
}
