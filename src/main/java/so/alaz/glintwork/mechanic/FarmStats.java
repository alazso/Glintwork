package so.alaz.glintwork.mechanic;

import java.util.List;
import java.util.concurrent.atomic.LongAdder;
import so.alaz.taffy.platform.DiagnosticReport;

/**
 * Counts what the farming effects planned, changed and left, by effect type: a run of {@code crop_break} counts as a
 * harvest, of {@code soil_till} as a till, of {@code seed_plant} as a planting and of {@code crop_grow} as a growth,
 * whatever enchantment carries it. The refusals, the blocks left and the stops of every farming effect add up in
 * shared lines. Safe to use from any thread.
 */
public final class FarmStats {

    private final LongAdder harvests = new LongAdder();
    private final LongAdder harvestPlanned = new LongAdder();
    private final LongAdder broken = new LongAdder();
    private final LongAdder notGrown = new LongAdder();
    private final LongAdder tills = new LongAdder();
    private final LongAdder tillPlanned = new LongAdder();
    private final LongAdder tilled = new LongAdder();
    private final LongAdder plantings = new LongAdder();
    private final LongAdder plantPlanned = new LongAdder();
    private final LongAdder planted = new LongAdder();
    private final LongAdder offHand = new LongAdder();
    private final LongAdder hotbar = new LongAdder();
    private final LongAdder creative = new LongAdder();
    private final LongAdder untaken = new LongAdder();
    private final LongAdder growths = new LongAdder();
    private final LongAdder stages = new LongAdder();
    private final LongAdder grownCrops = new LongAdder();
    private final LongAdder ripe = new LongAdder();
    private final LongAdder refused = new LongAdder();
    private final LongAdder cancelled = new LongAdder();
    private final LongAdder changed = new LongAdder();
    private final LongAdder left = new LongAdder();
    private final LongAdder chunks = new LongAdder();
    private final LongAdder budgetStops = new LongAdder();
    private final LongAdder limitStops = new LongAdder();
    private final LongAdder toolStops = new LongAdder();
    private final LongAdder cancelStops = new LongAdder();
    private final LongAdder seedStops = new LongAdder();
    private final LongAdder changedStops = new LongAdder();

    /** Where {@code crop_break} counts its runs. */
    public BlockStats harvests() {
        return this::harvest;
    }

    private void harvest(Plan plan, MultiBreak.Result result) {
        harvests.increment();
        harvestPlanned.add(result.planned());
        broken.add(result.broken());
        notGrown.add(plan.skipped(Skip.NOT_GROWN));
        refused.add(result.denied());
        cancelled.add(result.cancelled());
        changed.add(result.changed());
        left.add(plan.skipped().values().stream().mapToInt(Integer::intValue).sum());
        chunks.add(plan.unloadedChunks() + plan.unownedChunks());
        switch (result.stop()) {
            case BUDGET -> budgetStops.increment();
            case PLAYER_LIMIT -> limitStops.increment();
            case TOOL_WORN, TOOL_GONE -> toolStops.increment();
            case CANCELLED -> cancelStops.increment();
            case NONE -> {
            }
        }
    }

    /** Counts one run of {@code soil_till} over {@code field} that ended as {@code result}. */
    public void tilled(Field field, MultiChange.Result result) {
        tills.increment();
        tillPlanned.add(result.planned());
        tilled.add(result.done());
        changes(field, result);
    }

    /** Counts one run of {@code seed_plant} over {@code field} that ended as {@code result} and took {@code seeds}. */
    public void planted(Field field, MultiChange.Result result, SeedPlant.Seeds seeds) {
        plantings.increment();
        plantPlanned.add(result.planned());
        planted.add(result.done());
        offHand.add(seeds.offHand());
        hotbar.add(seeds.hotbar());
        creative.add(seeds.creative());
        untaken.add(seeds.untaken());
        changes(field, result);
    }

    /**
     * Counts one use of {@code crop_grow} on a crop of its block group. A use on a crop that could not be read passes
     * over one chunk.
     */
    public void grew(CropGrow.Growth growth) {
        growths.increment();
        stages.add(growth.stages());
        if (growth.unread()) {
            chunks.increment();
        }
        if (growth.stages() > 0) {
            grownCrops.increment();
        }
        if (growth.ripe()) {
            ripe.increment();
        }
        if (growth.denied()) {
            refused.increment();
        }
        if (growth.cancelled()) {
            cancelled.increment();
        }
        stop(growth.stop());
    }

    private void changes(Field field, MultiChange.Result result) {
        refused.add(result.denied());
        cancelled.add(result.cancelled());
        changed.add(result.changed());
        left.add(field.skipped().values().stream().mapToInt(Integer::intValue).sum() + result.passed());
        chunks.add(field.unloadedChunks() + field.unownedChunks());
        stop(result.stop());
    }

    private void stop(MultiChange.Stop stop) {
        switch (stop) {
            case BUDGET -> budgetStops.increment();
            case PLAYER_LIMIT -> limitStops.increment();
            case TOOL_WORN, TOOL_GONE -> toolStops.increment();
            case CANCELLED -> cancelStops.increment();
            case NO_SEED -> seedStops.increment();
            case SEEDS_CHANGED -> changedStops.increment();
            case NONE -> {
            }
        }
    }

    /** The lines of the diagnostics section on farming. */
    public List<DiagnosticReport.Line> lines() {
        return List.of(
            new DiagnosticReport.Line("Harvested", harvests.sum() + " runs, " + broken.sum() + " of "
                + harvestPlanned.sum() + " crops broken, " + notGrown.sum() + " not grown left"),
            new DiagnosticReport.Line("Tilled", tills.sum() + " runs, " + tilled.sum() + " of " + tillPlanned.sum()
                + " blocks tilled"),
            new DiagnosticReport.Line("Planted", plantings.sum() + " runs, " + planted.sum() + " of "
                + plantPlanned.sum() + " blocks planted"),
            new DiagnosticReport.Line("Seeds taken", (offHand.sum() + hotbar.sum()) + ": " + offHand.sum()
                + " from the off hand, " + hotbar.sum() + " from the hotbar; " + creative.sum()
                + " blocks in creative mode, " + untaken.sum() + " planted with no seed taken"),
            new DiagnosticReport.Line("Grown", growths.sum() + " runs, " + stages.sum() + " stages on "
                + grownCrops.sum() + " crops, " + ripe.sum() + " already grown"),
            new DiagnosticReport.Line("Refused", refused.sum() + " by protection, " + cancelled.sum()
                + " cancelled by a plugin"),
            new DiagnosticReport.Line("Changed before their turn", Long.toString(changed.sum())),
            new DiagnosticReport.Line("Left", Long.toString(left.sum())),
            new DiagnosticReport.Line("Chunks passed over", Long.toString(chunks.sum())),
            new DiagnosticReport.Line("Stops", "budget " + budgetStops.sum() + ", player limit " + limitStops.sum()
                + ", tool " + toolStops.sum() + ", cancelled " + cancelStops.sum() + ", out of seeds "
                + seedStops.sum() + ", seeds changed " + changedStops.sum()));
    }
}
