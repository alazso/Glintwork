package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import org.bukkit.entity.Wolf;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.DiagnosticReport;

class AllyLinesTest {

    private static final Allies.ChunkKey HOME = new Allies.ChunkKey(new UUID(0, 1), 0, 0);

    private final AllyStats stats = new AllyStats();
    private final Allies allies = new Allies(() -> 0L, stats);

    @Test
    void theLabelsAreTheAlliesAliveThenTheStatsInOrder() {
        assertThat(AllyLines.of(allies, stats)).extracting(DiagnosticReport.Line::label).containsExactly(
            "Allies alive", "Allies summoned", "Allies not summoned", "Allies removed", "Ally targets refused",
            "Ally hits stopped", "Hits on allies stopped", "Stray allies removed");
    }

    @Test
    void alliesAliveCountsTheAlliesAndThePlayersTheyFollow() {
        UUID steve = new UUID(1, 1);
        UUID alex = new UUID(1, 2);
        allies.reserve(steve, HOME, 2, 16, 24);
        allies.reserve(alex, HOME, 1, 16, 24);
        allies.enlist(new UUID(2, 1), steve, HOME, "tamer", AllyProfile.WOLF, mock(Wolf.class));
        allies.enlist(new UUID(2, 2), steve, HOME, "tamer", AllyProfile.WOLF, mock(Wolf.class));
        allies.enlist(new UUID(2, 3), alex, HOME, "tamer", AllyProfile.WOLF, mock(Wolf.class));
        stats.stray();

        Map<String, String> values = AllyLines.of(allies, stats).stream()
            .collect(Collectors.toMap(DiagnosticReport.Line::label, DiagnosticReport.Line::value));

        assertThat(values).containsEntry("Allies alive", "3 for 2 players").containsEntry("Stray allies removed", "1");
    }
}
