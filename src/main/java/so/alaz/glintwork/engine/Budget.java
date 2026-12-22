package so.alaz.glintwork.engine;

/**
 * What one activation may still affect. Not thread-safe: a budget belongs to the thread of its activation.
 */
public final class Budget {

    private int targets;
    private int blocks;
    private boolean exhausted;

    /**
     * @param targets the entities the activation may act on
     * @param blocks the blocks the activation may change
     */
    public Budget(int targets, int blocks) {
        this.targets = targets;
        this.blocks = blocks;
    }

    /** Takes one entity from the budget, or returns {@code false} when none is left. */
    public boolean takeTarget() {
        if (targets <= 0) {
            exhausted = true;
            return false;
        }
        targets--;
        return true;
    }

    /** Takes one block from the budget, or returns {@code false} when none is left. */
    public boolean takeBlock() {
        if (blocks <= 0) {
            exhausted = true;
            return false;
        }
        blocks--;
        return true;
    }

    /** Gives back one entity taken with {@link #takeTarget} for an entity that was left as it was. */
    public void returnTarget() {
        targets++;
    }

    /** Gives back one block taken with {@link #takeBlock} for a block that was not changed. */
    public void returnBlock() {
        blocks++;
    }

    /** Whether a take was refused. */
    public boolean exhausted() {
        return exhausted;
    }
}
