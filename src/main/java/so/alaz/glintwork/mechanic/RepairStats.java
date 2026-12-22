package so.alaz.glintwork.mechanic;

import java.util.List;
import java.util.concurrent.atomic.LongAdder;
import so.alaz.taffy.platform.DiagnosticReport;

/**
 * Counts what the effect {@value Repair#ID} did, whatever enchantment carries it. The counts are read only through
 * {@link #lines}. Safe to use from any thread.
 */
public final class RepairStats {

    private final LongAdder items = new LongAdder();
    private final LongAdder points = new LongAdder();
    private final LongAdder skipped = new LongAdder();

    /** Counts an item that regained {@code restored} durability. */
    void repaired(int restored) {
        items.increment();
        points.add(restored);
    }

    /**
     * Counts an item that carries the enchantment and was left as it was: it had lost no durability, was unbreakable
     * or had none, changed before the repair, or belongs to a player whose items are not repaired.
     */
    void skipped() {
        skipped.increment();
    }

    /** The lines of the diagnostics on repairs. */
    public List<DiagnosticReport.Line> lines() {
        return List.of(new DiagnosticReport.Line("Repairs", items.sum() + " items, " + points.sum() + " points, "
            + skipped.sum() + " skipped"));
    }
}
