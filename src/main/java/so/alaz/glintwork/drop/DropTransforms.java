package so.alaz.glintwork.drop;

import java.util.Objects;
import so.alaz.glintwork.engine.DropBox;

/**
 * Applies the requests of a {@link DropBox} to a drop list: smelt, then bonus, then pickup. An entry that is already
 * in the world is never smelted, grown or picked up.
 */
public final class DropTransforms {

    private final DropStats stats;

    /** @param stats counts what changed */
    public DropTransforms(DropStats stats) {
        this.stats = Objects.requireNonNull(stats, "stats");
    }

    /**
     * What one block's transforms did.
     *
     * @param smelted the items smelting made
     * @param bonus the bonus items added
     * @param pickedUp the items that went into the inventory
     * @param left the items a pickup left at the block
     */
    public record Result(int smelted, int bonus, int pickedUp, int left) {

        /** Nothing changed. */
        public static final Result NONE = new Result(0, 0, 0, 0);
    }

    /** Applies {@code box} to {@code drops} and returns what changed. Call it on the thread of the event. */
    public Result apply(DropBox box, DropList drops) {
        box.left().forEach(stats::left);
        if (!box.requested()) {
            return Result.NONE;
        }
        int smelted = 0;
        int first = -1;
        if (box.smelts()) {
            int size = drops.size();
            for (int index = 0; index < size; index++) {
                if (drops.spawned(index)) {
                    continue;
                }
                int made = drops.smelt(index);
                if (made > 0) {
                    smelted += made;
                    first = first < 0 ? index : first;
                }
            }
            if (first < 0) {
                stats.nothingToSmelt();
            } else {
                stats.smelted(smelted);
            }
        }
        int bonus = 0;
        if (first >= 0 && box.bonus() > 0) {
            bonus = drops.grow(first, box.bonus());
            stats.bonus(bonus);
        }
        int moved = 0;
        int left = 0;
        if (box.picksUp()) {
            int spawned = 0;
            int index = 0;
            while (index < drops.size()) {
                if (drops.spawned(index)) {
                    int amount = drops.amount(index);
                    left += amount;
                    spawned += amount;
                    index++;
                    continue;
                }
                DropList.Given given = drops.give(index);
                moved += given.moved();
                left += given.left();
                if (!given.removed()) {
                    index++;
                }
            }
            stats.pickedUp(moved, left, spawned);
        }
        return new Result(smelted, bonus, moved, left);
    }
}
