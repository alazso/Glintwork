package so.alaz.glintwork.drop;

/** One block's drop list while the transforms change it. Indexes count from the front of the list. */
public interface DropList {

    /** How many entries the list holds. */
    int size();

    /** How many items entry {@code index} holds. */
    int amount(int index);

    /** Whether entry {@code index} is already in the world, so it stays where it is whatever the list holds. */
    boolean spawned(int index);

    /**
     * Whether entry {@code index} was in the list when smelting and bonus items finished. A pickup leaves any other
     * entry alone.
     */
    boolean offered(int index);

    /**
     * Replaces entry {@code index} with its furnace result, times its amount, and gives how many items that made,
     * or 0 when it has no furnace recipe or is not a plain stack. Results beyond a full stack are appended.
     */
    int smelt(int index);

    /** Adds {@code amount} more of entry {@code index}, filling it and appending the rest; gives how many. */
    int grow(int index, int amount);

    /**
     * Moves entry {@code index} into the inventory as far as it fits, removing it from the list when all of it fits.
     * An entry that is already in the world is left as it is.
     */
    Given give(int index);

    /**
     * What {@link #give} did.
     *
     * @param moved the items that went into the inventory
     * @param left the items that stay at the block
     * @param removed whether the entry left the list
     */
    record Given(int moved, int left, boolean removed) {
    }
}
