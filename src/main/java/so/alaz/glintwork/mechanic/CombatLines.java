package so.alaz.glintwork.mechanic;

import java.util.ArrayList;
import java.util.List;
import java.util.function.IntSupplier;
import so.alaz.glintwork.drop.DeathStats;
import so.alaz.taffy.platform.DiagnosticReport;

/** The lines of the Combat section of the diagnostics. */
public final class CombatLines {

    private CombatLines() {
    }

    /**
     * The lines of the Combat section: those of {@code deaths}, then those of {@code pvp}, then those of
     * {@code rages}, each in its own order.
     *
     * @param deaths what the effects of kills changed on deaths
     * @param pvp what the effects on the player a hit struck did
     * @param rages the rage of each holder
     * @param bars the number of rage bars shown
     */
    public static List<DiagnosticReport.Line> of(DeathStats deaths, PvpStats pvp, RageStore rages, IntSupplier bars) {
        List<DiagnosticReport.Line> lines = new ArrayList<>(deaths.lines());
        lines.addAll(pvp.lines());
        lines.addAll(rages.lines(bars));
        return List.copyOf(lines);
    }
}
