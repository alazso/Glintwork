package so.alaz.glintwork;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.registry.RegistryAccess;
import io.papermc.paper.registry.RegistryKey;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.nio.file.Path;
import java.security.SecureRandom;
import java.time.InstantSource;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ThreadLocalRandom;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.logging.Level;
import java.util.random.RandomGenerator;
import java.util.stream.Collectors;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.OfflinePlayer;
import org.bukkit.Sound;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.plugin.ServicePriority;
import org.bukkit.inventory.ItemStack;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.plugin.java.JavaPlugin;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.api.Glintwork;
import so.alaz.glintwork.ce.CeAliasSwitch;
import so.alaz.glintwork.ce.CeAliases;
import so.alaz.glintwork.ce.CeNames;
import so.alaz.glintwork.ce.CePermissions;
import so.alaz.glintwork.ce.CeConfigImport;
import so.alaz.glintwork.ce.CeConversion;
import so.alaz.glintwork.ce.CeFilesImport;
import so.alaz.glintwork.ce.CeFinalize;
import so.alaz.glintwork.ce.CeFinalizeListener;
import so.alaz.glintwork.ce.CeSettingsDefaults;
import so.alaz.glintwork.ce.CeItemFormat;
import so.alaz.glintwork.ce.CeLore;
import so.alaz.glintwork.ce.CeDefaults;
import so.alaz.glintwork.ce.CeEnchantmentImport;
import so.alaz.glintwork.ce.CeGroupImport;
import so.alaz.glintwork.ce.CeImporter;
import so.alaz.glintwork.ce.CeItemSample;
import so.alaz.glintwork.ce.CeReportFiles;
import so.alaz.glintwork.ce.CeReportRun;
import so.alaz.glintwork.ce.CeMirror;
import so.alaz.glintwork.config.AcquisitionSettings;
import so.alaz.glintwork.config.EconomySettings;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.config.HeadsFile;
import so.alaz.glintwork.config.Settings;
import so.alaz.glintwork.config.TinkererFile;
import so.alaz.glintwork.definition.Catalog;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.Originals;
import so.alaz.glintwork.definition.ServerMaterials;
import so.alaz.glintwork.definition.ShippedYaml;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.drop.CatchEffects;
import so.alaz.glintwork.drop.DeathEffects;
import so.alaz.glintwork.drop.DeathStats;
import so.alaz.glintwork.drop.DropEffects;
import so.alaz.glintwork.drop.DropStats;
import so.alaz.glintwork.drop.DropTransforms;
import so.alaz.glintwork.drop.PendingXp;
import so.alaz.glintwork.drop.bukkit.BukkitBreakXp;
import so.alaz.glintwork.drop.bukkit.BukkitDrops;
import so.alaz.glintwork.drop.bukkit.FurnaceRecipes;
import so.alaz.glintwork.drop.bukkit.PendingXpListener;
import so.alaz.glintwork.drop.bukkit.RecipeListener;
import so.alaz.glintwork.editor.DefinitionEdits;
import so.alaz.glintwork.enchanter.AcquisitionDraw;
import so.alaz.glintwork.enchanter.AcquisitionStats;
import so.alaz.glintwork.enchanter.BlacksmithApproval;
import so.alaz.glintwork.enchanter.BlacksmithForge;
import so.alaz.glintwork.enchanter.BlacksmithNotice;
import so.alaz.glintwork.enchanter.DustApply;
import so.alaz.glintwork.enchanter.DustNotice;
import so.alaz.glintwork.enchanter.KitClaim;
import so.alaz.glintwork.enchanter.KitCommands;
import so.alaz.glintwork.enchanter.KitGate;
import so.alaz.glintwork.enchanter.KitLoader;
import so.alaz.glintwork.enchanter.KitParser;
import so.alaz.glintwork.enchanter.KitServer;
import so.alaz.glintwork.enchanter.KitStore;
import so.alaz.glintwork.enchanter.LostBookOpen;
import so.alaz.glintwork.enchanter.MysteryDustOpen;
import so.alaz.glintwork.enchanter.PoolLog;
import so.alaz.glintwork.enchanter.ProtectionCrystalApply;
import so.alaz.glintwork.enchanter.ProtectionCrystalNotice;
import so.alaz.glintwork.enchanter.PurchaseGuard;
import so.alaz.glintwork.enchanter.ScramblerApply;
import so.alaz.glintwork.enchanter.ScramblerNotice;
import so.alaz.glintwork.enchanter.ScrollApply;
import so.alaz.glintwork.enchanter.ScrollNotice;
import so.alaz.glintwork.enchanter.ShopItemPurchase;
import so.alaz.glintwork.enchanter.ShopOffer;
import so.alaz.glintwork.enchanter.ShopOffers;
import so.alaz.glintwork.enchanter.ShopPurchase;
import so.alaz.glintwork.enchanter.SlotCrystalApply;
import so.alaz.glintwork.enchanter.SlotCrystalNotice;
import so.alaz.glintwork.enchanter.SqlKitCooldowns;
import so.alaz.glintwork.enchanter.TinkererNotice;
import so.alaz.glintwork.enchanter.TinkererSale;
import so.alaz.glintwork.enchanter.XpBottleRedeem;
import so.alaz.glintwork.enchanter.bukkit.AcquisitionGifts;
import so.alaz.glintwork.enchanter.bukkit.FishingSource;
import so.alaz.glintwork.enchanter.bukkit.LootSource;
import so.alaz.glintwork.enchanter.bukkit.TableSource;
import so.alaz.glintwork.enchanter.bukkit.TradeSource;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInConditions;
import so.alaz.glintwork.engine.BuiltInEffects;
import so.alaz.glintwork.engine.BuiltInPassives;
import so.alaz.glintwork.engine.BuiltInState;
import so.alaz.glintwork.engine.BuiltInTargets;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.EngineStats;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.IntervalStats;
import so.alaz.glintwork.engine.Marks;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Pipeline;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.engine.WornDenials;
import so.alaz.glintwork.engine.bukkit.BukkitDeaths;
import so.alaz.glintwork.engine.bukkit.BukkitHost;
import so.alaz.glintwork.engine.bukkit.BukkitMotion;
import so.alaz.glintwork.engine.bukkit.EquipmentReader;
import so.alaz.glintwork.engine.bukkit.Extras;
import so.alaz.glintwork.engine.bukkit.FriendTrace;
import so.alaz.glintwork.engine.bukkit.IntervalTasks;
import so.alaz.glintwork.engine.bukkit.ServerNames;
import so.alaz.glintwork.engine.bukkit.TriggerListener;
import so.alaz.glintwork.engine.bukkit.WornListener;
import so.alaz.glintwork.engine.bukkit.WornState;
import so.alaz.glintwork.engine.bukkit.WornSweep;
import so.alaz.glintwork.command.CeCommands;
import so.alaz.glintwork.command.GlintworkCommand;
import so.alaz.glintwork.hook.LuckPermsGrants;
import so.alaz.glintwork.command.ImportOutcome;
import so.alaz.glintwork.command.KitDesk;
import so.alaz.glintwork.command.ImportRunner;
import so.alaz.glintwork.gui.BlacksmithKind;
import so.alaz.glintwork.gui.BlacksmithListener;
import so.alaz.glintwork.gui.BlacksmithMenu;
import so.alaz.glintwork.gui.DefinitionFileKind;
import so.alaz.glintwork.gui.DefinitionEditKind;
import so.alaz.glintwork.gui.DefinitionEditMenu;
import so.alaz.glintwork.gui.DefinitionFileMenu;
import so.alaz.glintwork.gui.DefinitionsKind;
import so.alaz.glintwork.gui.DefinitionsMenu;
import so.alaz.glintwork.gui.InfoFile;
import so.alaz.glintwork.gui.KitPreviewKind;
import so.alaz.glintwork.gui.KitPreviewMenu;
import so.alaz.glintwork.gui.KitsFile;
import so.alaz.glintwork.gui.KitsKind;
import so.alaz.glintwork.gui.KitsLayouts;
import so.alaz.glintwork.gui.KitsMenu;
import so.alaz.glintwork.gui.InfoKind;
import so.alaz.glintwork.gui.InfoLayouts;
import so.alaz.glintwork.gui.InfoMenu;
import so.alaz.glintwork.gui.ScramblerKind;
import so.alaz.glintwork.gui.ScramblerMenu;
import so.alaz.glintwork.gui.ScramblerShow;
import so.alaz.glintwork.gui.ShopFile;
import so.alaz.glintwork.gui.ShopItemsKind;
import so.alaz.glintwork.gui.ShopItemsMenu;
import so.alaz.glintwork.gui.ShopKind;
import so.alaz.glintwork.gui.ShopLayouts;
import so.alaz.glintwork.gui.ShopMenu;
import so.alaz.glintwork.gui.ShopMessenger;
import so.alaz.glintwork.gui.ShopOpener;
import so.alaz.glintwork.gui.ShopTableListener;
import so.alaz.glintwork.gui.TinkererKind;
import so.alaz.glintwork.gui.TinkererMenu;
import so.alaz.glintwork.gui.TinkererReader;
import so.alaz.glintwork.hook.BukkitSlots;
import so.alaz.glintwork.hook.Currencies;
import so.alaz.glintwork.hook.EconomyHook;
import so.alaz.glintwork.hook.ExchangeCoordinator;
import so.alaz.glintwork.hook.OwnedThreads;
import so.alaz.glintwork.hook.ProbeCache;
import so.alaz.glintwork.hook.ProtectionCheck;
import so.alaz.glintwork.hook.RelationProvider;
import so.alaz.glintwork.hook.TeamRelations;
import so.alaz.glintwork.hook.ReviewList;
import so.alaz.glintwork.hook.ServerXpBars;
import so.alaz.glintwork.hook.Slots;
import so.alaz.glintwork.hook.StackText;
import so.alaz.glintwork.hook.TaffyRegions;
import so.alaz.glintwork.hook.TransactionLog;
import so.alaz.glintwork.hook.bukkit.BukkitKitServer;
import so.alaz.glintwork.hook.bukkit.BukkitProtectionServer;
import so.alaz.glintwork.hook.bukkit.BukkitTeams;
import so.alaz.glintwork.hook.bukkit.DamageWatch;
import so.alaz.glintwork.item.BlacksmithItems;
import so.alaz.glintwork.info.Cooldown;
import so.alaz.glintwork.info.HeldText;
import so.alaz.glintwork.info.InfoText;
import so.alaz.glintwork.item.BookInfoListener;
import so.alaz.glintwork.item.BookData;
import so.alaz.glintwork.item.BookItems;
import so.alaz.glintwork.ce.CeStandby;
import so.alaz.glintwork.ce.CeSweepStats;
import so.alaz.glintwork.ce.CeSweeps;
import so.alaz.glintwork.ce.CeTextImport;
import so.alaz.glintwork.ce.FinalizeConfirm;
import so.alaz.glintwork.item.BookListener;
import so.alaz.glintwork.item.BookLoreListener;
import so.alaz.glintwork.item.LostBookData;
import so.alaz.glintwork.item.LostBookEffects;
import so.alaz.glintwork.item.LostBookItems;
import so.alaz.glintwork.item.HandOpenListener;
import so.alaz.glintwork.item.Dust;
import so.alaz.glintwork.item.DustData;
import so.alaz.glintwork.item.DustItems;
import so.alaz.glintwork.item.DustListener;
import so.alaz.glintwork.item.OwnTokens;
import so.alaz.glintwork.item.ProtectionCrystalData;
import so.alaz.glintwork.item.ProtectionCrystalDeathListener;
import so.alaz.glintwork.item.ProtectionCrystalItems;
import so.alaz.glintwork.item.ProtectionCrystalListener;
import so.alaz.glintwork.item.ScramblerData;
import so.alaz.glintwork.item.ScramblerItems;
import so.alaz.glintwork.item.ScramblerListener;
import so.alaz.glintwork.item.Scroll;
import so.alaz.glintwork.item.ScrollData;
import so.alaz.glintwork.item.ScrollItems;
import so.alaz.glintwork.item.ScrollListener;
import so.alaz.glintwork.item.SlotCrystalData;
import so.alaz.glintwork.item.SlotCrystalItems;
import so.alaz.glintwork.item.SlotCrystalListener;
import so.alaz.glintwork.item.StationListener;
import so.alaz.glintwork.item.TokenFeedListener;
import so.alaz.glintwork.item.TokenUseListener;
import so.alaz.glintwork.item.Tokens;
import so.alaz.glintwork.item.XpBottleData;
import so.alaz.glintwork.item.XpBottleItems;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.glintwork.item.ItemAccess;
import so.alaz.glintwork.item.ItemData;
import so.alaz.glintwork.item.ItemEnchanter;
import so.alaz.glintwork.item.ItemPresenter;
import so.alaz.glintwork.item.KitItems;
import so.alaz.glintwork.item.LoreLines;
import so.alaz.glintwork.mechanic.Allies;
import so.alaz.glintwork.mechanic.AllyGuard;
import so.alaz.glintwork.mechanic.AllyLines;
import so.alaz.glintwork.mechanic.AllyRelations;
import so.alaz.glintwork.mechanic.AllyStats;
import so.alaz.glintwork.mechanic.AuraEffects;
import so.alaz.glintwork.mechanic.AuraStats;
import so.alaz.glintwork.mechanic.BlockEffect;
import so.alaz.glintwork.mechanic.CombatLines;
import so.alaz.glintwork.mechanic.FarmEffect;
import so.alaz.glintwork.mechanic.FarmEffects;
import so.alaz.glintwork.mechanic.FarmStats;
import so.alaz.glintwork.mechanic.Flight;
import so.alaz.glintwork.mechanic.FlightEffects;
import so.alaz.glintwork.mechanic.FlightKeeper;
import so.alaz.glintwork.mechanic.FlightStats;
import so.alaz.glintwork.mechanic.MinedFaces;
import so.alaz.glintwork.mechanic.MiningEffects;
import so.alaz.glintwork.mechanic.MiningLimit;
import so.alaz.glintwork.mechanic.MiningStats;
import so.alaz.glintwork.mechanic.MovementLines;
import so.alaz.glintwork.mechanic.ProjectileEffects;
import so.alaz.glintwork.mechanic.PvpEffects;
import so.alaz.glintwork.mechanic.PvpStats;
import so.alaz.glintwork.mechanic.RageEffects;
import so.alaz.glintwork.mechanic.RageStore;
import so.alaz.glintwork.mechanic.RepairEffects;
import so.alaz.glintwork.mechanic.RepairStats;
import so.alaz.glintwork.mechanic.SummonEffects;
import so.alaz.glintwork.mechanic.bukkit.BukkitAllies;
import so.alaz.glintwork.mechanic.bukkit.BukkitAllyListener;
import so.alaz.glintwork.mechanic.bukkit.BukkitFarmServer;
import so.alaz.glintwork.mechanic.bukkit.BukkitFlightServer;
import so.alaz.glintwork.mechanic.bukkit.BukkitFlightView;
import so.alaz.glintwork.mechanic.bukkit.BukkitHarm;
import so.alaz.glintwork.mechanic.bukkit.BukkitMiningServer;
import so.alaz.glintwork.mechanic.bukkit.BukkitPvpServer;
import so.alaz.glintwork.mechanic.bukkit.BukkitRageView;
import so.alaz.glintwork.mechanic.bukkit.BukkitRepairServer;
import so.alaz.glintwork.mechanic.bukkit.BukkitVolleyServer;
import so.alaz.glintwork.mechanic.bukkit.BukkitWebs;
import so.alaz.glintwork.mechanic.bukkit.FaceListener;
import so.alaz.glintwork.mechanic.bukkit.FlightListener;
import so.alaz.glintwork.mechanic.bukkit.MinedFaceLookup;
import so.alaz.glintwork.mechanic.bukkit.RageListener;
import so.alaz.glintwork.mechanic.bukkit.WearGuard;
import so.alaz.glintwork.service.GlintworkService;
import so.alaz.glintwork.service.Threads;
import so.alaz.glintwork.service.bukkit.EventGate;
import so.alaz.glintwork.service.bukkit.ServiceListener;
import so.alaz.taffy.config.ConfigHolder;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigLoader;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.gui.BedrockPlayers;
import so.alaz.taffy.gui.MenuLayout;
import so.alaz.taffy.gui.Menus;
import so.alaz.taffy.gui.PromptMode;
import so.alaz.taffy.gui.Prompts;
import so.alaz.taffy.hooks.BedrockProvider;
import so.alaz.taffy.hooks.HookStatus;
import so.alaz.taffy.metrics.MetricChart;
import so.alaz.taffy.metrics.Metrics;
import so.alaz.taffy.metrics.MetricsBuilder;
import so.alaz.taffy.platform.DiagnosticFile;
import so.alaz.taffy.platform.EntityThread;
import so.alaz.taffy.platform.RecipeGuard;
import so.alaz.taffy.platform.DiagnosticReport;
import so.alaz.taffy.platform.ErrorReports;
import so.alaz.taffy.platform.Importers;
import so.alaz.taffy.platform.Messages;
import so.alaz.taffy.platform.RecentLog;
import so.alaz.taffy.platform.Scheduler;
import so.alaz.taffy.platform.Shutdown;
import so.alaz.taffy.storage.Storage;

