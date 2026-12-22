package so.alaz.glintwork.mechanic;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.IntSupplier;
import so.alaz.taffy.platform.DiagnosticReport;

/**
 * Counts what the effect {@value Flight#ID} and its keeper did, whatever enchantment carries it. The counts are read
 * only through {@link #lines}. Safe to use from any thread.
 */
public final class FlightStats {

    private final LongAdder granted = new LongAdder();
    private final LongAdder warnings = new LongAdder();
    private final LongAdder cushioned = new LongAdder();
    private final LongAdder stopped = new LongAdder();
    private final Map<FlightKeeper.Ended, LongAdder> ended = new EnumMap<>(FlightKeeper.Ended.class);

    /** Starts every count at zero. */
    public FlightStats() {
        for (FlightKeeper.Ended why : FlightKeeper.Ended.values()) {
            ended.put(why, new LongAdder());
        }
    }

    /** Counts a player Glintwork let fly. */
    void granted() {
        granted.increment();
    }

    /** Counts a warning that an enemy is near a flying player. */
    void warned() {
        warnings.increment();
    }

    /** Counts a flight Glintwork gave that ended, by why. */
    void ended(FlightKeeper.Ended why) {
        ended.get(why).increment();
    }

    /** Counts a move a flying player could not make because it left the area where it may fly. */
    void stopped() {
        stopped.increment();
    }

    /** Counts a fall whose damage was cancelled because the flight Glintwork gave ended in the air. */
    void cushioned() {
        cushioned.increment();
    }

    /**
     * The lines of the diagnostics on flight.
     *
     * @param live the number of players Glintwork lets fly now
     */
    public List<DiagnosticReport.Line> lines(IntSupplier live) {
        StringBuilder ends = new StringBuilder();
        for (FlightKeeper.Ended why : FlightKeeper.Ended.values()) {
            if (!ends.isEmpty()) {
                ends.append(", ");
            }
            ends.append(ended.get(why).sum()).append(' ').append(why.label());
        }
        return List.of(
            new DiagnosticReport.Line("Flight", live.getAsInt() + " players now, " + granted.sum() + " granted, "
                + warnings.sum() + " enemy warnings, " + stopped.sum() + " moves stopped at the border, "
                + cushioned.sum() + " landings cushioned"),
            new DiagnosticReport.Line("Flight ended", ends.toString()));
    }
}
