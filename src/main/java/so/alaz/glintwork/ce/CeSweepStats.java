package so.alaz.glintwork.ce;

import java.util.List;
import java.util.concurrent.atomic.LongAdder;
import so.alaz.taffy.platform.DiagnosticReport;

/** Counts what the sweeps after the finalize did since the server started. Thread-safe. */
public final class CeSweepStats {

    private final LongAdder converted = new LongAdder();
    private final LongAdder left = new LongAdder();
    private final LongAdder slots = new LongAdder();

    /** Counts an item whose CrazyEnchantments data became Glintwork data. */
    public void converted() {
        converted.increment();
    }

    /** Counts an item whose conversion did not keep its data, so that it stayed as it was. */
    public void left() {
        left.increment();
    }

    /** Counts a slot a sweep looked at. */
    public void slot() {
        slots.increment();
    }

    /** The items converted. */
    public long convertedCount() {
        return converted.sum();
    }

    /** The items left as they were. */
    public long leftCount() {
        return left.sum();
    }

    /** The slots looked at. */
    public long slotCount() {
        return slots.sum();
    }

    /**
     * The lines of the diagnostics file.
     *
     * @param finalized whether the import is finalized
     */
    public List<DiagnosticReport.Line> lines(boolean finalized) {
        return List.of(new DiagnosticReport.Line("CrazyEnchantments import finalized", finalized ? "yes" : "no"),
            new DiagnosticReport.Line("Items converted since start", Long.toString(converted.sum())),
            new DiagnosticReport.Line("Items left in CrazyEnchantments form", Long.toString(left.sum())),
            new DiagnosticReport.Line("Slots searched since start", Long.toString(slots.sum())));
    }
}