/** The plugin's main class. */
public final class GlintworkPlugin extends JavaPlugin {

    /** The start of the permission that denies an enchantment to its holder, followed by the enchantment id. */
    public static final String DENY = "glintwork.deny.";
    /** The id of the plugin on bStats, or 0 while it has none. */
    private static final int BSTATS_ID = 0;
    /** The warning for protection.unhooked-pvp-check set to allow while WorldGuard is hooked. */
    private static final String ALLOW_WARNING = "protection.unhooked-pvp-check is allow, so harmful potion effects"
        + " given, helpful ones removed, pushes, pulls and launches on other entities ignore the pvp flag of WorldGuard"
        + " regions."
        + " Glintwork does not read that flag; probe lets WorldGuard answer.";
    /** The token of the project on FastStats, or empty while it has none. */
    private static final String FASTSTATS_TOKEN = "15c04446295d4ea4a0a579185b5cd05a";

    private Metrics metrics;
    private final CeStandby standby = new CeStandby();
    private @Nullable CeMirror mirror;
    private @Nullable CeSweeps ceSweeps;
    private final CeSweepStats ceSweepStats = new CeSweepStats();
    private final AcquisitionStats acquisitionStats = new AcquisitionStats();
    private RecipeGuard recipeGuard;

    private final ErrorReports errors = new ErrorReports();
    private Scheduler scheduler;
    private Catalog catalog;
    private ConfigHolder<Settings> settings;
    private Messages messages;
    private ItemAccess items;
    private EngineTypes types;
    private Pipeline pipeline;
    private TriggerListener triggerListener;
    private volatile Supplier<ItemGroups> groups = () -> ItemGroups.EMPTY;
    private WornState worn;
    private WornSweep wornSweep;
    private WornDenials wornDenials;
    private @Nullable ScheduledTask wornRecheck;
    private @Nullable IntervalTasks intervalTasks;
    private Eligibility eligibility;
    private ItemEnchanter enchanter;
    private BookItems books;
    private @Nullable GlintworkService service;
    private ConfigLoader configFile;
    private GlintworkCommand command;
    private RecentLog recentLog;
    private EconomyHook economy;
    private ProtectionCheck protection;
    private volatile @Nullable EquipmentReader equipmentReader;
    private MiningLimit miningLimit;
    private MiningStats mining;
    private FarmStats farming;
    private ProjectileStats projectiles;
    private @Nullable BukkitWebs webs;
    private DropStats dropStats;
    private DeathStats deathStats;
    private PvpStats pvp;
    private @Nullable RageStore rages;
    private @Nullable BukkitRageView rageView;
    private IntervalStats intervalStats;
    private RepairStats repairStats;
    private AuraStats auraStats;
    private FlightStats flightStats;
    private @Nullable FlightKeeper flightKeeper;
    private @Nullable BukkitAllies allyServer;
    private AllyStats allyStats;
    private Allies allies;
    private FurnaceRecipes furnaceRecipes;
    private RecipeListener recipeListener;
    private RelationProvider relationProvider;
    private Relations relations;
    private ReviewList reviews;
    private Currencies currencies;
    private ExchangeCoordinator exchanges;
    private ConfigHolder<ShopFile> shopFile;
    private ConfigHolder<TinkererFile> tinkererFile;
    private ConfigHolder<InfoFile> infoFile;
    private KitsFile.Loaded kitsFile;
    private ConfigHolder<HeadsFile> headsFile;
    private Menus menus;
    private TinkererMenu tinkerer;
    private Function<ItemStack, String> stackText = BukkitSlots::plain;
    private @Nullable SqlKitCooldowns kitCooldowns;
    private @Nullable KitStore kits;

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

    /** Runs every exchange of a price or of items for goods. Set once the plugin is enabled. */
    public ExchangeCoordinator exchanges() {
        return exchanges;
    }

    /** The currencies a price is named in, by id. Set once the plugin is enabled. */
    public Currencies currencies() {
        return currencies;
    }

