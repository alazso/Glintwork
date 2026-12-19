package so.alaz.glintwork.drop;

import java.util.Objects;
import so.alaz.glintwork.engine.DropBox;

/**
 * Applies the requests of a {@link DropBox} to a drop list in two steps: smelting and bonus items when the trigger
 * fires, then, once the drop stands, the counters and the pickup. A drop that is cancelled counts nothing. An entry
 * that is already in the world is never smelted, grown or picked up.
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

    /**
     * Smelts {@code drops} and adds the bonus items as {@code box} asks, counting nothing, and gives what that made.
     * Call it on the thread of the event when the trigger fires.
     */
    public Result transform(DropBox box, DropList drops) {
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
        }
        int bonus = first >= 0 && box.bonus() > 0 ? drops.grow(first, box.bonus()) : 0;
        return new Result(smelted, bonus, 0, 0);
    }

    /**
     * Counts what {@link #transform} did and moves the offered drops into the inventory when {@code box} asks for
     * it, then gives the whole result. Call it on the thread of the event once the drop stands.
     *
     * @param box the requests of the effects
     * @param transformed what {@link #transform} gave for {@code box}
     * @param drops the drop list as it stands
     * @param present whether the player is online and alive
     */
    public Result settle(DropBox box, Result transformed, DropList drops, boolean present) {
        box.left().forEach(stats::left);
        if (!box.requested()) {
            return Result.NONE;
        }
        if (box.smelts()) {
            if (transformed.smelted() == 0) {
                stats.nothingToSmelt();
            } else {
                stats.smelted(transformed.smelted());
            }
        }
        if (transformed.bonus() > 0) {
            stats.bonus(transformed.bonus());
        }
        if (!box.picksUp()) {
            return new Result(transformed.smelted(), transformed.bonus(), 0, 0);
        }
        if (!present) {
            stats.left(DropBox.Left.PLAYER_GONE);
            return new Result(transformed.smelted(), transformed.bonus(), 0, 0);
        }
        int moved = 0;
        int left = 0;
        int spawned = 0;
        int index = 0;
        while (index < drops.size()) {
            if (!drops.offered(index)) {
                index++;
                continue;
            }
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
        return new Result(transformed.smelted(), transformed.bonus(), moved, left);
    }
}
