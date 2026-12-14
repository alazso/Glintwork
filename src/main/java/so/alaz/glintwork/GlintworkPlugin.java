package so.alaz.glintwork;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.random.RandomGenerator;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.plugin.java.JavaPlugin;
import so.alaz.glintwork.api.Glintwork;
import so.alaz.glintwork.ce.CeItemFormat;
import so.alaz.glintwork.config.Settings;
import so.alaz.glintwork.definition.Catalog;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.ServerMaterials;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInConditions;
import so.alaz.glintwork.engine.BuiltInEffects;
import so.alaz.glintwork.engine.BuiltInPassives;
import so.alaz.glintwork.engine.BuiltInState;
import so.alaz.glintwork.engine.BuiltInTargets;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Marks;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Pipeline;
import so.alaz.glintwork.engine.bukkit.BukkitHost;
import so.alaz.glintwork.engine.bukkit.EquipmentReader;
import so.alaz.glintwork.engine.bukkit.ServerNames;
import so.alaz.glintwork.engine.bukkit.TriggerListener;
import so.alaz.glintwork.engine.bukkit.WornListener;
import so.alaz.glintwork.engine.bukkit.WornState;
import so.alaz.glintwork.command.GlintworkCommand;
import so.alaz.glintwork.item.BookItems;
import so.alaz.glintwork.item.BookListener;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.glintwork.item.ItemAccess;
import so.alaz.glintwork.item.ItemData;
import so.alaz.glintwork.item.ItemEnchanter;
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
    private EngineTypes types;
    private Pipeline pipeline;
    private volatile Supplier<ItemGroups> groups = () -> ItemGroups.EMPTY;
    private WornState worn;
    private Eligibility eligibility;
    private ItemEnchanter enchanter;
    private BookItems books;
    private ConfigLoader configFile;
    private GlintworkCommand command;

    /** The {@code /glintwork} command. Set once the plugin is enabled. */
    public GlintworkCommand command() {
        return command;
    }

    /** Makes and applies enchantment books. Set once the plugin is enabled. */
    public BookItems books() {
        return books;
    }

    /** The policy for putting an enchantment on an item. Set once the plugin is enabled. */
    public Eligibility eligibility() {
        return eligibility;
    }

    /** The way every route puts an enchantment on an item. Set once the plugin is enabled. */
    public ItemEnchanter enchanter() {
        return enchanter;
    }

    /** What worn enchantments give entities. Set once the plugin is enabled. */
    public WornState worn() {
        return worn;
    }

    /** The registries of triggers, conditions, effects, targets and mechanics. Set once the plugin is enabled. */
    public EngineTypes types() {
        return types;
    }

    /** The engine that runs enchantments. Set once the plugin is enabled. */
    public Pipeline pipeline() {
        return pipeline;
    }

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

        types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());
        BuiltInPassives.register(types.passives(), ServerNames::potions, ServerNames::attributes);
        Host host = new BukkitHost(scheduler, () -> groups.get());
        Names names = new Names(ServerNames::potions, ServerNames::entityTypes, ServerNames::sounds,
            ServerNames::particles, ServerNames::causes, () -> groups.get().ids());
        BuiltInTargets.register(types.targets());
        BuiltInEffects.register(types, host, names);
        BuiltInConditions.register(types, host, names);
        Marks marks = new Marks();
        BuiltInState.register(types, marks);
        try {
            catalog = Catalog.load(getDataFolder().toPath(), this::getResource, types, new ServerMaterials(),
                getLogger(), loaded -> groups = loaded);
            ConfigLoader config = configFile = new ConfigLoader(getDataFolder().toPath(), () -> getResource("config.yml"),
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

        eligibility = new Eligibility(catalog::enchantments, catalog::groups, () -> settings.get().enchant(),
            getLogger()::info);
        enchanter = new ItemEnchanter(items, eligibility);

        RandomGenerator random = () -> ThreadLocalRandom.current().nextLong();
        books = new BookItems(items, eligibility, messages, () -> settings.get().books(),
            () -> ThreadLocalRandom.current().nextDouble(100));
        getServer().getPluginManager().registerEvents(new BookListener(books, messages), this);
        command = new GlintworkCommand(catalog, items, enchanter, books, messages, scheduler,
            () -> ThreadLocalRandom.current().nextLong(), () -> {
                List<String> problems = new ArrayList<>(catalog.validate());
                try {
                    Settings.read(configFile.load(), ConfigLoader.FILE_NAME);
                } catch (ConfigLoadException failure) {
                    problems.add(ConfigLoader.FILE_NAME + ": " + failure.getMessage());
                }
                return problems;
            }, () -> {
                boolean settingsLoaded = settings.reload();
                boolean catalogLoaded = catalog.reload();
                messages.reload();
                return settingsLoaded && catalogLoaded;
            });
        command.register(this);
        pipeline = new Pipeline(catalog::enchantments, types, random,
            (actor, id) -> actor instanceof Player player && player.isPermissionSet("glintwork.deny." + id)
                && player.hasPermission("glintwork.deny." + id),
            () -> new Budget(settings.get().engine().targets(), settings.get().engine().blocks()), errors::report);
        pipeline.onForget(marks::forget);
        EquipmentReader equipment = new EquipmentReader(items, catalog::enchantments,
            () -> settings.get().engine().mobs());
        getServer().getPluginManager().registerEvents(
            new TriggerListener(pipeline, equipment, catalog::enchantments), this);
        worn = new WornState(equipment, types.passives());
        getServer().getPluginManager().registerEvents(new WornListener(worn, pipeline, equipment, scheduler,
            () -> settings.get().engine().mobs()), this);

        String version = getPluginMeta().getVersion();
        getServer().getServicesManager().register(Glintwork.class, () -> version, this, ServicePriority.Normal);
    }

    @Override
    public void onDisable() {
        if (worn != null && scheduler != null && scheduler.mode() != Scheduler.Mode.FOLIA) {
            getServer().getOnlinePlayers().forEach(worn::clear);
        }
        getServer().getServicesManager().unregisterAll(this);
        if (scheduler != null) {
            Shutdown.closeQuietly("stop the scheduled tasks", scheduler::close, getLogger(), errors);
        }
    }
}