    /** The menus, which hold the shop and the enchantment info. Set once the plugin is enabled. */
    public Menus menus() {
        return menus;
    }

    /** The reader and writer of item state. Set once the plugin is enabled. */
    public ItemAccess items() {
        return items;
    }

    private void detectStandby() {
        if (standby.detect(name -> getServer().getPluginManager().getPlugin(name) != null)) {
            CeStandby.warning().forEach(getLogger()::warning);
            if (mirror != null && mirror.finalized()) {
                getLogger().warning("The CrazyEnchantments import was finalized on this server. Items Glintwork has"
                    + " seen since then hold no CrazyEnchantments data, so CrazyEnchantments reads them as plain"
                    + " items.");
            }
            wornSweep.run();
            BukkitAllies summons = allyServer;
            if (summons != null) {
                summons.dismissAll(Allies.Removal.STANDBY);
                summons.sweep();
            }
        }
    }

    /** Whether Glintwork stands by because CrazyEnchantments is on the server. */
    public boolean standby() {
        return standby.active();
    }

    @Override
    public void onEnable() {
        errors.install((source, error) -> getLogger().log(Level.WARNING, "Handled error in " + source, error));
        scheduler = new Scheduler(this, errors);
        recentLog = RecentLog.attach(this);

        types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());
        BuiltInPassives.register(types.passives(), ServerNames::potions, ServerNames::attributes);
        allyStats = new AllyStats();
        allies = new Allies(System::nanoTime, allyStats);
        Host host = new BukkitHost(scheduler, () -> groups.get(), allies::owner);
        BukkitAllies summons = allyServer = new BukkitAllies(host, allies, allyStats, scheduler, getServer(),
            getServer().getMobGoals());
        ServerMaterials materials = new ServerMaterials();
        Names names = new Names(ServerNames::potions, ServerNames::entityTypes, ServerNames::sounds,
            ServerNames::particles, ServerNames::causes,
            () -> Vocabulary.parsing().map(Vocabulary::groups).orElseGet(() -> groups.get().ids()),
            () -> Vocabulary.parsing().map(Vocabulary::blockGroups).orElseGet(() -> groups.get().blockIds()),
            () -> Vocabulary.parsing().map(Vocabulary::entityGroups).orElseGet(() -> groups.get().entityIds()),
            materials::items);
        BuiltInTargets.register(types.targets());
        TaffyRegions regions = TaffyRegions.worldGuard(this, errors::report);
        getLogger().info(HookStatus.summary("Regions", List.of(regions.status())));
        DamageWatch damageWatch = new DamageWatch();
        getServer().getPluginManager().registerEvents(damageWatch, this);
        relationProvider = new RelationProvider(List.of(new TeamRelations(new BukkitTeams(),
            () -> settings.get().relations())), errors::report, Clock.systemDefaultZone());
        relations = new AllyRelations(relationProvider, allies, getServer()::getPlayer, host::owned);
        EventGate events = new EventGate(getServer().getPluginManager()::callEvent, getServer().getConsoleSender());
        protection = new ProtectionCheck(new BukkitProtectionServer(damageWatch), regions, relations,
            new ProbeCache(System::nanoTime), () -> settings.get().protection(), errors::report);
        projectiles = new ProjectileStats();
        BuiltInEffects.register(types, host, names, protection, relations, projectiles);
        BuiltInConditions.register(types, host, names, relations);
        MinedFaces minedFaces = new MinedFaces();
        miningLimit = new MiningLimit(() -> settings.get().engine().blocks(), System::nanoTime);
        mining = new MiningStats();
        farming = new FarmStats();
        BukkitMiningServer miningServer = new BukkitMiningServer(() -> equipmentReader);
        MiningEffects.register(types, names, new BlockEffect.Context(protection, miningServer, () -> groups.get(),
            miningLimit, mining, events));
        FarmEffects.register(types, names, new FarmEffect.Context(protection, miningServer,
            new BukkitFarmServer(getServer().getMinecraftVersion()), () -> groups.get(), miningLimit, farming),
            new BlockEffect.Context(protection, miningServer, () -> groups.get(), miningLimit, farming.harvests(),
                events));
        BukkitWebs webStore = new BukkitWebs(scheduler, getServer(), InstantSource.system(), projectiles);
        webs = webStore;
        ProjectileEffects.register(types, new ProjectileEffects.Context(new BukkitVolleyServer(), protection,
            webStore, webStore.ledger(), projectiles));
        getServer().getPluginManager().registerEvents(webStore, this);
        webStore.sweep();
        getServer().getPluginManager().registerEvents(new FaceListener(minedFaces), this);
        Predicate<ItemStack> silkTouch = tool -> tool.containsEnchantment(Enchantment.SILK_TOUCH);
        dropStats = new DropStats();
        PendingXp pendingXp = new PendingXp(dropStats);
        DropEffects.register(types, () -> ThreadLocalRandom.current().nextLong(), dropStats, pendingXp,
            new BukkitBreakXp(silkTouch));
        CatchEffects.register(types, names);
        deathStats = new DeathStats();
        DeathEffects.register(types, () -> ThreadLocalRandom.current().nextLong(), () -> headsFile.get().table());
        pvp = new PvpStats();
        PvpEffects.register(types, names, new PvpEffects.Context(
            new BukkitPvpServer(getServer()::isOwnedByCurrentRegion), () -> groups.get(),
            () -> ThreadLocalRandom.current().nextLong(), pvp));
        RageStore rageStore = rages = new RageStore(System::nanoTime);
        BukkitRageView rageDisplay = rageView = new BukkitRageView(scheduler, rageStore, this::rageLine);
        RageEffects.register(types, new RageEffects.Context(host, rageStore, rageDisplay, BukkitHarm::harmed));
        getServer().getPluginManager().registerEvents(new RageListener(rageStore, rageDisplay), this);
        repairStats = new RepairStats();
        RepairEffects.register(types, new RepairEffects.Context(
            new BukkitRepairServer(getServer()::isOwnedByCurrentRegion, () -> equipmentReader), repairStats));
        auraStats = new AuraStats();
        AuraEffects.register(types, names, new AuraEffects.Context(host, protection, relations, auraStats));
        flightStats = new FlightStats();
        FlightKeeper keeper = flightKeeper = new FlightKeeper(new FlightKeeper.Context(new BukkitFlightServer(), host,
            relations, protection, new BukkitFlightView(this::rageLine), flightStats, this::flies, System::nanoTime));
        FlightEffects.register(types, keeper);
        getServer().getPluginManager().registerEvents(new FlightListener(keeper), this);
        AllyGuard allyGuard = new AllyGuard(host, allies, relations, protection, getServer()::getPlayer);
        SummonEffects.register(types, new SummonEffects.Context(host, protection, allyGuard, allies, summons,
            () -> new SummonEffects.Caps(settings.get().engine().alliesPerPlayer(),
                settings.get().engine().alliesPerChunk()), allyStats));
        getServer().getPluginManager().registerEvents(
            new BukkitAllyListener(allies, allyGuard, allyStats, host, summons), this);
        furnaceRecipes = new FurnaceRecipes(getServer()::recipeIterator, errors::report);
        furnaceRecipes.rebuild();
        recipeListener = new RecipeListener(furnaceRecipes, scheduler::global, this);
        getServer().getPluginManager().registerEvents(recipeListener, this);
        getServer().getPluginManager().registerEvents(new PendingXpListener(pendingXp), this);
        getServer().getPluginManager().registerEvents(new WearGuard(), this);
        Marks marks = new Marks();
        BuiltInState.register(types, marks, host);
        ShippedYaml shopYaml = new ShippedYaml(getDataFolder().toPath(), ShopFile.NAME,
            () -> getResource(ShopFile.NAME), ShopFile.VERSION_KEY, ShopFile.VERSION, getLogger());
        ShippedYaml tinkererYaml = new ShippedYaml(getDataFolder().toPath(), TinkererFile.NAME,
            () -> getResource(TinkererFile.NAME), TinkererFile.VERSION_KEY, TinkererFile.VERSION, getLogger());
        ShippedYaml infoYaml = new ShippedYaml(getDataFolder().toPath(), InfoFile.NAME,
            () -> getResource(InfoFile.NAME), InfoFile.VERSION_KEY, InfoFile.VERSION, getLogger());
        ShippedYaml headsYaml = new ShippedYaml(getDataFolder().toPath(), HeadsFile.NAME,
            () -> getResource(HeadsFile.NAME), HeadsFile.VERSION_KEY, HeadsFile.VERSION, getLogger());
        ShippedYaml kitsYaml = new ShippedYaml(getDataFolder().toPath(), KitsFile.NAME,
            () -> getResource(KitsFile.NAME), KitsFile.VERSION_KEY, KitsFile.VERSION, getLogger());
        // The menu has one action for each category of the first load. A category of a later reload has none.
        Set<String> shopCategories = new LinkedHashSet<>();
        try {
            catalog = Catalog.load(getDataFolder().toPath(), this::getResource, types, materials, getLogger(),
                loaded -> groups = loaded);
            shopCategories.addAll(catalog.categories().ids());
            ConfigLoader config = configFile = new ConfigLoader(getDataFolder().toPath(), () -> getResource("config.yml"),
                getLogger());
            settings = ConfigHolder.load(
                () -> Settings.read(config.load(), ConfigLoader.FILE_NAME,
                    warning -> getLogger().warning(ConfigLoader.FILE_NAME + ": " + warning)),
                getLogger()::warning);
            shopFile = ConfigHolder.load(
                () -> ShopFile.read(shopYaml.load(), ShopFile.NAME, shopCategories, catalog.categories().ids(),
                    ShopLayouts.ITEM),
                getLogger()::warning);
            tinkererFile = ConfigHolder.load(() -> TinkererFile.read(tinkererYaml.load(), TinkererFile.NAME),
                getLogger()::warning);
            infoFile = ConfigHolder.load(
                () -> InfoFile.read(infoYaml.load(), InfoFile.NAME, catalog.groups().ids(), ShopLayouts.ITEM),
                getLogger()::warning);
            headsFile = ConfigHolder.load(
                () -> HeadsFile.read(headsYaml.load(), HeadsFile.NAME, ServerNames.entityTypes()),
                getLogger()::warning);
        } catch (ConfigLoadException failure) {
            getLogger().severe("The settings could not be read, so the plugin is disabled: " + failure.getMessage());
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        // Read outside the block above: a mistake in menus/kits.yml keeps the kit menu closed and nothing else.
        kitsFile = KitsFile.load(() -> KitsFile.read(kitsYaml.load(), KitsFile.NAME, ShopLayouts.ITEM),
            () -> KitsFile.read(StrictYaml.parse(shipped(KitsFile.NAME), KitsFile.NAME), KitsFile.NAME,
                ShopLayouts.ITEM), getLogger()::warning);
        messages = Messages.load(getDataFolder().toPath(), () -> getResource("lang/en.yml"), getLogger(),
            settings.get().locale().fallback(), settings.get().locale().perPlayer());
        List<String> added = messages.addMissingKeys();
        if (!added.isEmpty()) {
            getLogger().info("Added " + added.size() + (added.size() == 1 ? " new message" : " new messages")
                + " to lang/en.yml.");
        }
        LoreLines lines = new LoreLines(catalog::enchantments, catalog::categories, messages,
            () -> settings.get().lore());
        Path folder = getDataFolder().toPath();
        mirror = CeMirror.detect(folder, folder.resolveSibling(CeStandby.PLUGIN),
            error -> errors.report("ce:mirror", error));
        CeAliases aliases = CeAliases.load();
        CeDefaults defaults = CeDefaults.load();
        CeSettingsDefaults settingsDefaults = CeSettingsDefaults.load();
        Set<String> serverEnchantments = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT)
            .keyStream().map(NamespacedKey::asString).collect(Collectors.toSet());
        CeItemFormat ceFormat = new CeItemFormat(aliases, mirror::active,
            CeLore.load(aliases, folder.resolveSibling(CeStandby.PLUGIN), folder.resolve(CeLore.FILE),
                error -> errors.report("ce:lore", error)));
        ItemData itemData = new ItemData(ceFormat);
        items = new ItemAccess(itemData,
            new ItemPresenter(lines, () -> settings.get().lore()));
        KitServer kitServer = BukkitKitServer.of(items);
        Clock wallClock = Clock.systemUTC();
        PoolLog.quiet();
        SqlKitCooldowns kitWaits = kitCooldowns = SqlKitCooldowns.open(() -> Storage.start(this, errors,
            SqlKitCooldowns.settings(), SqlKitCooldowns.MIGRATIONS, wallClock), wallClock, getLogger());
        CeImporter ceImporter = new CeImporter(
            folder.resolveSibling(CeStandby.PLUGIN), folder, new CeEnchantmentImport(aliases, defaults,
                () -> catalog.groups().ids(), () -> catalog.categories().ids()), new CeTextImport(aliases, defaults),
            new CeGroupImport(defaults, materials), new CeConfigImport(settingsDefaults, ShopLayouts.ITEM),
            new CeFilesImport(settingsDefaults, aliases, defaults, materials, () -> catalog.enchantments().ids(),
                serverEnchantments, kitServer, BukkitKitServer::bannerPattern, kitWaits, wallClock),
            () -> settings.get().locale().fallback(), standby::active, scheduler);
        CeAliasSwitch ceSwitch = new CeAliasSwitch(ceImporter, folder.resolveSibling(CeStandby.PLUGIN), folder,
            scheduler.asyncExecutor());
        Importers importers = Importers.create(getLogger(), errors).register(ceSwitch);
        CePermissions permissions = CePermissions.load();
        Optional<Supplier<CompletableFuture<List<String>>>> grants =
            getServer().getPluginManager().getPlugin("LuckPerms") == null ? Optional.empty()
                : Optional.of(new LuckPermsGrants(permissions, aliases)::lines);
        ZoneId zone = ZoneId.systemDefault();
        CeReportRun ceRun = new CeReportRun(ceSwitch::detailed, new CeReportFiles(folder, zone),
            () -> ceItems(ceFormat, itemData), InstantSource.system(), zone, getPluginMeta().getVersion());
        ImportRunner imports = (importer, dryRun) -> importer == ceSwitch
            ? ceRun.run(dryRun).thenApply(result -> new ImportOutcome(result.report(), List.of(result.items()),
                result.file(), result.problem(), result.open()))
            : importer.run(dryRun).thenApply(report -> new ImportOutcome(report, List.of(), null, null, false));

