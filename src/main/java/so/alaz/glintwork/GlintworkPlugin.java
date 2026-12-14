package so.alaz.glintwork;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Level;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import so.alaz.glintwork.api.Glintwork;
import so.alaz.glintwork.definition.DefinitionLoader;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.DefinitionStore;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.platform.ErrorReports;
import so.alaz.taffy.platform.Scheduler;
import so.alaz.taffy.platform.Shutdown;

/** The plugin's main class. */
public final class GlintworkPlugin extends JavaPlugin {

    private final ErrorReports errors = new ErrorReports();
    private Scheduler scheduler;
    private DefinitionStore definitions;

    @Override
    public void onEnable() {
        errors.install((source, error) -> getLogger().log(Level.WARNING, "Handled error in " + source, error));
        scheduler = new Scheduler(this, errors);

        EngineTypes types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());
        Vocabulary vocabulary = Vocabulary.defaults();
        Path folder = getDataFolder().toPath().resolve("enchantments");
        try {
            Files.createDirectories(folder);
            definitions = DefinitionStore.load(
                new DefinitionLoader(folder, new DefinitionParser(types, () -> vocabulary), getLogger()), getLogger());
        } catch (IOException | ConfigLoadException failure) {
            getLogger().log(Level.SEVERE, "Could not read the enchantments folder, so the plugin is disabled: "
                + failure.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }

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
