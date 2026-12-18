package so.alaz.glintwork.drop;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.IntSupplier;
import so.alaz.glintwork.engine.DropBox;
import so.alaz.taffy.platform.DiagnosticReport;

/** Counts what the drop and XP transforms changed and left. Safe to use from any thread. */
public final class DropStats {

    private final LongAdder smeltedItems = new LongAdder();
    private final LongAdder smeltedBlocks = new LongAdder();
    private final LongAdder bonusItems = new LongAdder();
    private final LongAdder nothingToSmelt = new LongAdder();
    private final LongAdder pickedUp = new LongAdder();
    private final LongAdder leftAtBlock = new LongAdder();
    private final LongAdder onTheGround = new LongAdder();
    private final LongAdder xpPoints = new LongAdder();
    private final LongAdder xpBlocks = new LongAdder();
    private final Map<DropBox.Left, LongAdder> left = new EnumMap<>(DropBox.Left.class);
    private final Map<BreakXp.Refusal, LongAdder> refusals = new EnumMap<>(BreakXp.Refusal.class);

    /** Counters that start at 0. */
    public DropStats() {
        for (DropBox.Left reason : DropBox.Left.values()) {
            left.put(reason, new LongAdder());
        }
        for (BreakXp.Refusal refusal : BreakXp.Refusal.values()) {
            refusals.put(refusal, new LongAdder());
        }
    }

    /** Counts one block whose drops were left as they were for {@code reason}. */
    public void left(DropBox.Left reason) {
        left.get(reason).increment();
    }

    /** Counts one block whose drops made {@code items} items by smelting. */
    public void smelted(int items) {
        smeltedItems.add(items);
        smeltedBlocks.increment();
    }

    /** Counts one block that asked for smelting and had no drop that smelts. */
    public void nothingToSmelt() {
        nothingToSmelt.increment();
    }

    /** Counts {@code items} bonus items. */
    public void bonus(int items) {
        bonusItems.add(items);
    }

    /**
     * Counts one pickup.
     *
     * @param moved the items that went into the inventory
     * @param left the items that stayed at the block, {@code spawned} included
     * @param spawned the items that were already in the world
     */
    public void pickedUp(int moved, int left, int spawned) {
        pickedUp.add(moved);
        leftAtBlock.add(left);
        onTheGround.add(spawned);
    }

    /** Counts {@code points} XP added to one block. */
    public void xp(int points) {
        xpPoints.add(points);
        xpBlocks.increment();
    }

    /** Counts one break that got no added XP because of {@code refusal}. */
    public void noXp(BreakXp.Refusal refusal) {
        refusals.get(refusal).increment();
    }

    /**
     * The lines of the diagnostics section on drops.
     *
     * @param recipes gives how many furnace recipes were read
     */
    public List<DiagnosticReport.Line> lines(IntSupplier recipes) {
        return List.of(
            new DiagnosticReport.Line("Furnace recipes", Integer.toString(recipes.getAsInt())),
            new DiagnosticReport.Line("Smelted", smeltedItems.sum() + " items on " + smeltedBlocks.sum()
                + " blocks, " + bonusItems.sum() + " bonus items"),
            new DiagnosticReport.Line("Nothing to smelt", nothingToSmelt.sum() + " blocks"),
            new DiagnosticReport.Line("Picked up", pickedUp.sum() + " items, " + leftAtBlock.sum()
                + " left at the block, " + onTheGround.sum() + " already on the ground"),
            new DiagnosticReport.Line("Left as they were", count(DropBox.Left.HELD_ITEMS)
                + " blocks that held items, " + count(DropBox.Left.SILK_TOUCH) + " with Silk Touch, "
                + count(DropBox.Left.OTHER_THREAD) + " on another thread, " + count(DropBox.Left.PLAYER_GONE)
                + " after the player left or died"),
            new DiagnosticReport.Line("Experience", xpPoints.sum() + " points on " + xpBlocks.sum() + " blocks"),
            new DiagnosticReport.Line("No XP added", count(BreakXp.Refusal.CREATIVE) + " in creative, "
                + count(BreakXp.Refusal.WRONG_TOOL) + " with the wrong tool, " + count(BreakXp.Refusal.SILK_TOUCH)
                + " with Silk Touch"));
    }

    private long count(DropBox.Left reason) {
        return left.get(reason).sum();
    }

    private long count(BreakXp.Refusal refusal) {
        return refusals.get(refusal).sum();
    }
}