        eligibility = new Eligibility(catalog::enchantments, catalog::groups, () -> settings.get().enchant(),
            getLogger()::info);
        enchanter = new ItemEnchanter(items, eligibility);
        enchanter.gate(events);
        KitStore kitStore = kits = KitStore.load(new KitLoader(
            KitLoader.writeShipped(folder, this::getResource, getLogger()),
            new KitParser(kitServer, eligibility), getLogger()), getLogger());

        TransactionLog transactionLog = new TransactionLog(folder.resolve(TransactionLog.FILE_NAME),
            scheduler::asyncOrRun, errors::report);
        reviews = new ReviewList(transactionLog.read(), transactionLog::append, getLogger()::warning,
            InstantSource.system(), ReviewList.references(new SecureRandom()));
        if (reviews.unreadable() > 0) {
            getLogger().warning(reviews.unreadable() + " lines of " + TransactionLog.FILE_NAME
                + " could not be read and are left out of /glintwork transactions.");
        }
        EconomySettings money = settings.get().economy();
        economy = EconomyHook.start(this, errors, scheduler, money);
        currencies = new Currencies(new ServerXpBars(getServer()), economy::current);
        exchanges = new ExchangeCoordinator(currencies, new OwnedThreads(getServer(), scheduler), reviews,
            standby::active, errors::report);

