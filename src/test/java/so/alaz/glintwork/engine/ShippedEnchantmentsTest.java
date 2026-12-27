package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.assertj.core.groups.Tuple.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.atLeast;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.lang.reflect.Method;
import java.util.function.Consumer;
import java.util.function.DoubleUnaryOperator;
import java.util.random.RandomGenerator;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.mockito.ArgumentCaptor;
import org.mockito.MockedStatic;
import so.alaz.glintwork.config.HeadsFile;
import so.alaz.glintwork.config.ProtectionSettings;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.drop.CatchEffects;
import so.alaz.glintwork.drop.DeathEffects;
import so.alaz.glintwork.drop.DeathStats;
import so.alaz.glintwork.drop.DropEffects;
import so.alaz.glintwork.drop.DropStats;
import so.alaz.glintwork.drop.FakeBreakXp;
import so.alaz.glintwork.drop.HeadTable;
import so.alaz.glintwork.drop.PendingXp;
import so.alaz.glintwork.drop.bukkit.BukkitDrops;
import so.alaz.glintwork.drop.bukkit.PendingXpListener;
import so.alaz.glintwork.engine.bukkit.BukkitDeaths;
import so.alaz.glintwork.engine.bukkit.CopiedData;
import so.alaz.glintwork.engine.bukkit.EquipmentReader;
import so.alaz.glintwork.engine.bukkit.Extras;
import so.alaz.glintwork.engine.bukkit.FriendTrace;
import so.alaz.glintwork.engine.bukkit.TriggerListener;
import so.alaz.glintwork.hook.ProbeCache;
import so.alaz.glintwork.hook.ProtectionCheck;
import so.alaz.glintwork.hook.RegionSource;
import so.alaz.glintwork.hook.VanillaRules;
import so.alaz.glintwork.item.ForeignFormat;
import so.alaz.glintwork.item.ItemAccess;
import so.alaz.glintwork.item.ItemData;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.ItemView;
import so.alaz.glintwork.item.MemoryData;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.glintwork.mechanic.Allies;
import so.alaz.glintwork.mechanic.AllyGuard;
import so.alaz.glintwork.mechanic.AllyStats;
import so.alaz.glintwork.mechanic.AuraEffects;
import so.alaz.glintwork.mechanic.AuraPotion;
import so.alaz.glintwork.mechanic.AuraStats;
import so.alaz.glintwork.mechanic.BlockEffect;
import so.alaz.glintwork.mechanic.FakeAllyServer;
import so.alaz.glintwork.mechanic.FakeFarm;
import so.alaz.glintwork.mechanic.FakeFlight;
import so.alaz.glintwork.mechanic.FakePvp;
import so.alaz.glintwork.mechanic.FakeRageView;
import so.alaz.glintwork.mechanic.FakeRepair;
import so.alaz.glintwork.mechanic.FakeVolleys;
import so.alaz.glintwork.mechanic.FakeWebs;
import so.alaz.glintwork.mechanic.FakeWorld;
import so.alaz.glintwork.mechanic.FarmEffect;
import so.alaz.glintwork.mechanic.FarmEffects;
import so.alaz.glintwork.mechanic.FarmStats;
import so.alaz.glintwork.mechanic.FlightEffects;
import so.alaz.glintwork.mechanic.FlightKeeper;
import so.alaz.glintwork.mechanic.FlightStats;
import so.alaz.glintwork.mechanic.FlightView;
import so.alaz.glintwork.mechanic.MiningEffects;
import so.alaz.glintwork.mechanic.MiningLimit;
import so.alaz.glintwork.mechanic.MiningStats;
import so.alaz.glintwork.mechanic.MultiArrow;
import so.alaz.glintwork.mechanic.Pos;
import so.alaz.glintwork.mechanic.ProjectileEffects;
import so.alaz.glintwork.mechanic.PvpEffects;
import so.alaz.glintwork.mechanic.PvpStats;
import so.alaz.glintwork.mechanic.RageEffects;
import so.alaz.glintwork.mechanic.RageStore;
import so.alaz.glintwork.mechanic.RepairEffects;
import so.alaz.glintwork.mechanic.RepairStats;
import so.alaz.glintwork.mechanic.StickyWeb;
import so.alaz.glintwork.mechanic.Summon;
import so.alaz.glintwork.mechanic.SummonEffects;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;

/** The enchantment files inside the plugin jar, read with the built-in types. */
class ShippedEnchantmentsTest {

    /** The ids of the categories of the shipped {@code categories.yml}. */
    private static final Set<String> CATEGORIES = Set.of("common", "rare", "legendary", "mythical", "glintwork");
    /** The ids of the shipped enchantments of the category {@code glintwork}. */
    private static final List<String> ORIGINALS = List.of("allure", "blackout", "blood_pact", "cure", "double_catch",
        "ender_bane", "extinguish", "frenzy", "glass_breaker", "iron_stance", "last_stand", "lucky_catch",
        "nether_bane", "nightfall", "spiked_hook", "tremor", "updraft");

    private final RecordingHost host = new RecordingHost();
    private final RecordingProtection protection = new RecordingProtection(host);
    private final EngineTypes types = EngineTypes.empty();
    private final List<String> errors = new ArrayList<>();
    private final long[] clock = {0};
    private final LivingEntity self = Fakes.living("self");
    private final LivingEntity victim = Fakes.living("victim");
    private final LivingEntity attacker = Fakes.living("attacker");
    private final Player bob = Fakes.player("bob");
    /** A player who is no friend of anyone, whom the auras reach. */
    private final Player foe = Fakes.player("foe");
    /** The player who wears the ally enchantments: only players summon allies. */
    private final Player wearer = Fakes.player("wearer");
    private final AllyStats allyStats = new AllyStats();
    private final Allies allies = new Allies(() -> clock[0], allyStats);
    /** The server the ally enchantments summon through; it writes its calls down with the calls of the host. */
    private final FakeAllyServer allyServer = new FakeAllyServer(host.calls);
    /** How many targets one activation may reach. */
    private int targets = 8;
    /** The names of the entities every actor counts as friends; while it is empty, no relation source is on. */
    private final Set<String> friends = new HashSet<>();
    /** The relations the built-in types read: each entity {@link #friends} names is a friend of every other. */
    private final Relations relations = new Relations() {
        @Override
        public Relation between(LivingEntity actor, LivingEntity other) {
            return !other.equals(actor) && friends.contains(other.getName()) ? Relation.FRIENDLY : Relation.NEUTRAL;
        }

        @Override
        public @Nullable String friendless(LivingEntity actor) {
            return friends.isEmpty() ? NO_SOURCE : null;
        }
    };
    private final EnchantmentRegistry registry;
    private final Pipeline pipeline;
    private final List<String> described = new ArrayList<>();
    private final Player miner = Fakes.player("miner");
    @Test
    void wingsLetsTheWearerFlyAndTakesAwayOnlyTheFlightItGave() {
        List<Held> boots = List.of(held("wings", 1, Slot.FEET));

        assertThat(check(wearer, boots, STILL)).containsExactly("near wearer 25.0", "lift wearer");
        assertThat(protection.asked).singleElement().asString().startsWith("allow_flight wearer at");
        assertThat(checks(wearer)).extracting(Attempt::outcome).containsExactly(Attempt.Outcome.FIRED);
        assertThat(checkAgain(wearer, boots, STILL)).containsExactly("near wearer 25.0");
        assertThat(checks(wearer)).extracting(Attempt::outcome).containsExactly(Attempt.Outcome.UNCHANGED);
        assertThat(flight.markers).containsEntry("wearer", FlightKeeper.GRANTED);

        flight.mayFly.add("bob");
        assertThat(check(bob, boots, STILL)).isEmpty();
        assertThat(flight.mayFly).contains("bob");
    }

    private final FakeBreakXp xp = new FakeBreakXp();
    private final DropStats dropStats = new DropStats();
    private final PendingXp heldXp = new PendingXp(dropStats);
    private final ProjectileStats projectiles = new ProjectileStats();
    private final FakeVolleys volleys = new FakeVolleys();
    private final FakeWebs webs = new FakeWebs();
    private final RageStore rages = new RageStore(() -> 0L);
    /** What rage showed, kept apart from the calls of {@link #host}. */
    private final FakeRageView rageView = new FakeRageView();
    /** The items each entity wears and holds for the repair types; repairs are written to the calls of the host. */
    private final FakeRepair repair = new FakeRepair(host.calls);
    /** The flight of each player for the flight types; lifts and grounds are written to the calls of the host. */
    private final FakeFlight flight = new FakeFlight(host.calls);
    /** The world the mining effects read. */
    private final FakeWorld miningWorld = new FakeWorld();
    /** The block groups the mining effects read: none until a test sets them. */
    private ItemGroups miningGroups = ItemGroups.EMPTY;
    /** The groups of the shipped {@code groups.yml}. */
    private final ItemGroups jarGroups;

    ShippedEnchantmentsTest() throws Exception {
        host.beneficial.addAll(ShippedTypes.BENEFICIAL);
        Names names = new Names(() -> ShippedTypes.POTIONS, () -> List.of("zombie", "player"),
            () -> List.of("entity.generic.explode", "entity.generic.extinguish_fire", "item.firecharge.use"),
            () -> List.of("explosion"),
            () -> List.of("entity_attack", "entity_sweep_attack", "fall", "fire_tick", "projectile"),
            () -> groups("groups"), () -> ShippedTypes.BLOCK_GROUPS, () -> groups(ItemGroups.ENTITY_GROUPS),
            () -> new TestMaterials().items());
        BuiltInTriggers.register(types.triggers());
        BuiltInPassives.register(types.passives(), names.potions(), () -> List.of("max_health"));
        BuiltInTargets.register(types.targets());
        BuiltInEffects.register(types, host, names, protection, relations, projectiles);
        BuiltInConditions.register(types, host, names, relations);
        BuiltInState.register(types, new Marks(() -> clock[0]), host);
        MiningEffects.register(types, names, new BlockEffect.Context(protection, miningWorld,
            () -> miningGroups, new MiningLimit(() -> 64, () -> 0L), new MiningStats()));
        FakeWorld world = new FakeWorld();
        FarmStats farming = new FarmStats();
        FarmEffects.register(types, names, new FarmEffect.Context(protection, world, new FakeFarm(world),
            () -> ItemGroups.EMPTY, new MiningLimit(() -> 64, () -> 0L), farming), new BlockEffect.Context(protection,
            world, () -> ItemGroups.EMPTY, new MiningLimit(() -> 64, () -> 0L), farming.harvests()));
        ProjectileEffects.register(types, new ProjectileEffects.Context(volleys, webs.placer(), webs,
            webs.ledger(projectiles), projectiles));
        RandomGenerator scripted = new RandomGenerator() {
            @Override
            public long nextLong() {
                return 0;
            }

            @Override
            public int nextInt(int bound) {
                return bound - 1;
            }
        };
        DropEffects.register(types, scripted, dropStats, heldXp, xp);
        CatchEffects.register(types, names);
        YamlConfiguration headsYaml = new YamlConfiguration();
        headsYaml.loadFromString(text("/" + HeadsFile.NAME));
        HeadTable heads = HeadsFile.read(headsYaml, HeadsFile.NAME,
            headsYaml.getConfigurationSection("heads").getKeys(false)).table();
        DeathEffects.register(types, scripted, () -> heads);
        YamlConfiguration groupsYaml = new YamlConfiguration();
        groupsYaml.loadFromString(text("/groups.yml"));
        jarGroups = ItemGroups.read(groupsYaml, "groups.yml", new TestMaterials());
        entityGroupsOf(jarGroups);
        PvpEffects.register(types, names, new PvpEffects.Context(new FakePvp(host.calls), () -> jarGroups, scripted,
            new PvpStats()));
        RageEffects.register(types, new RageEffects.Context(host, rages, rageView, event -> true));
        RepairEffects.register(types, new RepairEffects.Context(repair, new RepairStats()));
        AuraEffects.register(types, names, new AuraEffects.Context(host, protection, relations, new AuraStats()));
        FlightEffects.register(types, new FlightKeeper(new FlightKeeper.Context(flight, host, relations, protection,
            FlightView.NONE, new FlightStats(), id -> true, () -> 0L)));
        SummonEffects.register(types, new SummonEffects.Context(host, protection,
            new AllyGuard(host, allies, relations, protection, id -> null), allies, allyServer,
            () -> new SummonEffects.Caps(16, 24), allyStats));
        DefinitionParser parser = new DefinitionParser(types,
            () -> new Vocabulary(groups("groups"), Set.of(), CATEGORIES, groups(ItemGroups.ENTITY_GROUPS)));
        List<EnchantmentDefinition> definitions = new ArrayList<>();
        for (String file : index()) {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(text("/enchantments/" + file));
            definitions.add(parser.parse(file.replace(".yml", ""), file, yaml).entry());
        }
        registry = EnchantmentRegistry.of(definitions);
        RandomGenerator alwaysPasses = () -> 0L;
        pipeline = new Pipeline(() -> registry, types, alwaysPasses, (actor, id) -> false,
            () -> new Budget(targets, 8), (source, error) -> errors.add(source + ": " + error), new ProjectileStats());
        pipeline.onForget(rages::forget);
    }

