package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.DiagnosticReport;

class FarmStatsTest {

    private static String line(String label, String value) {
        return new DiagnosticReport.Line(label, value).toString();
    }

    private static Plan harvest(Map<Skip, Integer> skipped, int unloaded, int unowned) {
        return new Plan(List.of(), skipped, unloaded, unowned, false, false, false, new Pos(0, 64, 0), false, true);
    }

    private static Field field(Map<Skip, Integer> skipped, int unloaded, int unowned) {
        return new Field(List.of(), skipped, unloaded, unowned);
    }

    @Test
    void aFreshCountShowsEveryLineAtZero() {
        assertThat(new FarmStats().lines()).extracting(Object::toString).containsExactly(
            line("Harvested", "0 runs, 0 of 0 crops broken, 0 not grown left"),
            line("Tilled", "0 runs, 0 of 0 blocks tilled"),
            line("Planted", "0 runs, 0 of 0 blocks planted"),
            line("Seeds taken", "0: 0 from the off hand, 0 from the hotbar; 0 blocks in creative mode, 0 planted with"
                + " no seed taken"),
            line("Grown", "0 runs, 0 stages on 0 crops, 0 already grown"),
            line("Refused", "0 by protection, 0 cancelled by a plugin"),
            line("Changed before their turn", "0"),
            line("Left", "0"),
            line("Chunks passed over", "0"),
            line("Stops", "budget 0, player limit 0, tool 0, cancelled 0, out of seeds 0, seeds changed 0"));
    }

    @Test
    void theHarvestsAddUpInTheirLineAndInTheSharedLines() {
        FarmStats stats = new FarmStats();
        BlockStats harvests = stats.harvests();

        harvests.record(harvest(Map.of(Skip.NOT_GROWN, 3), 1, 0),
            new MultiBreak.Result(5, 3, 1, "WorldGuard denies building here", 0, 1, 0, MultiBreak.Stop.NONE));
        harvests.record(harvest(Map.of(Skip.NOT_GROWN, 1, Skip.UNBREAKABLE, 2), 0, 2),
            new MultiBreak.Result(4, 1, 0, "", 1, 0, 0, MultiBreak.Stop.CANCELLED));
        harvests.record(harvest(Map.of(), 0, 0), new MultiBreak.Result(8, 2, 0, "", 0, 0, 0, MultiBreak.Stop.BUDGET));
        harvests.record(harvest(Map.of(), 0, 0),
            new MultiBreak.Result(8, 4, 0, "", 0, 2, 0, MultiBreak.Stop.PLAYER_LIMIT));
        harvests.record(harvest(Map.of(), 0, 0),
            new MultiBreak.Result(2, 0, 0, "", 0, 0, 0, MultiBreak.Stop.TOOL_WORN));
        harvests.record(harvest(Map.of(), 0, 0),
            new MultiBreak.Result(2, 0, 0, "", 0, 0, 0, MultiBreak.Stop.TOOL_GONE));

        assertThat(stats.lines()).extracting(Object::toString).containsExactly(
            line("Harvested", "6 runs, 10 of 29 crops broken, 4 not grown left"),
            line("Tilled", "0 runs, 0 of 0 blocks tilled"),
            line("Planted", "0 runs, 0 of 0 blocks planted"),
            line("Seeds taken", "0: 0 from the off hand, 0 from the hotbar; 0 blocks in creative mode, 0 planted with"
                + " no seed taken"),
            line("Grown", "0 runs, 0 stages on 0 crops, 0 already grown"),
            line("Refused", "1 by protection, 1 cancelled by a plugin"),
            line("Changed before their turn", "3"),
            line("Left", "6"),
            line("Chunks passed over", "3"),
            line("Stops", "budget 1, player limit 1, tool 2, cancelled 1, out of seeds 0, seeds changed 0"));
    }

    @Test
    void tillsPlantingsAndGrowthsAddUpInTheirLinesAndInTheSharedLines() {
        FarmStats stats = new FarmStats();

        stats.tilled(field(Map.of(Skip.COVERED, 2, Skip.ATTACHED, 1), 1, 0),
            new MultiChange.Result(5, 3, 1, "WorldGuard denies building here", 0, 1, 0, MultiChange.Stop.NONE));
        stats.tilled(field(Map.of(), 0, 0),
            new MultiChange.Result(8, 2, 0, "", 1, 0, 0, MultiChange.Stop.CANCELLED));
        stats.planted(field(Map.of(Skip.COVERED, 1), 0, 2),
            new MultiChange.Result(9, 6, 0, "", 0, 0, 2, MultiChange.Stop.NO_SEED), new SeedPlant.Seeds(2, 3, 0, 1));
        stats.planted(field(Map.of(), 0, 0),
            new MultiChange.Result(9, 4, 1, "Spawn", 0, 2, 0, MultiChange.Stop.SEEDS_CHANGED),
            new SeedPlant.Seeds(0, 0, 4, 0));
        stats.planted(field(Map.of(), 0, 0),
            new MultiChange.Result(9, 1, 0, "", 0, 0, 0, MultiChange.Stop.PLAYER_LIMIT),
            new SeedPlant.Seeds(1, 0, 0, 0));
        stats.grew(new CropGrow.Growth(3, false, false, false, MultiChange.Stop.NONE));
        stats.grew(new CropGrow.Growth(0, true, false, false, MultiChange.Stop.NONE));
        stats.grew(new CropGrow.Growth(0, false, true, false, MultiChange.Stop.NONE));
        stats.grew(new CropGrow.Growth(0, false, false, true, MultiChange.Stop.CANCELLED));
        stats.grew(new CropGrow.Growth(0, false, false, false, MultiChange.Stop.TOOL_WORN));
        stats.grew(new CropGrow.Growth(0, false, false, false, MultiChange.Stop.BUDGET));
        stats.grew(new CropGrow.Growth(2, false, false, false, MultiChange.Stop.NONE));

        assertThat(stats.lines()).extracting(Object::toString).containsExactly(
            line("Harvested", "0 runs, 0 of 0 crops broken, 0 not grown left"),
            line("Tilled", "2 runs, 5 of 13 blocks tilled"),
            line("Planted", "3 runs, 11 of 27 blocks planted"),
            line("Seeds taken", "6: 3 from the off hand, 3 from the hotbar; 4 blocks in creative mode, 1 planted with"
                + " no seed taken"),
            line("Grown", "7 runs, 5 stages on 2 crops, 1 already grown"),
            line("Refused", "3 by protection, 2 cancelled by a plugin"),
            line("Changed before their turn", "3"),
            line("Left", "6"),
            line("Chunks passed over", "3"),
            line("Stops", "budget 1, player limit 1, tool 1, cancelled 2, out of seeds 1, seeds changed 1"));
    }
}
