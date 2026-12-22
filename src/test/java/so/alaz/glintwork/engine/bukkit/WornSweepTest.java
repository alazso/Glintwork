package so.alaz.glintwork.engine.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;
import java.util.UUID;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import so.alaz.taffy.platform.Scheduler;

class WornSweepTest {

    private final WornState worn = mock(WornState.class);
    private final Scheduler scheduler = mock(Scheduler.class);
    private final Server server = mock(Server.class);
    private final Player first = mock(Player.class);
    private final Player second = mock(Player.class);
    private final WornSweep sweep = new WornSweep(worn, scheduler, server);

    WornSweepTest() {
        UUID firstId = new UUID(0, 1);
        UUID secondId = new UUID(0, 2);
        when(first.getUniqueId()).thenReturn(firstId);
        when(second.getUniqueId()).thenReturn(secondId);
        when(worn.watches(firstId)).thenReturn(true);
        doReturn(List.of(first, second)).when(server).getOnlinePlayers();
    }

    @Test
    void recheckSchedulesOnlyWatchedPlayers() {
        sweep.recheck();

        verify(scheduler).entity(eq(first), any(Runnable.class));
        verify(scheduler, never()).entity(eq(second), any(Runnable.class));
        verify(worn, never()).recheck(any());
    }

    @Test
    void theScheduledTaskRechecksThatPlayer() {
        sweep.recheck();
        ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler).entity(eq(first), task.capture());

        task.getValue().run();

        verify(worn).recheck(first);
        verify(worn, never()).recheck(second);
    }

    @Test
    void anEnableRefreshesEachOnlinePlayerOnItsOwnThread() {
        sweep.atEnable();
        ArgumentCaptor<Runnable> task = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler).entity(eq(first), task.capture());
        verify(scheduler).entity(eq(second), task.capture());
        verify(scheduler, never()).global(any(Runnable.class));
        verify(worn, never()).refresh(any());

        task.getAllValues().forEach(Runnable::run);

        verify(worn).refresh(first);
        verify(worn).refresh(second);
        assertThat(sweep.rechecks()).isZero();
    }

    @Test
    void anEnableWithNoPlayerOnlineSchedulesNothing() {
        doReturn(List.of()).when(server).getOnlinePlayers();

        sweep.atEnable();

        verify(scheduler, never()).entity(any(), any(Runnable.class));
        verify(scheduler, never()).global(any(Runnable.class));
    }

    @Test
    void eachSweepIsCounted() {
        assertThat(sweep.rechecks()).isZero();

        sweep.recheck();
        doReturn(List.of()).when(server).getOnlinePlayers();
        sweep.recheck();

        assertThat(sweep.rechecks()).isEqualTo(2);
    }

    @Test
    void theRecheckRunsEveryTwoSeconds() {
        assertThat(WornSweep.RECHECK).hasSeconds(2);
    }
}
