package so.alaz.glintwork.drop;

import java.util.List;
import java.util.concurrent.atomic.LongAdder;
import so.alaz.glintwork.engine.DeathBox;
import so.alaz.taffy.platform.DiagnosticReport;

/**
 * Counts what the effects of kills changed on deaths, and the kills that ran on the killer's thread after the death.
 * The counts are read only through {@link #lines}. Safe to use from any thread.
 */
public final class DeathStats {

    private final LongAdder heads = new LongAdder();
    private final LongAdder xpDeaths = new LongAdder();
    private final LongAdder xpPoints = new LongAdder();
    private final LongAdder far = new LongAdder();
    private final LongAdder lost = new LongAdder();
    private final LongAdder revived = new LongAdder();

    /** Counts what {@code box} changed on a death that stood. */
    public void stood(DeathBox box) {
        if (box.head() != null) {
            heads.increment();
        }
        if (box.xp() > box.baseXp()) {
            xpDeaths.increment();
            xpPoints.add(box.xp() - box.baseXp());
        }
    }

    /** Counts a death a plugin cancelled after the effects of a kill changed it. */
    public void revived() {
        revived.increment();
    }

    /** Counts a kill that ran on the killer's thread after the death. */
    public void far() {
        far.increment();
    }

    /** Counts a kill for the killer's thread that never ran, because the killer left or died first. */
    public void lost() {
        lost.increment();
    }

    /** The lines of the diagnostics on deaths. */
    public List<DiagnosticReport.Line> lines() {
        return List.of(
            new DiagnosticReport.Line("Heads added", Long.toString(heads.sum())),
            new DiagnosticReport.Line("Deaths given extra XP", Long.toString(xpDeaths.sum())),
            new DiagnosticReport.Line("Extra XP points", Long.toString(xpPoints.sum())),
            new DiagnosticReport.Line("Kills handled after the death", Long.toString(far.sum())),
            new DiagnosticReport.Line("Far kills lost", Long.toString(lost.sum())),
            new DiagnosticReport.Line("Deaths revived after a change", Long.toString(revived.sum())));
    }
}
