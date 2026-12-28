package so.alaz.glintwork.engine;

import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;

/** Counts attempts, activations and time for each trigger. Safe to use from any thread. */
public final class EngineStats {

    private final Map<String, Counter> counters = new ConcurrentHashMap<>();

    /**
     * The totals of one trigger.
     *
     * @param attempts the enchantments that answered the trigger
     * @param fired the attempts whose effects ran and changed something
     * @param unchanged the attempts whose effects ran and all reported that they changed nothing
     * @param cancelled the attempts a plugin cancelled, or whose event was cancelled after they fired
     * @param nanos the time spent on the attempts
     */
    public record Totals(long attempts, long fired, long unchanged, long cancelled, long nanos) {
    }

    private static final class Counter {
        private final LongAdder attempts = new LongAdder();
        private final LongAdder fired = new LongAdder();
        private final LongAdder unchanged = new LongAdder();
        private final LongAdder cancelled = new LongAdder();
        private final LongAdder nanos = new LongAdder();
    }

    void record(String trigger, Attempt.Outcome outcome, long nanos) {
        Counter counter = counters.computeIfAbsent(trigger, id -> new Counter());
        counter.attempts.increment();
        if (outcome == Attempt.Outcome.FIRED) {
            counter.fired.increment();
        } else if (outcome == Attempt.Outcome.UNCHANGED) {
            counter.unchanged.increment();
        } else if (outcome == Attempt.Outcome.CANCELLED) {
            counter.cancelled.increment();
        }
        counter.nanos.add(nanos);
    }

    /** The totals of every trigger that had an attempt, by trigger id. */
    public Map<String, Totals> totals() {
        Map<String, Totals> totals = new TreeMap<>();
        counters.forEach((trigger, counter) -> totals.put(trigger, new Totals(counter.attempts.sum(),
            counter.fired.sum(), counter.unchanged.sum(), counter.cancelled.sum(), counter.nanos.sum())));
        return totals;
    }
}
