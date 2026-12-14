package so.alaz.glintwork;

import java.util.List;
import java.util.logging.Level;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import so.alaz.glintwork.api.Glintwork;
import so.alaz.glintwork.ce.CeItemFormat;
import so.alaz.glintwork.config.Settings;
import so.alaz.glintwork.definition.Catalog;
import so.alaz.glintwork.definition.ServerMaterials;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.item.ItemAccess;
import so.alaz.glintwork.item.ItemData;
import so.alaz.glintwork.item.ItemPresenter;
import so.alaz.glintwork.item.LoreLines;
import so.alaz.taffy.config.ConfigHolder;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigLoader;
import so.alaz.taffy.platform.ErrorReports;
import so.alaz.taffy.platform.Messages;
import so.alaz.taffy.platform.Scheduler;
import so.alaz.taffy.platform.Shutdown;

/** The plugin's main class. */
public final class GlintworkPlugin extends JavaPlugin {

    private final ErrorReports errors = new ErrorReports();
    private Scheduler scheduler;
    private Catalog catalog;
    private ConfigHolder<Settings> settings;
    private Messages messages;
    private ItemAccess items;

    /** The item groups, categories and enchantments in effect. Set once the plugin is enabled. */
    public Catalog catalog() {
        return catalog;
    }

    /** The reader and writer of item state. Set once the plugin is enabled. */
    public ItemAccess items() {
        return items;
    }

    @Override
    public void onEnable() {
        errors.install((source, error) -> getLogger().log(Level.WARNING, "Handled error in " + source, error));
        scheduler = new Scheduler(this, errors);

        EngineTypes types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());
        try {
            catalog = Catalog.load(getDataFolder().toPath(), this::getResource, types, new ServerMaterials(),
                getLogger());
            ConfigLoader config = new ConfigLoader(getDataFolder().toPath(), () -> getResource("config.yml"),
                getLogger());
            settings = ConfigHolder.load(() -> Settings.read(config.load(), ConfigLoader.FILE_NAME),
                getLogger()::warning);
        } catch (ConfigLoadException failure) {
            getLogger().severe("The settings could not be read, so the plugin is disabled: " + failure.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        messages = Messages.load(getDataFolder().toPath(), () -> getResource("lang/en.yml"), getLogger());
        LoreLines lines = new LoreLines(catalog::enchantments, catalog::categories, messages,
            () -> settings.get().lore());
        items = new ItemAccess(new ItemData(List.of(new CeItemFormat())),
            new ItemPresenter(lines, () -> settings.get().lore()));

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
