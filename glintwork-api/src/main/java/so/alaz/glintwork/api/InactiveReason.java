package so.alaz.glintwork.api;

/**
 * Why an enchantment on a worn or held item does not act where it is. When more than one reason holds, the first in
 * the order of the constants is given.
 */
public enum InactiveReason {
    /** Glintwork stands by, see {@link Glintwork#standby()}: no enchantment acts. */
    STANDBY,
    /** No file defines its id, as after its file was deleted. */
    UNKNOWN,
    /** Its file has {@code enabled: false}. */
    DISABLED,
    /** The holder is not a player and {@code engine.mobs} in {@code config.yml} is false. */
    MOBS_OFF,
    /**
     * The item is in a slot the enchantment does not count in: one its file does not list, or, for a file that lists
     * none, a slot other than the one the item is worn or held in by itself. An enchantment that only projectiles run
     * counts in either hand.
     */
    WRONG_SLOT,
    /** The holder is a player with {@code glintwork.deny.<id>} set to true. */
    DENIED
}
