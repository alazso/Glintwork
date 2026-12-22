package so.alaz.glintwork.mechanic;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;
import so.alaz.glintwork.engine.IntervalStats;
import so.alaz.taffy.platform.DiagnosticReport;

/** The lines of the Movement and auras section of the diagnostics. */
public final class MovementLines {

    private MovementLines() {
    }

    /**
     * The lines of the Movement and auras section: those of {@code intervals}, then those of {@code repairs}, then
     * those of {@code auras}, then those of {@code flight}, each in its own order.
     *
     * @param intervals the interval tasks and their checks
     * @param running the number of interval tasks running now
     * @param repairs what the effect repair did
     * @param auras what the auras did
     * @param flight what the effect flight did
     * @param flying the number of players Glintwork lets fly now
     */
    public static List<DiagnosticReport.Line> of(IntervalStats intervals, IntSupplier running, RepairStats repairs,
                                                 AuraStats auras, FlightStats flight, IntSupplier flying) {
        List<DiagnosticReport.Line> lines = new ArrayList<>(intervals.lines(running));
        lines.addAll(repairs.lines());
        lines.addAll(auras.lines());
        lines.addAll(flight.lines(flying));
        return List.copyOf(lines);
    }
}
