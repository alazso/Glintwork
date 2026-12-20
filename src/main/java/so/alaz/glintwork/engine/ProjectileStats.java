package so.alaz.glintwork.engine;

import java.util.List;
import java.util.concurrent.atomic.LongAdder;
import so.alaz.taffy.platform.DiagnosticReport;

/**
 * Counts what the effects of the projectile enchantments did, for the diagnostics. Every run of {@code area_damage}
 * counts, under any trigger. Safe to use from any thread.
 */
public final class ProjectileStats {

    private final LongAdder areaRuns = new LongAdder();
    private final LongAdder areaFound = new LongAdder();
    private final LongAdder areaDamaged = new LongAdder();
    private final LongAdder areaSpared = new LongAdder();
    private final LongAdder areaKept = new LongAdder();
    private final LongAdder areaBehind = new LongAdder();
    private final LongAdder areaRefused = new LongAdder();
    private final LongAdder areaNothing = new LongAdder();

    /**
     * Counts one run of {@code area_damage}. The entities it found are those of {@code reach} and, when
     * {@code struck} holds, the entity the trigger struck; each of them took the damage unless protection refused
     * it or the server dealt nothing.
     *
     * @param reach the entities reached around the centre and those left out, {@link Nearby.Reach#NONE} for a run
     *     that found no centre
     * @param struck whether the entity the trigger struck took the damage as part of its hit, which stood
     * @param refused the entities of {@code reach} protection refused
     * @param nothing the entities of {@code reach} the server dealt nothing to without a refusal
     */
    void area(Nearby.Reach reach, boolean struck, int refused, int nothing) {
        int found = reach.foes().size() + (struck ? 1 : 0);
        areaRuns.increment();
        areaFound.add(found);
        areaDamaged.add(found - refused - nothing);
        areaSpared.add(reach.spared());
        areaKept.add(reach.kept());
        areaBehind.add(reach.behind());
        areaRefused.add(refused);
        areaNothing.add(nothing);
    }

    /** The lines of the diagnostics section on projectiles. */
    public List<DiagnosticReport.Line> lines() {
        return List.of(new DiagnosticReport.Line("Area damage", areaRuns.sum() + " runs, " + areaDamaged.sum() + " of "
            + areaFound.sum() + " entities damaged, " + areaSpared.sum() + " spared, " + areaKept.sum() + " kept, "
            + areaBehind.sum() + " behind blocks, " + areaRefused.sum() + " refused by protection, "
            + areaNothing.sum() + " dealt nothing"));
    }
}
