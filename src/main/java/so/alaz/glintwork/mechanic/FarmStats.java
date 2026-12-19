package so.alaz.glintwork.mechanic;

import java.util.List;
import java.util.concurrent.atomic.LongAdder;
import so.alaz.taffy.platform.DiagnosticReport;

/**
 * Counts what the farming effects planned, changed and left, by effect type: a run of {@code crop_break} counts as a
 * harvest whatever enchantment carries it. The refusals, the blocks left and the stops of every farming effect add
 * up in shared lines. Safe to use from any thread.
 */
public final class FarmStats {

    private final LongAdder harvests = new LongAdder();
    private final LongAdder planned = new LongAdder();
    private final LongAdder broken = new LongAdder();
    private final LongAdder notGrown = new LongAdder();
    private final LongAdder refused = new LongAdder();
    private final LongAdder cancelled = new LongAdder();
    private final LongAdder changed = new LongAdder();
    private final LongAdder left = new LongAdder();
    private final LongAdder chunks = new LongAdder();
    private final LongAdder budgetStops = new LongAdder();
    private final LongAdder limitStops = new LongAdder();
    private final LongAdder toolStops = new LongAdder();
    private final LongAdder cancelStops = new LongAdder();

    /** Where {@code crop_break} counts its runs. */
    public BlockStats harvests() {
        return this::harvest;
    }

    private void harvest(Plan plan, MultiBreak.Result result) {
        harvests.increment();
        planned.add(result.planned());
        broken.add(result.broken());
        notGrown.add(plan.skipped(Skip.NOT_GROWN));
        refused.add(result.denied());
        cancelled.add(result.cancelled());
        changed.add(result.changed());
        left.add(plan.skipped().values().stream().mapToInt(Integer::intValue).sum());
        chunks.add(plan.unloadedChunks() + plan.unownedChunks());
        switch (result.stop()) {
            case BUDGET -> budgetStops.increment();
            case PLAYER_LIMIT -> limitStops.increment();
            case TOOL_WORN, TOOL_GONE -> toolStops.increment();
            case CANCELLED -> cancelStops.increment();
            case NONE -> {
            }
        }
    }

    /** The lines of the diagnostics section on farming. */
    public List<DiagnosticReport.Line> lines() {
        return List.of(
            new DiagnosticReport.Line("Harvested", harvests.sum() + " runs, " + broken.sum() + " of " + planned.sum()
                + " crops broken, " + notGrown.sum() + " not grown left"),
            new DiagnosticReport.Line("Refused", refused.sum() + " by protection, " + cancelled.sum()
                + " cancelled by a plugin"),
            new DiagnosticReport.Line("Changed before their turn", Long.toString(changed.sum())),
            new DiagnosticReport.Line("Left", Long.toString(left.sum())),
            new DiagnosticReport.Line("Chunks passed over", Long.toString(chunks.sum())),
            new DiagnosticReport.Line("Stops", "budget " + budgetStops.sum() + ", player limit " + limitStops.sum()
                + ", tool " + toolStops.sum() + ", cancelled " + cancelStops.sum()));
    }
}
