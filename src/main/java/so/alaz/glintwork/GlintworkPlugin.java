package so.alaz.glintwork;

import java.util.logging.Level;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import so.alaz.glintwork.api.Glintwork;
import so.alaz.taffy.platform.ErrorReports;
import so.alaz.taffy.platform.Scheduler;
import so.alaz.taffy.platform.Shutdown;

/** The plugin's main class. */
public final class GlintworkPlugin extends JavaPlugin {

    private final ErrorReports errors = new ErrorReports();
    private Scheduler scheduler;

    @Override
    public void onEnable() {
        errors.install((source, error) -> getLogger().log(Level.WARNING, "Handled error in " + source, error));
        scheduler = new Scheduler(this, errors);

        String version = getPluginMeta().getVersion();
        getServer().getServicesManager().register(Glintwork.class, () -> version, this, ServicePriority.Normal);
    }

    @Override
    public void onDisable() {
        getServer().getServicesManager().unregisterAll(this);
        if (scheduler != null) {
            Shutdown.closeQuietly("stop the scheduled tasks", scheduler::close, getLogger(), errors);
        }
    }
}