        RandomGenerator random = () -> ThreadLocalRandom.current().nextLong();
        books = new BookItems(items, new BookData(ceFormat), eligibility, messages, () -> settings.get().books(),
            () -> ThreadLocalRandom.current().nextDouble(100));
        books.gate(events);
        BooleanSupplier chances = () -> settings.get().books().chances();
        Supplier<TinkererFile> tinkererRates = () -> tinkererFile.get().withDust(chances.getAsBoolean());
        shopFile.get().warnings().forEach(warning -> getLogger().warning(ShopFile.NAME + ": " + warning));
        Originals.hint(catalog.arrivedOriginals(), shopFile.get().sells(Originals.CATEGORY))
            .ifPresent(getLogger()::info);
        catalog.announced();
        tinkererWarnings(tinkererFile.get())
            .forEach(warning -> getLogger().warning(TinkererFile.NAME + ": " + warning));
        tinkererRates.get().dustWarning()
            .ifPresent(warning -> getLogger().warning(TinkererFile.NAME + ": " + warning));
        acquisitionWarnings(settings.get().acquisition(), catalog.categories().ids(), catalog.enchantments(),
            materials.items()).forEach(getLogger()::warning);
        infoFile.get().warnings().forEach(warning -> getLogger().warning(InfoFile.NAME + ": " + warning));
        headsFile.get().warnings().forEach(warning -> getLogger().warning(HeadsFile.NAME + ": " + warning));
        EntityThread entity = EntityThread.on(scheduler, getServer());
        Menus shopMenus = menus = new Menus(Menus.Parts.of(this, messages, scheduler::entity, entity, errors)
            .layouts(layouts()));
        BedrockProvider bedrock = BedrockProvider.detect(this, errors, true).provider();
        Prompts prompts = new Prompts(shopMenus, PromptMode.ANVIL,
            bedrock == null ? BedrockPlayers.NONE : bedrock::bedrock, scheduler::delayedAsync);
        InfoText infoText = new InfoText(messages);
        Predicate<@Nullable ItemStack> token = new Tokens(ceFormat);
        BlacksmithItems smithItems = new BlacksmithItems(items, books, token);
        InfoMenu infoMenu = new InfoMenu(shopMenus, prompts, catalog::enchantments, catalog::groups,
            catalog::categories, infoFile, infoText, new InfoMenu.Parts(smithItems::piece, BlacksmithItems::display,
                eligibility, () -> settings.get().books(), () -> settings.get().info().openOnHeldItem(),
                standby::active, scheduler::entity, new Cooldown(InstantSource.system(), Duration.ofSeconds(1)),
                new HeldText(messages, infoText)));
        shopMenus.register(infoMenu);
        DefinitionsMenu definitionsMenu = new DefinitionsMenu(shopMenus, catalog::definitionLoad, infoText);
        shopMenus.register(definitionsMenu);
        DefinitionEdits definitionEdits = new DefinitionEdits(catalog.folder(),
            getDataFolder().toPath().resolve("backups").resolve("definitions"), catalog::parse);
        DefinitionEditMenu definitionEditor = new DefinitionEditMenu(shopMenus, new DefinitionEditMenu.Parts(
            () -> definitionEdits, scheduler.asyncExecutor(), entity, catalog::groups, catalog::categories,
            catalog::groupIdsOnDisk, catalog::categoryIdsOnDisk, infoText, messages, player -> command.reload(player),
            getLogger()));
        shopMenus.register(definitionEditor);
        shopMenus.register(new DefinitionFileMenu(catalog::definitionLoad, catalog::groups, catalog::categories,
            infoText, definitionEditor));
        PurchaseGuard shopGuard = new PurchaseGuard();
        CeMirror ceMirror = mirror;
        CeConversion conversion = new CeConversion(ceFormat, itemData, items, ceMirror::finalized, errors::report);
        CeSweeps sweeps = ceSweeps = new CeSweeps(scheduler, getServer(), conversion, ceMirror::finalized,
            standby::active, shopGuard::held, ceSweepStats);
        CeFinalize ceFinalize = new CeFinalize(ceMirror, standby::active,
            new FinalizeConfirm(InstantSource.system(), new SecureRandom()), () -> {
                getLogger().warning("The CrazyEnchantments import is finalized. Glintwork no longer keeps"
                    + " CrazyEnchantments item data in step and removes it from items as they are seen.");
                sweeps.start();
                sweeps.all();
            }, error -> errors.report("ce:mirror", error));
        getServer().getPluginManager().registerEvents(
            new CeFinalizeListener(sweeps, conversion, ceMirror::finalized), this);
        ShopMessenger messenger = new ShopMessenger(entity, messages);
        ShopOpener shop = new ShopOpener(shopMenus, standby::active, messages);
        getServer().getPluginManager().registerEvents(
            new ShopTableListener(() -> settings.get().shop(), standby::active, shop, shopGuard), this);
        LostBookItems lostBooks = new LostBookItems(new LostBookData(ceFormat), catalog::categories, messages);
        AcquisitionGifts gifts = new AcquisitionGifts(books, lostBooks, messages);
        Supplier<AcquisitionSettings> acquisition = () -> settings.get().acquisition();
        getServer().getPluginManager().registerEvents(new TableSource(acquisition, catalog::categories,
            catalog::enchantments, chances, standby::active, enchanter, gifts, acquisitionStats, random), this);
        getServer().getPluginManager().registerEvents(new LootSource(acquisition, catalog::categories,
            catalog::enchantments, chances, standby::active, gifts, acquisitionStats, random), this);
        getServer().getPluginManager().registerEvents(new FishingSource(acquisition, catalog::categories,
            catalog::enchantments, chances, standby::active, gifts, acquisitionStats, random, BukkitMotion::read),
            this);
        getServer().getPluginManager().registerEvents(new TradeSource(acquisition, catalog::categories,
            catalog::enchantments, chances, standby::active, gifts, acquisitionStats, random), this);
        LostBookEffects lostBookEffects = new LostBookEffects(() -> settings.get().lostBooks(), catalog::categories);
        LostBookOpen<ItemStack> lostBookOpen = new LostBookOpen<>(catalog::categories, catalog::enchantments,
            books::create, exchanges::run, shopGuard, random,
            (player, notice) -> messenger.tell(player, notice.key(), notice.tags(), notice.named(), online -> {
                if (notice.opened()) {
                    lostBookEffects.play(online, notice.tags().getOrDefault("category", ""));
                }
            }), errors::report, chances);
        getServer().getPluginManager().registerEvents(lostBookEffects, this);
        getServer().getPluginManager().registerEvents(new HandOpenListener<>(lostBooks::read, standby::active,
            (player, slot, held, category) -> lostBookOpen.open(holder(player), slot, held, category)), this);
        DustItems dusts = new DustItems(new DustData(ceFormat), messages);
        BiFunction<UUID, DustNotice, CompletableFuture<?>> tellDust = (player, notice) ->
            messenger.tell(player, notice.key(), notice.tags(), notice.named(), online -> {
                if (notice.done()) {
                    online.playSound(online.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1f, 1f);
                }
            });
        DustApply<ItemStack> dustApply = new DustApply<>(books::rewrite, exchanges::run, shopGuard, tellDust,
            errors::report);
        MysteryDustOpen<ItemStack> dustOpen = new MysteryDustOpen<>(() -> settings.get().dust(),
            dust -> dusts.create(dust, 1), exchanges::run, shopGuard, random, tellDust, errors::report, chances);
        getServer().getPluginManager().registerEvents(new DustListener(dusts, books, standby::active,
            (player, slot, clicked, cursor, dust, book, plan) ->
                dustApply.apply(holder(player), slot, clicked, cursor, dust, book, plan)), this);
        getServer().getPluginManager().registerEvents(new HandOpenListener<>(
            item -> dusts.read(item).filter(dust -> dust.kind() == Dust.Kind.MYSTERY), standby::active,
            (player, slot, held, dust) -> dustOpen.open(holder(player), slot, held, dust)), this);
        ScrollItems scrolls = new ScrollItems(new ScrollData(ceFormat), items, messages);
        ScramblerItems scramblers = new ScramblerItems(new ScramblerData(ceFormat), items, messages);
        XpBottleItems bottles = new XpBottleItems(new XpBottleData(ceFormat), messages);
        SlotCrystalItems crystals = new SlotCrystalItems(new SlotCrystalData(ceFormat), items, messages);
        ProtectionCrystalItems protectionCrystals =
            new ProtectionCrystalItems(new ProtectionCrystalData(ceFormat), items, messages);
        BiFunction<UUID, TinkererNotice, CompletableFuture<?>> tellTinkerer = (player, notice) ->
            messenger.tell(player, notice.key(), notice.tags(), notice.named(), online -> {
                notice.lines().forEach(line -> messenger.send(online, line.key(), line.tags(), line.named()));
                if (notice.done()) {
                    online.playSound(online.getLocation(), Sound.ENTITY_EXPERIENCE_ORB_PICKUP, 1f, 1f);
                }
                tinkerer.told(online, notice);
                shopMenus.session(online.getUniqueId()).ifPresent(shopMenus::rerenderLater);
            });
        XpBottleRedeem<ItemStack> redeem = new XpBottleRedeem<>(exchanges::run, shopGuard, tellTinkerer,
            errors::report);
        getServer().getPluginManager().registerEvents(new HandOpenListener<>(bottles::read, standby::active,
            (player, slot, held, points) -> redeem.open(holder(player), slot, held, points)), this);
        TinkererSale<ItemStack> sale = new TinkererSale<>(tinkererRates, points -> bottles.create(points, 1),
            dusts::create, exchanges::run, shopGuard, tellTinkerer, errors::report);
        TinkererReader tinkererReader = new TinkererReader(books::read, token, items);
        stackText = item -> {
            List<String> data = new ArrayList<>();
            books.read(item).ifPresent(book -> data.add(StackText.rates(book.success(), book.destroy())));
            bottles.read(item).ifPresent(points -> data.add(points + " points"));
            Component name = item.getData(DataComponentTypes.CUSTOM_NAME);
            return StackText.of(item.getAmount(), item.getType().getKey().getKey(),
                name == null ? null : PlainTextComponentSerializer.plainText().serialize(name),
                tinkererReader.apply(item).enchantments(), data);
        };
        TinkererMenu tinkererMenu = tinkerer = new TinkererMenu(shopMenus, tinkererRates, tinkererReader, sale,
            this::holder, messages, tellTinkerer, standby::active);
        shopMenus.register(tinkererMenu);
        getServer().getPluginManager().registerEvents(tinkererMenu, this);
        BiFunction<UUID, ScrollNotice, CompletableFuture<?>> tellScroll = (player, notice) ->
            messenger.tell(player, notice.key(), notice.tags(), notice.named(), online -> {
                if (notice.done()) {
                    online.playSound(online.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1f, 1f);
                }
            });
        ScrollApply<ItemStack> scrollApply = new ScrollApply<>(() -> settings.get().scrolls(),
            id -> catalog.enchantments().find(id).filter(EnchantmentDefinition::enabled).isPresent(), random,
            scrolls::change, books::create, exchanges::run, shopGuard, tellScroll, errors::report, chances);
        Predicate<ItemStack> enchantable = item -> {
            ItemGroups loaded = catalog.groups();
            String material = ServerMaterials.id(item.getType());
            return loaded.ids().stream().anyMatch(group -> loaded.contains(group, material));
        };
        getServer().getPluginManager().registerEvents(new ScrollListener(scrolls, books, dusts, token, enchantable,
            standby::active, scrollApply::plan, (player, slot, clicked, cursor, plan) ->
                scrollApply.apply(holder(player), slot, clicked, cursor, plan),
            player -> tellScroll.apply(player.getUniqueId(), ScrollNotice.busy())), this);
        ScramblerMenu scramblerMenu = new ScramblerMenu(shopMenus, books::create, standby::active);
        shopMenus.register(scramblerMenu);
        ScramblerShow scramblerShow = new ScramblerShow(() -> settings.get().scrambler(), random,
            online -> online.playSound(online.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1f, 1f),
            online -> online.getOpenInventory().getType() == InventoryType.CRAFTING, scramblerMenu::open);
        BiFunction<UUID, ScramblerNotice, CompletableFuture<?>> tellScrambler = (player, notice) ->
            messenger.tell(player, notice.key(), notice.tags(), notice.named(),
                online -> scramblerShow.show(online, notice));
        ScramblerApply<ItemStack> scramblerApply = new ScramblerApply<>(catalog::categories, catalog::enchantments,
            random, books::rewrite, exchanges::run, shopGuard, tellScrambler, errors::report, chances);
        getServer().getPluginManager().registerEvents(new ScramblerListener(scramblers, books, dusts, scrolls, token,
            standby::active, scramblerApply::plan, (player, slot, clicked, cursor, plan) ->
                scramblerApply.apply(holder(player), slot, clicked, cursor, plan),
            player -> tellScrambler.apply(player.getUniqueId(), ScramblerNotice.busy())), this);
        BiFunction<UUID, SlotCrystalNotice, CompletableFuture<?>> tellCrystal = (player, notice) ->
            messenger.tell(player, notice.key(), notice.tags(), Map.of(), online -> {
                if (notice.done()) {
                    online.playSound(online.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1f, 1f);
                }
            });
        SlotCrystalApply<ItemStack> crystalApply = new SlotCrystalApply<>(eligibility::slots, crystals::change,
            exchanges::run, shopGuard, tellCrystal, errors::report);
        getServer().getPluginManager().registerEvents(new SlotCrystalListener(crystals,
            item -> books.read(item).isPresent() || dusts.read(item).isPresent() || scrolls.read(item).isPresent()
                || scramblers.is(item), books, token, enchantable, standby::active, crystalApply::plan,
            (player, slot, clicked, cursor, plan) -> crystalApply.apply(holder(player), slot, clicked, cursor, plan),
            player -> tellCrystal.apply(player.getUniqueId(), SlotCrystalNotice.busy())), this);
        BiFunction<UUID, ProtectionCrystalNotice, CompletableFuture<?>> tellProtection = (player, notice) ->
            messenger.tell(player, notice.key(), notice.tags(), Map.of(), online -> {
                if (notice.kept()) {
                    online.playSound(online.getLocation(), Sound.BLOCK_ENCHANTMENT_TABLE_USE, 1f, 1f);
                } else if (notice.done()) {
                    online.playSound(online.getLocation(), Sound.BLOCK_GLASS_BREAK, 1f, 1f);
                }
            });
        ProtectionCrystalApply<ItemStack> protectionApply = new ProtectionCrystalApply<>(
            () -> settings.get().protectionCrystals(), random, protectionCrystals::change, exchanges::run, shopGuard,
            tellProtection, errors::report);
        getServer().getPluginManager().registerEvents(new ProtectionCrystalListener(protectionCrystals,
            item -> books.read(item).isPresent(), item -> books.read(item).isPresent() || dusts.read(item).isPresent()
                || scrolls.read(item).isPresent() || scramblers.is(item), token, enchantable, standby::active,
            protectionApply::plan, (player, slot, clicked, cursor, plan) ->
                protectionApply.apply(holder(player), slot, clicked, cursor, plan),
            player -> tellProtection.apply(player.getUniqueId(), ProtectionCrystalNotice.busy())), this);
        getServer().getPluginManager().registerEvents(new ProtectionCrystalDeathListener(protectionCrystals,
            () -> settings.get().protectionCrystals(), standby::active), this);
        BiFunction<UUID, BlacksmithNotice, CompletableFuture<?>> tellBlacksmith = (player, notice) ->
            messenger.tell(player, notice.key(), notice.tags(), notice.named(),
                online -> BlacksmithMenu.after(shopMenus, online, notice));
        BlacksmithForge<ItemStack> forge = new BlacksmithForge<>(smithItems::piece, smithItems::result, eligibility,
            catalog::enchantments, () -> settings.get().blacksmith(), () -> settings.get().books().upgrade(),
            exchanges::run, shopGuard, tellBlacksmith, errors::report, chances);
        forge.approval(new BlacksmithApproval(events));
        BlacksmithMenu blacksmith = new BlacksmithMenu(shopMenus, standby::active, messages, forge, tellBlacksmith,
            errors::report);
        shopMenus.register(blacksmith);
        getServer().getPluginManager().registerEvents(new BlacksmithListener(shopMenus, blacksmith), this);
        Function<Player, Slots<ItemStack>> buyerSlots = player -> new BukkitSlots(player, stackText);
        Supplier<ShopOffers> shopOffers =
            () -> ShopOffers.of(catalog.categories(), catalog.enchantments(), settings.get().shop(),
                chances.getAsBoolean());
        Function<ShopOffer, ItemStack> shopItems = offer -> switch (offer.item()) {
            case LOST_BOOK -> lostBooks.create(offer.category(), 1);
            case SUCCESS_DUST -> dusts.create(new Dust(Dust.Kind.SUCCESS, offer.percent()), 1);
            case DESTROY_DUST -> dusts.create(new Dust(Dust.Kind.DESTROY, offer.percent()), 1);
            case MYSTERY_DUST -> dusts.create(new Dust(Dust.Kind.MYSTERY, offer.percent()), 1);
            case WHITE_SCROLL -> scrolls.create(Scroll.WHITE, 1);
            case BLACK_SCROLL -> scrolls.create(Scroll.BLACK, 1);
            case TRANSMOG_SCROLL -> scrolls.create(Scroll.TRANSMOG, 1);
            case SLOT_CRYSTAL -> crystals.create(1);
            case PROTECTION_CRYSTAL -> protectionCrystals.create(1);
            case SCRAMBLER -> scramblers.create(1);
        };
        ShopItemPurchase<ItemStack> itemPurchase = new ShopItemPurchase<>(shopOffers, shopItems, exchanges::run,
            shopGuard, messenger::tell, errors::report);
        ShopItemsMenu shopItemsMenu = new ShopItemsMenu(shopMenus, shopOffers, catalog::categories, shopItems,
            itemPurchase, buyerSlots, shopFile, messages, standby::active);
        shopMenus.register(shopItemsMenu);
        shopMenus.register(new ShopMenu(ShopKind.kind(shopCategories), catalog::categories, catalog::enchantments,
            shopFile, messages, new ShopPurchase<>(catalog::categories, catalog::enchantments, books::create,
                exchanges::run, shopGuard, random, messenger::tell, errors::report, chances),
            Map.of(BlacksmithKind.MENU, new ShopMenu.Feature(BlacksmithMenu.PERMISSION, blacksmith::open),
                ShopKind.TINKERER, new ShopMenu.Feature(TinkererMenu.PERMISSION, tinkererMenu::open)),
            infoMenu::open, new ShopMenu.Items(shopOffers, itemPurchase, shopItemsMenu::open, buyerSlots),
            () -> settings.get().books().failTakesSlot(), chances));
        KitCommands kitCommands = new KitCommands(scheduler::global,
            line -> getServer().dispatchCommand(getServer().getConsoleSender(), line), getLogger()::warning);
        KitClaim<ItemStack> kitClaim = new KitClaim<>(kitStore, kitWaits, wallClock, catalog::enchantments,
            new KitItems(enchanter, getLogger()), random, standby::active, () -> settings.get().kits(),
            exchanges::run, shopGuard, messenger::tell, kitCommands::run, errors::report);
        Function<Player, KitClaim.Receiver<ItemStack>> kitReceivers = player -> new KitClaim.Receiver<>(
            player.getUniqueId(), player.getName(), buyerSlots.apply(player),
            KitGate.permissions(player::isPermissionSet, player::hasPermission), player::isDead);
        KitDesk<Player, ItemStack> kitDesk = new KitDesk<>(kitStore, kitClaim, kitWaits, kitReceivers,
            this::person);
        KitItems kitItems = new KitItems(enchanter, getLogger());
        KitsMenu kitsMenu = new KitsMenu(shopMenus, kitStore, kitClaim, kitReceivers, new KitsMenu.Parts(
            standby::active, () -> settings.get().kits(), kitsFile.open(), messages, kitItems::icon));
        shopMenus.register(kitsMenu);
        shopMenus.register(new KitPreviewMenu(shopMenus, kitStore, kitClaim, kitReceivers, catalog::enchantments,
            kitItems::preview, messages));
        getServer().getPluginManager().registerEvents(new BookListener(books, messages, standby::active, token),
            this);
        BookLoreListener bookLore = new BookLoreListener(books::refreshed, standby::active, shopGuard::held,
            top -> CeSweeps.container(top) && sweeps.owned(top), scheduler::entity);
        getServer().getPluginManager().registerEvents(bookLore, this);
        getServer().getPluginManager().registerEvents(new BookInfoListener(books::read,
            id -> catalog.enchantments().find(id), () -> settings.get().info().bookRightClick(), standby::active,
            InfoMenu.PERMISSION, infoText, new Cooldown(InstantSource.system(), Duration.ofSeconds(1))), this);
        getServer().getPluginManager().registerEvents(
            new StationListener(token, items, () -> settings.get().enchant()), this);
        getServer().getPluginManager().registerEvents(new TokenUseListener(token,
            item -> OwnTokens.carries(item.getPersistentDataContainer()), standby::active, this::nextTick), this);
        getServer().getPluginManager().registerEvents(new TokenFeedListener(token, this::nextTick), this);
        recipeGuard = RecipeGuard.protect(this, errors, token::test, Set.of(RecipeGuard.Station.SMITHING));
        BiPredicate<LivingEntity, String> deny = (actor, id) -> actor instanceof Player player && denied(player, id);
        pipeline = new Pipeline(catalog::enchantments, types, random, deny,
            () -> new Budget(settings.get().engine().targets(), settings.get().engine().blocks()), errors::report,
            projectiles);
        pipeline.gate(events);
        pipeline.onForget(marks::forget);
        pipeline.onForget(minedFaces::forget);
        pipeline.onForget(miningLimit::forget);
        wornDenials = new WornDenials(pipeline.trace());
        pipeline.onForget(wornDenials::forget);
        pipeline.onForget(rageStore::forget);
        pipeline.onForget(rageDisplay::forget);
        if (protection.allowIgnoresRegions()) {
            getLogger().warning(ALLOW_WARNING);
        }
        getLogger().info(HookStatus.summary("Relations", relationProvider.statuses()));
        EquipmentReader equipment = equipmentReader = new EquipmentReader(items, catalog::enchantments,
            () -> settings.get().engine().mobs());
        FriendTrace friends = new FriendTrace(pipeline, relations, scheduler, catalog::enchantments, projectiles);
        pipeline.onForget(friends::forget);
        triggerListener = new TriggerListener(pipeline, equipment, catalog::enchantments, scheduler,
            new MinedFaceLookup(minedFaces), new BukkitDrops(furnaceRecipes, new DropTransforms(dropStats), silkTouch,
                getServer()::isOwnedByCurrentRegion),
            new Extras(relations, getServer()::isOwnedByCurrentRegion, allies::owner), projectiles, friends,
            new BukkitDeaths(), deathStats, allies::known);
        getServer().getPluginManager().registerEvents(triggerListener, this);
        command = new GlintworkCommand(catalog, items, enchanter, books, lostBooks, dusts, scrolls, scramblers,
            crystals, protectionCrystals, bottles, eligibility, messages,
            scheduler, () -> ThreadLocalRandom.current().nextLong(), () -> {
                List<String> configProblems = new ArrayList<>();
                Settings onDisk = settings.get();
                try {
                    onDisk = Settings.read(configFile.load(), ConfigLoader.FILE_NAME,
                        warning -> configProblems.add(ConfigLoader.FILE_NAME + ": " + warning));
                } catch (ConfigLoadException failure) {
                    configProblems.add(ConfigLoader.FILE_NAME + ": " + failure.getMessage());
                }
                boolean chancesOnDisk = onDisk.books().chances();
                Catalog.Checked checked = catalog.check();
                List<String> problems = fileProblems(checked, kitStore, onDisk.enchant());
                problems.addAll(configProblems);
                problems.addAll(acquisitionWarnings(onDisk.acquisition(), catalog.categoryIdsOnDisk(),
                    checked.enchantments(), materials.items()));
                try {
                    ShopFile.read(shopYaml.load(), ShopFile.NAME, shopCategories, catalog.categoryIdsOnDisk(),
                        ShopLayouts.ITEM).warnings().forEach(warning -> problems.add(ShopFile.NAME + ": " + warning));
                } catch (ConfigLoadException failure) {
                    String message = String.valueOf(failure.getMessage());
                    problems.add(message.startsWith(ShopFile.NAME) ? message : ShopFile.NAME + ": " + message);
                }
                try {
                    TinkererFile read = TinkererFile.read(tinkererYaml.load(), TinkererFile.NAME);
                    read.warnings(tinkererWarnings(read), chancesOnDisk)
                        .forEach(warning -> problems.add(TinkererFile.NAME + ": " + warning));
                } catch (ConfigLoadException failure) {
                    if (failure.problems().isEmpty()) {
                        problems.add(String.valueOf(failure.getMessage()));
                    } else {
                        failure.problems().forEach(problem ->
                            problems.add(TinkererFile.NAME + ": " + problem.message()));
                    }
                }
                try {
                    InfoFile.read(infoYaml.load(), InfoFile.NAME, catalog.groups().ids(), ShopLayouts.ITEM)
                        .warnings().forEach(warning -> problems.add(InfoFile.NAME + ": " + warning));
                } catch (ConfigLoadException failure) {
                    String message = String.valueOf(failure.getMessage());
                    problems.add(message.startsWith(InfoFile.NAME) ? message : InfoFile.NAME + ": " + message);
                }
                try {
                    HeadsFile.read(headsYaml.load(), HeadsFile.NAME, ServerNames.entityTypes()).warnings()
                        .forEach(warning -> problems.add(HeadsFile.NAME + ": " + warning));
                } catch (ConfigLoadException failure) {
                    String message = String.valueOf(failure.getMessage());
                    problems.add(message.startsWith(HeadsFile.NAME) ? message : HeadsFile.NAME + ": " + message);
                }
                try {
                    KitsFile.read(kitsYaml.load(), KitsFile.NAME, ShopLayouts.ITEM);
                } catch (ConfigLoadException failure) {
                    String message = String.valueOf(failure.getMessage());
                    problems.add(message.startsWith(KitsFile.NAME) ? message : KitsFile.NAME + ": " + message);
                }
                return problems;
            }, () -> {
                boolean allowedBefore = protection.allowIgnoresRegions();
                boolean settingsLoaded = settings.reload();
                if (!allowedBefore && protection.allowIgnoresRegions()) {
                    getLogger().warning(ALLOW_WARNING);
                }
                boolean catalogLoaded = catalog.reload();
                if (settingsLoaded || catalogLoaded) {
                    acquisitionWarnings(settings.get().acquisition(), catalog.categories().ids(),
                        catalog.enchantments(), materials.items()).forEach(getLogger()::warning);
                }
                boolean kitsLoaded = kitStore.reload();
                messages.reload();
                boolean shopLoaded = shopFile.reload();
                boolean tinkererLoaded = tinkererFile.reload();
                if (tinkererLoaded) {
                    tinkererWarnings(tinkererFile.get())
                        .forEach(warning -> getLogger().warning(TinkererFile.NAME + ": " + warning));
                }
                tinkererRates.get().dustWarning()
                    .ifPresent(warning -> getLogger().warning(TinkererFile.NAME + ": " + warning));
                boolean infoLoaded = infoFile.reload();
                boolean kitMenuLoaded = kitsFile.reload();
                boolean headsLoaded = headsFile.reload();
                if (headsLoaded) {
                    headsFile.get().warnings()
                        .forEach(warning -> getLogger().warning(HeadsFile.NAME + ": " + warning));
                }
                if (shopLoaded || infoLoaded || kitMenuLoaded) {
                    try {
                        shopMenus.reload(layouts());
                        shopFile.get().warnings()
                            .forEach(warning -> getLogger().warning(ShopFile.NAME + ": " + warning));
                        infoFile.get().warnings()
                            .forEach(warning -> getLogger().warning(InfoFile.NAME + ": " + warning));
                    } catch (IllegalArgumentException failure) {
                        getLogger().warning(ShopFile.NAME + ", " + InfoFile.NAME + " and " + KitsFile.NAME
                            + " are not applied, and the menus keep their last layouts: " + failure.getMessage());
                        shopLoaded = false;
                        infoLoaded = false;
                        kitMenuLoaded = false;
                    }
                }
                getServer().getOnlinePlayers().forEach(player ->
                    shopMenus.session(player.getUniqueId()).ifPresent(shopMenus::rerenderLater));
                getServer().getOnlinePlayers().forEach(player ->
                    scheduler.entity(player, () -> bookLore.own(player)));
                wornSweep.run();
                summons.dismissWhere(id -> catalog.enchantments().find(id).filter(EnchantmentDefinition::enabled)
                    .isEmpty(), Allies.Removal.RELOAD);
                recipeListener.request();
                if (!settings.get().economy().equals(money)) {
                    getLogger().warning("The economy settings are read when the server starts. Restart the server to"
                        + " put the new ones in effect.");
                }
                return settingsLoaded && catalogLoaded && kitsLoaded && shopLoaded && tinkererLoaded && infoLoaded
                    && kitMenuLoaded && headsLoaded;
            }, new GlintworkCommand.Tools(equipment, pipeline, GlintworkPlugin::denied, this::writeDiagnostics,
                standby::active, reviews, shop::open, tinkererMenu::open, player -> infoMenu.open(player, null),
                blacksmith::open, importers, imports, permissions, grants, ceFinalize, getServer()::getConsoleSender,
                zone, kitStore::withdrawn, kitDesk, kitsMenu::open, definitionsMenu::open));
        command.register(this);
        new CeCommands(command.targets(), new CeNames(aliases)).register(this,
            () -> settings.get().imports().ceAliases() && !standby.active(), getLogger()::info);
        intervalStats = new IntervalStats();
        IntervalTasks tasks = intervalTasks = new IntervalTasks(scheduler, equipment, pipeline, standby::active,
            intervalStats, errors::report);
        worn = new WornState(equipment, types.passives(), deny, wornDenials, tasks);
        worn.watch(keeper);
        wornSweep = new WornSweep(worn, scheduler, getServer());
        worn.standDown(standby::active);
        pipeline.standDown(standby::active);
        items.standDown(standby::active);
        detectStandby();
        if (ceMirror.finalized()) {
            sweeps.start();
            sweeps.all();
        }
        getServer().getPluginManager().registerEvents(new Listener() {
            @EventHandler
            public void onPlugin(PluginEnableEvent event) {
                detectStandby();
            }

            @EventHandler
            public void onLoad(ServerLoadEvent event) {
                detectStandby();
            }
        }, this);
        getServer().getPluginManager().registerEvents(new WornListener(worn, pipeline, equipment, scheduler,
            () -> settings.get().engine().mobs(), standby::active), this);
        wornRecheck = scheduler.repeatingGlobal(wornSweep::recheck, WornSweep.RECHECK, WornSweep.RECHECK);
        wornSweep.atEnable();
        summons.sweep();

