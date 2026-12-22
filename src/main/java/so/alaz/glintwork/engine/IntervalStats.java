package so.alaz.glintwork.engine;

import java.util.List;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.IntSupplier;
import so.alaz.taffy.platform.DiagnosticReport;

/**
 * Counts the interval tasks, one for each player who wears an enchantment of the {@code interval} trigger, why they
 * ended, and their checks. The counts are read only through {@link #lines}. Safe to use from any thread.
 */
public final class IntervalStats {

    /** Why an interval task ended. */
    public enum Ended {
        /** The player wears nothing the trigger runs any more: the last such item came off, or a deny or a reload. */
        NOTHING_TO_RUN,
        /** The player left the server, or the server removed the player after death. */
        LEFT_OR_DIED,
        /** Glintwork stands by. */
        STANDBY,
        /** A refresh found the task ended without word, or started for an earlier entity of the player. */
        FOUND_STOPPED,
        /** A check threw an error that was not an exception. */
        ERROR
    }

    private final LongAdder started = new LongAdder();
    private final LongAdder[] ended = new LongAdder[Ended.values().length];
    private final LongAdder runs = new LongAdder();
    private final LongAdder skipped = new LongAdder();

    /** No task counted yet. */
    public IntervalStats() {
        for (int at = 0; at < ended.length; at++) {
            ended[at] = new LongAdder();
        }
    }

    /** Counts a task started. */
    void started() {
        started.increment();
    }

    /** Counts a task that ended for {@code why}. */
    void ended(Ended why) {
        ended[why.ordinal()].increment();
    }

    /** Counts a check that fired the trigger. */
    public void checked() {
        runs.increment();
    }

    /** Counts a check that fired nothing because the player was dead or in spectator mode. */
    public void skipped() {
        skipped.increment();
    }

    /**
     * The lines of the diagnostics on the interval tasks.
     *
     * @param running the number of tasks running now
     */
    public List<DiagnosticReport.Line> lines(IntSupplier running) {
        return List.of(
            new DiagnosticReport.Line("Interval tasks", running.getAsInt() + " running, " + started.sum()
                + " started"),
            new DiagnosticReport.Line("Interval tasks ended", count(Ended.NOTHING_TO_RUN) + " nothing to run, "
                + count(Ended.LEFT_OR_DIED) + " left or died, " + count(Ended.STANDBY) + " standby, "
                + count(Ended.FOUND_STOPPED) + " found stopped, " + count(Ended.ERROR) + " errors"),
            new DiagnosticReport.Line("Interval checks", runs.sum() + " run, " + skipped.sum()
                + " skipped dead or spectating"));
    }

    private long count(Ended why) {
        return ended[why.ordinal()].sum();
    }
}
