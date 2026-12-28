package so.alaz.glintwork.service.bukkit;

import java.util.Objects;
import java.util.function.Consumer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.plugin.Plugin;
import so.alaz.glintwork.service.GlintworkService;

/**
 * Removes the relation sources of a plugin that disables: at its disable event, while it is still enabled, and once
 * more after its disable ended, which removes a source it registered from another thread in between.
 */
public final class ServiceListener implements Listener {

    private final GlintworkService service;
    private final Consumer<Runnable> later;

    /**
     * @param service the service that holds the relation sources
     * @param later runs a task on the global region thread at a later tick
     */
    public ServiceListener(GlintworkService service, Consumer<Runnable> later) {
        this.service = Objects.requireNonNull(service, "service");
        this.later = Objects.requireNonNull(later, "later");
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onPluginDisable(PluginDisableEvent event) {
        Plugin plugin = event.getPlugin();
        service.forget(plugin);
        later.accept(() -> service.forgetDisabled(plugin));
    }
}
