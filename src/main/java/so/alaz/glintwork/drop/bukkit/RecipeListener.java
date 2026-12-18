package so.alaz.glintwork.drop.bukkit;

import io.papermc.paper.event.server.ServerResourcesReloadedEvent;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.plugin.Plugin;

/**
 * Asks for a rebuild of the furnace recipes when another plugin is enabled or disabled, when the server has loaded
 * and when its resources were reloaded. Requests that arrive before the rebuild runs are served by that one rebuild.
 */
public final class RecipeListener implements Listener {

    private final FurnaceRecipes recipes;
    private final Predicate<Runnable> global;
    private final Plugin plugin;
    private final AtomicBoolean pending = new AtomicBoolean();

    /**
     * @param recipes the recipes to rebuild
     * @param global runs a task on the global thread and answers whether it was scheduled
     * @param plugin the plugin that owns the listener
     */
    public RecipeListener(FurnaceRecipes recipes, Predicate<Runnable> global, Plugin plugin) {
        this.recipes = Objects.requireNonNull(recipes, "recipes");
        this.global = Objects.requireNonNull(global, "global");
        this.plugin = Objects.requireNonNull(plugin, "plugin");
    }

    /** Schedules a rebuild unless one is already waiting or the plugin is not enabled. Callable from any thread. */
    public void request() {
        if (!plugin.isEnabled() || !pending.compareAndSet(false, true)) {
            return;
        }
        if (!global.test(() -> {
            pending.set(false);
            recipes.rebuild();
        })) {
            pending.set(false);
        }
    }

    /** Asks for a rebuild when another plugin is enabled. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onEnable(PluginEnableEvent event) {
        if (event.getPlugin() != plugin) {
            request();
        }
    }

    /** Asks for a rebuild when another plugin is disabled. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onDisable(PluginDisableEvent event) {
        if (event.getPlugin() != plugin) {
            request();
        }
    }

    /** Asks for a rebuild once every plugin is enabled, at startup and after a reload of the plugins. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onLoad(ServerLoadEvent event) {
        request();
    }

    /** Asks for a rebuild after the datapacks were reloaded, as {@code /minecraft:reload} does. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onResources(ServerResourcesReloadedEvent event) {
        request();
    }
}
