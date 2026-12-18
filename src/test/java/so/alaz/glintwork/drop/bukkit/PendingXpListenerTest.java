package so.alaz.glintwork.drop.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.drop.DropStats;
import so.alaz.glintwork.drop.PendingXp;
import so.alaz.taffy.platform.DiagnosticReport;

class PendingXpListenerTest {

    private final DropStats stats = new DropStats();
    private final PendingXp pending = new PendingXp(stats);
    private final PendingXpListener listener = new PendingXpListener(pending);

    private static BlockBreakEvent broken(boolean cancelled) {
        BlockBreakEvent event = mock(BlockBreakEvent.class);
        when(event.isCancelled()).thenReturn(cancelled);
        return event;
    }

    private String experience() {
        return stats.lines(() -> 0).stream().filter(line -> line.label().equals("Experience"))
            .map(DiagnosticReport.Line::value).findFirst().orElseThrow();
    }

    @Test
    void theHandlerRunsAtMonitorAndAlsoForCancelledBreaks() throws Exception {
        EventHandler handler = PendingXpListener.class.getMethod("onBreak", BlockBreakEvent.class)
            .getAnnotation(EventHandler.class);

        assertThat(handler.priority()).isEqualTo(EventPriority.MONITOR);
        assertThat(handler.ignoreCancelled()).isFalse();
    }

    @Test
    void aCancelledBreakDropsItsXpAndOneThatStandsCountsIt() {
        BlockBreakEvent cancelled = broken(true);
        BlockBreakEvent stands = broken(false);
        pending.hold(cancelled, 3);
        pending.hold(stands, 5);

        listener.onBreak(cancelled);
        listener.onBreak(stands);
        listener.onBreak(broken(false));

        assertThat(experience()).isEqualTo("5 points on 1 blocks");
        assertThat(pending.size()).isZero();
    }
}
