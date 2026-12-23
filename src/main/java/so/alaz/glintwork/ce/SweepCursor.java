package so.alaz.glintwork.ce;

import org.jspecify.annotations.Nullable;

/**
 * The slots of one player still to look at: those of a container the player has open, then those of the
 * player's inventory, then those of the player's ender chest. Used on the thread of the player only.
 */
final class SweepCursor {

    /** The inventory a slot is in. */
    enum Area {
        /** The inventory of the player, with the armor and the off hand. */
        INVENTORY,
        /** The ender chest of the player. */
        ENDER_CHEST,
        /** The container the player has open. */
        CONTAINER
    }

    /** One slot to look at. */
    record Slot(Area area, int index) {
    }

    private int containerSize;
    private int containerNext;
    private int inventorySize;
    private int enderSize;
    private int ownNext;
    private boolean ownRuns;
    private boolean ownAgain;

    /**
     * Starts a pass over the inventory and the ender chest. While one runs that has left its first slot behind,
     * it runs once more from the first slot after it ends.
     */
    void own(int inventorySize, int enderSize) {
        this.inventorySize = inventorySize;
        this.enderSize = enderSize;
        if (ownRuns && ownNext > 0) {
            ownAgain = true;
            return;
        }
        ownRuns = inventorySize + enderSize > 0;
        ownNext = 0;
    }

    /** Starts a pass over a container with {@code size} slots, in place of the container pass that ran. */
    void container(int size) {
        containerSize = size;
        containerNext = 0;
    }

    /** Ends the container pass. */
    void dropContainer() {
        containerSize = 0;
        containerNext = 0;
    }

    /** Whether no slot is left. */
    boolean done() {
        return containerNext >= containerSize && !ownRuns;
    }

    /** The next slot, or {@code null} when none is left. */
    @Nullable Slot peek() {
        if (containerNext < containerSize) {
            return new Slot(Area.CONTAINER, containerNext);
        }
        if (!ownRuns) {
            return null;
        }
        return ownNext < inventorySize ? new Slot(Area.INVENTORY, ownNext)
            : new Slot(Area.ENDER_CHEST, ownNext - inventorySize);
    }

    /** Leaves the slot {@link #peek} gives behind. */
    void advance() {
        if (containerNext < containerSize) {
            containerNext++;
            return;
        }
        if (!ownRuns) {
            return;
        }
        ownNext++;
        if (ownNext >= inventorySize + enderSize) {
            ownNext = 0;
            ownRuns = ownAgain;
            ownAgain = false;
        }
    }
}
