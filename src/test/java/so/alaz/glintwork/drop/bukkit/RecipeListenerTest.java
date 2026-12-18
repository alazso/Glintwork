package so.alaz.glintwork.drop.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.papermc.paper.event.server.ServerResourcesReloadedEvent;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.inventory.Recipe;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;

class RecipeListenerTest {

    private final List<Runnable> scheduled = new ArrayList<>();
    private final int[] rebuilds = {0};
    private final Plugin plugin = mock(Plugin.class);
    private final Plugin other = mock(Plugin.class);
    private boolean accepting = true;
    private final RecipeListener listener = new RecipeListener(new FurnaceRecipes(() -> {
        rebuilds[0]++;
        return Collections.<Recipe>emptyIterator();
    }, (source, error) -> { }), task -> accepting && scheduled.add(task), plugin);

    RecipeListenerTest() {
        when(plugin.isEnabled()).thenReturn(true);
    }

    private static PluginEnableEvent enabled(Plugin plugin) {
        PluginEnableEvent event = mock(PluginEnableEvent.class);
        when(event.getPlugin()).thenReturn(plugin);
        return event;
    }

    private static PluginDisableEvent disabled(Plugin plugin) {
        PluginDisableEvent event = mock(PluginDisableEvent.class);
        when(event.getPlugin()).thenReturn(plugin);
        return event;
    }

    private void runScheduled() {
        List<Runnable> tasks = List.copyOf(scheduled);
        scheduled.clear();
        tasks.forEach(Runnable::run);
    }

    @Test
    void manyRequestsBeforeTheRebuildRunsScheduleOneRebuild() {
        for (int plugins = 0; plugins < 5; plugins++) {
            listener.onEnable(enabled(other));
        }
        assertThat(scheduled).hasSize(1);
        runScheduled();
        assertThat(rebuilds[0]).isEqualTo(1);

        listener.onEnable(enabled(other));
        assertThat(scheduled).hasSize(1);
    }

    @Test
    void aDisabledPluginTheServerLoadAndAResourceReloadAskForARebuild() {
        listener.onDisable(disabled(other));
        runScheduled();
        listener.onLoad(mock(ServerLoadEvent.class));
        runScheduled();
        listener.onResources(mock(ServerResourcesReloadedEvent.class));
        runScheduled();

        assertThat(rebuilds[0]).isEqualTo(3);
    }

    @Test
    void glintworkItselfAndADisabledGlintworkAskForNothing() {
        listener.onEnable(enabled(plugin));
        listener.onDisable(disabled(plugin));
        assertThat(scheduled).isEmpty();

        when(plugin.isEnabled()).thenReturn(false);
        listener.request();
        assertThat(scheduled).isEmpty();
    }

    @Test
    void aTaskTheSchedulerRefusedLeavesTheNextRequestFree() {
        accepting = false;
        listener.request();
        assertThat(scheduled).isEmpty();

        accepting = true;
        listener.request();
        assertThat(scheduled).hasSize(1);
    }
}
