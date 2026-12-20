package so.alaz.glintwork.engine;

import java.util.List;
import java.util.concurrent.atomic.LongAdder;
import so.alaz.taffy.platform.DiagnosticReport;

/**
 * Counts what the effects of the projectile enchantments did, for the diagnostics. Every run of {@code area_damage}
 * and {@code multi_arrow} counts, under any trigger, and so do the hits and removals of the extra arrows. Safe to use
 * from any thread.
 */
public final class ProjectileStats {

    private final LongAdder extrasAsked = new LongAdder();
    private final LongAdder extrasCancelled = new LongAdder();
    private final LongAdder extrasOnTridents = new LongAdder();
    private final LongAdder extrasPassed = new LongAdder();
    private final LongAdder extraBlocks = new LongAdder();
    private final LongAdder extrasRemoved = new LongAdder();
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

    /**
     * Counts one run of {@code multi_arrow} that asked for {@code asked} extra arrows, {@code cancelled} of which a
     * plugin cancelled.
     */
    public void extras(int asked, int cancelled) {
        extrasAsked.add(asked);
        extrasCancelled.add(cancelled);
    }

    /** Counts one run of {@code multi_arrow} that shot nothing because the projectile is a trident. */
    public void extraOnTrident() {
        extrasOnTridents.increment();
    }

    /**
     * Counts one hit of an extra arrow that was cancelled: on an entity it passed through when {@code entity} holds,
     * on a block otherwise.
     */
    public void extraPassed(boolean entity) {
        (entity ? extrasPassed : extraBlocks).increment();
    }

    /** Counts one extra arrow whose removal after it landed on a block was scheduled. */
    public void extraRemoved() {
        extrasRemoved.increment();
    }

    /** The lines of the diagnostics section on projectiles. */
    public List<DiagnosticReport.Line> lines() {
        long asked = extrasAsked.sum();
        long cancelled = extrasCancelled.sum();
        DiagnosticReport.Line extras = new DiagnosticReport.Line("Extra arrows", (asked - cancelled) + " of " + asked
            + " launched, " + cancelled + " cancelled by a plugin, " + extrasOnTridents.sum()
            + " refused on a trident, " + extrasPassed.sum() + " passed through an entity, " + extraBlocks.sum()
            + " block hits cancelled, " + extrasRemoved.sum() + " removed after landing");
        DiagnosticReport.Line area = new DiagnosticReport.Line("Area damage", areaRuns.sum() + " runs, "
            + areaDamaged.sum() + " of " + areaFound.sum() + " entities damaged, " + areaSpared.sum() + " spared, "
            + areaKept.sum() + " kept, " + areaBehind.sum() + " behind blocks, " + areaRefused.sum()
            + " refused by protection, " + areaNothing.sum() + " dealt nothing");
        return List.of(extras, area);
    }
}
