package so.alaz.glintwork.mechanic;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.LongAdder;
import so.alaz.taffy.platform.DiagnosticReport;

/** Counts what the mining effects planned, broke and left. Safe to use from any thread. */
public final class MiningStats {

    private final LongAdder runs = new LongAdder();
    private final LongAdder planned = new LongAdder();
    private final LongAdder broken = new LongAdder();
    private final LongAdder refused = new LongAdder();
    private final LongAdder cancelled = new LongAdder();
    private final LongAdder changed = new LongAdder();
    private final LongAdder unreached = new LongAdder();
    private final LongAdder left = new LongAdder();
    private final LongAdder chunks = new LongAdder();
    private final Map<MultiBreak.Stop, LongAdder> stops = new EnumMap<>(MultiBreak.Stop.class);

    /** Counters that start at 0. */
    public MiningStats() {
        for (MultiBreak.Stop stop : MultiBreak.Stop.values()) {
            stops.put(stop, new LongAdder());
        }
    }

    /** Counts one run of {@code plan} that ended as {@code result}. */
    public void record(Plan plan, MultiBreak.Result result) {
        runs.increment();
        planned.add(result.planned());
        broken.add(result.broken());
        refused.add(result.denied());
        cancelled.add(result.cancelled());
        changed.add(result.changed());
        unreached.add(result.unreached());
        left.add(plan.skipped().values().stream().mapToInt(Integer::intValue).sum());
        chunks.add(plan.unloadedChunks() + plan.unownedChunks());
        stops.get(result.stop()).increment();
    }

    /** The lines of the diagnostics section on mining. */
    public List<DiagnosticReport.Line> lines() {
        return List.of(
            new DiagnosticReport.Line("Runs", Long.toString(runs.sum())),
            new DiagnosticReport.Line("Blocks", broken.sum() + " of " + planned.sum() + " broken"),
            new DiagnosticReport.Line("Refused", refused.sum() + " by protection, " + cancelled.sum()
                + " cancelled by a plugin"),
            new DiagnosticReport.Line("Changed before their turn", Long.toString(changed.sum())),
            new DiagnosticReport.Line("Beyond a block that did not break", Long.toString(unreached.sum())),
            new DiagnosticReport.Line("Left", Long.toString(left.sum())),
            new DiagnosticReport.Line("Chunks passed over", Long.toString(chunks.sum())),
            new DiagnosticReport.Line("Stops", "budget " + count(MultiBreak.Stop.BUDGET) + ", player limit "
                + count(MultiBreak.Stop.PLAYER_LIMIT) + ", tool "
                + (count(MultiBreak.Stop.TOOL_WORN) + count(MultiBreak.Stop.TOOL_GONE)) + ", cancelled "
                + count(MultiBreak.Stop.CANCELLED)));
    }

    private long count(MultiBreak.Stop stop) {
        return stops.get(stop).sum();
    }
}