    /** The ids of the groups under {@code section} of the shipped {@code groups.yml}. */
    private static Set<String> groups(String section) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(text("/groups.yml"));
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
        return yaml.getConfigurationSection(section).getKeys(false);
    }

    /** Makes the entity groups of {@code groups} those the host answers {@code entityIn} from. */
    private void entityGroupsOf(ItemGroups groups) {
        host.entityGroups.clear();
        for (String group : groups.entityIds()) {
            for (String type : groups.entities(group)) {
                host.entityGroups.computeIfAbsent(type, key -> new HashSet<>()).add(group);
            }
        }
    }

    private static String text(String resource) throws Exception {
        try (InputStream stream = ShippedEnchantmentsTest.class.getResourceAsStream(resource)) {
            assertThat(stream).as(resource).isNotNull();
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static List<String> index() throws Exception {
        return text("/enchantments/index.txt").lines().filter(line -> !line.isBlank()).toList();
    }

    private Held worn(String id, int level) {
        return new Held(Slot.CHEST, StoredEnchant.of(ItemState.EMPTY.with(id, level), registry));
    }

    private List<String> fire(String id, int level, String trigger, Consumer<Activation> seed) {
        host.calls.clear();
        protection.asked.clear();
        pipeline.forget(self.getUniqueId());
        pipeline.fire(trigger, self, List.of(worn(id, level)), seed);
        assertThat(errors).isEmpty();
        return List.copyOf(host.calls);
    }

    private List<Attempt.Outcome> outcomes() {
        return pipeline.trace().of(self.getUniqueId()).stream().map(Attempt::outcome).toList();
    }

    @Test
    void theIndexNamesEveryFileOfTheFolder() throws Exception {
        Path folder = Path.of(ShippedEnchantmentsTest.class.getResource("/enchantments/index.txt").toURI()).getParent();
        try (Stream<Path> files = Files.list(folder)) {
            assertThat(index()).containsExactlyElementsOf(files.map(file -> file.getFileName().toString())
                .filter(name -> name.endsWith(".yml")).sorted().toList());
        }
    }

    @Test
    void everyEnchantmentHasANameInTheLanguageFile() throws Exception {
        YamlConfiguration lang = new YamlConfiguration();
        lang.loadFromString(text("/lang/en.yml"));

        assertThat(registry.ids()).isNotEmpty().allSatisfy(id ->
            assertThat(lang.getString("enchant." + id + ".name")).as(id).isNotBlank());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "glowing, 1, helmet, CRL, ,", "mermaid, 3, helmet, CRL, ,", "burnshield, 1, armor, CRL, ,",
        "overload, 5, armor, CRL, ,", "ninja, 2, armor, CRL, ,", "hulk, 2, armor, CRL, ,", "drunk, 3, armor, CRL, ,",
        "valor, 2, armor, CRL, ,", "cyborg, 1, armor, L, ,", "springs, 5, boots, CRL, ,", "gears, 3, boots, CRL, ,",
        "antigravity, 3, boots, CRL, ,", "haste, 3, tool, CRL, 100, 100", "oxygenate, 1, tool, CRL, 100, 100",
        "blast, 3, pickaxe, CRL, 100, 100", "veinminer, 6, pickaxe, CRL, 100, 100", "treefeller, 5, axe, CRL, 100, 100",
        "slowmo, 3, sword, CRL, 5, 15", "blindness, 2, sword, CRL, 5, 6", "viper, 3, sword, CRL, 10, 20",
        "disarmer, 3, sword, CRL, 5, 7", "disorder, 1, sword, CRL, 1, 1", "demonforged, 5, axe, CRL, 10, 30",
        "skillswipe, 5, sword, CRL, 5, 25", "rage, 3, sword, CRL, 100, 100",
        "confusion, 4, sword, CRL, 15, 30", "snare, 3, sword, CRL, 10, 16", "paralyze, 3, sword, CRL, 15, 25",
        "trap, 2, sword, CRL, 10, 15",
        "wither, 3, sword, CRL, 10, 16", "famished, 3, sword, R, 10, 20", "cursed, 3, axe, CRL, 10, 20",
        "dizzy, 3, axe, CRL, 10, 20", "battlecry, 5, axe, CRL, 10, 30", "venom, 5, bow|crossbow|trident, CRL, 10, 30",
        "icefreeze, 1, bow|crossbow|trident, CRL, 25, 25",
        "boom, 3, bow|crossbow|trident, CRL, 20, 40", "lightning, 1, bow|crossbow|trident, CRL, 25, 25",
        "multiarrow, 5, bow|crossbow, CRL, 25, 65", "sticky_shot, 3, bow|crossbow|trident, CRL, 10, 30",
        "doctor, 3, bow|crossbow|trident, CRL, 100, 100",
        "sniper, 2, bow|crossbow|trident, L, 25, 30", "lifesteal, 5, sword, CRL, 15, 35",
        "vampire, 5, sword, CRL, 5, 25", "headless, 5, sword, CRL, 10, 50", "decapitation, 5, axe, CRL, 10, 50",
        "inquisitive, 5, sword, CRL, 50, 100", "charge, 5, sword, CRL, 100, 100", "revenge, 1, sword, CRL, 100, 100",
        "nutrition, 3, sword, CRL, 15, 25", "execute, 5, sword, CRL, 100, 100", "lightweight, 3, sword, CRL, 15, 25",
        "feedme, 5, axe, CRL, 10, 30", "berserk, 3, axe, CRL, 10, 12", "blessed, 3, axe, CRL, 10, 20",
        "doubledamage, 3, sword, CRL, 5, 7", "fastturn, 2, sword, CRL, 5, 10", "rekt, 3, axe, CRL, 5, 7",
        "piercing, 3, bow|crossbow|trident, CRL, 5, 15", "fortify, 3, armor, CRL, 10, 20",
        "voodoo, 3, armor, CRL, 15, 25",
        "freeze, 2, armor, CRL, 10, 15", "paingiver, 4, armor, CRL, 10, 25", "smokebomb, 3, armor, CRL, 5, 15",
        "savior, 5, armor, CRL, 15, 35", "maneuver, 3, armor, M, 10, 20", "crouch, 3, armor, M, 10, 20",
        "systemreboot, 3, armor, M, 10, 20", "enlightened, 5, armor, CRL, 10, 30", "cactus, 3, armor, CRL, 25, 75",
        "molten, 5, armor, CRL, 10, 14", "insomnia, 1, armor, CRL, 10, 10", "stormcaller, 5, armor, CRL, 10, 30",
        "leadership, 5, armor, CRL, 10, 30", "recover, 1, armor, CRL, 100, 100",
        "nursery, 5, armor, CRL, 5, 25", "implants, 5, helmet, CRL, 5, 25",
        "hellforged, 4, damaged_items, CRL, 5, 20", "commander, 5, helmet, CRL, 100, 100",
        "angel, 5, armor, CRL, 100, 100", "blizzard, 1, armor, CRL, 100, 100",
        "intimidate, 2, armor, CRL, 100, 100", "acidrain, 3, armor, CRL, 5, 15", "sandstorm, 1, armor, CRL, 5, 5",
        "radiant, 3, armor, CRL, 100, 100",
        "guards, 3, armor, CRL, 100, 100",
        "tamer, 5, armor, CRL, 100, 100",
        "necromancer, 3, armor, CRL, 100, 100",
        "infestation, 2, armor, CRL, 100, 100",
        "beekeeper, 2, armor, CRL, 100, 100",
        "selfdestruct, 5, armor, CRL, 100, 100", "adrenaline, 3, boots, M, 15, 25",
        "obliterate, 3, sword, CRL, 15, 25", "pull, 3, bow|crossbow|trident, CRL, 25, 45",
        "shockwave, 3, armor, M, 10, 20",
        "rocket, 3, boots, CRL, 15, 25", "autosmelt, 5, pickaxe, CRL, 25, 100", "furnace, 1, pickaxe, CRL, 100, 100",
        "experience, 3, pickaxe, CRL, 25, 75", "telepathy, 1, tool, CRL, 100, 100",
        "harvester, 1, hoe, CRL, 100, 100", "tiller, 1, hoe, CRL, 100, 100", "planter, 1, hoe, CRL, 100, 100",
        "greenthumb, 3, hoe, CRL, 10, 30", "wings, 1, boots, CRL, 100, 100",
        "last_stand, 3, chestplate, G, 100, 100", "blood_pact, 3, helmet, G, 100, 100",
        "frenzy, 2, sword|axe, G, 100, 100", "blackout, 3, axe, G, 5, 9", "tremor, 3, mace, G, 100, 100",
        "updraft, 3, crossbow|trident, G, 10, 20", "lucky_catch, 3, fishing_rod, G, 100, 100",
        "spiked_hook, 3, fishing_rod, G, 100, 100", "glass_breaker, 1, pickaxe|axe, G, 100, 100",
        "ender_bane, 3, sword|axe, G, 100, 100", "nether_bane, 3, sword|axe, G, 100, 100",
        "allure, 3, sword|axe, G, 25, 45", "double_catch, 3, fishing_rod, G, 10, 30",
        "iron_stance, 2, leggings, G, 100, 100", "cure, 3, armor, G, 20, 40",
        "extinguish, 3, armor, G, 20, 50", "nightfall, 3, bow|crossbow|trident, G, 10, 20",
    })
    void eachFileCarriesTheDefaultLevelGroupCategoriesAndChance(String id, int max, String group, String categories,
                                                                Double atOne, Double atMax) {
        EnchantmentDefinition definition = registry.find(id).orElseThrow();
        described.add(id);

        assertThat(definition.maxLevel()).isEqualTo(max);
        assertThat(definition.groups()).containsExactlyInAnyOrder(group.split("\\|"));
        assertThat(definition.categories()).containsExactlyInAnyOrderElementsOf(switch (categories) {
            case "L" -> List.of("legendary");
            case "R" -> List.of("rare");
            case "M" -> List.of("mythical");
            case "G" -> List.of("glintwork");
            default -> List.of("common", "rare", "legendary");
        });
        if (atOne == null) {
            assertThat(definition.triggers()).isEmpty();
            assertThat(definition.passives()).isNotEmpty();
        } else {
            assertThat(definition.triggers().getFirst().chance().at(1)).isEqualTo(atOne);
            assertThat(definition.triggers().getFirst().chance().at(max)).isEqualTo(atMax);
        }
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "mermaid | 3 | {water_breathing=2}",
        "burnshield | 1 | {fire_resistance=0}",
        "ninja | 2 | {health_boost=1, speed=1}",
        "hulk | 2 | {resistance=1, slowness=1, strength=1}",
        "drunk | 3 | {mining_fatigue=2, slowness=2, strength=2}",
        "valor | 2 | {resistance=1}",
        "cyborg | 1 | {jump_boost=0, speed=0, strength=1}",
        "springs | 5 | {jump_boost=4}",
        "gears | 3 | {speed=2}",
        "antigravity | 3 | {jump_boost=4}",
        "insomnia | 1 | {mining_fatigue=0, nausea=0, slowness=0}",
    })
    void aPassiveGivesItsPotionEffectsWhileWorn(String id, int level, String potions) {
        assertThat(WornPlan.of(List.of(worn(id, level)), types.passives(), none -> false).potions())
            .hasToString(potions);
    }

    /** Fires the first trigger of {@code id} in a fight where every condition of a shipped file holds. */
    private String fight(String id, int level, String cause) {
        DamageBox damage = new DamageBox(10);
        List<String> calls = fire(id, level, registry.find(id).orElseThrow().triggers().getFirst().trigger(),
            activation -> activation.set(Keys.VICTIM, victim).set(Keys.ATTACKER, attacker).set(Keys.CAUSE, cause)
                .set(Keys.DAMAGE, damage));
        return String.join("; ", calls) + marks(damage);
    }

    /** What the effects did to the damage of a hit, as a suffix of the calls. */
    private static String marks(DamageBox damage) {
        return damage.cancelled() ? " #cancelled"
            : damage.changed() ? " #" + String.format(java.util.Locale.ROOT, "%.3f", damage.result()) : "";
    }

    /**
     * Fires the first trigger of {@code id} as {@link #fight} does, into a held hit whose damage lands as
     * {@code landed} gives it from the result of the box, settled cancelled or not.
     */
    private String heldFight(String id, int level, DoubleUnaryOperator landed, boolean cancelled) {
        return heldFight(id, level, "entity_attack", "hit", landed, cancelled);
    }

    /**
     * Fires the first trigger of {@code id} as {@link #heldFight(String, int, DoubleUnaryOperator, boolean)} does,
     * with the damage cause {@code cause}, into a held {@code event}, such as damage for a burn.
     */
    private String heldFight(String id, int level, String cause, String event, DoubleUnaryOperator landed,
                             boolean cancelled) {
        DamageBox damage = new DamageBox(10);
        host.calls.clear();
        protection.asked.clear();
        pipeline.forget(self.getUniqueId());
        Pending pending = pipeline.pending(event);
        pipeline.fire(registry.find(id).orElseThrow().triggers().getFirst().trigger(), self, List.of(worn(id, level)),
            pending, activation -> activation.set(Keys.VICTIM, victim).set(Keys.ATTACKER, attacker)
                .set(Keys.CAUSE, cause).set(Keys.DAMAGE, damage));
        damage.settle(landed.applyAsDouble(damage.result()));
        pending.settle(cancelled);
        assertThat(errors).isEmpty();
        return String.join("; ", host.calls) + marks(damage);
    }

    /** The rows of {@link #aTriggeredEnchantmentDoesWhatItsFileSays} whose enchantment answers a hit. */
    static Stream<Arguments> hitRows() {
        Method table = Arrays.stream(ShippedEnchantmentsTest.class.getDeclaredMethods())
            .filter(method -> method.getName().equals("aTriggeredEnchantmentDoesWhatItsFileSays")).findFirst()
            .orElseThrow();
        return Arrays.stream(table.getAnnotation(CsvSource.class).value()).map(row -> row.split("\\|", -1))
            .filter(cells -> !Set.of("haste", "oxygenate", "lucky_catch", "spiked_hook").contains(cells[0].strip()))
            .map(cells -> Arguments.of(cells[0].strip(), Integer.parseInt(cells[1].strip()),
                cells[2].strip().replace("'", "")));
    }

    /** What a shipped enchantment alone does on a hit another plugin cancels after the trigger. */
    private static final Map<String, String> ON_A_CANCELLED_HIT = Map.of("fastturn", " #13.333", "rekt", " #20.000",
        "piercing", " #20.000", "crouch", " #7.500", "maneuver", " #cancelled", "systemreboot",
        "heal self 1024.0 #cancelled", "blood_pact", " #11.500");

    private void everyConditionHolds() {
        host.sneaking.add("self");
        host.falls.put("self", 4.0);
        host.points.put("self", 4.0);
        host.health.put("victim", 20.0);
        host.types.put("victim", "player");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "haste | 3 | potion self haste 2 100",
        "oxygenate | 1 | potion self water_breathing 5 100",
        "slowmo | 3 | potion victim slowness 3 60",
        "blindness | 2 | potion victim blindness 1 60",
        "confusion | 4 | potion victim nausea 0 85",
        "snare | 3 | potion victim slowness 0 60; potion victim mining_fatigue 0 60",
        "paralyze | 3 | potion victim slowness 0 60; potion victim mining_fatigue 0 60; lightning at victim;"
            + " near victim 2.0",
        "trap | 2 | potion victim slowness 2 60",
        "wither | 3 | potion victim wither 2 40",
        "famished | 3 | potion victim hunger 1 200",
        "vampire | 5 | heal self 5.0",
        "nutrition | 3 | feed self 0 6.0",
        "execute | 5 | potion self strength 3 103",
        "lightweight | 3 | potion self haste 2 100",
        "fastturn | 2 | ' #13.333'",
        "cursed | 3 | potion victim mining_fatigue 1 240",
        "dizzy | 3 | potion victim nausea 0 240",
        "feedme | 5 | feed self 10 0.0",
        "berserk | 3 | potion self mining_fatigue 1 160; potion self strength 0 160",
        "blessed | 3 | cleanse self [blindness, nausea, hunger, poison, slowness, mining_fatigue, weakness, wither]",
        "rekt | 3 | ' #20.000'",
        "disarmer | 3 | disarm victim feet > 9",
        "disorder | 1 | shuffle victim 8 0 1 2 3 4 5 6 7",
        "demonforged | 5 | wear victim feet 25",
        "skillswipe | 5 | xp victim 160 > 151; xp self 0 > 9",
        "battlecry | 5 | near self 3.0",
        "icefreeze | 1 | potion victim slowness 1 100",
        "sniper | 2 | potion victim poison 1 100",
        "piercing | 3 | ' #20.000'",
        "pull | 3 | knock victim from self -3.0 0.0",
        "fortify | 3 | potion attacker weakness 3 100",
        "voodoo | 3 | potion attacker weakness 3 100",
        "freeze | 2 | potion attacker slowness 3 60",
        "paingiver | 4 | potion attacker poison 4 60",
        "smokebomb | 3 | potion attacker slowness 1 60; potion attacker blindness 0 60",
        "maneuver | 3 | ' #cancelled'",
        "crouch | 3 | ' #7.500'",
        "systemreboot | 3 | heal self 1024.0 #cancelled",
        "enlightened | 5 | heal self 5.0",
        "molten | 5 | ignite attacker 200",
        "insomnia | 1 | damage attacker 11.0 by self",
        "stormcaller | 5 | lightning at attacker; near attacker 2.0",
        "leadership | 5 | ''",
        "shockwave | 3 | knock attacker from self 2.0 1.25",
        "adrenaline | 3 | potion self speed 10 63",
        "last_stand | 3 | potion self resistance 1 120; potion self regeneration 1 120",
        "blood_pact | 3 | ' #11.500'",
        "blackout | 3 | potion victim darkness 0 100",
        "tremor | 3 | near victim 3.0",
        "updraft | 3 | potion victim levitation 1 30",
        "nightfall | 3 | potion victim darkness 0 100; message self action_bar <green>Nightfall <gray>darkens your"
            + " target {enchantment=nightfall, level=3, player=self, target=self}",
        "lucky_catch | 3 | potion self luck 2 600",
        "spiked_hook | 3 | potion victim poison 0 100",
    })
    void aTriggeredEnchantmentDoesWhatItsFileSays(String id, int level, String expected) {
        everyConditionHolds();

        assertThat(fight(id, level, "entity_attack")).isEqualTo(expected);
    }

    @Test
    void theExampleShipsSwitchedOffAndWorksOnceSwitchedOn() throws Exception {
        everyConditionHolds();
        host.health.put("self", 40.0);
        EnchantmentDefinition example = registry.find("example").orElseThrow();
        assertThat(example.enabled()).isFalse();
        assertThat(fight("example", 3, "entity_attack")).isEmpty();
        assertThat(WornPlan.of(List.of(worn("example", 3)), types.passives(), none -> false).isEmpty()).isTrue();

        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text("/enchantments/example.yml").replace("enabled: false", "enabled: true"));
        EnchantmentDefinition on = new DefinitionParser(types, () -> new Vocabulary(groups("groups"), Set.of(),
            CATEGORIES)).parse("example", "example.yml", yaml).entry();
        EnchantmentRegistry enabled = EnchantmentRegistry.of(List.of(on));
        Pipeline live = new Pipeline(() -> enabled, types, () -> 0L, (actor, id) -> false, () -> new Budget(8, 8),
            (source, error) -> errors.add(source + ": " + error), new ProjectileStats());
        Held held = new Held(Slot.CHEST, StoredEnchant.of(ItemState.EMPTY.with("example", 3), enabled));
        DamageBox damage = new DamageBox(10);
        Consumer<Activation> hit = activation -> activation.set(Keys.ATTACKER, attacker)
            .set(Keys.CAUSE, "entity_attack").set(Keys.DAMAGE, damage);
        host.calls.clear();
        live.fire("damage_taken", self, List.of(held), hit);
        live.fire("damage_taken", self, List.of(held), hit);

        assertThat(on.triggers().getFirst().chance().at(3)).isEqualTo(40);
        assertThat(damage.result()).isEqualTo(6);
        assertThat(host.calls).containsExactly("ignite attacker 80", "sound self item.firecharge.use 1.0 1.0",
            "message self action_bar <gold>Ember Ward <level> flares up"
                + " {enchantment=example, level=3, player=self, target=self}");
        assertThat(live.trace().of(self.getUniqueId())).extracting(Attempt::outcome)
            .containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.COOLDOWN);
        assertThat(WornPlan.of(List.of(held), types.passives(), none -> false).potions())
            .containsExactly(Map.entry("fire_resistance", 0));
        assertThat(errors).isEmpty();
    }

    @Test
    void anArmorEnchantmentAnswersMeleeHitsOnly() {
        everyConditionHolds();

        assertThat(registry.all().stream()
            .filter(definition -> definition.triggers().stream().anyMatch(b -> b.trigger().equals("damage_taken")))
            .filter(definition -> !definition.categories().contains("glintwork"))
            .map(EnchantmentDefinition::id).filter(id -> !id.equals("rocket") && !id.equals("example"))
            .filter(id -> !allyKeys().contains(id)))
            .hasSize(16).allSatisfy(id -> assertThat(fight(id, 1, "projectile")).as(id).isEmpty());
    }

    /** The shipped enchantments that summon allies. */
    private List<String> allyKeys() {
        return registry.all().stream().filter(definition -> definition.triggers().stream()
            .anyMatch(binding -> binding.effects().stream().anyMatch(effect -> effect.type().equals(Summon.ID))))
            .map(EnchantmentDefinition::id).toList();
    }

    /**
     * Fires the first trigger of {@code id} at {@code level} for {@link #wearer} as {@link #attacker} hits it with
     * {@code cause}, after forgetting the cooldowns of the wearer and removing its allies when {@code fresh} says
     * so, and gives the calls of the host and of the ally server.
     */
    private List<String> summon(String id, int level, String cause, boolean fresh) {
        host.calls.clear();
        protection.asked.clear();
        if (fresh) {
            pipeline.forget(wearer.getUniqueId());
            allies.of(wearer.getUniqueId()).forEach(ally -> allies.drop(ally.id(), Allies.Removal.LIFETIME));
        }
        pipeline.fire(registry.find(id).orElseThrow().triggers().getFirst().trigger(), wearer,
            List.of(worn(id, level)), activation -> activation.set(Keys.VICTIM, wearer).set(Keys.ATTACKER, attacker)
                .set(Keys.CAUSE, cause).set(Keys.DAMAGE, new DamageBox(10)));
        assertThat(errors).isEmpty();
        return List.copyOf(host.calls);
    }

    private List<String> summon(String id, int level) {
        return summon(id, level, "entity_attack", true);
    }

    /** The calls among {@code calls} that sent an ally to fight. */
    private static List<String> fights(List<String> calls) {
        return calls.stream().filter(call -> call.startsWith("fight ")).toList();
    }

    private Attempt lastSummon() {
        return pipeline.trace().of(wearer.getUniqueId()).getLast();
    }

    @Test
    void anAllyKeyAnswersMeleeAndProjectileHits() {
        everyConditionHolds();

        assertThat(allyKeys()).containsExactlyInAnyOrder("tamer", "guards", "infestation", "necromancer", "beekeeper");
        assertThat(allyKeys()).allSatisfy(id -> {
            for (String cause : List.of("entity_attack", "entity_sweep_attack", "projectile")) {
                assertThat(fights(summon(id, 1, cause, true))).as(id + " " + cause).isNotEmpty();
            }
            assertThat(summon(id, 1, "fall", true)).as(id).isEmpty();
            assertThat(summon(id, 1, "magic", true)).as(id).isEmpty();
        });
    }

    @Test
    void anAllyKeyWithNoRoomGivesTheCooldownBack() {
        everyConditionHolds();
        List<Location> spots = List.copyOf(allyServer.free);

        assertThat(allyKeys()).isNotEmpty().allSatisfy(id -> {
            allyServer.free.clear();
            assertThat(summon(id, 1, "entity_attack", true)).as(id).isEmpty();
            assertThat(lastSummon().outcome()).as(id).isEqualTo(Attempt.Outcome.UNCHANGED);
            assertThat(lastSummon().notes()).as(id).contains("No free spot near the wearer, so no ally came.",
                Pending.GIVEN_BACK);

            allyServer.free.addAll(spots);
            assertThat(fights(summon(id, 1, "entity_attack", false))).as(id).isNotEmpty();
            assertThat(lastSummon().outcome()).as(id).isEqualTo(Attempt.Outcome.FIRED);

            assertThat(summon(id, 1, "entity_attack", false)).as(id).isEmpty();
            assertThat(lastSummon().outcome()).as(id).isEqualTo(Attempt.Outcome.COOLDOWN);
        });
    }

    @Test
    void aCancelledHitSummonsNothing() {
        everyConditionHolds();

        assertThat(allyKeys()).isNotEmpty().allSatisfy(id -> {
            for (boolean cancelled : new boolean[] {true, false}) {
                host.calls.clear();
                protection.asked.clear();
                pipeline.forget(wearer.getUniqueId());
                DamageBox damage = new DamageBox(10);
                Pending pending = pipeline.pending("hit");
                pipeline.fire("damage_taken", wearer, List.of(worn(id, 1)), pending,
                    activation -> activation.set(Keys.VICTIM, wearer).set(Keys.ATTACKER, attacker)
                        .set(Keys.CAUSE, "entity_attack").set(Keys.DAMAGE, damage));
                damage.settle(10);
                pending.settle(cancelled);

                assertThat(errors).isEmpty();
                if (cancelled) {
                    assertThat(host.calls).as(id).isEmpty();
                    assertThat(protection.asked).as(id).isEmpty();
                    assertThat(lastSummon().outcome()).as(id).isEqualTo(Attempt.Outcome.CANCELLED);
                } else {
                    assertThat(fights(host.calls)).as(id).isNotEmpty();
                    assertThat(lastSummon().outcome()).as(id).isEqualTo(Attempt.Outcome.FIRED);
                }
            }
        });
    }

    @Test
    void tamerSummonsOneWolfPerLevel() {
        everyConditionHolds();

        for (int level : new int[] {1, 5}) {
            List<String> calls = summon("tamer", level);

            assertThat(fights(calls)).as("level %s", level).hasSize(level).containsOnly("fight wolf attacker 30s");
            assertThat(calls).as("level %s", level).filteredOn(call -> call.startsWith("spawn ")).hasSize(level)
                .allMatch(call -> call.startsWith("spawn wolf at "));
            assertThat(lastSummon().outcome()).as("level %s", level).isEqualTo(Attempt.Outcome.FIRED);
        }
        assertThat(allyServer.preparing).last().isEqualTo("wolf for wearer 30s");
    }

    @Test
    void guardsSummonsOneGolemPerLevel() {
        everyConditionHolds();

        for (int level : new int[] {1, 3}) {
            assertThat(fights(summon("guards", level))).as("level %s", level).hasSize(level)
                .containsOnly("fight iron_golem attacker 30s");
            assertThat(lastSummon().outcome()).as("level %s", level).isEqualTo(Attempt.Outcome.FIRED);
        }
        assertThat(allyServer.preparing).last().isEqualTo("iron_golem for wearer 30s");
    }

    @Test
    void infestationSummonsBothKinds() {
        everyConditionHolds();
        targets = 16;

        List<String> first = fights(summon("infestation", 1));
        assertThat(first).filteredOn("fight endermite attacker 30s"::equals).hasSize(3);
        assertThat(first).filteredOn("fight silverfish attacker 30s"::equals).hasSize(3);

        List<String> second = fights(summon("infestation", 2));
        assertThat(second).hasSize(12).filteredOn("fight endermite attacker 30s"::equals).hasSize(6);
        assertThat(second).filteredOn("fight silverfish attacker 30s"::equals).hasSize(6);
        assertThat(lastSummon().outcome()).isEqualTo(Attempt.Outcome.FIRED);
    }

    @Test
    void infestationOnPeacefulGivesTheCooldownBack() {
        everyConditionHolds();
        allyServer.peaceful = true;

        assertThat(summon("infestation", 2)).isEmpty();
        assertThat(lastSummon().outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(lastSummon().notes()).contains("Peaceful difficulty removes endermites at once, so none came.",
            "Peaceful difficulty removes silverfish at once, so none came.", Pending.GIVEN_BACK);
    }

    @Test
    void necromancerSummonsTwoZombiesPerLevel() {
        everyConditionHolds();

        for (int level : new int[] {1, 3}) {
            assertThat(fights(summon("necromancer", level))).as("level %s", level).hasSize(2 * level)
                .containsOnly("fight zombie attacker 30s");
            assertThat(lastSummon().outcome()).as("level %s", level).isEqualTo(Attempt.Outcome.FIRED);
        }

        allyServer.peaceful = true;
        assertThat(summon("necromancer", 1)).isEmpty();
        assertThat(lastSummon().outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
        assertThat(lastSummon().notes()).contains("Peaceful difficulty removes zombies at once, so none came.");
    }

    @Test
    void beekeeperSummonsOneBeePerLevel() {
        everyConditionHolds();

        for (int level : new int[] {1, 2}) {
            assertThat(fights(summon("beekeeper", level))).as("level %s", level).hasSize(level)
                .containsOnly("fight bee attacker 30s");
            assertThat(lastSummon().outcome()).as("level %s", level).isEqualTo(Attempt.Outcome.FIRED);
        }
        assertThat(allyServer.preparing).last().isEqualTo("bee for wearer 30s");
    }

    @Test
    void aConditionOfAFileHoldsItBack() {
        everyConditionHolds();
        host.sneaking.clear();
        host.points.put("self", 4.5);
        host.health.put("victim", 25.0);

        assertThat(fight("crouch", 3, "entity_attack")).isEmpty();
        assertThat(fight("adrenaline", 3, "entity_attack")).isEmpty();
        assertThat(fight("execute", 5, "entity_attack")).isEmpty();
        host.points.put("self", 10.5);
        assertThat(fight("systemreboot", 3, "entity_attack")).isEmpty();
        host.types.remove("victim");
        assertThat(fight("disarmer", 3, "entity_attack")).isEmpty();
        assertThat(fight("disorder", 1, "entity_attack")).isEmpty();
        assertThat(fight("demonforged", 5, "entity_attack")).isEmpty();
        assertThat(fight("skillswipe", 5, "entity_attack")).isEmpty();
        assertThat(fight("nightfall", 3, "projectile")).isEmpty();
        host.sneaking.add("self");
        host.health.put("self", 50.0);
        host.active.put("self wither", new RecordingHost.Active(0, 100));
        assertThat(check(List.of(worn("iron_stance", 2)), STILL)).isEmpty();
        assertThat(check(List.of(worn("cure", 3)), STILL)).isEmpty();
    }

    @Test
    void everyShippedFileIsCoveredByTheTablesAbove() throws Exception {
        java.lang.reflect.Method metadata = Arrays.stream(ShippedEnchantmentsTest.class.getDeclaredMethods())
            .filter(method -> method.getName().equals("eachFileCarriesTheDefaultLevelGroupCategoriesAndChance"))
            .findFirst().orElseThrow();
        List<String> listed = Arrays.stream(metadata.getAnnotation(CsvSource.class).value())
            .map(row -> row.substring(0, row.indexOf(','))).sorted().toList();

        assertThat(listed).hasSize(122).containsExactlyElementsOf(
            registry.ids().stream().filter(id -> !id.equals("example")).sorted().toList());
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"blast, blast_blocks, area_break, blast_blocks", "veinminer, ores, vein_break, ores"})
    void theMiningEnchantmentsAnswerABlockThePlayerDug(String id, String condition, String effect, String blocks) {
        EnchantmentDefinition definition = registry.find(id).orElseThrow();

        assertThat(definition.triggers()).singleElement().satisfies(binding -> {
            assertThat(binding.trigger()).isEqualTo(BuiltInTriggers.BLOCK_MINED);
            assertThat(binding.onGenerated()).isFalse();
            assertThat(binding.conditions()).singleElement().satisfies(use -> {
                assertThat(use.type()).isEqualTo("block_group");
                assertThat(use.options().toString()).contains(condition);
            });
            assertThat(binding.effects()).singleElement().satisfies(use -> {
                assertThat(use.type()).isEqualTo(effect);
                assertThat(use.options().toString()).contains("blocks=" + blocks, "durability=per_block");
            });
        });
        assertThat(fire(id, 1, BuiltInTriggers.BLOCK_MINED,
            activation -> activation.set(Keys.BLOCK, mock(Block.class))))
            .containsExactly("blockIn [" + condition + "]");
        assertThat(outcomes()).containsExactly(Attempt.Outcome.CONDITION);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "harvester | block_mined | farm_crops | crop_break | blocks=farm_crops; radius=1",
        "tiller | block_use | tillable | soil_till | blocks=tillable; radius=1; durability=per_block",
        "planter | block_use | soil | seed_plant | blocks=soil; crops=farm_crops; radius=1",
        "greenthumb | block_use | farm_crops | crop_grow | blocks=farm_crops; cost=1",
    })
    void theFarmingEnchantmentsAnswerTheirTriggers(String id, String trigger, String condition, String effect,
                                                   String options) {
        EnchantmentDefinition definition = registry.find(id).orElseThrow();

        assertThat(definition.triggers()).singleElement().satisfies(binding -> {
            assertThat(binding.trigger()).isEqualTo(trigger);
            assertThat(binding.onGenerated()).isFalse();
            assertThat(binding.conditions()).singleElement().satisfies(use -> {
                assertThat(use.type()).isEqualTo("block_group");
                assertThat(use.options().toString()).contains("[" + condition + "]");
            });
            assertThat(binding.effects()).singleElement().satisfies(use -> {
                assertThat(use.type()).isEqualTo(effect);
                assertThat(use.options().toString()).contains(options.split("; "));
            });
        });
        assertThat(types.effects().find(effect).orElseThrow().onGenerated()).isFalse();
        assertThat(types.effects().find(effect).orElseThrow().triggers()).containsExactly(trigger);
        assertThat(fire(id, 1, trigger, activation -> activation.set(Keys.BLOCK, mock(Block.class))))
            .containsExactly("blockIn [" + condition + "]");
        assertThat(outcomes()).containsExactly(Attempt.Outcome.CONDITION);
    }

    @Test
    void glassBreakerAsksTheFirstHitOnGlassToBreakItAtOnceAndItsConditionStopsOtherBlocks() {
        EnchantmentDefinition definition = registry.find("glass_breaker").orElseThrow();

        assertThat(definition.triggers()).singleElement().satisfies(binding -> {
            assertThat(binding.trigger()).isEqualTo(BuiltInTriggers.BLOCK_DAMAGE);
            assertThat(binding.onGenerated()).isFalse();
            assertThat(binding.cooldown()).isZero();
            assertThat(binding.conditions()).singleElement().satisfies(use -> {
                assertThat(use.type()).isEqualTo("block_group");
                assertThat(use.options().toString()).contains("[glass]");
            });
            assertThat(binding.effects()).singleElement().satisfies(use -> {
                assertThat(use.type()).isEqualTo("insta_break");
                assertThat(use.options().toString()).contains("blocks=glass");
            });
        });
        Effect effect = types.effects().find("insta_break").orElseThrow();
        assertThat(effect.triggers()).containsExactly(BuiltInTriggers.BLOCK_DAMAGE);
        assertThat(effect.onGenerated()).isFalse();
        assertThat(effect.stage()).isEqualTo(Effect.Stage.EVENT);

        miningGroups = jarGroups;
        miningWorld.set(new Pos(0, 64, 0), "light_blue_stained_glass_pane").set(new Pos(1, 64, 0), "stone");
        host.blockGroups.add("glass");
        DigBox pane = new DigBox(false);
        host.calls.clear();
        mine(ItemState.EMPTY.with("glass_breaker", 1), BuiltInTriggers.BLOCK_DAMAGE, activation -> activation
            .set(Keys.BLOCK, FakeWorld.block(0, 64, 0)).set(Keys.DIG, pane));

        assertThat(host.calls).containsExactly("blockIn [glass]");
        assertThat(pane.asked()).isTrue();
        assertThat(protection.asked).isEmpty();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED);

        host.blockGroups.clear();
        DigBox outside = new DigBox(false);
        host.calls.clear();
        mine(ItemState.EMPTY.with("glass_breaker", 1), BuiltInTriggers.BLOCK_DAMAGE, activation -> activation
            .set(Keys.BLOCK, FakeWorld.block(1, 64, 0)).set(Keys.DIG, outside));

        assertThat(host.calls).containsExactly("blockIn [glass]");
        assertThat(outside.asked()).isFalse();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.CONDITION);
    }

    @Test
    void treeFellerAnswersTreeLogsAndFungusStems() {
        List<TriggerBinding> bindings = registry.find("treefeller").orElseThrow().triggers();
        String[][] pairs = {{"tree_logs", "tree_leaves"}, {"fungus_stems", "fungus_caps"}};

        assertThat(bindings).hasSize(pairs.length);
        for (int index = 0; index < pairs.length; index++) {
            TriggerBinding binding = bindings.get(index);
            String blocks = pairs[index][0];
            String through = pairs[index][1];
            assertThat(binding.trigger()).isEqualTo(BuiltInTriggers.BLOCK_MINED);
            assertThat(binding.onGenerated()).isFalse();
            assertThat(binding.conditions()).singleElement().satisfies(use -> {
                assertThat(use.type()).isEqualTo("block_group");
                assertThat(use.options().toString()).contains("[" + blocks + "]");
            });
            assertThat(binding.effects()).singleElement().satisfies(use -> {
                assertThat(use.type()).isEqualTo("tree_break");
                assertThat(use.options().toString()).contains("blocks=" + blocks, "through=" + through,
                    "match=type", "durability=per_block");
            });
        }
        assertThat(fire("treefeller", 1, BuiltInTriggers.BLOCK_MINED,
            activation -> activation.set(Keys.BLOCK, mock(Block.class))))
            .containsExactly("blockIn [tree_logs]", "blockIn [fungus_stems]");
        assertThat(outcomes()).containsExactly(Attempt.Outcome.CONDITION, Attempt.Outcome.CONDITION);
        assertThat(types.effects().find("tree_break").orElseThrow().options().options())
            .filteredOn(option -> option.name().equals("through")).singleElement()
            .satisfies(option -> assertThat(option.description()).contains("such as tree_leaves."));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "autosmelt | block_drop | ores | smelt_drops | bonus=Scaled[base=1.0, perLevel=1.0",
        "furnace | block_drop | ores | smelt_drops | {}",
        "experience | block_break | ores | block_xp | amount=Scaled[base=3.0, perLevel=1.0",
        "telepathy | block_drop | | pickup_drops | {}",
    })
    void theDropEnchantmentsAnswerEveryBlockOfABreak(String id, String trigger, String group, String effect,
                                                     String options) {
        assertThat(registry.find(id).orElseThrow().triggers()).singleElement().satisfies(binding -> {
            assertThat(binding.trigger()).isEqualTo(trigger);
            assertThat(binding.onGenerated()).isTrue();
            if (group == null) {
                assertThat(binding.conditions()).isEmpty();
            } else {
                assertThat(binding.conditions()).singleElement().satisfies(use -> {
                    assertThat(use.type()).isEqualTo("block_group");
                    assertThat(use.options().toString()).contains("[" + group + "]");
                });
            }
            assertThat(binding.effects()).singleElement().satisfies(use -> {
                assertThat(use.type()).isEqualTo(effect);
                assertThat(use.options().toString()).contains(options);
            });
        });
        assertThat(types.effects().find(effect).orElseThrow().onGenerated()).isTrue();
    }

    private Held tool(ItemState state) {
        return new Held(Slot.MAIN_HAND, StoredEnchant.of(state, registry));
    }

    /** Fires {@code trigger} for the miner holding {@code state} in the main hand. */
    private void mine(ItemState state, String trigger, Consumer<Activation> seed) {
        pipeline.fire(trigger, miner, List.of(tool(state)), seed);
        assertThat(errors).isEmpty();
    }

    private List<Attempt.Outcome> minerOutcomes() {
        return pipeline.trace().of(miner.getUniqueId()).stream().map(Attempt::outcome).toList();
    }

    private static Consumer<Activation> drop(String broken, DropBox box) {
        return activation -> activation.set(Keys.BROKEN, broken).set(Keys.DROP_BOX, box);
    }

    @Test
    void autoSmeltAsksForTheDropsOfAnOreToBeSmeltedWithBonusItemsUpToItsLevel() {
        host.typeGroups.put("iron_ore", Set.of("ores"));
        DropBox box = new DropBox("iron_ore", false, false, true, true);
        mine(ItemState.EMPTY.with("autosmelt", 2), "block_drop", drop("iron_ore", box));

        assertThat(box.smelts()).isTrue();
        assertThat(box.bonus()).isEqualTo(2);
        assertThat(box.picksUp()).isFalse();
        assertThat(host.calls).contains("typeIn iron_ore [ores]");

        DropBox held = new DropBox("iron_ore", true, false, true, true);
        mine(ItemState.EMPTY.with("autosmelt", 2), "block_drop", drop("iron_ore", held));
        assertThat(held.requested()).isFalse();
        assertThat(held.left()).containsExactly(DropBox.Left.HELD_ITEMS);

        DropBox stone = new DropBox("stone", false, false, true, true);
        mine(ItemState.EMPTY.with("autosmelt", 2), "block_drop", drop("stone", stone));
        assertThat(stone.requested()).isFalse();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.FIRED,
            Attempt.Outcome.CONDITION);
    }

    @Test
    void furnaceSmeltsWithoutBonusAndTelepathyPicksUpTheDropsOfAnyBlock() {
        host.typeGroups.put("coal_ore", Set.of("ores"));
        DropBox ore = new DropBox("coal_ore", false, false, true, true);
        mine(ItemState.EMPTY.with("furnace", 1), "block_drop", drop("coal_ore", ore));
        DropBox stone = new DropBox("stone", false, false, true, true);
        mine(ItemState.EMPTY.with("telepathy", 1), "block_drop", drop("stone", stone));

        assertThat(ore.smelts()).isTrue();
        assertThat(ore.bonus()).isZero();
        assertThat(stone.picksUp()).isTrue();
        assertThat(stone.smelts()).isFalse();
    }

    @Test
    void theDropEnchantmentsAnswerTheExtraBlocksOfARunAndTheMinedBlock() {
        host.typeGroups.put("iron_ore", Set.of("ores"));
        ItemState pickaxe = ItemState.EMPTY.with("telepathy", 1).with("autosmelt", 1);
        DropBox extra = new DropBox("iron_ore", false, false, true, true);
        Execution.run(new Execution.Frame("blast", 0, new Budget(8, 8)),
            () -> mine(pickaxe, "block_drop", drop("iron_ore", extra)));
        DropBox mined = new DropBox("iron_ore", false, false, true, true);
        mine(pickaxe, "block_drop", drop("iron_ore", mined));

        for (DropBox box : List.of(extra, mined)) {
            assertThat(box.smelts()).isTrue();
            assertThat(box.picksUp()).isTrue();
        }
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.FIRED,
            Attempt.Outcome.FIRED, Attempt.Outcome.FIRED);
    }

    @Test
    void aThreeByThreeBreakPaysExperienceOncePerBlock() {
        host.blockGroups.add("ores");
        ItemState pickaxe = ItemState.EMPTY.with("experience", 1);
        List<Event> events = new ArrayList<>();
        for (int block = 0; block < 9; block++) {
            events.add(mock(BlockBreakEvent.class));
        }
        Consumer<Event> broken = event -> mine(pickaxe, "block_break", activation -> activation
            .set(Keys.EVENT, event).set(Keys.BLOCK, mock(Block.class)));

        Execution.run(new Execution.Frame("blast", 0, new Budget(8, 8)),
            () -> events.subList(0, 8).forEach(broken));
        broken.accept(events.get(8));

        assertThat(xp.events).containsExactlyElementsOf(events);
        assertThat(xp.amounts).hasSize(9).containsOnly(3);
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.FIRED);
        assertThat(pipeline.stats().totals().get("block_break").fired()).isEqualTo(9);

        host.blockGroups.clear();
        broken.accept(mock(BlockBreakEvent.class));
        assertThat(xp.events).hasSize(9);
        assertThat(minerOutcomes().getLast()).isEqualTo(Attempt.Outcome.CONDITION);
    }

    @Test
    void veinMinerConflictsWithBlast() {
        assertThat(registry.conflict("veinminer", "blast")).isTrue();
        assertThat(registry.conflictsOf("blast")).containsExactly("veinminer");
        assertThat(registry.conflictsOf("treefeller")).isEmpty();
    }

    @Test
    void glowingGivesNightVisionWhileWorn() {
        assertThat(WornPlan.of(List.of(worn("glowing", 1)), types.passives(), none -> false).potions())
            .containsExactly(Map.entry("night_vision", 0));
    }

    @Test
    void overloadGivesTheHealthBoostOfTheHighestLevelWorn() {
        assertThat(WornPlan.of(List.of(worn("overload", 2), worn("overload", 5), worn("overload", 1)),
            types.passives(), none -> false).potions()).containsExactly(Map.entry("health_boost", 4));
    }

    @Test
    void lifestealHealsTheAttackerByItsLevel() {
        assertThat(fire("lifesteal", 3, "melee_hit", activation -> activation.set(Keys.VICTIM, victim)))
            .containsExactly("heal self 3.0");
    }

    @Test
    void viperPoisonsTheVictimForFiveSeconds() {
        assertThat(fire("viper", 1, "melee_hit", activation -> activation.set(Keys.VICTIM, victim)))
            .containsExactly("potion victim poison 1 100");
        assertThat(fire("viper", 3, "melee_hit", activation -> activation.set(Keys.VICTIM, victim)))
            .containsExactly("potion victim poison 3 100");
    }

    @Test
    void doubleDamageDoublesTheHit() {
        DamageBox damage = new DamageBox(6);

        fire("doubledamage", 1, "melee_hit", activation -> activation.set(Keys.VICTIM, victim).set(Keys.DAMAGE, damage));

        assertThat(damage.result()).isEqualTo(12);
    }

    @Test
    void saviorHalvesAHitFromAnEntityAndNothingElse() {
        DamageBox hit = new DamageBox(10);
        fire("savior", 1, "damage_taken", activation -> activation.set(Keys.ATTACKER, attacker)
            .set(Keys.CAUSE, "entity_attack").set(Keys.DAMAGE, hit));
        DamageBox fall = new DamageBox(10);
        fire("savior", 1, "damage_taken", activation -> activation.set(Keys.CAUSE, "fall").set(Keys.DAMAGE, fall));

        assertThat(hit.result()).isEqualTo(5);
        assertThat(fall.result()).isEqualTo(10);
    }

    @Test
    void cactusDamagesTheAttackerByItsLevel() {
        assertThat(fire("cactus", 2, "damage_taken", activation -> activation.set(Keys.ATTACKER, attacker)
            .set(Keys.CAUSE, "entity_attack").set(Keys.DAMAGE, new DamageBox(4))))
            .containsExactly("damage attacker 2.0 by self");
        assertThat(fire("cactus", 2, "damage_taken", activation -> activation.set(Keys.CAUSE, "fall")
            .set(Keys.DAMAGE, new DamageBox(4)))).isEmpty();
    }

    @Test
    void venomPoisonsWhoTheArrowHitsForTwoSeconds() {
        assertThat(fire("venom", 3, "projectile_hit", activation -> activation.set(Keys.VICTIM, victim)))
            .containsExactly("potion victim poison 2 40");
        assertThat(fire("venom", 3, "melee_hit", activation -> activation.set(Keys.VICTIM, victim))).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"venom, 5", "icefreeze, 1", "sniper, 2", "piercing, 3", "pull, 3", "updraft, 3", "nightfall, 3"})
    void theBowEnchantmentsActOnEveryHitOfATridentAndOfEveryArrowOfACrossbowsShot(String id, int level) {
        // Nightfall acts only on a player.
        host.types.put("victim", "player");
        assertThat(registry.find(id).orElseThrow().triggers()).singleElement().satisfies(binding -> {
            assertThat(binding.trigger()).isEqualTo(BuiltInTriggers.PROJECTILE_HIT);
            assertThat(binding.options().get(BuiltInTriggers.PER_HIT)).isEqualTo("hit");
            assertThat(binding.cooldown()).isZero();
        });
        UUID trident = UUID.randomUUID();
        UUID middle = UUID.randomUUID();
        // A thrown trident, the middle arrow of a crossbow's Multishot through two mobs, a side arrow and an extra
        // arrow MultiArrow made, all of one shot but the trident.
        List<Shot> hits = List.of(new Shot(trident, trident, false, false, "minecraft:trident"),
            new Shot(middle, middle, false, false, "minecraft:crossbow"),
            new Shot(middle, middle, false, false, "minecraft:crossbow"),
            new Shot(middle, UUID.randomUUID(), true, false, "minecraft:crossbow"),
            new Shot(middle, UUID.randomUUID(), true, true, "minecraft:crossbow"));
        FakeTurns turns = new FakeTurns();
        List<String> done = new ArrayList<>();
        pipeline.forget(miner.getUniqueId());

        for (Shot hit : hits) {
            DamageBox damage = new DamageBox(10);
            host.calls.clear();
            mine(ItemState.EMPTY.with(id, level), BuiltInTriggers.PROJECTILE_HIT, activation -> activation
                .set(Keys.VICTIM, victim).set(Keys.CAUSE, "projectile").set(Keys.DAMAGE, damage).set(Keys.SHOT, hit)
                .set(Keys.TURNS, turns));
            done.add(String.join("; ", host.calls) + marks(damage));
        }

        assertThat(minerOutcomes()).hasSize(hits.size()).containsOnly(Attempt.Outcome.FIRED);
        assertThat(done).hasSize(hits.size()).doesNotContain("").containsOnly(done.getFirst());
        assertThat(turns.taken).isEmpty();
    }

    @Test
    void theProjectileEnchantmentsThatActWhereAProjectileStruckActOncePerShot() {
        assertThat(registry.all()).filteredOn(definition -> definition.triggers().stream().anyMatch(binding ->
                binding.trigger().equals(BuiltInTriggers.PROJECTILE_HIT)
                    && binding.options().get(BuiltInTriggers.PER_HIT).equals("shot")))
            .extracting(EnchantmentDefinition::id).containsExactlyInAnyOrder("boom", "lightning", "sticky_shot");
    }

    @Test
    void theProjectileEnchantmentsThatActAtTheLaunchActOncePerShot() {
        assertThat(registry.all()).filteredOn(definition -> definition.triggers().stream().anyMatch(binding ->
                binding.trigger().equals(BuiltInTriggers.PROJECTILE_LAUNCH)
                    && binding.options().get(BuiltInTriggers.PER_LAUNCH).equals("shot")))
            .extracting(EnchantmentDefinition::id).containsExactly("multiarrow");
    }

    @Test
    void multiArrowShootsOneExtraArrowPerLevelBesideTheArrowItsShotBeganWith() {
        assertThat(registry.find("multiarrow").orElseThrow().triggers()).singleElement().satisfies(binding -> {
            assertThat(binding.trigger()).isEqualTo(BuiltInTriggers.PROJECTILE_LAUNCH);
            assertThat(binding.onGenerated()).isFalse();
            assertThat(binding.conditions()).isEmpty();
            assertThat(binding.effects()).singleElement().extracting(TypeUse::type).isEqualTo(MultiArrow.ID);
        });
        Arrow arrow = mock(Arrow.class);
        when(arrow.getVelocity()).thenReturn(new Vector(0, 0, 3));
        when(arrow.getPersistentDataContainer()).thenReturn(new CopiedData());
        UUID lead = UUID.randomUUID();
        FakeTurns leading = new FakeTurns();
        Consumer<Activation> side = activation -> activation.set(Keys.PROJECTILE, arrow).set(Keys.TURNS,
            new FakeTurns()).set(Keys.SHOT, new Shot(lead, UUID.randomUUID(), true, false, "minecraft:crossbow"));
        Consumer<Activation> centre = activation -> activation.set(Keys.PROJECTILE, arrow).set(Keys.TURNS, leading)
            .set(Keys.SHOT, new Shot(lead, lead, false, false, "minecraft:crossbow"));

        mine(ItemState.EMPTY.with("multiarrow", 3), BuiltInTriggers.PROJECTILE_LAUNCH, side);
        assertThat(volleys.launches).isEmpty();
        mine(ItemState.EMPTY.with("multiarrow", 3), BuiltInTriggers.PROJECTILE_LAUNCH, centre);
        assertThat(volleys.launches).hasSize(3).allSatisfy(launch -> assertThat(launch.arrow()).isSameAs(arrow));
        mine(ItemState.EMPTY.with("multiarrow", 3), BuiltInTriggers.PROJECTILE_LAUNCH, centre);

        assertThat(volleys.launches).hasSize(3);
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.ONCE, Attempt.Outcome.FIRED,
            Attempt.Outcome.ONCE);
        assertThat(ProjectileLines.value(projectiles, "Extra arrows")).startsWith("3 of 3 launched");
    }

    @Test
    void doctorHealsTheFriendAProjectileReachesOneHeartAndHalfAHeartMorePerLevel() {
        assertThat(registry.find("doctor").orElseThrow().triggers()).singleElement().satisfies(binding -> {
            assertThat(binding.trigger()).isEqualTo(BuiltInTriggers.PROJECTILE_FRIEND);
            assertThat(binding.options().get(BuiltInTriggers.PER_FRIEND)).isEqualTo("hit");
            assertThat(binding.cooldown()).isZero();
            assertThat(binding.onGenerated()).isFalse();
            assertThat(binding.conditions()).isEmpty();
        });
        Consumer<Activation> reached = activation -> activation.set(Keys.VICTIM, victim);

        assertThat(fire("doctor", 1, BuiltInTriggers.PROJECTILE_FRIEND, reached)).containsExactly("heal victim 2.0");
        assertThat(fire("doctor", 2, BuiltInTriggers.PROJECTILE_FRIEND, reached)).containsExactly("heal victim 3.0");
        assertThat(fire("doctor", 3, BuiltInTriggers.PROJECTILE_FRIEND, reached)).containsExactly("heal victim 4.0");
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED);
        assertThat(fire("doctor", 3, BuiltInTriggers.PROJECTILE_HIT, reached)).isEmpty();
        assertThat(fire("doctor", 3, BuiltInTriggers.MELEE_HIT, reached)).isEmpty();
        assertThat(outcomes()).isEmpty();
    }

    @Test
    void onlyDoctorAnswersAFriendAProjectileReached() {
        assertThat(registry.all()).filteredOn(definition -> !definition.bindings(BuiltInTriggers.PROJECTILE_FRIEND)
            .isEmpty()).extracting(EnchantmentDefinition::id).containsExactly("doctor");
    }

    /** A hit of {@code projectile} of the shot {@code lead}, whose turns {@code turns} keeps, at {@code place}. */
    private Consumer<Activation> struck(UUID lead, UUID projectile, FakeTurns turns, Location place,
                                        @Nullable LivingEntity hit) {
        return activation -> {
            activation.set(Keys.PLACE, place.clone()).set(Keys.TURNS, turns)
                .set(Keys.SHOT, new Shot(lead, projectile, !lead.equals(projectile), false, "minecraft:crossbow"));
            if (hit != null) {
                activation.set(Keys.VICTIM, hit);
            }
        };
    }

    /** Fires {@code id} at level 1 on {@code projectile_hit} for the miner, a player, and returns the calls. */
    private List<String> shot(String id, Consumer<Activation> seed) {
        host.calls.clear();
        protection.asked.clear();
        pipeline.forget(miner.getUniqueId());
        mine(ItemState.EMPTY.with(id, 1), BuiltInTriggers.PROJECTILE_HIT, seed);
        return List.copyOf(host.calls);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"boom, explosion, 3.0", "lightning, lightning, 2.0"})
    void boomAndLightningHurtTheFoesAroundWhereTheAimedProjectileStruckOncePerShot(String id, String look,
                                                                                   String radius) {
        assertThat(registry.find(id).orElseThrow().triggers()).singleElement().satisfies(binding -> {
            assertThat(binding.trigger()).isEqualTo(BuiltInTriggers.PROJECTILE_HIT);
            assertThat(binding.onGenerated()).isFalse();
            assertThat(binding.conditions()).isEmpty();
            assertThat(binding.effects()).singleElement().satisfies(use -> {
                assertThat(use.type()).isEqualTo(AreaDamage.ID);
                assertThat(use.options().toString()).contains("look=" + look, "foes=hostile");
            });
        });
        LivingEntity zombie = Fakes.living("zombie");
        host.standings.put("victim", new Host.Standing(Host.Standing.Kind.HOSTILE, false));
        host.standings.put("zombie", new Host.Standing(Host.Standing.Kind.HOSTILE, false));
        host.standings.put("stand", new Host.Standing(Host.Standing.Kind.STATUE, false));
        host.nearby.addAll(List.of(zombie, Fakes.living("villager"), Fakes.living("stand")));
        Location landing = new Location(null, 10, 64, 5);
        String from = " by miner from (10.00, 64.00, 5.00)";
        UUID lead = UUID.randomUUID();
        FakeTurns leading = new FakeTurns();

        assertThat(shot(id, struck(lead, UUID.randomUUID(), new FakeTurns(), landing, victim))).isEmpty();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.ONCE);
        DamageBox hit = new DamageBox(6);
        assertThat(shot(id, struck(lead, lead, leading, landing, victim).andThen(activation -> activation
            .set(Keys.DAMAGE, hit)))).containsExactly(look + " at (10.00, 64.00, 5.00)",
            "near (10.00, 64.00, 5.00) " + radius, "damage zombie 5.0" + from);
        assertThat(hit.result()).isEqualTo(11);
        assertThat(protection.asked).containsExactly("damage zombie");
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED);
        assertThat(shot(id, struck(lead, lead, leading, landing, null))).isEmpty();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.ONCE);
        assertThat(pipeline.trace().of(miner.getUniqueId()).getLast().detail())
            .isEqualTo("once per shot: the projectile the shot began with had the turn");
        assertThat(ProjectileLines.value(projectiles, "Area damage")).contains("1 runs, 2 of 2 entities damaged");
    }

    @Test
    void stickyShotLeavesAWebForFiveSecondsWhereTheAimedProjectileLandedOncePerShot() {
        assertThat(registry.find("sticky_shot").orElseThrow().triggers()).singleElement().satisfies(binding -> {
            assertThat(binding.trigger()).isEqualTo(BuiltInTriggers.PROJECTILE_HIT);
            assertThat(binding.onGenerated()).isFalse();
            assertThat(binding.conditions()).isEmpty();
            assertThat(binding.effects()).singleElement().satisfies(use -> {
                assertThat(use.type()).isEqualTo(StickyWeb.ID);
                assertThat(use.options().toString()).isEqualTo("{duration=PT5S}");
            });
        });
        Pos ground = new Pos(10, 63, 5);
        webs.set(ground, "grass_block").set(ground.offset(0, 1, 0), "short_grass");
        Location landing = new Location(null, 10.5, 64, 5.5);
        Consumer<Activation> onTheGround = activation -> activation.set(Keys.BLOCK, webs.block(ground))
            .set(Keys.FACE, BlockFace.UP);
        UUID lead = UUID.randomUUID();
        FakeTurns leading = new FakeTurns();

        assertThat(shot("sticky_shot", struck(lead, UUID.randomUUID(), new FakeTurns(), landing, null)
            .andThen(onTheGround))).isEmpty();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.ONCE);
        assertThat(webs.places()).isEmpty();
        shot("sticky_shot", struck(lead, lead, leading, landing, null).andThen(onTheGround));
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED);
        assertThat(webs.places()).containsExactly("place cobweb at 10 64 5 against 10 63 5 from HAND with the cobweb");
        shot("sticky_shot", struck(lead, lead, leading, landing, null).andThen(onTheGround));
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.ONCE);
        assertThat(ProjectileLines.value(projectiles, "Webs"))
            .isEqualTo("1 placed, 0 refused, 1 waiting now (no new web while 512 wait)");

        webs.pass(Duration.ofSeconds(5));
        assertThat(webs.type(ground.offset(0, 1, 0))).isEqualTo("short_grass");
    }

    @Test
    void rocketThrowsTheWearerBackAtLowHealthAndCancelsFallDamageForEightSeconds() {
        Consumer<Activation> hit = activation -> activation.set(Keys.ATTACKER, attacker)
            .set(Keys.CAUSE, "entity_attack").set(Keys.DAMAGE, new DamageBox(2));
        host.points.put("self", 9.0);
        assertThat(fire("rocket", 1, "damage_taken", hit)).isEmpty();

        host.points.put("self", 8.0);
        assertThat(fire("rocket", 1, "damage_taken", hit))
            .containsExactly("knock self from attacker 1.0 1.0", "particle self explosion 1");
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.CONDITION);

        DamageBox soon = new DamageBox(6);
        clock[0] += 7_900_000_000L;
        fire("rocket", 1, "damage_taken", activation -> activation.set(Keys.CAUSE, "fall").set(Keys.DAMAGE, soon));
        DamageBox late = new DamageBox(6);
        clock[0] += 200_000_000L;
        fire("rocket", 1, "damage_taken", activation -> activation.set(Keys.CAUSE, "fall").set(Keys.DAMAGE, late));

        assertThat(soon.cancelled()).isTrue();
        assertThat(late.cancelled()).isFalse();
    }

    @Test
    void obliterateThrowsTheVictimAwayAndUp() {
        assertThat(fire("obliterate", 1, "melee_hit", activation -> activation.set(Keys.VICTIM, victim)))
            .containsExactly("knock victim from self 2.0 1.25");
    }

    /** The last attempt of the wearer. */
    private Attempt lastAttempt() {
        return pipeline.trace().of(self.getUniqueId()).getLast();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "cactus | 2 | damage attacker 2.0 by self | 1",
        "insomnia | 1 | damage attacker 11.0 by self | 1",
        "fortify | 3 | potion attacker weakness 3 100 | 1",
        "freeze | 2 | potion attacker slowness 3 60 | 1",
        "paingiver | 4 | potion attacker poison 4 60 | 1",
        "smokebomb | 3 | potion attacker slowness 1 60; potion attacker blindness 0 60 | 2",
        "voodoo | 3 | potion attacker weakness 3 100 | 1",
        "molten | 5 | ignite attacker 200 | 1",
        "shockwave | 3 | knock attacker from self 2.0 1.25 | 1",
    })
    void aReflectEnchantmentAsksBeforeItReachesTheAttacker(String id, int level, String today, int effects) {
        everyConditionHolds();
        assertThat(fight(id, level, "entity_attack")).isEqualTo(today);
        assertThat(protection.asked).hasSize(effects);

        for (Protection.Action action : Protection.Action.values()) {
            protection.answers.put(action, Protection.Decision.deny(action, "a test denies it"));
        }
        assertThat(fight(id, level, "entity_attack")).isEmpty();
        assertThat(lastAttempt().outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(lastAttempt().notes()).hasSize(effects).allSatisfy(note ->
            assertThat(note).startsWith("Protection stopped").endsWith(" on the attacker: a test denies it."));
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "cactus | 2 | damage attacker 2.0 by self | dealt nothing",
        "insomnia | 1 | damage attacker 11.0 by self | dealt nothing",
        "fortify | 3 | potion attacker weakness 3 100 | stopped",
        "freeze | 2 | potion attacker slowness 3 60 | stopped",
        "paingiver | 4 | potion attacker poison 4 60 | stopped",
        "smokebomb | 3 | potion attacker slowness 1 60; potion attacker blindness 0 60 | stopped",
        "voodoo | 3 | potion attacker weakness 3 100 | stopped",
        "molten | 5 | ignite attacker 200 | stopped",
        "shockwave | 3 | knock attacker from self 2.0 1.25 | stopped",
    })
    void withoutProtectionPluginsAReflectDoesWhatItDidAndStopsOnlyOnACreativeOrInvulnerableAttacker(String id,
        int level, String today, String stopped) {
        everyConditionHolds();
        ServerWithoutPlugins server = new ServerWithoutPlugins(host);
        protection.through = new ProtectionCheck(server, RegionSource.NONE, Relations.NONE,
            new ProbeCache(() -> clock[0]), () -> ProtectionSettings.DEFAULTS,
            (source, error) -> errors.add(source + ": " + error));

        assertThat(fight(id, level, "entity_attack")).isEqualTo(today);
        assertThat(lastAttempt().notes()).isEmpty();
        assertThat(server.probes).isEqualTo(today.startsWith("potion") || today.startsWith("knock") ? 1 : 0);

        for (VanillaRules.Facts facts : List.of(new VanillaRules.Facts(false, false, "CREATIVE", true, true, "world",
            null), new VanillaRules.Facts(false, true, null, false, null, "world", null))) {
            server.facts = facts;
            assertThat(fight(id, level, "entity_attack")).isEmpty();
            assertThat(lastAttempt().notes()).isNotEmpty().allSatisfy(note -> assertThat(note)
                .contains(stopped.equals("stopped") ? "Protection stopped" : "dealt nothing to the attacker")
                .contains(facts.invulnerable() ? "invulnerable" : stopped.equals("stopped") ? "creative mode"
                    : "the server refused it"));
        }
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "cactus | 2 | 1",
        "insomnia | 1 | 1",
        "fortify | 3 | 1",
        "freeze | 2 | 1",
        "paingiver | 4 | 1",
        "smokebomb | 3 | 2",
        "voodoo | 3 | 1",
        "molten | 5 | 1",
        "shockwave | 3 | 1",
    })
    void aReflectSparesAnAttackerWhoIsAFriend(String id, int level, int effects) {
        everyConditionHolds();
        protection.through = new ProtectionCheck(new ServerWithoutPlugins(host), RegionSource.NONE,
            (actor, other) -> other.equals(attacker) ? Relations.Relation.FRIENDLY : Relations.Relation.NEUTRAL,
            new ProbeCache(() -> clock[0]), () -> ProtectionSettings.DEFAULTS,
            (source, error) -> errors.add(source + ": " + error));

        assertThat(fight(id, level, "entity_attack")).isEmpty();
        assertThat(lastAttempt().outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(lastAttempt().notes()).hasSize(effects).allSatisfy(note ->
            assertThat(note).startsWith("Protection stopped").endsWith(" on the attacker: they are friends."));
    }

    @Test
    void anEffectOnTheDirectVictimOrOnTheWearerIsNeverAskedFor() {
        everyConditionHolds();
        for (Protection.Action action : Protection.Action.values()) {
            protection.answers.put(action, Protection.Decision.deny(action, "a test denies it"));
        }

        assertThat(fight("obliterate", 1, "entity_attack")).isEqualTo("knock victim from self 2.0 1.25");
        assertThat(fight("pull", 3, "entity_attack")).isEqualTo("knock victim from self -3.0 0.0");
        assertThat(fight("viper", 1, "entity_attack")).isEqualTo("potion victim poison 1 100");
        assertThat(rocket()).containsExactly("knock self from attacker 1.0 1.0", "particle self explosion 1");
        assertThat(protection.asked).isEmpty();
    }

    private List<String> rocket() {
        host.points.put("self", 8.0);
        return fire("rocket", 1, "damage_taken", activation -> activation.set(Keys.ATTACKER, attacker)
            .set(Keys.CAUSE, "entity_attack").set(Keys.DAMAGE, new DamageBox(2)));
    }

    @Test
    void theStageOfEveryShippedEffectIsEventOnlyForThoseThatChangeTheEvent() {
        Set<String> changeTheEvent = Set.of("damage_multiply", "damage_add", "damage_per_friend", "damage_reduce",
            "damage_cancel", "block_xp", "smelt_drops", "pickup_drops", "drop_head", "kill_xp", "insta_break",
            "double_catch");

        assertThat(ShippedTypes.of(Set.of()).effects().all()).allSatisfy(effect -> assertThat(effect.stage())
            .as(effect.id())
            .isEqualTo(changeTheEvent.contains(effect.id()) ? Effect.Stage.EVENT : Effect.Stage.OUTCOME));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("hitRows")
    void eachTriggeredEnchantmentAloneDoesWhatItsFileSaysOnAHitThatStands(String id, int level, String expected) {
        everyConditionHolds();

        assertThat(heldFight(id, level, result -> result, false)).isEqualTo(expected);
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("hitRows")
    void aHitCancelledAfterTheTriggerRunsOnlyWhatChangesTheHit(String id, int level, String standing) {
        everyConditionHolds();
        boolean claims = id.equals("maneuver") || id.equals("systemreboot");
        String left = ON_A_CANCELLED_HIT.getOrDefault(id, "");

        assertThat(heldFight(id, level, result -> result, true)).isEqualTo(left);
        assertThat(standing).endsWith(left);
        assertThat(protection.asked).isEmpty();
        assertThat(outcomes()).containsExactly(claims ? Attempt.Outcome.FIRED : Attempt.Outcome.CANCELLED);
        if (!claims) {
            assertThat(lastAttempt().detail()).isEqualTo("the hit was cancelled");
        }
    }

    private Held held(String id, int level, Slot slot) {
        return new Held(slot, StoredEnchant.of(ItemState.EMPTY.with(id, level), registry));
    }

    /** One item in each of {@code slots}, each holding {@code id} at {@code level}. */
    private List<Held> wornOn(String id, int level, Slot... slots) {
        return Arrays.stream(slots).map(slot -> held(id, level, slot)).toList();
    }

    @Test
    void saviorOnFourPiecesHalvesTheHitOnce() {
        DamageBox hit = new DamageBox(10);

        pipeline.fire("damage_taken", self, wornOn("savior", 5, Slot.HEAD, Slot.CHEST, Slot.LEGS, Slot.FEET),
            activation -> activation.set(Keys.ATTACKER, attacker).set(Keys.CAUSE, "entity_attack")
                .set(Keys.DAMAGE, hit));

        assertThat(errors).isEmpty();
        assertThat(hit.result()).isEqualTo(5);
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED);
    }

    @Test
    void enlightenedOnFourPiecesHealsOnce() {
        host.calls.clear();
        List<Held> pieces = new ArrayList<>(wornOn("enlightened", 2, Slot.HEAD, Slot.CHEST));
        pieces.addAll(wornOn("enlightened", 4, Slot.LEGS, Slot.FEET));

        pipeline.fire("damage_taken", self, pieces, activation -> activation.set(Keys.ATTACKER, attacker)
            .set(Keys.CAUSE, "entity_attack").set(Keys.DAMAGE, new DamageBox(10)));

        assertThat(errors).isEmpty();
        assertThat(host.calls).containsExactly("heal self 4.0");
    }

    /** How a wearer who walks and looks around moved between two checks. */
    private static final MotionCheck WALKING = new MotionCheck(false, false, 2, null, true, Duration.ZERO);
    /** How a wearer who stands still moved between two checks. */
    private static final MotionCheck STILL = new MotionCheck(false, false, 0, null, false, Duration.ZERO);

    /** Fires {@code interval} for {@code pieces} worn by {@link #self}, who moved as {@code motion} says. */
    private List<String> check(List<Held> pieces, MotionCheck motion) {
        return check(self, pieces, motion);
    }

    /** Fires {@code interval} for {@code pieces} worn by {@code wearer}, who moved as {@code motion} says. */
    private List<String> check(LivingEntity wearer, List<Held> pieces, MotionCheck motion) {
        pipeline.forget(wearer.getUniqueId());
        return checkAgain(wearer, pieces, motion);
    }

    /** Fires {@code interval} as {@link #check} does, keeping the cooldowns and the checks of the fires before. */
    private List<String> checkAgain(LivingEntity wearer, List<Held> pieces, MotionCheck motion) {
        host.calls.clear();
        protection.asked.clear();
        pipeline.fire(BuiltInTriggers.INTERVAL, wearer, pieces, activation -> activation.set(Keys.MOTION, motion));
        assertThat(errors).isEmpty();
        return List.copyOf(host.calls);
    }

    /** The latest check of each binding of {@link #self}, as explain shows them. */
    private List<Attempt> checks() {
        return checks(self);
    }

    /** The latest check of each binding of {@code wearer}, as explain shows them. */
    private List<Attempt> checks(LivingEntity wearer) {
        return pipeline.trace().checks(wearer.getUniqueId()).stream().map(TraceLog.Check::latest).toList();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "nursery | 5 | heal self 1.0",
        "implants | 5 | feed self 5 0.0",
        "hellforged | 4 | repair self chest 4",
        "commander | 5 | near self 9.0; potion bob haste 0 320",
        "angel | 5 | near self 9.0; potion bob regeneration 0 320",
        "blizzard | 1 | near self 3.0; potion foe slowness 0 60",
        "intimidate | 2 | near self 3.0; potion foe weakness 0 80",
        "acidrain | 3 | near self 3.0; potion foe poison 0 80",
        "sandstorm | 1 | near self 3.0; potion foe blindness 0 60",
        "radiant | 3 | near self 3.0; ignite foe 80",
    })
    void anIntervalEnchantmentDoesWhatItsFileSaysWhileTheWearerMoves(String id, int level, String expected) {
        host.health.put("self", 50.0);
        host.points.put("self", 10.0);
        host.food.put("self", 10);
        repair.put("self", Slot.CHEST, FakeRepair.Item.of(10, id));
        friends.add("bob");
        host.nearby.addAll(List.of(bob, foe));

        assertThat(String.join("; ", check(List.of(worn(id, level)), WALKING))).isEqualTo(expected);
        assertThat(checks()).extracting(Attempt::outcome).containsExactly(Attempt.Outcome.FIRED);
        assertThat(pipeline.trace().of(self.getUniqueId())).isEmpty();
    }

    @Test
    void nurseryDoesNothingAtFullHealth() {
        assertThat(check(List.of(worn("nursery", 5)), WALKING)).isEmpty();
        assertThat(checks()).extracting(Attempt::outcome, Attempt::detail)
            .containsExactly(tuple(Attempt.Outcome.CONDITION, "health_below"));
    }

    @Test
    void nurseryDoesNothingWhileStill() {
        host.health.put("self", 50.0);

        assertThat(check(List.of(worn("nursery", 5)), STILL)).isEmpty();
        assertThat(checks()).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.CONDITION);
            assertThat(attempt.detail()).isEqualTo("moving");
            assertThat(attempt.notes()).containsExactly("The wearer moved 0 blocks since the last check, less than 1.");
        });
    }

    @Test
    void implantsDoesNothingOnAFullBar() {
        host.food.put("self", 20);

        assertThat(check(List.of(worn("implants", 5)), WALKING)).isEmpty();
        assertThat(checks()).extracting(Attempt::outcome, Attempt::detail)
            .containsExactly(tuple(Attempt.Outcome.CONDITION, "food_below"));
    }

    @Test
    void nurseryOnFourPiecesHealsOnce() {
        host.health.put("self", 50.0);
        List<Held> pieces = List.of(held("nursery", 1, Slot.HEAD), held("nursery", 3, Slot.CHEST),
            held("nursery", 5, Slot.LEGS), held("nursery", 2, Slot.FEET));

        assertThat(check(pieces, WALKING)).containsExactly("heal self 1.0");
        assertThat(checks()).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.FIRED);
            assertThat(attempt.level()).isEqualTo(5);
            assertThat(attempt.notes()).contains("On 4 items; it counts once, at its highest level, 5.");
        });
    }

    @Test
    void hellForgedRepairsMixedArmorWithoutAngel() {
        repair.put("self", Slot.HEAD, FakeRepair.Item.of(30, "glowing"))
            .put("self", Slot.CHEST, FakeRepair.Item.of(100, "hellforged"))
            .put("self", Slot.FEET, FakeRepair.Item.of(50))
            .put("self", Slot.MAIN_HAND, FakeRepair.Item.of(10, "hellforged"));
        List<Held> pieces = List.of(held("glowing", 1, Slot.HEAD), held("hellforged", 4, Slot.CHEST),
            new Held(Slot.FEET, List.of()), held("hellforged", 1, Slot.MAIN_HAND));

        assertThat(check(pieces, WALKING)).containsExactly("repair self chest 4", "repair self main_hand 1");
        assertThat(repair.lost("self", Slot.CHEST)).isEqualTo(96);
        assertThat(repair.lost("self", Slot.MAIN_HAND)).isEqualTo(9);
        assertThat(repair.lost("self", Slot.HEAD)).isEqualTo(30);
        assertThat(repair.lost("self", Slot.FEET)).isEqualTo(50);
        assertThat(checks()).extracting(Attempt::enchantment, Attempt::level, Attempt::outcome)
            .containsExactly(tuple("hellforged", 4, Attempt.Outcome.FIRED));
    }

    @Test
    void hellForgedRepairsNothingWhileStill() {
        repair.put("self", Slot.CHEST, FakeRepair.Item.of(100, "hellforged"));

        assertThat(check(List.of(worn("hellforged", 4)), STILL)).isEmpty();
        assertThat(repair.lost("self", Slot.CHEST)).isEqualTo(100);
        assertThat(checks()).extracting(Attempt::outcome, Attempt::detail)
            .containsExactly(tuple(Attempt.Outcome.CONDITION, "moving"));
    }

    @Test
    void hellForgedRollsNothingWithoutAnItemItCanRepair() {
        repair.put("self", Slot.CHEST, FakeRepair.Item.of(0, "hellforged"));

        assertThat(check(List.of(worn("hellforged", 4)), WALKING)).isEmpty();
        assertThat(checks()).extracting(Attempt::outcome, Attempt::detail)
            .containsExactly(tuple(Attempt.Outcome.CONDITION, "repairable"));

        repair.put("self", Slot.CHEST, FakeRepair.Item.of(100, "hellforged"));
        repair.idle.add("self");

        assertThat(check(List.of(worn("hellforged", 4)), WALKING)).isEmpty();
        assertThat(repair.lost("self", Slot.CHEST)).isEqualTo(100);
        assertThat(checks()).extracting(Attempt::outcome, Attempt::detail)
            .containsExactly(tuple(Attempt.Outcome.CONDITION, "repairable"));
    }

    @Test
    void commanderReachesNineBlocksAtLevelFive() {
        friends.add("bob");
        host.nearby.add(bob);

        assertThat(check(List.of(held("commander", 1, Slot.HEAD)), WALKING))
            .containsExactly("near self 5.0", "potion bob haste 0 320");
        assertThat(check(List.of(held("commander", 3, Slot.HEAD)), WALKING))
            .containsExactly("near self 7.0", "potion bob haste 0 320");
        assertThat(check(List.of(held("commander", 5, Slot.HEAD)), WALKING))
            .containsExactly("near self 9.0", "potion bob haste 0 320");
    }

    @Test
    void commanderGivesTheWearerNothing() {
        Player wearer = Fakes.player("wearer");
        friends.addAll(List.of("wearer", "bob"));
        host.nearby.add(wearer);

        assertThat(check(wearer, List.of(held("commander", 1, Slot.HEAD)), WALKING))
            .containsExactly("near wearer 5.0");
        assertThat(checks(wearer)).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
            assertThat(attempt.notes()).containsExactly("No friend was within 5 blocks.");
        });

        host.nearby.add(bob);
        assertThat(check(wearer, List.of(held("commander", 1, Slot.HEAD)), WALKING))
            .containsExactly("near wearer 5.0", "potion bob haste 0 320");
        assertThat(checks(wearer)).extracting(Attempt::outcome).containsExactly(Attempt.Outcome.FIRED);
    }

    @Test
    void commanderAndAngelGiveWhileTheWearerStandsStill() {
        friends.add("bob");
        host.nearby.add(bob);

        assertThat(check(List.of(held("commander", 1, Slot.HEAD)), STILL))
            .containsExactly("near self 5.0", "potion bob haste 0 320");
        assertThat(check(List.of(held("angel", 1, Slot.FEET)), STILL))
            .containsExactly("near self 5.0", "potion bob regeneration 0 320");
    }

    @Test
    void angelWithoutFriendsIsUnchanged() {
        host.nearby.add(bob);

        assertThat(check(List.of(worn("angel", 5)), WALKING)).isEmpty();
        assertThat(checks()).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
            assertThat(attempt.notes()).containsExactly("No friend was found: no relation source is on.");
        });

        friends.add("someone else");
        assertThat(check(List.of(worn("angel", 5)), WALKING)).containsExactly("near self 9.0");
        assertThat(checks()).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
            assertThat(attempt.notes()).containsExactly("No friend was within 9 blocks.");
        });
    }

    @Test
    void commanderDoesNotRenewAboveElevenSeconds() {
        friends.add("bob");
        host.nearby.add(bob);

        for (int left : List.of(320, 221, Integer.MAX_VALUE)) {
            host.active.put("bob haste", new RecordingHost.Active(0, left));
            assertThat(check(List.of(held("commander", 1, Slot.HEAD)), WALKING)).as("%s ticks left", left)
                .containsExactly("near self 5.0");
            assertThat(checks()).singleElement().satisfies(attempt -> {
                assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
                assertThat(attempt.notes()).containsExactly("1 friend within 5 blocks still had enough of what"
                    + " friends_potion gives.");
            });
        }
        host.active.put("bob haste", new RecordingHost.Active(1, 221));
        assertThat(check(List.of(held("commander", 1, Slot.HEAD)), WALKING)).containsExactly("near self 5.0");

        host.active.put("bob haste", new RecordingHost.Active(0, 220));
        assertThat(check(List.of(held("commander", 1, Slot.HEAD)), WALKING))
            .containsExactly("near self 5.0", "potion bob haste 0 320");
        assertThat(checks()).extracting(Attempt::outcome).containsExactly(Attempt.Outcome.FIRED);
    }

    @Test
    void angelIsNotNeededByAnyOtherKey() {
        host.health.put("self", 50.0);
        host.food.put("self", 10);
        friends.add("bob");
        host.nearby.add(bob);
        repair.put("self", Slot.CHEST, FakeRepair.Item.of(10, "nursery", "hellforged"));
        List<Held> pieces = List.of(
            new Held(Slot.HEAD, StoredEnchant.of(ItemState.EMPTY.with("commander", 5).with("implants", 5), registry)),
            new Held(Slot.CHEST, StoredEnchant.of(ItemState.EMPTY.with("nursery", 5).with("hellforged", 4),
                registry)),
            new Held(Slot.LEGS, List.of()), new Held(Slot.FEET, List.of()));

        assertThat(check(pieces, WALKING)).containsExactlyInAnyOrder("near self 9.0", "potion bob haste 0 320",
            "feed self 5 0.0", "heal self 1.0", "repair self chest 4");
        assertThat(checks()).extracting(Attempt::enchantment, Attempt::outcome).containsExactlyInAnyOrder(
            tuple("commander", Attempt.Outcome.FIRED), tuple("implants", Attempt.Outcome.FIRED),
            tuple("nursery", Attempt.Outcome.FIRED), tuple("hellforged", Attempt.Outcome.FIRED));
    }

    @Test
    void blizzardReachesNoTeammate() {
        Player mate = Fakes.player("mate");
        friends.add("mate");
        host.nearby.addAll(List.of(mate, foe));

        assertThat(check(List.of(worn("blizzard", 1)), STILL)).containsExactly("near self 3.0",
            "potion foe slowness 0 60");
        assertThat(protection.asked).containsExactly("aura foe");
        assertThat(checks()).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.FIRED);
            assertThat(attempt.notes()).containsExactly("1 friend near the wearer was spared.");
        });

        host.nearby.remove(foe);
        assertThat(check(List.of(worn("blizzard", 1)), STILL)).containsExactly("near self 3.0");
        assertThat(protection.asked).isEmpty();
        assertThat(checks()).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
            assertThat(attempt.notes()).containsExactly("1 friend near the wearer was spared.",
                "No player within 3 blocks of the wearer was reached.", Pending.GIVEN_BACK);
        });
    }

    @Test
    void blizzardReachesNoPlayerProtectionDenies() {
        NoPvpRegion region = new NoPvpRegion();
        ServerWithoutPlugins server = new ServerWithoutPlugins(host);
        protection.through = new ProtectionCheck(server, region, relations, new ProbeCache(() -> clock[0]),
            () -> ProtectionSettings.DEFAULTS, (source, error) -> errors.add(source + ": " + error));
        region.inside.add("guarded");
        host.nearby.addAll(List.of(Fakes.player("guarded"), foe));

        assertThat(check(List.of(worn("blizzard", 1)), STILL)).containsExactly("near self 3.0",
            "potion foe slowness 0 60");
        assertThat(protection.asked).containsExactly("aura guarded", "aura foe");
        assertThat(server.probes).isEqualTo(1);
        assertThat(checks()).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.FIRED);
            assertThat(attempt.notes()).containsExactly("Protection stopped aura_potion on 1 of 2 players near the"
                + " wearer; the first: WorldGuard denies it here.");
        });

        region.inside.add("self");
        assertThat(check(List.of(worn("blizzard", 1)), STILL)).containsExactly("near self 3.0");
        assertThat(protection.asked).containsExactly("aura guarded", "aura foe");
        assertThat(checks()).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
            assertThat(attempt.notes()).containsExactly("Protection stopped aura_potion on 2 of 2 players near the"
                + " wearer; the first: WorldGuard denies it here.", Pending.GIVEN_BACK);
        });
    }

    @Test
    void blizzardAloneGivesTheCooldownBack() {
        List<Held> pieces = List.of(worn("blizzard", 1));

        assertThat(check(pieces, STILL)).containsExactly("near self 3.0");
        assertThat(checks()).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
            assertThat(attempt.notes()).containsExactly("No player within 3 blocks of the wearer was reached.",
                Pending.GIVEN_BACK);
        });

        host.nearby.add(foe);
        assertThat(checkAgain(self, pieces, STILL)).containsExactly("near self 3.0", "potion foe slowness 0 60");
        assertThat(checks()).extracting(Attempt::outcome).containsExactly(Attempt.Outcome.FIRED);

        assertThat(checkAgain(self, pieces, STILL)).isEmpty();
        assertThat(checks()).extracting(Attempt::outcome).containsExactly(Attempt.Outcome.COOLDOWN);
    }

    @Test
    void acidRainSkipsAnAlreadyPoisonedPlayer() {
        String covered = "1 player near the wearer already had as much of what aura_potion gives, or cannot take it.";
        host.nearby.addAll(List.of(foe, Fakes.player("fresh")));
        host.active.put("foe poison", new RecordingHost.Active(0, 80));

        assertThat(check(List.of(worn("acidrain", 1)), STILL)).containsExactly("near self 3.0",
            "potion fresh poison 0 80");
        assertThat(protection.asked).containsExactly("aura fresh");
        assertThat(checks()).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.FIRED);
            assertThat(attempt.notes()).containsExactly(covered);
        });

        host.nearby.removeLast();
        host.active.put("foe poison", new RecordingHost.Active(1, Integer.MAX_VALUE));
        assertThat(check(List.of(worn("acidrain", 1)), STILL)).containsExactly("near self 3.0");
        assertThat(protection.asked).isEmpty();
        assertThat(checks()).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
            assertThat(attempt.notes()).containsExactly(covered,
                "No player within 3 blocks of the wearer was reached.", Pending.GIVEN_BACK);
        });

        host.active.put("foe poison", new RecordingHost.Active(0, 79));
        assertThat(check(List.of(worn("acidrain", 1)), STILL)).containsExactly("near self 3.0",
            "potion foe poison 0 80");
        assertThat(checks()).extracting(Attempt::outcome).containsExactly(Attempt.Outcome.FIRED);
    }

    @Test
    void radiantSkipsAFireResistantPlayer() {
        String covered = "1 player near the wearer had Fire Resistance, enough Fire Protection to burn for no time,"
            + " stood in water, rain or powder snow, or already burned as long.";
        host.nearby.addAll(List.of(foe, Fakes.player("fresh")));
        host.resisting.add("foe");

        assertThat(check(List.of(worn("radiant", 1)), STILL)).containsExactly("near self 3.0", "ignite fresh 40");
        assertThat(protection.asked).containsExactly("burn fresh");
        assertThat(checks()).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.FIRED);
            assertThat(attempt.notes()).containsExactly(covered);
        });

        host.nearby.removeLast();
        assertThat(check(List.of(worn("radiant", 1)), STILL)).containsExactly("near self 3.0");
        assertThat(protection.asked).isEmpty();
        assertThat(checks()).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.UNCHANGED);
            assertThat(attempt.notes()).containsExactly(covered,
                "No player within 3 blocks of the wearer was reached.", Pending.GIVEN_BACK);
        });
    }

    @Test
    void radiantFireIsShortenedByFireProtection() {
        host.nearby.add(foe);
        host.burning.put("foe", 0.25);

        assertThat(check(List.of(worn("radiant", 3)), STILL)).containsExactly("near self 3.0", "ignite foe 20");

        host.fire.put("foe", 20);
        assertThat(check(List.of(worn("radiant", 3)), STILL)).containsExactly("near self 3.0");
        assertThat(checks()).extracting(Attempt::outcome).containsExactly(Attempt.Outcome.UNCHANGED);
    }

    @Test
    void radiantSetsNoBlockOnFire() {
        host.nearby.add(foe);

        for (int level = 1; level <= 3; level++) {
            assertThat(check(List.of(worn("radiant", level)), STILL)).as("level %s", level)
                .containsExactly("near self 3.0", "ignite foe " + (20 + 20 * level));
            assertThat(protection.asked).as("level %s", level).containsExactly("burn foe");
            assertThat(checks()).extracting(Attempt::outcome).containsExactly(Attempt.Outcome.FIRED);
        }
    }

    /** A region plugin with a region that denies PvP to whoever stands in it, as the wearer or as the target. */
    private static final class NoPvpRegion implements RegionSource {

        /** The names of the entities that stand in the region. */
        final Set<String> inside = new HashSet<>();

        @Override
        public String name() {
            return "WorldGuard";
        }

        @Override
        public HookStatus status() {
            return new HookStatus(name(), HookState.ON, "7.0.13", null);
        }

        @Override
        public long failures() {
            return 0;
        }

        @Override
        public @Nullable String lastFailure() {
            return null;
        }

        @Override
        public Answer build(Player player, Location place) {
            return Answer.ABSTAIN;
        }

        @Override
        public Answer pvp(LivingEntity actor, LivingEntity target) {
            return inside.contains(actor.getName()) || inside.contains(target.getName()) ? Answer.DENY : Answer.ABSTAIN;
        }

        @Override
        public List<String> regionsAt(Location place) {
            return List.of();
        }
    }

    /** Makes the entity named {@code name} stand to every actor as {@code kind}, kept by no one. */
    private void stands(String name, Host.Standing.Kind kind) {
        host.standings.put(name, new Host.Standing(kind, false));
    }

    /**
     * Fires melee_hit for the miner, a player, holding {@code id} at {@code level} in the main hand, into a hit on the
     * victim that stands, seeded as the listener seeds it, and returns the calls.
     */
    private List<String> swing(String id, int level, DamageBox box) {
        host.calls.clear();
        protection.asked.clear();
        pipeline.forget(miner.getUniqueId());
        Pending pending = pipeline.pending("hit");
        pipeline.fire(BuiltInTriggers.MELEE_HIT, miner, List.of(tool(ItemState.EMPTY.with(id, level))), pending,
            activation -> activation.set(Keys.VICTIM, victim).set(Keys.DAMAGE, box).set(Keys.CAUSE, "entity_attack")
                .set(Keys.PLACE, host.middle(victim)));
        box.settle(box.result());
        pending.settle(false);
        assertThat(errors).isEmpty();
        return List.copyOf(host.calls);
    }

    /** Fires damage_taken for {@code wearer} wearing {@code pieces}, into a melee hit of the attacker that stands. */
    private List<String> struckWearing(LivingEntity wearer, List<Held> pieces, DamageBox box) {
        host.calls.clear();
        protection.asked.clear();
        pipeline.forget(wearer.getUniqueId());
        Pending pending = pipeline.pending("hit");
        pipeline.fire("damage_taken", wearer, pieces, pending, activation -> activation.set(Keys.ATTACKER, attacker)
            .set(Keys.CAUSE, "entity_attack").set(Keys.DAMAGE, box));
        box.settle(box.result());
        pending.settle(false);
        assertThat(errors).isEmpty();
        return List.copyOf(host.calls);
    }

    @Test
    void paralyzeSlowsAHostileVictimAddsTheShareAndStrikesTheHostileAround() {
        stands("victim", Host.Standing.Kind.HOSTILE);
        stands("zombie", Host.Standing.Kind.HOSTILE);
        stands("villager", Host.Standing.Kind.OTHER);
        stands("stand", Host.Standing.Kind.STATUE);
        host.nearby.addAll(List.of(Fakes.living("zombie"), Fakes.living("villager"), Fakes.living("stand")));
        DamageBox hit = new DamageBox(10);

        assertThat(swing("paralyze", 3, hit)).containsExactly("potion victim slowness 0 60",
            "potion victim mining_fatigue 0 60", "lightning at victim", "near victim 2.0",
            "damage zombie 5.0 by miner from victim");
        assertThat(hit.result()).isEqualTo(15);
        assertThat(protection.asked).containsExactly("damage zombie");
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED);
    }

    @Test
    void paralyzeOnAVillagerSlowsItAndAddsNothingToTheHit() {
        stands("victim", Host.Standing.Kind.OTHER);
        DamageBox hit = new DamageBox(10);

        assertThat(swing("paralyze", 3, hit)).containsExactly("potion victim slowness 0 60",
            "potion victim mining_fatigue 0 60", "lightning at victim", "near victim 2.0");
        assertThat(hit.changed()).isFalse();
        assertThat(protection.asked).isEmpty();
        assertThat(pipeline.trace().of(miner.getUniqueId()).getLast().notes()).containsExactly(
            "The entity struck is not one area_damage reaches with foes: hostile, so it took no area damage.",
            "No entity within 2 blocks of the victim was reached besides the one struck.");
    }

    @Test
    void stormCallerStrikesTheAttackerAwayFromTheWearerAndTheHostileAround() {
        Player wearer = Fakes.player("wearer");
        stands("attacker", Host.Standing.Kind.ATTACKING);
        stands("zombie", Host.Standing.Kind.HOSTILE);
        stands("villager", Host.Standing.Kind.OTHER);
        stands("stand", Host.Standing.Kind.STATUE);
        host.nearby.addAll(List.of(attacker, wearer, Fakes.living("zombie"), Fakes.living("villager"),
            Fakes.living("stand")));
        DamageBox hit = new DamageBox(10);

        assertThat(struckWearing(wearer, List.of(held("stormcaller", 5, Slot.CHEST)), hit)).containsExactly(
            "lightning at attacker", "near attacker 2.0", "damage attacker 5.0 by wearer from wearer",
            "damage zombie 5.0 by wearer from attacker");
        assertThat(hit.changed()).isFalse();
        assertThat(protection.asked).containsExactly("damage attacker", "damage zombie");
        assertThat(pipeline.trace().of(wearer.getUniqueId())).extracting(Attempt::outcome)
            .containsExactly(Attempt.Outcome.FIRED);
    }

    @Test
    void stormCallerOnFourPiecesStrikesOnce() {
        stands("attacker", Host.Standing.Kind.ATTACKING);
        host.nearby.add(attacker);
        List<Held> pieces = new ArrayList<>(wornOn("stormcaller", 2, Slot.HEAD, Slot.CHEST));
        pieces.addAll(wornOn("stormcaller", 5, Slot.LEGS, Slot.FEET));

        assertThat(struckWearing(self, pieces, new DamageBox(10))).containsExactly("lightning at attacker",
            "near attacker 2.0", "damage attacker 5.0 by self from self");
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED);
        assertThat(lastAttempt().notes()).contains("On 4 items; it counts once, at its highest level, 5.");
    }

    @Test
    void battleCryPushesAHostileVictimAndTheHostileAroundAwayFromTheHolder() {
        stands("victim", Host.Standing.Kind.HOSTILE);
        stands("zombie", Host.Standing.Kind.HOSTILE);
        stands("villager", Host.Standing.Kind.OTHER);
        stands("stand", Host.Standing.Kind.STATUE);
        host.nearby.addAll(List.of(Fakes.living("zombie"), Fakes.living("villager"), Fakes.living("stand")));
        DamageBox hit = new DamageBox(10);

        assertThat(swing("battlecry", 5, hit)).containsExactly("knock victim from miner 0.7 0.4", "near miner 3.0",
            "knock zombie from miner 0.7 0.4");
        assertThat(hit.changed()).isFalse();
        assertThat(protection.asked).containsExactly("move_entity zombie");
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED);
    }

    /**
     * Fires kill for the miner, a player, holding {@code held} in the main hand, into the death {@code box} of the
     * victim, seeded as the listener seeds it, and lets the death stand.
     */
    private DeathBox kill(ItemState held, DeathBox box) {
        assertThat(killing(List.of(tool(held)), box, false)).isEmpty();
        return box;
    }

    /**
     * Fires kill for the miner, a player, with the enchantments of {@code items}, into the death {@code box} of the
     * victim, seeded as the listener seeds it, settles the death cancelled or not and returns the calls.
     */
    private List<String> killing(List<Held> items, DeathBox box, boolean cancelled) {
        host.calls.clear();
        pipeline.forget(miner.getUniqueId());
        Pending pending = pipeline.pending("death");
        pipeline.fire(BuiltInTriggers.KILL, miner, items, pending, activation -> activation
            .set(Keys.VICTIM, victim).set(Keys.VICTIM_TYPE, box.victimType()).set(Keys.DEATH, box));
        pending.settle(cancelled);
        assertThat(errors).isEmpty();
        return List.copyOf(host.calls);
    }

    /** The death of an entity of {@code type} that drops {@code xp} and no head. */
    private static DeathBox death(String type, int xp) {
        return new DeathBox(type, null, xp, Set.of(), Set.of());
    }

    @Test
    void headlessDropsTheZombieHeadOnAKill() {
        DeathBox zombie = kill(ItemState.EMPTY.with("headless", 1), death("zombie", 5));

        assertThat(zombie.head()).isEqualTo("zombie_head");
        assertThat(zombie.xp()).isEqualTo(5);
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED);
        assertThat(last(miner).notes()).containsExactly("Added a zombie_head to the drops.");

        DeathBox player = kill(ItemState.EMPTY.with("headless", 1),
            new DeathBox("player", UUID.randomUUID(), 7, Set.of(), Set.of()));
        assertThat(player.head()).isEqualTo(DeathBox.PLAYER_HEAD);

        DeathBox cow = kill(ItemState.EMPTY.with("headless", 5), death("cow", 3));
        assertThat(cow.changed()).isFalse();
        assertThat(last(miner).notes()).containsExactly("heads.yml lists no head for cow.");
    }

    @Test
    void headlessAddsOneHeadPerDeathWhenTwoUsesAsk() {
        DeathBox zombie = kill(ItemState.EMPTY.with("headless", 5).with("decapitation", 5), death("zombie", 5));

        assertThat(zombie.head()).isEqualTo("zombie_head");
        assertThat(pipeline.trace().of(miner.getUniqueId())).extracting(Attempt::outcome, Attempt::notes)
            .containsExactly(tuple(Attempt.Outcome.FIRED, List.of("Added a zombie_head to the drops.")),
                tuple(Attempt.Outcome.FIRED, List.of("Another enchantment already added a head to this death.")));

        DeathBox skull = kill(ItemState.EMPTY.with("headless", 5),
            new DeathBox("wither_skeleton", null, 5, Set.of("wither_skeleton_skull"), Set.of()));
        assertThat(skull.changed()).isFalse();
        assertThat(last(miner).notes()).containsExactly("The drops already hold this head, so drop_head adds none.");
    }

    @Test
    void decapitationIsHeadlessOnAnAxe() {
        EnchantmentDefinition headless = registry.find("headless").orElseThrow();
        EnchantmentDefinition decapitation = registry.find("decapitation").orElseThrow();

        assertThat(headless.groups()).containsExactly("sword");
        assertThat(decapitation.groups()).containsExactly("axe");
        assertThat(decapitation.maxLevel()).isEqualTo(headless.maxLevel());
        assertThat(decapitation.categories()).isEqualTo(headless.categories());
        assertThat(decapitation.triggers()).hasToString(headless.triggers().toString());
        assertThat(headless.triggers()).singleElement().satisfies(binding -> {
            assertThat(binding.trigger()).isEqualTo(BuiltInTriggers.KILL);
            assertThat(binding.onGenerated()).isTrue();
        });

        DeathBox skeleton = kill(ItemState.EMPTY.with("decapitation", 3), death("wither_skeleton", 5));
        assertThat(skeleton.head()).isEqualTo("wither_skeleton_skull");
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED);
    }

    @Test
    void inquisitiveGivesTwiceTheXpAtLevelOneAndSixTimesAtFive() {
        DeathBox one = kill(ItemState.EMPTY.with("inquisitive", 1), death("zombie", 10));

        assertThat(one.xp()).isEqualTo(20);
        assertThat(one.head()).isNull();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED);
        assertThat(last(miner).notes()).containsExactly("The death drops 20 XP instead of 10.");

        assertThat(kill(ItemState.EMPTY.with("inquisitive", 5), death("zombie", 10)).xp()).isEqualTo(60);
        assertThat(last(miner).notes()).containsExactly("The death drops 60 XP instead of 10.");
    }

    @Test
    void inquisitiveLeavesAPlayerVictimAlone() {
        DeathBox player = kill(ItemState.EMPTY.with("inquisitive", 5),
            new DeathBox("player", UUID.randomUUID(), 7, Set.of(), Set.of()));

        assertThat(player.changed()).isFalse();
        assertThat(player.xp()).isEqualTo(7);
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED);
        assertThat(last(miner).notes())
            .containsExactly("The victim is a player and players is off, so its XP stays as it is.");
    }

    @Test
    void inquisitiveAddsAtMostTheCapOnABossSizedDrop() {
        assertThat(kill(ItemState.EMPTY.with("inquisitive", 5), death("ender_dragon", 500)).xp()).isEqualTo(1500);
        assertThat(last(miner).notes()).containsExactly("The death drops 1500 XP instead of 500.");
        assertThat(kill(ItemState.EMPTY.with("inquisitive", 5), death("blaze", 200)).xp()).isEqualTo(1200);
    }

    @Test
    void recoverGivesAbsorptionAndRegenerationToTheKiller() {
        List<String> potions = List.of("potion miner absorption 0 200", "potion miner regeneration 1 100");

        assertThat(killing(wornOn("recover", 1, Slot.CHEST), death("zombie", 5), false))
            .containsExactlyElementsOf(potions);
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED);
        assertThat(killing(wornOn("recover", 1, Slot.FEET),
            new DeathBox("player", UUID.randomUUID(), 7, Set.of(), Set.of()), false))
            .containsExactlyElementsOf(potions);
        assertThat(registry.find("recover").orElseThrow().triggers()).singleElement()
            .satisfies(binding -> assertThat(binding.onGenerated()).isTrue());
    }

    @Test
    void recoverGivesItsPotionsOnceForFourPieces() {
        assertThat(killing(wornOn("recover", 1, Slot.HEAD, Slot.CHEST, Slot.LEGS, Slot.FEET), death("zombie", 5),
            false)).containsExactly("potion miner absorption 0 200", "potion miner regeneration 1 100");
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED);
        assertThat(last(miner).notes()).containsExactly("On 4 items; it counts once, at its highest level, 1.");
    }

    @Test
    void recoverRunsNothingWhenTheDeathIsCancelled() {
        assertThat(killing(wornOn("recover", 1, Slot.CHEST), death("zombie", 5), true)).isEmpty();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.CANCELLED);
        assertThat(last(miner).detail()).isEqualTo("the death was cancelled");
    }

    @Test
    void chargeFiresOnlyForAPlayerVictim() {
        DeathBox player = new DeathBox("player", UUID.randomUUID(), 7, Set.of(), Set.of());

        assertThat(killing(List.of(tool(ItemState.EMPTY.with("charge", 5))), death("zombie", 5), false)).isEmpty();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.CONDITION);
        assertThat(killing(List.of(tool(ItemState.EMPTY.with("charge", 5))), player, false))
            .containsExactly("potion miner speed 1 260");
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED);
        assertThat(last(miner).notes()).containsExactly("No friend was found: no relation source is on.");
        assertThat(killing(List.of(tool(ItemState.EMPTY.with("charge", 1))), player, false))
            .containsExactly("potion miner speed 1 100");
        assertThat(killing(List.of(tool(ItemState.EMPTY.with("charge", 5))), player, true)).isEmpty();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.CANCELLED);
    }

    /**
     * Fires death for {@code wearer} wearing {@code pieces}, killed by {@code killer} unless it is null, seeded as the
     * listener seeds it for a killer on the thread of the death, lets the death stand and returns the calls.
     */
    private List<String> dying(Player wearer, List<Held> pieces, @Nullable Player killer) {
        host.calls.clear();
        protection.asked.clear();
        pipeline.forget(wearer.getUniqueId());
        Pending pending = pipeline.pending("death");
        pipeline.fire(BuiltInTriggers.DEATH, wearer, pieces, pending, activation -> {
            if (killer != null) {
                activation.set(Keys.ATTACKER, killer).set(Keys.ATTACKER_TYPE, "player");
            }
        });
        pending.settle(false);
        assertThat(errors).isEmpty();
        return List.copyOf(host.calls);
    }

    @Test
    void selfDestructBlastsAroundTheDeadWearerOnlyWhenAPlayerKilledIt() {
        assertThat(registry.find("selfdestruct").orElseThrow().triggers()).singleElement().satisfies(binding -> {
            assertThat(binding.trigger()).isEqualTo(BuiltInTriggers.DEATH);
            assertThat(binding.onGenerated()).isFalse();
            assertThat(binding.effects()).singleElement().satisfies(use -> {
                assertThat(use.type()).isEqualTo(AreaDamage.ID);
                assertThat(use.options().toString()).contains("look=explosion", "foes=hostile");
            });
        });
        Player wearer = Fakes.player("wearer");
        Player killer = Fakes.player("killer");
        stands("zombie", Host.Standing.Kind.HOSTILE);
        stands("villager", Host.Standing.Kind.OTHER);
        stands("stand", Host.Standing.Kind.STATUE);
        host.nearby.addAll(List.of(wearer, killer, Fakes.living("zombie"), Fakes.living("villager"),
            Fakes.living("stand")));
        List<String> blast = List.of("explosion at wearer", "near wearer 3.0",
            "damage killer 5.0 by wearer from wearer", "damage zombie 5.0 by wearer from wearer");

        assertThat(dying(wearer, wornOn("selfdestruct", 1, Slot.CHEST), killer)).containsExactlyElementsOf(blast);
        assertThat(protection.asked).containsExactly("damage killer", "damage zombie");
        assertThat(last(wearer).outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(dying(wearer, wornOn("selfdestruct", 5, Slot.LEGS), killer)).containsExactlyElementsOf(blast);
        assertThat(dying(wearer, wornOn("selfdestruct", 5, Slot.LEGS), null)).isEmpty();
        assertThat(protection.asked).isEmpty();
        assertThat(last(wearer).outcome()).isEqualTo(Attempt.Outcome.CONDITION);
    }

    @Test
    void selfDestructBlastsOnceWhenFourPiecesCarryIt() {
        Player wearer = Fakes.player("wearer");
        Player killer = Fakes.player("killer");
        host.nearby.add(killer);

        assertThat(dying(wearer, wornOn("selfdestruct", 5, Slot.HEAD, Slot.CHEST, Slot.LEGS, Slot.FEET), killer))
            .containsExactly("explosion at wearer", "near wearer 3.0", "damage killer 5.0 by wearer from wearer");
        assertThat(pipeline.trace().of(wearer.getUniqueId())).extracting(Attempt::outcome)
            .containsExactly(Attempt.Outcome.FIRED);
        assertThat(last(wearer).notes()).contains("On 4 items; it counts once, at its highest level, 5.");
    }

    @Test
    void selfDestructDoesNotAnswerADeathItsOwnKindCaused() {
        Player wearer = Fakes.player("wearer");
        Player killer = Fakes.player("killer");
        host.nearby.add(killer);
        List<List<String>> calls = new ArrayList<>();

        generated(() -> calls.add(dying(wearer, wornOn("selfdestruct", 5, Slot.CHEST), killer)));

        assertThat(calls).containsExactly(List.of());
        assertThat(protection.asked).isEmpty();
        assertThat(pipeline.trace().of(wearer.getUniqueId())).extracting(Attempt::outcome)
            .containsExactly(Attempt.Outcome.GENERATED);
        assertThat(last(wearer).detail()).isEqualTo("the event was caused by boom and on-generated is not set");
    }

    /** Fires melee_hit for the attacker and damage_taken for the victim into one held hit, as the listener does. */
    private Pending hit(List<Held> striking, List<Held> struck, DamageBox box) {
        host.calls.clear();
        protection.asked.clear();
        Pending pending = pipeline.pending("hit");
        pipeline.fire("melee_hit", attacker, striking, pending, activation -> activation.set(Keys.VICTIM, victim)
            .set(Keys.DAMAGE, box).set(Keys.CAUSE, "entity_attack"));
        pipeline.fire("damage_taken", victim, struck, pending, activation -> activation.set(Keys.ATTACKER, attacker)
            .set(Keys.DAMAGE, box).set(Keys.CAUSE, "entity_attack"));
        assertThat(errors).isEmpty();
        return pending;
    }

    private Attempt last(LivingEntity entity) {
        return pipeline.trace().of(entity.getUniqueId()).getLast();
    }

    @Test
    void aManeuverDodgeStopsViperOnTheSameHit() {
        DamageBox box = new DamageBox(10);
        Pending pending = hit(List.of(held("viper", 3, Slot.MAIN_HAND)), List.of(held("maneuver", 3, Slot.CHEST),
            held("cactus", 3, Slot.LEGS), held("molten", 5, Slot.FEET)), box);

        assertThat(box.cancelled()).isTrue();
        box.settle(box.result());
        pending.settle(true);

        assertThat(host.calls).isEmpty();
        assertThat(protection.asked).isEmpty();
        assertThat(pipeline.trace().of(attacker.getUniqueId())).extracting(Attempt::outcome)
            .containsExactly(Attempt.Outcome.CANCELLED);
        assertThat(last(attacker).detail()).isEqualTo("the hit was cancelled by maneuver");
        assertThat(pipeline.trace().of(victim.getUniqueId())).extracting(Attempt::enchantment, Attempt::outcome,
            Attempt::detail).containsExactly(tuple("maneuver", Attempt.Outcome.FIRED, ""),
            tuple("cactus", Attempt.Outcome.CANCELLED, "the hit was cancelled by maneuver"),
            tuple("molten", Attempt.Outcome.CANCELLED, "the hit was cancelled by maneuver"));
    }

    @Test
    void aManeuverDodgeStopsDisarmerOnTheSameHit() {
        everyConditionHolds();
        DamageBox box = new DamageBox(10);
        Pending pending = hit(List.of(held("disarmer", 3, Slot.MAIN_HAND)), List.of(held("maneuver", 3, Slot.CHEST)),
            box);

        assertThat(box.cancelled()).isTrue();
        box.settle(box.result());
        pending.settle(true);

        assertThat(host.calls).isEmpty();
        assertThat(pipeline.trace().of(attacker.getUniqueId())).extracting(Attempt::outcome)
            .containsExactly(Attempt.Outcome.CANCELLED);
        assertThat(last(attacker).detail()).isEqualTo("the hit was cancelled by maneuver");
    }

    @Test
    void anOwnCancelOfTheHitMovesNothing() throws Exception {
        everyConditionHolds();
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("config-version: 1\nmax-level: 1\ngroups: [sword]\ntriggers:\n  - trigger: melee_hit\n"
            + "    effects:\n      - {type: damage_cancel}\n      - {type: disarm}\n");
        EnchantmentDefinition parry = new DefinitionParser(types, () -> new Vocabulary(groups("groups"), Set.of(),
            CATEGORIES)).parse("parry", "parry.yml", yaml).entry();
        EnchantmentRegistry own = EnchantmentRegistry.of(List.of(parry));
        Pipeline live = new Pipeline(() -> own, types, () -> 0L, (actor, id) -> false, () -> new Budget(8, 8),
            (source, error) -> errors.add(source + ": " + error), new ProjectileStats());
        DamageBox box = new DamageBox(10);
        host.calls.clear();
        Pending pending = live.pending("hit");
        live.fire("melee_hit", self, List.of(new Held(Slot.MAIN_HAND,
            StoredEnchant.of(ItemState.EMPTY.with("parry", 1), own))), pending, activation -> activation
            .set(Keys.VICTIM, victim).set(Keys.DAMAGE, box).set(Keys.CAUSE, "entity_attack"));
        box.settle(box.result());
        pending.settle(true);

        assertThat(box.cancelled()).isTrue();
        assertThat(host.calls).isEmpty();
        assertThat(live.trace().of(self.getUniqueId())).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.FIRED);
            assertThat(attempt.notes()).containsExactly("disarm acts only on the entity a hit that stands struck.");
        });
        assertThat(errors).isEmpty();
    }

    /**
     * A melee hit of the attacker, holding Rage at {@code level}, on the victim, whose damage is 10 and which stands;
     * gives the damage it lands with.
     */
    private double raging(int level) {
        DamageBox box = new DamageBox(10);
        Pending pending = hit(List.of(held("rage", level, Slot.MAIN_HAND)), List.of(), box);
        double landed = box.result();
        box.settle(landed);
        pending.settle(false);
        return landed;
    }

    /** The value of the line on rage labelled {@code label}. */
    private String rageLine(String label) {
        return rages.lines(() -> 0).stream().filter(line -> line.label().equals(label)).findFirst().orElseThrow()
            .value();
    }

    @Test
    void rageMakesEachHitThatStandsStrongerUpToDoubleAtLevelThree() {
        stands("victim", Host.Standing.Kind.ATTACKING);
        List<Double> landed = new ArrayList<>();
        for (int each = 0; each < 7; each++) {
            landed.add(raging(3));
        }

        assertThat(landed).zipSatisfy(List.of(10.0, 12.0, 14.0, 16.0, 18.0, 20.0, 20.0),
            (hit, expected) -> assertThat(hit).isCloseTo(expected, within(1e-9)));
        assertThat(rages.hits(attacker.getUniqueId())).isEqualTo(5);
        assertThat(rageView.calls).hasSize(7).startsWith("shown attacker action_bar x1.2 1/5")
            .endsWith("shown attacker action_bar x2 5/5");
        assertThat(rageLine("Hits rage made stronger")).isEqualTo("6");
        assertThat(host.calls).isEmpty();
    }

    @Test
    void rageSendsNoChatLineByDefault() {
        stands("victim", Host.Standing.Kind.HOSTILE);

        assertThat(swing("rage", 3, new DamageBox(10))).isEmpty();
        assertThat(rageView.calls).containsExactly("shown miner action_bar x1.2 1/5");
        assertThat(registry.find("rage").orElseThrow().triggers().getFirst().effects()).singleElement()
            .satisfies(use -> assertThat(use.options().toString()).contains("display=action_bar"));
    }

    @Test
    void aManeuverDodgeBuildsNoRage() {
        stands("victim", Host.Standing.Kind.ATTACKING);
        assertThat(raging(3)).isEqualTo(10);
        DamageBox dodged = new DamageBox(10);
        Pending pending = hit(List.of(held("rage", 3, Slot.MAIN_HAND)), List.of(held("maneuver", 3, Slot.CHEST)),
            dodged);

        assertThat(dodged.cancelled()).isTrue();
        dodged.settle(dodged.result());
        pending.settle(true);

        assertThat(rages.hits(attacker.getUniqueId())).isOne();
        assertThat(last(attacker).outcome()).isEqualTo(Attempt.Outcome.CANCELLED);
        assertThat(last(attacker).detail()).isEqualTo("the hit was cancelled by maneuver");
        assertThat(raging(3)).isCloseTo(12, within(1e-9));
        assertThat(rageLine("Hits that built rage")).isEqualTo("2");
        assertThat(rageLine("Hits rage made stronger")).isEqualTo("1");
    }

    @Test
    void rageIsGoneAfterTheHolderLeaves() {
        stands("victim", Host.Standing.Kind.ATTACKING);
        raging(3);
        assertThat(raging(3)).isCloseTo(12, within(1e-9));

        pipeline.forget(attacker.getUniqueId());

        assertThat(rages.holds(attacker.getUniqueId())).isFalse();
        assertThat(rageLine("Rage ended by death, world change or leaving")).isEqualTo("1");
        assertThat(raging(3)).isEqualTo(10);
    }

    @Test
    void aHitNoEnchantmentCancelledRunsTheEffectsOfBothSides() {
        DamageBox box = new DamageBox(10);
        Pending pending = hit(List.of(held("viper", 3, Slot.MAIN_HAND)), List.of(held("cactus", 3, Slot.LEGS)), box);
        box.settle(box.result());
        pending.settle(false);

        assertThat(host.calls).containsExactly("potion victim poison 3 100", "damage attacker 3.0 by victim");
        assertThat(last(attacker).outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(last(victim).outcome()).isEqualTo(Attempt.Outcome.FIRED);
    }

    @Test
    void systemRebootHealsTheHitItCancels() {
        host.points.put("self", 2.0);

        assertThat(heldFight("systemreboot", 3, result -> result, true)).isEqualTo("heal self 1024.0 #cancelled");
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED);
    }

    @Test
    void theShippedDefencesAreTheDamageTakenBindingsThatOnlyChangeTheHitOrHealTheWearer() {
        assertThat(registry.all()).filteredOn(definition -> definition.triggers().stream()
                .anyMatch(TriggerBinding::defends))
            .extracting(EnchantmentDefinition::id)
            .containsExactlyInAnyOrder("blood_pact", "crouch", "enlightened", "maneuver", "rocket", "savior",
                "systemreboot");
        assertThat(registry.find("rocket").orElseThrow().triggers()).extracting(TriggerBinding::defends)
            .containsExactly(false, true);
        assertThat(registry.answersGenerated("damage_taken")).isTrue();
        assertThat(registry.answersGenerated("melee_hit")).isFalse();
        assertThat(registry.answersGenerated("projectile_hit")).isFalse();
    }

    /** Runs {@code fight} inside an activation of an enchantment, as damage that enchantment deals arrives. */
    private static void generated(Runnable fight) {
        Execution.run(new Execution.Frame("boom", 0, new Budget(8, 8)), fight);
    }

    @Test
    void saviorHalvesAGeneratedHitAndCactusDoesNotAnswerIt() {
        DamageBox halved = new DamageBox(10);
        DamageBox reflected = new DamageBox(10);
        List<List<String>> calls = new ArrayList<>();
        List<Attempt.Outcome> savior = new ArrayList<>();
        boolean[] wanted = new boolean[1];

        generated(() -> {
            wanted[0] = pipeline.wants("damage_taken");
            calls.add(fire("savior", 1, "damage_taken", activation -> activation.set(Keys.ATTACKER, attacker)
                .set(Keys.CAUSE, "entity_attack").set(Keys.DAMAGE, halved)));
        });
        savior.addAll(outcomes());
        generated(() -> calls.add(fire("cactus", 3, "damage_taken", activation -> activation
            .set(Keys.ATTACKER, attacker).set(Keys.CAUSE, "entity_attack").set(Keys.DAMAGE, reflected))));

        assertThat(wanted[0]).isTrue();
        assertThat(halved.result()).isEqualTo(5);
        assertThat(savior).containsExactly(Attempt.Outcome.FIRED);
        assertThat(reflected.changed()).isFalse();
        assertThat(calls).containsExactly(List.of(), List.of());
        assertThat(protection.asked).isEmpty();
        assertThat(outcomes()).containsExactly(Attempt.Outcome.GENERATED);
        assertThat(pipeline.trace().of(self.getUniqueId()).getFirst().detail())
            .isEqualTo("the event was caused by boom and on-generated is not set");
    }

    @Test
    void systemRebootSurvivesALethalGeneratedHitAndInsomniaDoesNotAnswerIt() {
        host.points.put("self", 2.0);
        String[] answered = new String[2];
        List<Attempt.Outcome> reboot = new ArrayList<>();

        generated(() -> answered[0] = heldFight("systemreboot", 3, result -> result, true));
        reboot.addAll(outcomes());
        generated(() -> answered[1] = heldFight("insomnia", 1, result -> 6, false));

        assertThat(answered[0]).isEqualTo("heal self 1024.0 #cancelled");
        assertThat(reboot).containsExactly(Attempt.Outcome.FIRED);
        assertThat(answered[1]).isEmpty();
        assertThat(outcomes()).containsExactly(Attempt.Outcome.GENERATED);
    }

    @Test
    void vampireHealsHalfAndInsomniaReflectsTheDamageTheHitLandedWith() {
        assertThat(heldFight("vampire", 5, result -> 6, false)).isEqualTo("heal self 3.0");
        assertThat(heldFight("insomnia", 1, result -> 6, false)).isEqualTo("damage attacker 7.0 by self");
    }

    /** Fires damage_taken for the wearer of rocket into a held event settled as the listener would. */
    private DamageBox rocketHit(String cause, boolean cancelled) {
        DamageBox box = new DamageBox(cause.equals("fall") ? 6 : 2);
        Pending pending = pipeline.pending(cause.equals("fall") ? "damage" : "hit");
        pipeline.fire("damage_taken", self, List.of(held("rocket", 3, Slot.FEET)), pending, activation -> {
            activation.set(Keys.CAUSE, cause).set(Keys.DAMAGE, box);
            if (!cause.equals("fall")) {
                activation.set(Keys.ATTACKER, attacker);
            }
        });
        box.settle(box.result());
        pending.settle(cancelled || box.cancelled());
        return box;
    }

    @Test
    void rocketMarksOnlyAHitThatStands() {
        host.points.put("self", 4.0);

        rocketHit("entity_attack", true);
        assertThat(host.calls).isEmpty();
        assertThat(rocketHit("fall", false).cancelled()).isFalse();
        assertThat(outcomes()).containsExactly(Attempt.Outcome.CANCELLED, Attempt.Outcome.CONDITION,
            Attempt.Outcome.CONDITION, Attempt.Outcome.CONDITION);

        rocketHit("entity_attack", false);
        assertThat(host.calls).containsExactly("knock self from attacker 1.0 1.0", "particle self explosion 1");
        assertThat(rocketHit("fall", false).cancelled()).isTrue();
        assertThat(outcomes().subList(4, 8)).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.CONDITION,
            Attempt.Outcome.CONDITION, Attempt.Outcome.FIRED);
    }

    @Test
    void conditionsOfOneHitAreTestedBeforeAnyEffectActs() {
        host.healRaisesHealth = true;
        host.points.put("self", 7.0);
        DamageBox box = new DamageBox(1);
        Pending pending = pipeline.pending("hit");
        pipeline.fire("damage_taken", self, List.of(held("enlightened", 5, Slot.HEAD), held("rocket", 3, Slot.FEET)),
            pending, activation -> activation.set(Keys.ATTACKER, attacker).set(Keys.CAUSE, "entity_attack")
                .set(Keys.DAMAGE, box));
        assertThat(host.calls).isEmpty();
        box.settle(box.result());
        pending.settle(false);

        assertThat(host.calls).containsExactly("heal self 5.0", "knock self from attacker 1.0 1.0",
            "particle self explosion 1");
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.FIRED,
            Attempt.Outcome.CONDITION);
        assertThat(host.health(self)).isEqualTo(12);
    }

    /** Fires block_break for the wearer of {@code id} into a held break, as the listener does, and settles it. */
    private List<String> heldBreak(String id, int level, boolean cancelled) {
        host.calls.clear();
        pipeline.forget(self.getUniqueId());
        Pending pending = pipeline.pending("break");
        pipeline.fire("block_break", self, List.of(worn(id, level)), pending, activation -> activation
            .set(Keys.EVENT, mock(BlockBreakEvent.class)).set(Keys.BLOCK, mock(Block.class)));
        assertThat(host.calls).isEmpty();
        assertThat(outcomes()).isEmpty();
        pending.settle(cancelled);
        assertThat(errors).isEmpty();
        return List.copyOf(host.calls);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "haste | 3 | potion self haste 2 100",
        "oxygenate | 1 | potion self water_breathing 5 100",
    })
    void hasteAndOxygenateGiveTheirPotionOnlyForABreakThatStands(String id, int level, String potion) {
        assertThat(heldBreak(id, level, true)).isEmpty();
        assertThat(outcomes()).containsExactly(Attempt.Outcome.CANCELLED);
        assertThat(lastAttempt().detail()).isEqualTo("the break was cancelled");

        assertThat(heldBreak(id, level, false)).containsExactly(potion);
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED);
    }

    @Test
    void experienceAddsItsXpWhenTheBreakFiresAndIsTracedCancelledWhenTheBreakIsCancelled() {
        host.blockGroups.add("ores");
        Event broken = mock(BlockBreakEvent.class);
        Pending pending = pipeline.pending("break");
        pipeline.fire("block_break", miner, List.of(tool(ItemState.EMPTY.with("experience", 1))), pending,
            activation -> activation.set(Keys.EVENT, broken).set(Keys.BLOCK, mock(Block.class)));

        assertThat(xp.events).containsExactly(broken);
        assertThat(heldXp.size()).isEqualTo(1);
        assertThat(minerOutcomes()).isEmpty();

        pending.settle(true);

        assertThat(errors).isEmpty();
        assertThat(xp.events).containsExactly(broken);
        assertThat(pipeline.trace().of(miner.getUniqueId())).extracting(Attempt::outcome, Attempt::detail)
            .containsExactly(tuple(Attempt.Outcome.CANCELLED, "the break was cancelled"));
        assertThat(heldXp.size()).isEqualTo(1);
    }

    /** Sends {@code event} through the break handlers of the listener and of the held XP, as the server does. */
    private void breakThrough(TriggerListener listener, BlockBreakEvent event) {
        listener.onBlockBreak(event);
        listener.onBlockBreakOutcome(event);
        new PendingXpListener(heldXp).onBreak(event);
        assertThat(errors).isEmpty();
    }

    private String countedXp() {
        return dropStats.lines(() -> 0).stream().filter(line -> line.label().equals("Experience")).findFirst()
            .orElseThrow().value();
    }

    @Test
    void aBreakEventAPluginFiresToTestABreakGetsNoXpAndNoHaste() {
        host.blockGroups.add("ores");
        EquipmentReader equipment = mock(EquipmentReader.class);
        when(equipment.held(miner))
            .thenReturn(List.of(tool(ItemState.EMPTY.with("experience", 1).with("haste", 1))));
        TriggerListener listener = new TriggerListener(pipeline, equipment, () -> registry, null,
            (player, block) -> null, mock(BukkitDrops.class),
            new Extras(Relations.NONE, entity -> true, id -> null), projectiles,
            new FriendTrace(pipeline, Relations.NONE, null, () -> registry, projectiles),
            new BukkitDeaths(), new DeathStats(), id -> false);

        breakThrough(listener, new BlockBreakEvent(mock(Block.class), miner) { });

        assertThat(xp.events).isEmpty();
        assertThat(heldXp.size()).isZero();
        assertThat(countedXp()).isEqualTo("0 points on 0 blocks");
        assertThat(host.calls).isEmpty();
        assertThat(minerOutcomes()).isEmpty();

        BlockBreakEvent real = new BlockBreakEvent(mock(Block.class), miner);
        breakThrough(listener, real);

        assertThat(xp.events).containsExactly(real);
        assertThat(countedXp()).isEqualTo("3 points on 1 blocks");
        assertThat(host.calls).containsExactly("blockIn [ores]", "potion miner haste 0 100");
    }

    @Test
    void autoSmeltAndTelepathyAskForTheirTransformsWhenTheDropFiresAndAreTracedCancelledWhenTheDropIsCancelled() {
        host.typeGroups.put("iron_ore", Set.of("ores"));
        ItemState pickaxe = ItemState.EMPTY.with("telepathy", 1).with("autosmelt", 1);
        DropBox cancelled = new DropBox("iron_ore", false, false, true, true);
        Pending pending = pipeline.pending("drop");
        pipeline.fire("block_drop", miner, List.of(tool(pickaxe)), pending, drop("iron_ore", cancelled));

        assertThat(cancelled.smelts()).isTrue();
        assertThat(cancelled.picksUp()).isTrue();
        assertThat(minerOutcomes()).isEmpty();

        pending.settle(true);

        assertThat(errors).isEmpty();
        assertThat(pipeline.trace().of(miner.getUniqueId())).extracting(Attempt::outcome, Attempt::detail)
            .containsExactly(tuple(Attempt.Outcome.CANCELLED, "the drop was cancelled"),
                tuple(Attempt.Outcome.CANCELLED, "the drop was cancelled"));

        DropBox standing = new DropBox("iron_ore", false, false, true, true);
        Pending stands = pipeline.pending("drop");
        pipeline.fire("block_drop", miner, List.of(tool(pickaxe)), stands, drop("iron_ore", standing));
        stands.settle(false);

        assertThat(standing.smelts()).isTrue();
        assertThat(standing.picksUp()).isTrue();
        assertThat(minerOutcomes().subList(2, 4)).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.FIRED);
    }

    @Test
    void theCategoryGlintworkHoldsTheOriginalsAndNoOtherEnchantment() {
        assertThat(registry.all()).filteredOn(definition -> definition.categories().contains("glintwork"))
            .extracting(EnchantmentDefinition::id).containsExactlyInAnyOrderElementsOf(ORIGINALS);
        assertThat(ORIGINALS).allSatisfy(id -> {
            EnchantmentDefinition definition = registry.find(id).orElseThrow();
            assertThat(definition.enabled()).as(id).isTrue();
            assertThat(definition.categories()).as(id).containsExactly("glintwork");
            assertThat(definition.conflicts()).as(id).isEmpty();
            assertThat(definition.triggers()).as(id).isNotEmpty().noneMatch(TriggerBinding::onGenerated);
        });
    }

    /** Fires damage_taken for the wearer of Last Stand at {@code level}, hit by the attacker with {@code cause}. */
    private List<String> lastStand(int level, String cause) {
        return fire("last_stand", level, "damage_taken", activation -> activation.set(Keys.ATTACKER, attacker)
            .set(Keys.CAUSE, cause).set(Keys.DAMAGE, new DamageBox(2)));
    }

    @Test
    void lastStandGivesResistanceAndRegenerationAtThreeHeartsOrLess() {
        host.points.put("self", 6.0);

        assertThat(lastStand(1, "entity_attack")).containsExactly("potion self resistance 1 80",
            "potion self regeneration 1 80");
        assertThat(lastStand(2, "entity_attack")).containsExactly("potion self resistance 1 100",
            "potion self regeneration 1 100");
        assertThat(lastStand(3, "entity_attack")).containsExactly("potion self resistance 1 120",
            "potion self regeneration 1 120");
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED);

        host.points.put("self", 6.5);
        assertThat(lastStand(3, "entity_attack")).isEmpty();
        assertThat(outcomes()).containsExactly(Attempt.Outcome.CONDITION);
        assertThat(lastAttempt().detail()).isEqualTo("health_at_most");
    }

    @Test
    void lastStandAnswersAMeleeHitASweepAndAProjectileAndNoOtherDamage() {
        host.points.put("self", 4.0);

        for (String cause : List.of("entity_attack", "entity_sweep_attack", "projectile")) {
            assertThat(lastStand(1, cause)).as(cause).containsExactly("potion self resistance 1 80",
                "potion self regeneration 1 80");
        }
        for (String cause : List.of("fall", "fire", "magic")) {
            assertThat(lastStand(1, cause)).as(cause).isEmpty();
            assertThat(outcomes()).as(cause).containsExactly(Attempt.Outcome.CONDITION);
        }
    }

    @Test
    void lastStandActsOnceAMinuteAndAHitAboveThreeHeartsDoesNotStartTheMinute() {
        List<Held> chest = List.of(held("last_stand", 1, Slot.CHEST));
        Consumer<Activation> hit = activation -> activation.set(Keys.ATTACKER, attacker)
            .set(Keys.CAUSE, "entity_attack").set(Keys.DAMAGE, new DamageBox(2));
        assertThat(registry.find("last_stand").orElseThrow().triggers()).singleElement()
            .satisfies(binding -> assertThat(binding.cooldown()).isEqualTo(Duration.ofSeconds(60)));

        host.points.put("self", 7.0);
        pipeline.fire("damage_taken", self, chest, hit);
        host.points.put("self", 6.0);
        pipeline.fire("damage_taken", self, chest, hit);
        pipeline.fire("damage_taken", self, chest, hit);

        assertThat(errors).isEmpty();
        assertThat(host.calls).containsExactly("potion self resistance 1 80", "potion self regeneration 1 80");
        assertThat(outcomes()).containsExactly(Attempt.Outcome.CONDITION, Attempt.Outcome.FIRED,
            Attempt.Outcome.COOLDOWN);
    }

    @Test
    void lastStandReachesOnlyItsWearerAndDoesNotAnswerDamageAnEnchantmentDeals() {
        host.points.put("self", 4.0);
        for (Protection.Action action : Protection.Action.values()) {
            protection.answers.put(action, Protection.Decision.deny(action, "a test denies it"));
        }

        assertThat(lastStand(1, "entity_attack")).containsExactly("potion self resistance 1 80",
            "potion self regeneration 1 80");
        assertThat(protection.asked).isEmpty();

        List<List<String>> dealt = new ArrayList<>();
        generated(() -> dealt.add(lastStand(1, "entity_attack")));
        assertThat(dealt).containsExactly(List.of());
        assertThat(outcomes()).containsExactly(Attempt.Outcome.GENERATED);
    }

    @ParameterizedTest(name = "level {0}")
    @CsvSource({"1, 10.5", "2, 11.0", "3, 11.5"})
    void bloodPactOnAHelmetRaisesAMeleeHitOfItsWearerByFivePercentALevel(int level, double dealt) {
        DamageBox hit = new DamageBox(10);

        pipeline.fire("melee_hit", self, List.of(held("blood_pact", level, Slot.HEAD)), activation -> activation
            .set(Keys.VICTIM, victim).set(Keys.CAUSE, "entity_attack").set(Keys.DAMAGE, hit));

        assertThat(errors).isEmpty();
        assertThat(hit.result()).isCloseTo(dealt, within(1e-9));
        assertThat(host.calls).isEmpty();
        assertThat(protection.asked).isEmpty();
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"entity_attack, 11.5", "entity_sweep_attack, 11.5", "projectile, 10", "fall, 10", "magic, 10"})
    void bloodPactRaisesOnlyTheMeleeAndSweepDamageItsWearerTakes(String cause, double taken) {
        DamageBox hit = new DamageBox(10);

        pipeline.fire("damage_taken", self, List.of(held("blood_pact", 3, Slot.HEAD)), activation -> activation
            .set(Keys.ATTACKER, attacker).set(Keys.CAUSE, cause).set(Keys.DAMAGE, hit));

        assertThat(errors).isEmpty();
        assertThat(hit.result()).isCloseTo(taken, within(1e-9));
        assertThat(hit.changed()).isEqualTo(taken > 10);
        assertThat(outcomes()).containsExactly(taken > 10 ? Attempt.Outcome.FIRED : Attempt.Outcome.CONDITION);
    }

    @Test
    void bloodPactOnBothPlayersOfAFightMultipliesTheHitOnceForEach() {
        DamageBox box = new DamageBox(10);
        Pending pending = hit(List.of(held("blood_pact", 3, Slot.HEAD)), List.of(held("blood_pact", 3, Slot.HEAD)),
            box);
        box.settle(box.result());
        pending.settle(false);

        assertThat(box.result()).isCloseTo(13.225, within(1e-9));
        assertThat(host.calls).isEmpty();
        assertThat(protection.asked).isEmpty();
        assertThat(last(attacker).outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(last(victim).outcome()).isEqualTo(Attempt.Outcome.FIRED);
    }

    @Test
    void bloodPactRaisesDamageAnEnchantmentDealsToItsWearerAndNotWhatItsWearerDealsThroughOne() {
        List<Held> helmet = List.of(held("blood_pact", 3, Slot.HEAD));
        DamageBox taken = new DamageBox(10);
        DamageBox dealt = new DamageBox(10);

        generated(() -> {
            pipeline.fire("damage_taken", self, helmet, activation -> activation.set(Keys.ATTACKER, attacker)
                .set(Keys.CAUSE, "entity_attack").set(Keys.DAMAGE, taken));
            pipeline.fire("melee_hit", self, helmet, activation -> activation.set(Keys.VICTIM, victim)
                .set(Keys.CAUSE, "entity_attack").set(Keys.DAMAGE, dealt));
        });

        assertThat(errors).isEmpty();
        assertThat(taken.result()).isCloseTo(11.5, within(1e-9));
        assertThat(dealt.changed()).isFalse();
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.GENERATED);
    }

    /** The slot the one armor group of the shipped enchantment {@code id} is worn in. */
    private Slot wornIn(String id) {
        return switch (String.join(", ", registry.find(id).orElseThrow().groups())) {
            case "helmet" -> Slot.HEAD;
            case "chestplate" -> Slot.CHEST;
            case "leggings" -> Slot.LEGS;
            case "boots" -> Slot.FEET;
            default -> throw new AssertionError(id + " is not for one armor piece");
        };
    }

    /**
     * What an entity wears that has SystemReboot III on the piece of {@code slot} and Blood Pact III on the piece of
     * its group, in the order the equipment is read: by slot, and on one item as its stored data is read back.
     */
    private List<Held> rebootWithBloodPact(Slot slot) {
        Slot pact = wornIn("blood_pact");
        if (slot == pact) {
            ItemData items = new ItemData(ForeignFormat.NONE);
            MemoryData data = new MemoryData();
            assertThat(items.write(data, ItemState.EMPTY.with("systemreboot", 3).with("blood_pact", 3))).isTrue();
            return List.of(new Held(slot, StoredEnchant.of(items.read(data).state(), registry)));
        }
        return Stream.of(held("systemreboot", 3, slot), held("blood_pact", 3, pact))
            .sorted(Comparator.comparing(Held::slot)).toList();
    }

    @ParameterizedTest(name = "SystemReboot on {0}")
    @EnumSource(value = Slot.class, names = {"HEAD", "CHEST", "LEGS", "FEET"})
    void systemRebootOnAnyArmorPieceTestsAHitAsBloodPactRaisedIt(Slot slot) {
        host.points.put("self", 5.6);
        DamageBox deadly = new DamageBox(5);

        assertThat(struckWearing(self, rebootWithBloodPact(slot), deadly)).containsExactly("heal self 1024.0");
        assertThat(deadly.cancelled()).isTrue();

        DamageBox survived = new DamageBox(4.8);
        assertThat(struckWearing(self, rebootWithBloodPact(slot), survived)).isEmpty();
        assertThat(survived.cancelled()).isFalse();
        assertThat(survived.result()).isCloseTo(5.52, within(1e-9));
    }

    @Test
    void frenzyGivesHasteFromTheSecondHitWithinThreeSeconds() {
        assertThat(swing("frenzy", 1, new DamageBox(10))).isEmpty();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.CONDITION, Attempt.Outcome.FIRED);

        clock[0] += 2_900_000_000L;
        assertThat(swing("frenzy", 1, new DamageBox(10))).containsExactly("potion miner haste 0 60");
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.FIRED);
        assertThat(swing("frenzy", 2, new DamageBox(10))).containsExactly("potion miner haste 1 60");
        assertThat(protection.asked).isEmpty();

        clock[0] += 3_100_000_000L;
        assertThat(swing("frenzy", 2, new DamageBox(10))).isEmpty();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.CONDITION, Attempt.Outcome.FIRED);
        assertThat(swing("frenzy", 2, new DamageBox(10))).containsExactly("potion miner haste 1 60");
    }

    @Test
    void frenzyCountsNoCancelledHitAndNoDamageAnEnchantmentDeals() {
        List<Held> sword = List.of(tool(ItemState.EMPTY.with("frenzy", 1)));
        DamageBox box = new DamageBox(10);
        Consumer<Activation> hit = activation -> activation.set(Keys.VICTIM, victim).set(Keys.DAMAGE, box)
            .set(Keys.CAUSE, "entity_attack");
        Pending pending = pipeline.pending("hit");
        pipeline.fire(BuiltInTriggers.MELEE_HIT, miner, sword, pending, hit);
        box.settle(box.result());
        pending.settle(true);
        generated(() -> pipeline.fire(BuiltInTriggers.MELEE_HIT, miner, sword, activation -> activation
            .set(Keys.VICTIM, victim).set(Keys.DAMAGE, new DamageBox(3)).set(Keys.CAUSE, "entity_attack")));

        assertThat(errors).isEmpty();
        assertThat(host.calls).isEmpty();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.CONDITION, Attempt.Outcome.CANCELLED,
            Attempt.Outcome.GENERATED, Attempt.Outcome.GENERATED);
        assertThat(swing("frenzy", 1, new DamageBox(10))).isEmpty();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.CONDITION, Attempt.Outcome.FIRED);
    }

    @Test
    void frenzyKeepsItsStreakOnAnArmorStandAndReachesOnlyItsHolder() {
        stands("victim", Host.Standing.Kind.STATUE);
        for (Protection.Action action : Protection.Action.values()) {
            protection.answers.put(action, Protection.Decision.deny(action, "a test denies it"));
        }

        assertThat(swing("frenzy", 2, new DamageBox(10))).isEmpty();
        assertThat(swing("frenzy", 2, new DamageBox(10))).containsExactly("potion miner haste 1 60");
        assertThat(protection.asked).isEmpty();
    }

    @Test
    void blackoutGivesAPlayerDarknessForFiveSecondsAndDoesNothingToAMob() {
        host.types.put("victim", "player");
        for (Protection.Action action : Protection.Action.values()) {
            protection.answers.put(action, Protection.Decision.deny(action, "a test denies it"));
        }

        for (int level = 1; level <= 3; level++) {
            assertThat(swing("blackout", level, new DamageBox(10))).as("level %s", level)
                .containsExactly("potion victim darkness 0 100");
            assertThat(minerOutcomes()).as("level %s", level).containsExactly(Attempt.Outcome.FIRED);
        }
        assertThat(protection.asked).isEmpty();

        host.types.put("victim", "zombie");
        DamageBox hit = new DamageBox(10);
        assertThat(swing("blackout", 3, hit)).isEmpty();
        assertThat(hit.changed()).isFalse();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.CONDITION);
    }

    @Test
    void tremorNeedsAFallOfThreeBlocks() {
        stands("victim", Host.Standing.Kind.HOSTILE);
        DamageBox standing = new DamageBox(10);
        assertThat(swing("tremor", 3, standing)).isEmpty();
        assertThat(standing.changed()).isFalse();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.CONDITION);

        host.falls.put("miner", 2.9);
        DamageBox low = new DamageBox(10);
        assertThat(swing("tremor", 3, low)).isEmpty();
        assertThat(low.changed()).isFalse();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.CONDITION);
        assertThat(last(miner).detail()).isEqualTo("fallen");

        host.falls.put("miner", 3.0);
        DamageBox high = new DamageBox(10);
        assertThat(swing("tremor", 3, high)).containsExactly("near victim 3.0");
        assertThat(high.result()).isEqualTo(15);
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED);
    }

    @Test
    void tremorHurtsAHostileVictimWithTheHitAndTheHostileAroundIt() {
        stands("victim", Host.Standing.Kind.HOSTILE);
        stands("zombie", Host.Standing.Kind.HOSTILE);
        stands("villager", Host.Standing.Kind.OTHER);
        stands("stand", Host.Standing.Kind.STATUE);
        host.nearby.addAll(List.of(Fakes.living("zombie"), Fakes.living("villager"), Fakes.living("stand")));
        host.falls.put("miner", 4.0);
        DamageBox hit = new DamageBox(10);

        assertThat(swing("tremor", 1, hit)).containsExactly("near victim 3.0",
            "damage zombie 3.0 by miner from victim");
        assertThat(hit.result()).isEqualTo(13);
        assertThat(protection.asked).containsExactly("damage zombie");
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED);

        DamageBox strong = new DamageBox(10);
        assertThat(swing("tremor", 3, strong)).containsExactly("near victim 3.0",
            "damage zombie 5.0 by miner from victim");
        assertThat(strong.result()).isEqualTo(15);
    }

    @Test
    void tremorOnAPlayerAddsItsShareToTheHitAndAsksForEveryOtherPlayerItReaches() {
        stands("victim", Host.Standing.Kind.PLAYER);
        host.nearby.add(foe);
        host.falls.put("miner", 4.0);
        DamageBox hit = new DamageBox(10);

        assertThat(swing("tremor", 2, hit)).containsExactly("near victim 3.0",
            "damage foe 4.0 by miner from victim");
        assertThat(hit.result()).isEqualTo(14);
        assertThat(protection.asked).containsExactly("damage foe");

        DamageBox cancelled = new DamageBox(10);
        host.calls.clear();
        protection.asked.clear();
        pipeline.forget(miner.getUniqueId());
        Pending pending = pipeline.pending("hit");
        pipeline.fire(BuiltInTriggers.MELEE_HIT, miner, List.of(tool(ItemState.EMPTY.with("tremor", 2))), pending,
            activation -> activation.set(Keys.VICTIM, victim).set(Keys.DAMAGE, cancelled)
                .set(Keys.CAUSE, "entity_attack").set(Keys.PLACE, host.middle(victim)));
        cancelled.settle(0);
        pending.settle(true);

        assertThat(errors).isEmpty();
        assertThat(host.calls).isEmpty();
        assertThat(protection.asked).isEmpty();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.CANCELLED);
    }

    @Test
    void tremorSparesATeamMateNearTheVictim() {
        Player mate = Fakes.player("mate");
        friends.add("mate");
        stands("victim", Host.Standing.Kind.HOSTILE);
        host.nearby.addAll(List.of(mate, foe));
        host.falls.put("miner", 4.0);

        assertThat(swing("tremor", 1, new DamageBox(10))).containsExactly("near victim 3.0",
            "damage foe 3.0 by miner from victim");
        assertThat(protection.asked).containsExactly("damage foe");
        assertThat(last(miner).notes()).containsExactly("1 friend near the victim was spared.");
    }

    @Test
    void tremorHurtsNoOneAroundTheVictimThatProtectionGuards() {
        stands("victim", Host.Standing.Kind.HOSTILE);
        host.nearby.addAll(List.of(foe, bob));
        host.falls.put("miner", 4.0);
        protection.answers.put(Protection.Action.DAMAGE_ENTITY,
            Protection.Decision.deny(Protection.Action.DAMAGE_ENTITY, "a test denies it"));

        assertThat(swing("tremor", 3, new DamageBox(10))).containsExactly("near victim 3.0");
        assertThat(protection.asked).containsExactly("damage foe", "damage bob");
        assertThat(last(miner).outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(last(miner).notes()).containsExactly("Protection stopped area_damage on 2 of 2 entities near the"
            + " victim; the first: a test denies it.");
    }

    @Test
    void tremorNeverHurtsAnArmorStand() {
        stands("victim", Host.Standing.Kind.STATUE);
        stands("stand", Host.Standing.Kind.STATUE);
        host.nearby.add(Fakes.living("stand"));
        host.falls.put("miner", 4.0);
        DamageBox hit = new DamageBox(10);

        assertThat(swing("tremor", 3, hit)).containsExactly("near victim 3.0");
        assertThat(hit.changed()).isFalse();
        assertThat(protection.asked).isEmpty();
    }

    @Test
    void tremorReachesNoMoreMobsOfAFarmThanTheTargetBudgetAndActsOnceInFiveSeconds() {
        targets = 2;
        stands("victim", Host.Standing.Kind.HOSTILE);
        for (int index = 1; index <= 5; index++) {
            stands("zombie" + index, Host.Standing.Kind.HOSTILE);
            host.nearby.add(Fakes.living("zombie" + index));
        }
        host.falls.put("miner", 4.0);

        assertThat(swing("tremor", 1, new DamageBox(10))).containsExactly("near victim 3.0",
            "damage zombie1 3.0 by miner from victim", "damage zombie2 3.0 by miner from victim");
        assertThat(last(miner).notes())
            .containsExactly("The budget of targets or blocks ran out, so the effect stopped early.");

        List<Held> mace = List.of(tool(ItemState.EMPTY.with("tremor", 1)));
        Consumer<Activation> hit = activation -> activation.set(Keys.VICTIM, victim)
            .set(Keys.DAMAGE, new DamageBox(10)).set(Keys.CAUSE, "entity_attack")
            .set(Keys.PLACE, host.middle(victim));
        assertThat(registry.find("tremor").orElseThrow().triggers()).singleElement()
            .satisfies(binding -> assertThat(binding.cooldown()).isEqualTo(Duration.ofSeconds(5)));
        pipeline.forget(miner.getUniqueId());
        pipeline.fire(BuiltInTriggers.MELEE_HIT, miner, mace, hit);
        pipeline.fire(BuiltInTriggers.MELEE_HIT, miner, mace, hit);

        assertThat(errors).isEmpty();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.COOLDOWN);
    }

    /**
     * Fires melee_hit for the wearer holding or wearing {@code items} into a hit of 10 on the victim, an entity of
     * the type {@code type}, settled cancelled or not, and gives the calls of the host and the mark of the damage.
     */
    private String strike(String type, List<Held> items, boolean cancelled) {
        host.types.put("victim", type);
        DamageBox damage = new DamageBox(10);
        host.calls.clear();
        protection.asked.clear();
        pipeline.forget(self.getUniqueId());
        Pending pending = pipeline.pending("hit");
        pipeline.fire(BuiltInTriggers.MELEE_HIT, self, items, pending, activation -> activation
            .set(Keys.VICTIM, victim).set(Keys.ATTACKER, attacker).set(Keys.DAMAGE, damage)
            .set(Keys.CAUSE, "entity_attack"));
        damage.settle(damage.result());
        pending.settle(cancelled);
        assertThat(errors).isEmpty();
        return String.join("; ", host.calls) + marks(damage);
    }

    /** Strikes an entity of the type {@code type} with a sword of {@code id} at {@code level}, in a hit that stands. */
    private String strike(String type, String id, int level) {
        return strike(type, List.of(tool(ItemState.EMPTY.with(id, level))), false);
    }

    @ParameterizedTest(name = "{0} on {1}")
    @CsvSource({
        "ender_bane, enderman, end_mobs", "ender_bane, endermite, end_mobs", "ender_bane, shulker, end_mobs",
        "ender_bane, ender_dragon, end_mobs", "nether_bane, blaze, nether_mobs", "nether_bane, ghast, nether_mobs",
        "nether_bane, magma_cube, nether_mobs", "nether_bane, piglin, nether_mobs",
        "nether_bane, piglin_brute, nether_mobs", "nether_bane, zombified_piglin, nether_mobs",
        "nether_bane, hoglin, nether_mobs", "nether_bane, zoglin, nether_mobs",
        "nether_bane, wither_skeleton, nether_mobs",
    })
    void aBaneDealsTwentyPercentMoreAndTwentyMoreALevelToAMobOfItsGroup(String id, String type, String group) {
        for (int level = 1; level <= 3; level++) {
            assertThat(strike(type, id, level)).as("level %s", level)
                .isEqualTo("entityIn " + type + " [" + group + "] #" + (10 + 2 * level) + ".000");
            assertThat(outcomes()).as("level %s", level).containsExactly(Attempt.Outcome.FIRED);
            assertThat(protection.asked).as("level %s", level).isEmpty();
        }
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"ender_bane, end_mobs, nether_mobs", "nether_bane, nether_mobs, end_mobs"})
    void aBaneLeavesAHitOnAPlayerARiddenMobABuiltBossAndTheMobsOfTheOtherBaneAsItWas(String id, String group,
                                                                                     String other) {
        List<String> types = new ArrayList<>(List.of("zombie", "player", "strider", "happy_ghast", "wither",
            "skeleton"));
        assertThat(jarGroups.entities(other)).isNotEmpty().doesNotContainAnyElementsOf(jarGroups.entities(group));
        types.addAll(jarGroups.entities(other));

        for (String type : types) {
            assertThat(strike(type, id, 3)).as(type).isEqualTo("entityIn " + type + " [" + group + "]");
            assertThat(outcomes()).as(type).containsExactly(Attempt.Outcome.CONDITION);
        }
    }

    @Test
    void aBaneMultipliesTheHitWithDoubleDamageOnItsSwordAndWithBloodPactOnTheHelmet() {
        assertThat(strike("enderman", List.of(tool(ItemState.EMPTY.with("ender_bane", 3).with("doubledamage", 3))),
            false)).isEqualTo("entityIn enderman [end_mobs] #32.000");
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.FIRED);

        assertThat(strike("blaze", List.of(held("blood_pact", 3, Slot.HEAD),
            tool(ItemState.EMPTY.with("nether_bane", 3))), false)).isEqualTo("entityIn blaze [nether_mobs] #18.400");
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.FIRED);
    }

    @Test
    void aBaneHitAPluginCancelsAfterTheTriggerIsTracedCancelled() {
        assertThat(strike("wither_skeleton", List.of(tool(ItemState.EMPTY.with("nether_bane", 2))), true))
            .isEqualTo("entityIn wither_skeleton [nether_mobs] #14.000");
        assertThat(outcomes()).containsExactly(Attempt.Outcome.CANCELLED);
        assertThat(lastAttempt().detail()).isEqualTo("the hit was cancelled");
    }

    @Test
    void allurePullsAMobTowardTheAttackerWithoutLiftOnAHitThatStands() {
        for (int level = 1; level <= 3; level++) {
            assertThat(strike("zombie", "allure", level)).as("level %s", level)
                .isEqualTo("entityIn zombie [allure_spared]; riders victim; knock victim from self -0.3 0.0");
            assertThat(outcomes()).as("level %s", level).containsExactly(Attempt.Outcome.FIRED);
            assertThat(protection.asked).as("level %s", level).isEmpty();
        }
    }

    @Test
    void allureNeverPullsAnEntityOfItsGroup() {
        assertThat(jarGroups.entities("allure_spared")).containsExactlyInAnyOrder("player", "armor_stand",
            "mannequin", "villager", "ender_dragon", "wither", "warden", "iron_golem", "shulker");

        for (String type : jarGroups.entities("allure_spared")) {
            assertThat(strike(type, "allure", 3)).as(type).isEqualTo("entityIn " + type + " [allure_spared]");
            assertThat(outcomes()).as(type).containsExactly(Attempt.Outcome.CONDITION);
        }
    }

    @Test
    void allurePullsNothingOnAHitAPluginCancelsAfterTheTrigger() {
        assertThat(strike("zombie", List.of(tool(ItemState.EMPTY.with("allure", 3))), true))
            .isEqualTo("entityIn zombie [allure_spared]; riders victim");
        assertThat(outcomes()).containsExactly(Attempt.Outcome.CANCELLED);
        assertThat(protection.asked).isEmpty();
    }

    @Test
    void allureAndObliterateOnOneSwordBothKnockAndObliterateKnocksLastSoItsDirectionStands() {
        assertThat(strike("zombie", List.of(tool(ItemState.EMPTY.with("allure", 3).with("obliterate", 3))), false))
            .isEqualTo("entityIn zombie [allure_spared]; riders victim; knock victim from self -0.3 0.0;"
                + " knock victim from self 2.0 1.25");
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.FIRED);
    }

    @Test
    void allureSparesAMountAPlayerRidesAndPullsAMountOnlyAMobRides() {
        host.riders.put("victim", List.of("player"));
        for (String mount : List.of("horse", "happy_ghast")) {
            assertThat(strike(mount, "allure", 3)).as(mount).isEqualTo("entityIn " + mount + " [allure_spared];"
                + " riders victim; entityIn player [allure_spared]");
            assertThat(outcomes()).as(mount).containsExactly(Attempt.Outcome.CONDITION);
        }

        host.riders.put("victim", List.of("skeleton"));
        assertThat(strike("skeleton_horse", "allure", 3)).isEqualTo("entityIn skeleton_horse [allure_spared];"
            + " riders victim; entityIn skeleton [allure_spared]; knock victim from self -0.3 0.0");
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED);
    }

    @Test
    void allurePullsPlayersAndTheMountsTheyRideOnceTheGroupsFileTakesPlayerOutOfItsGroup() throws Exception {
        String shipped = text("/groups.yml");
        String spared = "    types: [player, armor_stand,";
        assertThat(shipped).containsOnlyOnce(spared);
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(shipped.replace(spared, "    types: [armor_stand,"));
        entityGroupsOf(ItemGroups.read(yaml, "groups.yml", new TestMaterials()));

        assertThat(strike("player", "allure", 3)).isEqualTo("entityIn player [allure_spared]; riders victim;"
            + " knock victim from self -0.3 0.0");
        host.riders.put("victim", List.of("player"));
        assertThat(strike("horse", "allure", 3)).isEqualTo("entityIn horse [allure_spared]; riders victim;"
            + " entityIn player [allure_spared]; knock victim from self -0.3 0.0");
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED);
    }

    @Test
    void theDescriptionOfAnOriginalWithAWaitNamesIt() throws Exception {
        YamlConfiguration lang = new YamlConfiguration();
        lang.loadFromString(text("/lang/en.yml"));
        Map<String, Duration> waits = new LinkedHashMap<>();
        for (String id : ORIGINALS) {
            for (TriggerBinding binding : registry.find(id).orElseThrow().triggers()) {
                // The wait of a binding that only shows a line paces the line, not what the enchantment does.
                if (!binding.cooldown().isZero()
                    && !binding.effects().stream().allMatch(use -> use.type().equals("message"))) {
                    waits.put(id, binding.cooldown());
                }
            }
        }

        assertThat(waits).containsExactly(Map.entry("cure", Duration.ofSeconds(10)),
            Map.entry("last_stand", Duration.ofSeconds(60)), Map.entry("lucky_catch", Duration.ofSeconds(120)),
            Map.entry("tremor", Duration.ofSeconds(5)));
        assertThat(lang.getString("enchant.cure.description")).endsWith(", at most every 10 seconds.");
        assertThat(lang.getString("enchant.last_stand.description")).endsWith(", at most once a minute.");
        assertThat(lang.getString("enchant.lucky_catch.description")).contains(", at most every 2 minutes,");
        assertThat(lang.getString("enchant.tremor.description")).endsWith(", at most every 5 seconds.");
    }

    @Test
    void updraftGivesWhoAnArrowOrTridentHitsLevitationTwoForOneSecondAndAQuarterMoreALevel() {
        Consumer<Activation> struck = activation -> activation.set(Keys.VICTIM, victim);
        for (Protection.Action action : Protection.Action.values()) {
            protection.answers.put(action, Protection.Decision.deny(action, "a test denies it"));
        }

        assertThat(fire("updraft", 1, "projectile_hit", struck)).containsExactly("potion victim levitation 1 20");
        assertThat(fire("updraft", 2, "projectile_hit", struck)).containsExactly("potion victim levitation 1 25");
        assertThat(fire("updraft", 3, "projectile_hit", struck)).containsExactly("potion victim levitation 1 30");
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED);
        assertThat(protection.asked).isEmpty();
    }

    @Test
    void updraftDoesNothingOnAMeleeHitOrWhereAProjectileHitsABlock() {
        assertThat(fire("updraft", 3, "melee_hit", activation -> activation.set(Keys.VICTIM, victim))).isEmpty();
        assertThat(outcomes()).isEmpty();

        assertThat(fire("updraft", 3, "projectile_hit", activation -> { })).isEmpty();
        assertThat(outcomes()).containsExactly(Attempt.Outcome.UNCHANGED);
    }

    /**
     * Fires fish for the miner, a player, holding {@code id} at {@code level}, into a reel that pulls in
     * {@code caught}, or nothing living when it is {@code null}, settled cancelled or not. The cooldowns of the reels
     * before stay.
     */
    private List<String> reel(String id, int level, @Nullable LivingEntity caught, boolean cancelled) {
        host.calls.clear();
        protection.asked.clear();
        Pending pending = pipeline.pending("reel");
        pipeline.fire("fish", miner, List.of(tool(ItemState.EMPTY.with(id, level))), pending, activation -> {
            if (caught != null) {
                activation.set(Keys.VICTIM, caught);
            }
        });
        pending.settle(cancelled);
        assertThat(errors).isEmpty();
        return List.copyOf(host.calls);
    }

    @Test
    void luckyCatchGivesLuckOfItsLevelForThirtySecondsOnceInTwoMinutes() {
        assertThat(registry.find("lucky_catch").orElseThrow().triggers()).singleElement().satisfies(binding -> {
            assertThat(binding.cooldown()).isEqualTo(Duration.ofSeconds(120));
            assertThat(binding.conditions()).isEmpty();
        });

        assertThat(reel("lucky_catch", 1, null, false)).containsExactly("potion miner luck 0 600");
        for (int again = 0; again < 6; again++) {
            assertThat(reel("lucky_catch", 1, again % 2 == 0 ? victim : null, false)).as("reel %s", again).isEmpty();
        }
        assertThat(minerOutcomes()).hasSize(7).startsWith(Attempt.Outcome.FIRED)
            .containsOnlyOnce(Attempt.Outcome.FIRED).endsWith(Attempt.Outcome.COOLDOWN);
        assertThat(protection.asked).isEmpty();

        pipeline.forget(miner.getUniqueId());
        assertThat(reel("lucky_catch", 3, victim, false)).containsExactly("potion miner luck 2 600");
        assertThat(protection.asked).isEmpty();
    }

    @Test
    void luckyCatchGivesNothingForACancelledReelAndStillActsOnTheNextThatStands() {
        assertThat(reel("lucky_catch", 2, null, true)).isEmpty();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.CANCELLED);
        assertThat(last(miner).detail()).isEqualTo("the reel was cancelled");

        assertThat(reel("lucky_catch", 2, null, false)).containsExactly("potion miner luck 1 600");
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.CANCELLED, Attempt.Outcome.FIRED);
    }

    @Test
    void spikedHookPoisonsTheMobOrPlayerAReelPullsInOnceProtectionAllowsIt() {
        assertThat(reel("spiked_hook", 1, victim, false)).containsExactly("potion victim poison 0 60");
        assertThat(protection.asked).containsExactly("apply_effect victim");
        assertThat(reel("spiked_hook", 2, foe, false)).containsExactly("potion foe poison 0 80");
        assertThat(reel("spiked_hook", 3, victim, false)).containsExactly("potion victim poison 0 100");
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.FIRED,
            Attempt.Outcome.FIRED);
    }

    @Test
    void spikedHookDoesNothingForAReelThatCaughtNothingLivingOrThatIsCancelled() {
        assertThat(reel("spiked_hook", 3, null, false)).isEmpty();
        assertThat(protection.asked).isEmpty();
        assertThat(reel("spiked_hook", 3, victim, true)).isEmpty();
        assertThat(protection.asked).isEmpty();
        assertThat(minerOutcomes()).containsExactly(Attempt.Outcome.UNCHANGED, Attempt.Outcome.CANCELLED);
    }

    @Test
    void spikedHookPoisonsNoOneInARegionThatDeniesPvp() {
        NoPvpRegion region = new NoPvpRegion();
        ServerWithoutPlugins server = new ServerWithoutPlugins(host);
        protection.through = new ProtectionCheck(server, region, relations, new ProbeCache(() -> clock[0]),
            () -> ProtectionSettings.DEFAULTS, (source, error) -> errors.add(source + ": " + error));
        region.inside.add("foe");

        assertThat(reel("spiked_hook", 3, foe, false)).isEmpty();
        assertThat(protection.asked).containsExactly("apply_effect foe");
        assertThat(last(miner).outcome()).isEqualTo(Attempt.Outcome.FIRED);
        assertThat(last(miner).notes())
            .containsExactly("Protection stopped potion on the victim: WorldGuard denies it here.");

        assertThat(reel("spiked_hook", 3, bob, false)).containsExactly("potion bob poison 0 100");
        assertThat(last(miner).notes()).isEmpty();
    }

    @Test
    void spikedHookSparesATeamMate() {
        friends.add("bob");
        protection.through = new ProtectionCheck(new ServerWithoutPlugins(host), RegionSource.NONE, relations,
            new ProbeCache(() -> clock[0]), () -> ProtectionSettings.DEFAULTS,
            (source, error) -> errors.add(source + ": " + error));

        assertThat(reel("spiked_hook", 3, bob, false)).isEmpty();
        assertThat(last(miner).notes())
            .containsExactly("Protection stopped potion on the victim: they are friends.");
        assertThat(reel("spiked_hook", 3, foe, false)).containsExactly("potion foe poison 0 100");
    }

    /** A player the server holds equipment for, whom the host knows by {@code name}. */
    private static Player angler(String name) {
        Player angler = mock(Player.class);
        when(angler.getUniqueId()).thenReturn(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)));
        when(angler.getName()).thenReturn(name);
        return angler;
    }

    /** A listener over the pipeline that reads what an entity wears and holds through {@code equipment}. */
    private TriggerListener listening(EquipmentReader equipment) {
        return new TriggerListener(pipeline, equipment, () -> registry, null, (player, block) -> null,
            mock(BukkitDrops.class), new Extras(Relations.NONE, entity -> true, id -> null), projectiles,
            new FriendTrace(pipeline, Relations.NONE, null, () -> registry, projectiles), new BukkitDeaths(),
            new DeathStats(), id -> false);
    }

    /**
     * The calls of one fishing event in {@code state} of {@code angler} that pulls in {@code caught}, or nothing when
     * it is {@code null}, with a fishing rod with {@code enchants} in {@code hand}, as
     * {@link #fishes(PlayerFishEvent, Map, boolean)} reads it.
     */
    private List<String> fishes(Player angler, ItemState enchants, EquipmentSlot hand, PlayerFishEvent.State state,
                                @Nullable Entity caught) {
        return fishes(new PlayerFishEvent(angler, caught, mock(FishHook.class), state), Map.of(hand, enchants),
            false);
    }

    /**
     * The calls of {@code event} through the listener and an equipment reader that reads, in each hand of
     * {@code rods}, a fishing rod with the enchantments it gives, and nothing in any other slot; a plugin cancels the
     * event after Glintwork's HIGH handler when {@code cancelled}. The slot the item type of a rod has by itself is
     * the main hand, as the server gives it for an item that is not worn.
     */
    private List<String> fishes(PlayerFishEvent event, Map<EquipmentSlot, ItemState> rods, boolean cancelled) {
        ItemAccess items = mock(ItemAccess.class);
        EntityEquipment equipment = mock(EntityEquipment.class);
        for (Map.Entry<EquipmentSlot, ItemState> held : rods.entrySet()) {
            ItemStack rod = mock(ItemStack.class);
            when(items.view(rod)).thenReturn(new ItemView(held.getValue(), ItemView.Source.GLINTWORK, List.of()));
            when(equipment.getItem(held.getKey())).thenReturn(rod);
        }
        Player angler = event.getPlayer();
        when(angler.getEquipment()).thenReturn(equipment);
        host.calls.clear();
        protection.asked.clear();
        try (MockedStatic<EquipmentReader> reader = mockStatic(EquipmentReader.class)) {
            reader.when(() -> EquipmentReader.bukkit(any())).thenCallRealMethod();
            reader.when(() -> EquipmentReader.natural(any())).thenReturn(Slot.MAIN_HAND);
            TriggerListener listener = listening(new EquipmentReader(items, () -> registry, () -> false));
            listener.onFish(event);
            if (cancelled) {
                event.setCancelled(true);
            }
            listener.onFishOutcome(event);
        }
        assertThat(errors).isEmpty();
        return List.copyOf(host.calls);
    }

    /**
     * A reel of {@code angler} that caught {@code caught} from the water, watched so a test can tell what it was asked
     * to do.
     */
    private static PlayerFishEvent reelIn(Player angler, Item caught) {
        return spy(new PlayerFishEvent(angler, caught, mock(FishHook.class), PlayerFishEvent.State.CAUGHT_FISH));
    }

    /**
     * An item a reel caught from the water, in no world yet, holding {@code amount} of {@code type}, with data such as
     * a name when {@code marked}.
     */
    private static Item caught(Material type, int amount, boolean marked) {
        Item item = mock(Item.class);
        when(item.isValid()).thenReturn(false);
        ItemStack stack = caughtStack(type, amount, marked);
        when(item.getItemStack()).thenReturn(stack);
        return item;
    }

    /**
     * A stack of {@code amount} of {@code type}, with data when {@code marked}, that gives a stack of the amount
     * {@link ItemStack#asQuantity} asks for.
     */
    private static ItemStack caughtStack(Material type, int amount, boolean marked) {
        ItemStack stack = mock(ItemStack.class);
        when(stack.getType()).thenReturn(type);
        when(stack.getAmount()).thenReturn(amount);
        when(stack.getMaxStackSize()).thenReturn(type == Material.ENCHANTED_BOOK ? 1 : 64);
        when(stack.hasItemMeta()).thenReturn(marked);
        when(stack.asQuantity(anyInt())).thenAnswer(call -> caughtStack(type, call.getArgument(0), marked));
        return stack;
    }

    /** The amounts the stack of {@code item} was set to, in order. */
    private static List<Integer> grown(Item item) {
        ArgumentCaptor<ItemStack> set = ArgumentCaptor.forClass(ItemStack.class);
        verify(item, atLeast(0)).setItemStack(set.capture());
        return set.getAllValues().stream().map(ItemStack::getAmount).toList();
    }

    private List<Attempt.Outcome> outcomesOf(Player player) {
        return pipeline.trace().of(player.getUniqueId()).stream().map(Attempt::outcome).toList();
    }

    @Test
    void aRodOfAFishingOriginalCountsInEitherHand() {
        for (String id : List.of("double_catch", "lucky_catch", "spiked_hook")) {
            assertThat(registry.find(id).orElseThrow().slots()).as(id)
                .containsExactlyInAnyOrder(Slot.MAIN_HAND, Slot.OFF_HAND);
        }
        ItemState hook = ItemState.EMPTY.with("spiked_hook", 3);
        ItemState luck = ItemState.EMPTY.with("lucky_catch", 2);
        ItemState twice = ItemState.EMPTY.with("double_catch", 1);
        Player right = angler("right");
        Player left = angler("left");

        assertThat(fishes(right, hook, EquipmentSlot.HAND, PlayerFishEvent.State.CAUGHT_ENTITY, victim))
            .containsExactly("potion victim poison 0 100");
        assertThat(fishes(left, hook, EquipmentSlot.OFF_HAND, PlayerFishEvent.State.CAUGHT_ENTITY, victim))
            .containsExactly("potion victim poison 0 100");
        assertThat(protection.asked).containsExactly("apply_effect victim");
        assertThat(fishes(right, luck, EquipmentSlot.HAND, PlayerFishEvent.State.CAUGHT_FISH, null))
            .containsExactly("potion right luck 1 600");
        assertThat(fishes(left, luck, EquipmentSlot.OFF_HAND, PlayerFishEvent.State.CAUGHT_FISH, null))
            .containsExactly("potion left luck 1 600");
        Item mainHandCod = caught(Material.COD, 1, false);
        Item offHandCod = caught(Material.COD, 1, false);
        assertThat(fishes(reelIn(right, mainHandCod), Map.of(EquipmentSlot.HAND, twice), false)).isEmpty();
        assertThat(fishes(reelIn(left, offHandCod), Map.of(EquipmentSlot.OFF_HAND, twice), false)).isEmpty();
        assertThat(grown(mainHandCod)).containsExactly(2);
        assertThat(grown(offHandCod)).containsExactly(2);
        assertThat(outcomesOf(left)).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.FIRED,
            Attempt.Outcome.FIRED);
    }

    @Test
    void doubleCatchMakesACaughtCodComeUpAsTwoAtEachLevelAndAsksNoProtection() {
        assertThat(registry.find("double_catch").orElseThrow().triggers()).singleElement().satisfies(binding -> {
            assertThat(binding.cooldown()).isZero();
            assertThat(binding.conditions()).isEmpty();
        });

        for (int level = 1; level <= 3; level++) {
            Player angler = angler("angler" + level);
            Item cod = caught(Material.COD, 1, false);
            PlayerFishEvent reel = reelIn(angler, cod);

            assertThat(fishes(reel, Map.of(EquipmentSlot.HAND, ItemState.EMPTY.with("double_catch", level)), false))
                .as("level %s", level).isEmpty();

            assertThat(grown(cod)).as("level %s", level).containsExactly(2);
            assertThat(protection.asked).as("level %s", level).isEmpty();
            assertThat(outcomesOf(angler)).as("level %s", level).containsExactly(Attempt.Outcome.FIRED);
            assertThat(last(angler).notes()).as("level %s", level)
                .containsExactly("The caught cod comes up as 2, unless a plugin cancels the reel.");
            verify(reel, never()).setExpToDrop(anyInt());
        }
    }

    @Test
    void twoRodsOfDoubleCatchMakeTheCatchComeUpAsTwoOnce() {
        Player angler = angler("angler");
        Item cod = caught(Material.COD, 1, false);

        assertThat(fishes(reelIn(angler, cod), Map.of(EquipmentSlot.HAND, ItemState.EMPTY.with("double_catch", 2),
            EquipmentSlot.OFF_HAND, ItemState.EMPTY.with("double_catch", 3)), false)).isEmpty();

        assertThat(grown(cod)).containsExactly(2);
        assertThat(outcomesOf(angler)).containsExactly(Attempt.Outcome.FIRED);
        assertThat(last(angler).notes()).containsExactly("On 2 items; it counts once, at its highest level, 3.",
            "The caught cod comes up as 2, unless a plugin cancels the reel.");
    }

    @Test
    void doubleCatchLeavesTreasureJunkAFishWithDataAndAnEmptyReelAsTheyWere() {
        Player angler = angler("angler");
        ItemState rod = ItemState.EMPTY.with("double_catch", 3);
        List<Item> single = List.of(caught(Material.ENCHANTED_BOOK, 1, true), caught(Material.NAME_TAG, 1, false),
            caught(Material.COD, 1, true));

        for (Item item : single) {
            PlayerFishEvent reel = reelIn(angler, item);
            assertThat(fishes(reel, Map.of(EquipmentSlot.HAND, rod), false)).isEmpty();
            assertThat(grown(item)).isEmpty();
            verify(reel, never()).setExpToDrop(anyInt());
        }
        assertThat(fishes(angler, rod, EquipmentSlot.HAND, PlayerFishEvent.State.REEL_IN, null)).isEmpty();

        assertThat(outcomesOf(angler)).containsExactly(Attempt.Outcome.UNCHANGED, Attempt.Outcome.UNCHANGED,
            Attempt.Outcome.UNCHANGED, Attempt.Outcome.UNCHANGED);
        assertThat(pipeline.trace().of(angler.getUniqueId())).extracting(attempt -> attempt.notes().getLast())
            .containsExactly("The caught enchanted_book is not one of the items of double_catch.",
                "The caught name_tag is not one of the items of double_catch.",
                "The caught cod carries a name, enchantments or other data, so it does not come up as two.",
                "Only a catch from the water comes up as two, and this reel brought up none.");
    }

    @Test
    void luckyCatchAndDoubleCatchOnOneRodBothAnswerOneReel() {
        Player angler = angler("angler");
        Item cod = caught(Material.COD, 1, false);

        assertThat(fishes(reelIn(angler, cod), Map.of(EquipmentSlot.HAND,
            ItemState.EMPTY.with("lucky_catch", 3).with("double_catch", 3)), false))
            .containsExactly("potion angler luck 2 600");

        assertThat(grown(cod)).containsExactly(2);
        assertThat(pipeline.trace().of(angler.getUniqueId())).extracting(Attempt::enchantment, Attempt::outcome)
            .containsExactlyInAnyOrder(tuple("double_catch", Attempt.Outcome.FIRED),
                tuple("lucky_catch", Attempt.Outcome.FIRED));
    }

    @Test
    void aReelAPluginCancelsAfterDoubleCatchAskedIsTracedCancelled() {
        Player angler = angler("angler");
        Item cod = caught(Material.COD, 1, false);

        assertThat(fishes(reelIn(angler, cod), Map.of(EquipmentSlot.HAND, ItemState.EMPTY.with("double_catch", 3)),
            true)).isEmpty();

        assertThat(outcomesOf(angler)).containsExactly(Attempt.Outcome.CANCELLED);
        assertThat(last(angler).detail()).isEqualTo("the reel was cancelled");
        assertThat(grown(cod)).containsExactly(2);
    }

    @Test
    void anEnchantmentThatListsNoSlotsStaysSilentOnARodInTheOffHand() {
        Player left = angler("left");
        ItemState both = ItemState.EMPTY.with("frenzy", 2).with("lucky_catch", 1);
        assertThat(registry.find("frenzy").orElseThrow().slots()).isEmpty();

        assertThat(fishes(left, both, EquipmentSlot.OFF_HAND, PlayerFishEvent.State.CAUGHT_FISH, null))
            .containsExactly("potion left luck 0 600");

        assertThat(pipeline.trace().of(left.getUniqueId())).extracting(Attempt::enchantment)
            .containsExactly("lucky_catch");
    }

    @Test
    void luckyCatchCountsABiteItsHolderMissesAndNoCastLureOrBite() {
        Player angler = angler("angler");
        ItemState rod = ItemState.EMPTY.with("lucky_catch", 3);

        for (PlayerFishEvent.State state : List.of(PlayerFishEvent.State.FISHING, PlayerFishEvent.State.LURED,
            PlayerFishEvent.State.BITE)) {
            assertThat(fishes(angler, rod, EquipmentSlot.HAND, state, null)).as("%s", state).isEmpty();
        }
        assertThat(outcomesOf(angler)).isEmpty();

        assertThat(fishes(angler, rod, EquipmentSlot.HAND, PlayerFishEvent.State.FAILED_ATTEMPT, null))
            .containsExactly("potion angler luck 2 600");
        assertThat(fishes(angler, rod, EquipmentSlot.HAND, PlayerFishEvent.State.CAUGHT_FISH, null)).isEmpty();
        assertThat(outcomesOf(angler)).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.COOLDOWN);
    }

    @Test
    void theWaitsOfLuckyCatchAndLastStandEndWhenThePlayerLeavesTheServer() {
        Player player = angler("player");
        ItemState rod = ItemState.EMPTY.with("lucky_catch", 1);
        List<Held> chest = List.of(held("last_stand", 1, Slot.CHEST));
        Consumer<Activation> hit = activation -> activation.set(Keys.ATTACKER, attacker)
            .set(Keys.CAUSE, "entity_attack").set(Keys.DAMAGE, new DamageBox(2));
        host.points.put("player", 4.0);

        assertThat(fishes(player, rod, EquipmentSlot.HAND, PlayerFishEvent.State.CAUGHT_FISH, null))
            .containsExactly("potion player luck 0 600");
        assertThat(fishes(player, rod, EquipmentSlot.HAND, PlayerFishEvent.State.CAUGHT_FISH, null)).isEmpty();
        pipeline.fire("damage_taken", player, chest, hit);
        pipeline.fire("damage_taken", player, chest, hit);
        assertThat(host.calls).containsExactly("potion player resistance 1 80", "potion player regeneration 1 80");
        assertThat(outcomesOf(player)).containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.COOLDOWN,
            Attempt.Outcome.FIRED, Attempt.Outcome.COOLDOWN);

        listening(mock(EquipmentReader.class))
            .onQuit(new PlayerQuitEvent(player, (Component) null, PlayerQuitEvent.QuitReason.DISCONNECTED));

        assertThat(fishes(player, rod, EquipmentSlot.HAND, PlayerFishEvent.State.CAUGHT_FISH, null))
            .containsExactly("potion player luck 0 600");
        pipeline.fire("damage_taken", player, chest, hit);
        assertThat(host.calls).containsExactly("potion player luck 0 600", "potion player resistance 1 80",
            "potion player regeneration 1 80");
        assertThat(errors).isEmpty();
    }

    /** The line above the hotbar that Iron Stance at {@code level} shows {@code wearer}, as the host writes it. */
    private static String ironStanceLine(String wearer, int level) {
        return "message " + wearer + " action_bar <green>Iron Stance <gray>heals you {enchantment=iron_stance, level="
            + level + ", player=" + wearer + ", target=" + wearer + "}";
    }

    @ParameterizedTest(name = "level {0}")
    @CsvSource({"1, 0.4", "2, 0.8"})
    void ironStanceHealsAndSlowsAWearerWhoCrouchesHurt(int level, String heal) {
        host.crouching.add("self");
        host.health.put("self", 50.0);

        assertThat(check(List.of(held("iron_stance", level, Slot.LEGS)), STILL)).containsExactly("heal self " + heal,
            "potion self slowness 1 30", ironStanceLine("self", level));
        assertThat(checks()).extracting(Attempt::outcome)
            .containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.FIRED);
        assertThat(protection.asked).isEmpty();
    }

    @Test
    void ironStanceShowsItsLineAtMostEveryTenSeconds() {
        List<TriggerBinding> bindings = registry.find("iron_stance").orElseThrow().triggers();
        assertThat(bindings).extracting(TriggerBinding::cooldown)
            .containsExactly(Duration.ZERO, Duration.ofSeconds(10));
        assertThat(bindings.getFirst().effects()).extracting(TypeUse::type).containsExactly("heal", "potion");
        assertThat(bindings.getLast().effects()).extracting(TypeUse::type).containsExactly("message");
        List<Held> legs = List.of(held("iron_stance", 1, Slot.LEGS));
        host.crouching.add("wearer");
        host.health.put("wearer", 50.0);

        assertThat(check(wearer, legs, STILL)).containsExactly("heal wearer 0.4", "potion wearer slowness 1 30",
            ironStanceLine("wearer", 1));
        assertThat(checkAgain(wearer, legs, STILL)).containsExactly("heal wearer 0.4", "potion wearer slowness 1 30");
        assertThat(checks(wearer)).extracting(Attempt::outcome)
            .containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.COOLDOWN);

        listening(mock(EquipmentReader.class))
            .onQuit(new PlayerQuitEvent(wearer, (Component) null, PlayerQuitEvent.QuitReason.DISCONNECTED));

        assertThat(checkAgain(wearer, legs, STILL)).containsExactly("heal wearer 0.4", "potion wearer slowness 1 30",
            ironStanceLine("wearer", 1));
        assertThat(checks(wearer)).extracting(Attempt::outcome)
            .containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.FIRED);
    }

    @Test
    void ironStanceDoesNothingAtFullHealthOrWhileOnlyTheKeyIsDown() {
        List<Held> legs = List.of(held("iron_stance", 2, Slot.LEGS));
        host.crouching.add("self");

        assertThat(check(legs, STILL)).isEmpty();
        assertThat(checks()).extracting(Attempt::outcome, Attempt::detail).containsExactly(
            tuple(Attempt.Outcome.CONDITION, "health_below"), tuple(Attempt.Outcome.CONDITION, "health_below"));

        host.crouching.clear();
        host.sneaking.add("self");
        host.health.put("self", 50.0);

        assertThat(check(legs, STILL)).isEmpty();
        assertThat(checks()).hasSize(2).allSatisfy(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.CONDITION);
            assertThat(attempt.detail()).isEqualTo("crouching");
            assertThat(attempt.notes()).containsExactly("The wearer does not crouch on their own feet.");
        });
    }

    @Test
    void ironStanceStopsForAWearerWhoHasNotTurnedTheView() {
        host.crouching.add("self");
        host.health.put("self", 50.0);
        MotionCheck unturned = new MotionCheck(false, false, 0, null, false, Duration.ofSeconds(61));

        assertThat(check(List.of(held("iron_stance", 2, Slot.LEGS)), unturned)).isEmpty();
        assertThat(checks()).hasSize(2).allSatisfy(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.CONDITION);
            assertThat(attempt.detail()).isEqualTo("crouching");
            assertThat(attempt.notes()).containsExactly("The wearer has not turned the view for more than 1m.");
        });
    }

    @Test
    void ironStanceHealsAsFastAsRegenerationOfItsLevel() {
        host.crouching.add("self");
        host.health.put("self", 50.0);
        long checkTicks = IntervalTickets.PERIOD.toMillis() / 50;
        EnchantmentDefinition ironStance = registry.find("iron_stance").orElseThrow();

        assertThat(ironStance.maxLevel()).isEqualTo(2);
        for (int level = 1; level <= ironStance.maxLevel(); level++) {
            // Regeneration heals 1 health each 50 >> amplifier ticks.
            double regeneration = (double) checkTicks / (50 >> (level - 1));
            List<String> calls = check(List.of(held("iron_stance", level, Slot.LEGS)), STILL);
            assertThat(calls).as("level %s", level).filteredOn(call -> call.startsWith("heal self ")).singleElement()
                .satisfies(call -> assertThat(Double.parseDouble(call.substring("heal self ".length())))
                    .isCloseTo(regeneration, within(1e-9)));
            assertThat(calls).as("level %s", level).filteredOn(call -> call.startsWith("potion self slowness "))
                .singleElement().satisfies(call -> assertThat(Long.parseLong(call.substring(call.lastIndexOf(' ') + 1)))
                    .isGreaterThan(checkTicks));
        }
    }

    /** The calls of a check in which Cure at {@code level} clears the effects of {@code wearer}. */
    private static List<String> cureClears(String wearer, int level) {
        return List.of("cleanse " + wearer + " [poison, blindness]", "message " + wearer
            + " action_bar <green>Cure <gray>cleanses you {enchantment=cure, level=" + level + ", player=" + wearer
            + ", target=" + wearer + "}");
    }

    @Test
    void cureClearsPoisonAndBlindnessThenWaitsTenSeconds() {
        List<Held> chest = List.of(held("cure", 3, Slot.CHEST));
        host.active.put("self poison", new RecordingHost.Active(0, 100));

        assertThat(check(chest, STILL)).containsExactlyElementsOf(cureClears("self", 3));
        assertThat(checks()).extracting(Attempt::outcome).containsExactly(Attempt.Outcome.FIRED);
        assertThat(protection.asked).isEmpty();
        assertThat(checkAgain(self, chest, STILL)).isEmpty();
        assertThat(checks()).extracting(Attempt::outcome).containsExactly(Attempt.Outcome.COOLDOWN);
        assertThat(registry.find("cure").orElseThrow().triggers()).singleElement()
            .satisfies(binding -> assertThat(binding.cooldown()).isEqualTo(Duration.ofSeconds(10)));
    }

    @Test
    void cureDoesNothingWithoutPoisonOrBlindnessAndStartsNoWait() {
        List<Held> chest = List.of(held("cure", 1, Slot.CHEST));
        host.active.put("self wither", new RecordingHost.Active(1, 200));

        assertThat(check(chest, STILL)).isEmpty();
        assertThat(checks()).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.CONDITION);
            assertThat(attempt.detail()).isEqualTo("has_potion");
            assertThat(attempt.notes()).isEmpty();
        });

        host.active.put("self blindness", new RecordingHost.Active(0, 60));

        assertThat(checkAgain(self, chest, STILL)).containsExactlyElementsOf(cureClears("self", 1));
        assertThat(checks()).extracting(Attempt::outcome).containsExactly(Attempt.Outcome.FIRED);
    }

    @Test
    void cureOnFourPiecesTriesOnce() {
        host.active.put("self poison", new RecordingHost.Active(0, 100));
        List<Held> pieces = List.of(held("cure", 1, Slot.HEAD), held("cure", 3, Slot.CHEST),
            held("cure", 2, Slot.LEGS), held("cure", 1, Slot.FEET));

        assertThat(check(pieces, STILL)).containsExactlyElementsOf(cureClears("self", 3));
        assertThat(checks()).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.FIRED);
            assertThat(attempt.level()).isEqualTo(3);
            assertThat(attempt.notes()).contains("On 4 items; it counts once, at its highest level, 3.");
        });
    }

    /** How long the potion effect of {@code use}, an effect of {@code definition}, lasts at the highest level. */
    private static Duration lastsAtMax(EnchantmentDefinition definition, TypeUse use) {
        Option<Duration> duration = Option.absent("duration", OptionTypes.duration(), "How long it lasts.");
        Option<Duration> step = Option.optional("duration-per-level", OptionTypes.duration(), Duration.ZERO,
            "What each level above the first adds.");
        return use.options().get(duration).plus(use.options().get(step).multipliedBy(definition.maxLevel() - 1));
    }

    @Test
    void cureWaitsLongerThanAnyShippedPoisonOrBlindnessLasts() {
        Option<String> potion = Option.absent("potion", OptionTypes.text(), "The potion effect.");
        Option<List<String>> potions = Option.absent("potions", OptionTypes.texts(), "The potion effects.");
        Set<String> cleared = Set.of("poison", "blindness");
        Map<String, Duration> longest = new LinkedHashMap<>();
        for (EnchantmentDefinition definition : registry.all()) {
            if (!definition.enabled()) {
                continue;
            }
            for (TriggerBinding binding : definition.triggers()) {
                for (TypeUse use : binding.effects()) {
                    boolean gives = switch (use.type()) {
                        case "potion" -> use.options().find(potion).filter(cleared::contains).isPresent();
                        case AuraPotion.ID -> use.options().find(potions).orElse(List.of()).stream()
                            .anyMatch(cleared::contains);
                        default -> false;
                    };
                    if (gives) {
                        longest.merge(definition.id(), lastsAtMax(definition, use),
                            (one, other) -> one.compareTo(other) >= 0 ? one : other);
                    }
                }
            }
        }
        Duration wait = registry.find("cure").orElseThrow().triggers().getFirst().cooldown();

        assertThat(longest).isNotEmpty().allSatisfy((id, lasts) -> assertThat(lasts).as(id).isLessThan(wait));
        assertThat(longest.values().stream().max(Comparator.naturalOrder())).contains(Duration.ofSeconds(5));
        assertThat(longest).containsEntry("viper", Duration.ofSeconds(5)).containsEntry("sniper", Duration.ofSeconds(5))
            .containsEntry("spiked_hook", Duration.ofSeconds(5)).containsEntry("acidrain", Duration.ofSeconds(4))
            .containsEntry("sandstorm", Duration.ofSeconds(3));
    }

    @Test
    void theWaitOfCureEndsWhenTheWearerLeavesTheServer() {
        List<Held> chest = List.of(held("cure", 1, Slot.CHEST));
        host.active.put("wearer poison", new RecordingHost.Active(0, 100));

        assertThat(checkAgain(wearer, chest, STILL)).containsExactlyElementsOf(cureClears("wearer", 1));
        assertThat(checks(wearer)).extracting(Attempt::outcome).containsExactly(Attempt.Outcome.FIRED);
        assertThat(checkAgain(wearer, chest, STILL)).isEmpty();
        assertThat(checks(wearer)).extracting(Attempt::outcome).containsExactly(Attempt.Outcome.COOLDOWN);

        listening(mock(EquipmentReader.class))
            .onQuit(new PlayerQuitEvent(wearer, (Component) null, PlayerQuitEvent.QuitReason.DISCONNECTED));

        assertThat(checkAgain(wearer, chest, STILL)).containsExactlyElementsOf(cureClears("wearer", 1));
        assertThat(checks(wearer)).extracting(Attempt::outcome).containsExactly(Attempt.Outcome.FIRED);
    }

    /** The calls of a fight in which Extinguish at {@code level} puts out the fire of {@link #self}, joined. */
    private static String extinguishPutsOut(int level) {
        return "extinguish self; sound self entity.generic.extinguish_fire 0.7 1.6; message self action_bar"
            + " <green>Extinguish <gray>puts out the fire {enchantment=extinguish, level=" + level
            + ", player=self, target=self}";
    }

    @Test
    void extinguishPutsOutOnlyABurnOfBeingOnFireAwayFromFire() {
        host.types.put("self", "player");

        assertThat(fight("extinguish", 3, "fire_tick")).isEqualTo(extinguishPutsOut(3));
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED);
        assertThat(protection.asked).isEmpty();
        for (String cause : List.of("fire", "lava", "hot_floor", "entity_attack", "projectile")) {
            assertThat(fight("extinguish", 3, cause)).as(cause).isEmpty();
            assertThat(lastAttempt()).as(cause).extracting(Attempt::outcome, Attempt::detail)
                .containsExactly(Attempt.Outcome.CONDITION, "damage_cause");
        }

        host.inFire.add("self");
        assertThat(fight("extinguish", 3, "fire_tick")).isEmpty();
        assertThat(lastAttempt()).extracting(Attempt::outcome, Attempt::detail)
            .containsExactly(Attempt.Outcome.CONDITION, "out_of_fire");

        host.types.put("self", "zombie");
        assertThat(fight("extinguish", 3, "fire_tick")).isEmpty();
        assertThat(lastAttempt()).extracting(Attempt::outcome, Attempt::detail)
            .containsExactly(Attempt.Outcome.CONDITION, "target_type");
    }

    @Test
    void aBurnCancelledAfterTheTriggerPutsNothingOut() {
        host.types.put("self", "player");

        assertThat(heldFight("extinguish", 3, "fire_tick", "damage", result -> result, true)).isEmpty();
        assertThat(outcomes()).containsExactly(Attempt.Outcome.CANCELLED);
        assertThat(lastAttempt().detail()).isEqualTo("the damage was cancelled");
        assertThat(protection.asked).isEmpty();
        assertThat(heldFight("extinguish", 3, "fire_tick", "damage", result -> result, false))
            .isEqualTo(extinguishPutsOut(3));
        assertThat(outcomes()).containsExactly(Attempt.Outcome.FIRED);
    }

    @Test
    void extinguishOnFourPiecesTriesOnce() {
        host.types.put("self", "player");
        host.calls.clear();
        List<Held> pieces = List.of(held("extinguish", 2, Slot.HEAD), held("extinguish", 1, Slot.CHEST),
            held("extinguish", 3, Slot.LEGS), held("extinguish", 1, Slot.FEET));

        pipeline.fire("damage_taken", self, pieces, activation -> activation.set(Keys.CAUSE, "fire_tick")
            .set(Keys.DAMAGE, new DamageBox(1)));

        assertThat(errors).isEmpty();
        assertThat(String.join("; ", host.calls)).isEqualTo(extinguishPutsOut(3));
        assertThat(pipeline.trace().of(self.getUniqueId())).singleElement().satisfies(attempt -> {
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.FIRED);
            assertThat(attempt.level()).isEqualTo(3);
            assertThat(attempt.notes()).contains("On 4 items; it counts once, at its highest level, 3.");
        });
    }

    @Test
    void extinguishLeavesTheFirstBurnAndNeverMatchesFireResistance() {
        EnchantmentDefinition extinguish = registry.find("extinguish").orElseThrow();
        TriggerBinding binding = extinguish.triggers().getFirst();
        double chance = binding.chance().at(extinguish.maxLevel()) / 100;
        // A fire of 15 seconds burns 1 health each second, and a burn comes only while no roll before it put the fire
        // out.
        double burnt = (1 - Math.pow(1 - chance, 15)) / chance;

        assertThat(extinguish.triggers()).hasSize(1);
        assertThat(chance).isLessThan(1);
        assertThat(binding.defends()).isFalse();
        assertThat(binding.effects()).allSatisfy(use -> assertThat(types.effects().find(use.type()).orElseThrow()
            .stage()).as(use.type()).isEqualTo(Effect.Stage.OUTCOME));
        assertThat(burnt).isBetween(1.0, 7.5);
    }

    @Test
    void nightfallIsNoStrongerThanIceFreezeAndNoLongerThanBlackout() {
        Map<String, Double> chance = new LinkedHashMap<>();
        Map<String, Duration> lasts = new LinkedHashMap<>();
        for (String id : List.of("nightfall", "icefreeze", "blackout")) {
            EnchantmentDefinition definition = registry.find(id).orElseThrow();
            TriggerBinding binding = definition.triggers().getFirst();
            chance.put(id, binding.chance().at(definition.maxLevel()) / 100);
            lasts.put(id, lastsAtMax(definition, binding.effects().getFirst()));
        }

        assertThat(lasts).containsEntry("nightfall", Duration.ofSeconds(5));
        assertThat(chance.get("nightfall") * lasts.get("nightfall").toMillis())
            .isLessThanOrEqualTo(chance.get("icefreeze") * lasts.get("icefreeze").toMillis());
        assertThat(lasts.get("nightfall")).isLessThanOrEqualTo(lasts.get("blackout"));
    }
}
