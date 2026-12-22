package so.alaz.glintwork.mechanic;

import java.util.ArrayList;
import java.util.List;
import so.alaz.taffy.platform.DiagnosticReport;

/** The lines of the Ally summons section of the diagnostics. */
public final class AllyLines {

    private AllyLines() {
    }

    /**
     * The lines of the Ally summons section: the allies out now and the players they follow, then those of
     * {@code stats} in their order.
     *
     * @param allies the allies out now
     * @param stats what summons and allies did
     */
    public static List<DiagnosticReport.Line> of(Allies allies, AllyStats stats) {
        List<DiagnosticReport.Line> lines = new ArrayList<>();
        lines.add(new DiagnosticReport.Line("Allies alive", allies.size() + " for " + allies.owners() + " players"));
        lines.addAll(stats.lines());
        return List.copyOf(lines);
    }
}
