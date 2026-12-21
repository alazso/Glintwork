package so.alaz.glintwork.drop;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

import java.util.Set;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.DeathBox;
import so.alaz.taffy.platform.DiagnosticReport;

class DeathStatsTest {

    private final DeathStats stats = new DeathStats();

    private static DeathBox zombie(int xp) {
        return new DeathBox("zombie", null, xp, Set.of(), Set.of());
    }

    @Test
    void aFreshCountShowsTheSixLinesInTheirOrderAtZero() {
        assertThat(stats.lines()).extracting(DiagnosticReport.Line::label, DiagnosticReport.Line::value)
            .containsExactly(tuple("Heads added", "0"), tuple("Deaths given extra XP", "0"),
                tuple("Extra XP points", "0"), tuple("Kills handled after the death", "0"),
                tuple("Far kills lost", "0"), tuple("Deaths revived after a change", "0"));
    }

    @Test
    void theCountsAreReadOnlyThroughTheLines() {
        DeathBox head = zombie(5);
        head.head("zombie_head");
        DeathBox xp = zombie(10);
        xp.xp(3, 1000);
        DeathBox both = zombie(4);
        both.head("zombie_head");
        both.xp(2, 1000);
        DeathBox none = zombie(4);

        stats.stood(head);
        stats.stood(xp);
        stats.stood(both);
        stats.stood(none);
        stats.far();
        stats.far();
        stats.lost();
        stats.revived();

        assertThat(stats.lines()).extracting(DiagnosticReport.Line::value)
            .containsExactly("2", "2", "24", "2", "1", "1");
    }
}
