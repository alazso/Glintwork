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

    /** The lines of the diagnostics on the effects on the player a hit struck. */
    public List<DiagnosticReport.Line> lines() {
        return List.of(
            new DiagnosticReport.Line("Disarm", moved.sum() + " pieces moved, " + leftOn.sum()
                + " left on for want of a free slot, " + nothingToTake.sum() + " hits with nothing to take, "
                + disarmLeftAlone.sum() + " hits left alone"));
    }
}
