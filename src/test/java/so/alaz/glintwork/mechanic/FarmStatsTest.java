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

    @Test
    void aFreshCountShowsEveryLineAtZero() {
        assertThat(new FarmStats().lines()).extracting(Object::toString).containsExactly(
            line("Harvested", "0 runs, 0 of 0 crops broken, 0 not grown left"),
            line("Refused", "0 by protection, 0 cancelled by a plugin"),
            line("Changed before their turn", "0"),
            line("Left", "0"),
            line("Chunks passed over", "0"),
            line("Stops", "budget 0, player limit 0, tool 0, cancelled 0"));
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
            line("Refused", "1 by protection, 1 cancelled by a plugin"),
            line("Changed before their turn", "3"),
            line("Left", "6"),
            line("Chunks passed over", "3"),
            line("Stops", "budget 1, player limit 1, tool 2, cancelled 1"));
    }
}