        Set<String> shipped = Catalog.shippedIds(this::getResource);
        MetricsBuilder builder = new MetricsBuilder(this, errors, settings.get().metrics())
            .addChart(MetricChart.number("enchantments", () -> catalog.enchantments().size()))
            .addChart(MetricChart.number("custom_enchantments", () ->
                (int) catalog.enchantments().ids().stream().filter(id -> !shipped.contains(id)).count()))
            .addChart(MetricChart.counter("activations", () -> pipeline.stats().totals().values().stream()
                .mapToLong(EngineStats.Totals::fired).sum()))
            .addChart(MetricChart.counter("books_applied", books::applied))
            .addChart(MetricChart.bool("per_player_locale", messages::perPlayer));
        if (BSTATS_ID > 0) {
            builder.bStats(BSTATS_ID);
        }
        if (!FASTSTATS_TOKEN.isEmpty()) {
            builder.fastStats(FASTSTATS_TOKEN);
        }
        Metrics started = metrics = builder.start();
        // start() replaces the target installed above, or clears it when metrics are off.
        errors.install((source, error) -> {
            getLogger().log(Level.WARNING, "Handled error in " + source, error);
            started.report(source, error);
        }, (source, error) -> {
            getLogger().log(Level.SEVERE, "Unhandled error in " + source, error);
            started.reportUnhandled(source, error);
        });
        String version = getPluginMeta().getVersion();
        GlintworkService api = service = new GlintworkService(version, items, enchanter, catalog::enchantments,
            books::name, books::description, standby::active, deny, () -> settings.get().engine().mobs(),
            EquipmentReader::natural, Threads.of(getServer()), relationProvider, getLogger()::info,
            (message, failure) -> getLogger().log(Level.WARNING, message, failure));
        getServer().getServicesManager().register(Glintwork.class, api, this, ServicePriority.Normal);
        // A task asked while Glintwork itself disables never runs; close() removes every source then.
        getServer().getPluginManager().registerEvents(new ServiceListener(api, scheduler::global), this);
    }

    /** The layout of each menu, from the menu files in effect. Taffy replaces every layout at a reload. */
    private Map<String, MenuLayout> layouts() {
        return Map.ofEntries(Map.entry(ShopKind.MENU, ShopLayouts.layout(shopFile.get())),
            Map.entry(ScramblerKind.MENU, ScramblerMenu.layout()), Map.entry(TinkererKind.MENU, TinkererMenu.layout()),
            Map.entry(InfoKind.MENU, InfoLayouts.layout(infoFile.get())),
            Map.entry(BlacksmithKind.MENU, BlacksmithMenu.layout()),
            Map.entry(ShopItemsKind.MENU, ShopItemsMenu.layout(shopFile.get())),
            Map.entry(KitsKind.MENU, KitsLayouts.list(kitsFile.holder().get())),
            Map.entry(KitPreviewKind.MENU, KitsLayouts.preview(kitsFile.holder().get())),
            Map.entry(DefinitionsKind.MENU, DefinitionsMenu.layout()),
            Map.entry(DefinitionFileKind.MENU, DefinitionFileMenu.layout()),
            Map.entry(DefinitionEditKind.MENU, DefinitionEditMenu.layout()));
    }

    /** The text of the file {@code name} of the plugin jar. */
    private String shipped(String name) throws ConfigLoadException {
        try (InputStream in = getResource(name)) {
            if (in == null) {
                throw new ConfigLoadException(name + " is missing from the plugin jar");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new ConfigLoadException(name + " of the plugin jar could not be read: " + failure.getMessage(),
                failure);
        }
    }

    private LostBookOpen.Holder<ItemStack> holder(Player player) {
        return new LostBookOpen.Holder<>(player.getUniqueId(), player.getName(), new BukkitSlots(player, stackText));
    }

    /** The warnings for the enchantments {@code file} names that neither Glintwork nor the server has. */
    private List<String> tinkererWarnings(TinkererFile file) {
        Set<String> server = RegistryAccess.registryAccess().getRegistry(RegistryKey.ENCHANTMENT).keyStream()
            .map(NamespacedKey::asString).collect(Collectors.toSet());
        return file.unknownEnchantments(catalog.enchantments().ids(), server);
    }

    /**
     * The player named {@code name}: the one online with exactly that name, else the one the server remembers
     * under it. Asks no other server, so a name this server has not seen gives nothing.
     */
    private Optional<KitDesk.Person> person(String name) {
        Player online = getServer().getPlayerExact(name);
        if (online != null) {
            return Optional.of(new KitDesk.Person(online.getUniqueId(), online.getName()));
        }
        OfflinePlayer cached = getServer().getOfflinePlayerIfCached(name);
        return cached == null ? Optional.empty()
            : Optional.of(new KitDesk.Person(cached.getUniqueId(), cached.getName() == null ? name
                : cached.getName()));
    }

    /**
     * The error and warning lines of the enchantment files and the kit files as they now read. The kits are checked
     * against the enchantments and the item groups a reload would leave in effect.
     *
     * @param checked what {@link Catalog#check()} read of the enchantment, group and category files
     * @param limits the rules of {@code config.yml} the kits are checked against
     */
    private static List<String> fileProblems(Catalog.Checked checked, @Nullable KitStore kits,
                                             EnchantSettings limits) {
        List<String> problems = new ArrayList<>(checked.lines());
        if (kits != null) {
            problems.addAll(kits.validate(new Eligibility(checked::enchantments, checked::groups, () -> limits,
                line -> { })));
        }
        return problems;
    }

    /**
     * The warnings of the vanilla sources of {@code acquisition} that are on, as {@code config.yml} lines, judged
     * against {@code categories} and {@code enchantments} of one view: the catalog in effect, or the files on disk,
     * and against the item ids {@code items} of the server.
     */
    private static List<String> acquisitionWarnings(AcquisitionSettings acquisition, Set<String> categories,
                                                    EnchantmentRegistry enchantments, Collection<String> items) {
        return acquisition.warnings(categories, AcquisitionDraw.offers(categories, enchantments), items).stream()
            .map(line -> ConfigLoader.FILE_NAME + ": " + line).toList();
    }

    private static boolean denied(Player player, String id) {
        return player.isPermissionSet(DENY + id) && player.hasPermission(DENY + id);
    }

    /**
     * Counts the CrazyEnchantments items of the players online, each on the thread that owns the player. Players
     * not counted within two seconds are left out of the count.
     */
    private CompletableFuture<CeItemSample> ceItems(CeItemFormat format, ItemData data) {
        List<Player> players = List.copyOf(getServer().getOnlinePlayers());
        CeItemSample.Counter counter = new CeItemSample.Counter(players.size());
        for (Player player : players) {
            scheduler.entity(player, () -> {
                int enchanted = 0;
                int tokens = 0;
                try {
                    for (ItemStack item : player.getInventory().getContents()) {
                        if (item == null || item.isEmpty()) {
                            continue;
                        }
                        switch (CeItemSample.kind(format, data, item.getPersistentDataContainer())) {
                            case ENCHANTED -> enchanted++;
                            case TOKEN -> tokens++;
                            case NONE -> { }
                        }
                    }
                } catch (RuntimeException failure) {
                    counter.gone();
                    return;
                }
                counter.player(enchanted, tokens);
            }, counter::gone);
        }
        return counter.result().orTimeout(2, TimeUnit.SECONDS).exceptionally(late -> counter.partial());
    }

    private CompletableFuture<Path> writeDiagnostics() {
        Path folder = getDataFolder().toPath();
        DiagnosticReport report = DiagnosticReport.builder(this, scheduler.mode())
            .section("Enchantments", () -> List.of(
                new DiagnosticReport.Line("Loaded", Integer.toString(catalog.enchantments().size())),
                new DiagnosticReport.Line("Switched off", Long.toString(catalog.enchantments().all().stream()
                    .filter(definition -> !definition.enabled()).count())),
                new DiagnosticReport.Line("Item groups", Integer.toString(catalog.groups().ids().size())),
                new DiagnosticReport.Line("Categories", Integer.toString(catalog.categories().ids().size()))))
            .section("File errors", () -> {
                List<String> problems = fileProblems(catalog.check(), kits, settings.get().enchant());
                return problems.isEmpty() ? List.of(DiagnosticReport.Line.of("None"))
                    : problems.stream().limit(DiagnosticReport.MAX_LINES).map(DiagnosticReport.Line::of).toList();
            })
            .section("Hooks", () -> {
                List<DiagnosticReport.Line> hooks = new ArrayList<>();
                hooks.add(new DiagnosticReport.Line(CeStandby.PLUGIN,
                    getServer().getPluginManager().getPlugin(CeStandby.PLUGIN) == null ? "absent" : "present"));
                hooks.add(new DiagnosticReport.Line("Standby", standby.active() ? "yes" : "no"));
                hooks.add(new DiagnosticReport.Line("CrazyEnchantments item data kept in step",
                    mirror != null && mirror.active() ? "yes" : "no"));
                hooks.addAll(ceSweepStats.lines(mirror != null && mirror.finalized()));
                hooks.add(new DiagnosticReport.Line("Economy", economy.status().line()));
                hooks.add(new DiagnosticReport.Line("Transactions to review",
                    Integer.toString(reviews.open().size())));
                return hooks;
            })
            .section("Kits", () -> {
                List<DiagnosticReport.Line> lines = new ArrayList<>();
                KitStore kitFiles = kits;
                if (kitFiles != null) {
                    lines.addAll(kitFiles.diagnostics());
                }
                SqlKitCooldowns cooldowns = kitCooldowns;
                if (cooldowns == null) {
                    lines.add(DiagnosticReport.Line.of("Cooldowns not started"));
                } else {
                    lines.addAll(cooldowns.diagnostics());
                }
                return lines;
            })
            .section("Acquisition", acquisitionStats::lines)
            .section("Protection", protection::lines)
            .section("Relations", relationProvider::lines)
            .section("Mining", mining::lines)
            .section("Drops", () -> dropStats.lines(furnaceRecipes::size))
            .section("Farming", farming::lines)
            .section("Projectiles", projectiles::lines)
            .section("Combat", this::combatLines)
            .section("Movement and auras", this::movementLines)
            .section("Ally summons", () -> AllyLines.of(allies, allyStats))
            .section("Metrics", () -> metrics == null
                ? List.of(DiagnosticReport.Line.of("Not started")) : metrics.diagnostics())
            .section("Engine", () -> {
                List<DiagnosticReport.Line> lines = new ArrayList<>();
                lines.add(new DiagnosticReport.Line("Tracked actors", Integer.toString(pipeline.tracked())));
                lines.add(new DiagnosticReport.Line("Actors with a trace", Integer.toString(pipeline.trace().actors())));
                lines.add(new DiagnosticReport.Line("Generated events passed over",
                    Long.toString(pipeline.passedOver())));
                lines.add(new DiagnosticReport.Line("Held events open", Long.toString(triggerListener.held())));
                lines.add(new DiagnosticReport.Line("Held activations never settled",
                    Long.toString(pipeline.abandoned())));
                ScheduledTask recheck = wornRecheck;
                lines.add(new DiagnosticReport.Line("Worn deny check", recheck != null && !recheck.isCancelled()
                    ? "every " + WornSweep.RECHECK.toSeconds() + " s" : "not running"));
                lines.add(new DiagnosticReport.Line("Worn deny sweeps run", Long.toString(wornSweep.rechecks())));
                lines.add(new DiagnosticReport.Line("Players watched for a deny change",
                    Integer.toString(wornDenials.watched())));
                lines.add(new DiagnosticReport.Line("Worn enchantments withheld by deny",
                    Integer.toString(wornDenials.withheld())));
                lines.add(new DiagnosticReport.Line("Deny changes found", Long.toString(wornDenials.found())));
                pipeline.stats().totals().forEach((trigger, totals) -> lines.add(new DiagnosticReport.Line(trigger,
                    totals.attempts() + " attempts, " + totals.fired() + " fired, " + totals.unchanged()
                        + " unchanged, " + totals.cancelled() + " cancelled, " + totals.nanos() / 1_000_000
                        + " ms")));
                return lines;
            })
            .build();
        KitStore kitFiles = kits;
        return DiagnosticFile.builder(this, report)
            .config(List.of(folder.resolve("config.yml"), folder.resolve("groups.yml"), folder.resolve("categories.yml"),
                folder.resolve(ShopFile.NAME), folder.resolve(TinkererFile.NAME), folder.resolve(InfoFile.NAME),
                folder.resolve(KitsFile.NAME),
                folder.resolve(HeadsFile.NAME), folder.resolve(TransactionLog.FILE_NAME)))
            .config(kitFiles == null ? List.of() : kitFiles.files())
            .log(recentLog).write(scheduler);
    }

    /** The lines of the Combat section of the diagnostics: deaths, hits on players and rage. */
    private List<DiagnosticReport.Line> combatLines() {
        RageStore store = rages;
        BukkitRageView bars = rageView;
        if (store == null) {
            return List.of();
        }
        return CombatLines.of(deathStats, pvp, store, bars == null ? () -> 0 : bars::bars);
    }

    /** The lines of the Movement and auras section of the diagnostics: interval tasks, repairs, auras and flight. */
    private List<DiagnosticReport.Line> movementLines() {
        IntervalTasks tasks = intervalTasks;
        FlightKeeper keeper = flightKeeper;
        return MovementLines.of(intervalStats, tasks == null ? () -> 0 : tasks::live, repairStats, auraStats,
            flightStats, keeper == null ? () -> 0 : keeper::live);
    }

    /** Whether the enchantment {@code id} gives flight under the interval trigger. */
    private boolean flies(String id) {
        return catalog.enchantments().find(id).map(definition -> definition.bindings(BuiltInTriggers.INTERVAL)
            .stream().anyMatch(binding -> binding.effects().stream().anyMatch(use -> Flight.ID.equals(use.type()))))
            .orElse(false);
    }

    private void nextTick(Location location, Runnable task) {
        scheduler.delayedRegion(location, task, Duration.ofMillis(50));
    }

    /** The line {@code key} in the language of {@code player} with {@code tags}, or {@code null} when it is empty. */
    private @Nullable Component rageLine(Player player, String key, Map<String, String> tags) {
        if (messages.template(player.locale(), key).isBlank()) {
            return null;
        }
        return messages.render(player.locale(), key, tags.entrySet().stream()
            .map(tag -> Placeholder.unparsed(tag.getKey(), tag.getValue())).toArray(TagResolver[]::new));
    }

    @Override
    public void onDisable() {
        IntervalTasks tasks = intervalTasks;
        if (tasks != null) {
            tasks.close();
        }
        CeSweeps sweeps = ceSweeps;
        if (sweeps != null) {
            sweeps.close();
        }
        if (webs != null) {
            Shutdown.closeQuietly("remove the webs", webs::close, getLogger(), errors);
        }
        BukkitAllies summons = allyServer;
        if (summons != null) {
            Shutdown.closeQuietly("remove the allies", summons::close, getLogger(), errors);
        }
        if (worn != null && scheduler != null && scheduler.mode() != Scheduler.Mode.FOLIA) {
            getServer().getOnlinePlayers().forEach(worn::clear);
        }
        GlintworkService api = service;
        if (api != null) {
            api.close();
        }
        getServer().getServicesManager().unregisterAll(this);
        if (recentLog != null) {
            recentLog.close();
        }
        if (recipeGuard != null) {
            recipeGuard.close();
        }
        if (metrics != null) {
            metrics.shutdown();
        }
        if (menus != null) {
            Shutdown.closeQuietly("close the menus", menus::shutdown, getLogger(), errors);
        }
        if (economy != null) {
            Shutdown.closeQuietly("stop watching the economy", economy::close, getLogger(), errors);
        }
        BukkitRageView bars = rageView;
        if (bars != null && scheduler != null && scheduler.mode() != Scheduler.Mode.FOLIA) {
            Shutdown.closeQuietly("hide the rage bars", () -> bars.close(getServer().getOnlinePlayers()), getLogger(),
                errors);
        }
        if (rages != null) {
            rages.clear();
        }
        if (scheduler != null) {
            Shutdown.closeQuietly("stop the scheduled tasks", scheduler::close, getLogger(), errors);
        }
        SqlKitCooldowns cooldowns = kitCooldowns;
        if (cooldowns != null) {
            Shutdown.closeQuietly("close the kit cooldowns", () -> cooldowns.close(Duration.ofSeconds(10)),
                getLogger(), errors);
        }
    }
}
