package so.alaz.glintwork.mechanic;

import java.util.List;
import java.util.concurrent.atomic.LongAdder;
import so.alaz.taffy.platform.DiagnosticReport;

/**
 * Counts what the effects on the player a hit struck did, by effect type, whatever enchantment carries it. The counts
 * are read only through {@link #lines}. Safe to use from any thread.
 */
public final class PvpStats {

    private final LongAdder moved = new LongAdder();
    private final LongAdder leftOn = new LongAdder();
    private final LongAdder nothingToTake = new LongAdder();
    private final LongAdder disarmLeftAlone = new LongAdder();
    private final LongAdder shuffled = new LongAdder();
    private final LongAdder emptyHotbar = new LongAdder();
    private final LongAdder shuffleLeftAlone = new LongAdder();
    private final LongAdder worn = new LongAdder();
    private final LongAdder broke = new LongAdder();
    private final LongAdder spared = new LongAdder();
    private final LongAdder nothingToWear = new LongAdder();
    private final LongAdder wearLeftAlone = new LongAdder();
    private final LongAdder pointsMoved = new LongAdder();
    private final LongAdder steals = new LongAdder();
    private final LongAdder noPoints = new LongAdder();
    private final LongAdder stealLeftAlone = new LongAdder();

    /** Counts a piece {@code disarm} moved into the inventory. */
    void moved() {
        moved.increment();
    }

    /** Counts a piece {@code disarm} left on for want of a free slot. */
    void leftOn() {
        leftOn.increment();
    }

    /** Counts a hit on a player who wore no piece {@code disarm} may take. */
    void nothingToTake() {
        nothingToTake.increment();
    }

    /** Counts a hit {@code disarm} left alone by the rules of every effect on the player a hit struck. */
    void disarmLeftAlone() {
        disarmLeftAlone.increment();
    }

    /** Counts a hotbar {@code hotbar_shuffle} shuffled. */
    void shuffled() {
        shuffled.increment();
    }

    /** Counts a hit on a player whose hotbar held no item, which {@code hotbar_shuffle} left as it was. */
    void emptyHotbar() {
        emptyHotbar.increment();
    }

    /** Counts a hit {@code hotbar_shuffle} left alone by the rules of every effect on the player a hit struck. */
    void shuffleLeftAlone() {
        shuffleLeftAlone.increment();
    }

    /** Counts a piece {@code armor_wear} wore down without breaking it. */
    void worn() {
        worn.increment();
    }

    /** Counts a piece {@code armor_wear} wore out, which broke. */
    void broke() {
        broke.increment();
    }

    /** Counts a piece that lost no durability to {@code armor_wear}, as when Unbreaking or a plugin spared it. */
    void spared() {
        spared.increment();
    }

    /** Counts a hit on a player who wore no piece {@code armor_wear} may wear. */
    void nothingToWear() {
        nothingToWear.increment();
    }

    /** Counts a hit {@code armor_wear} left alone by the rules of every effect on the player a hit struck. */
    void wearLeftAlone() {
        wearLeftAlone.increment();
    }

    /** Counts a move of {@code points} experience points {@code xp_steal} made. */
    void stolen(long points) {
        pointsMoved.add(points);
        steals.increment();
    }

    /** Counts a hit {@code xp_steal} found the victim without experience points on. */
    void noPoints() {
        noPoints.increment();
    }

    /**
     * Counts a hit {@code xp_steal} left alone by the rules of every effect on the player a hit struck, or for a
     * holder that may not gain points.
     */
    void stealLeftAlone() {
        stealLeftAlone.increment();
    }

    /** The lines of the diagnostics on the effects on the player a hit struck. */
    public List<DiagnosticReport.Line> lines() {
        return List.of(
            new DiagnosticReport.Line("Disarm", moved.sum() + " pieces moved, " + leftOn.sum()
                + " left on for want of a free slot, " + nothingToTake.sum() + " hits with nothing to take, "
                + disarmLeftAlone.sum() + " hits left alone"),
            new DiagnosticReport.Line("Hotbar shuffle", shuffled.sum() + " hotbars shuffled, " + emptyHotbar.sum()
                + " empty, " + shuffleLeftAlone.sum() + " hits left alone"),
            new DiagnosticReport.Line("Armor wear", worn.sum() + " pieces worn, " + broke.sum() + " broke, "
                + spared.sum() + " spared by Unbreaking or a plugin, " + nothingToWear.sum()
                + " hits with nothing to wear, " + wearLeftAlone.sum() + " hits left alone"),
            new DiagnosticReport.Line("XP steal", pointsMoved.sum() + " points moved in " + steals.sum() + " steals, "
                + noPoints.sum() + " hits on victims without points, " + stealLeftAlone.sum() + " hits left alone"));
    }
}
