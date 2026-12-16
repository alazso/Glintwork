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

    /**
     * Takes back a {@link #commit} that went through: gives back what it took and takes back what it gave, as far
     * as the player still holds what it gave. Called at most once, in a later task than the commit, when the
     * payout that was to follow the commit was not made. Changes nothing unless it can take back all of it.
     *
     * @return whether everything the commit took is back and everything it gave is taken back
     */
    boolean undo();

    /** The goods in one line, for the log. */
    String describe();
}
