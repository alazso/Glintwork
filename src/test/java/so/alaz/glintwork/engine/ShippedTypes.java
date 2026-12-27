package so.alaz.glintwork.engine;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.random.RandomGenerator;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.drop.CatchEffects;
import so.alaz.glintwork.drop.DeathEffects;
import so.alaz.glintwork.drop.DropEffects;
import so.alaz.glintwork.drop.DropStats;
import so.alaz.glintwork.drop.FakeBreakXp;
import so.alaz.glintwork.drop.HeadTable;
import so.alaz.glintwork.drop.PendingXp;
import so.alaz.glintwork.mechanic.Allies;
import so.alaz.glintwork.mechanic.AllyGuard;
import so.alaz.glintwork.mechanic.AllyStats;
import so.alaz.glintwork.mechanic.AuraEffects;
import so.alaz.glintwork.mechanic.AuraStats;
import so.alaz.glintwork.mechanic.BlockEffect;
import so.alaz.glintwork.mechanic.FakeAllyServer;
import so.alaz.glintwork.mechanic.FakeFlight;
import so.alaz.glintwork.mechanic.FakePvp;
import so.alaz.glintwork.mechanic.FakeRageView;
import so.alaz.glintwork.mechanic.FakeRepair;
import so.alaz.glintwork.mechanic.FakeFarm;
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
import so.alaz.glintwork.mechanic.ProjectileEffects;
import so.alaz.glintwork.mechanic.PvpEffects;
import so.alaz.glintwork.mechanic.PvpStats;
import so.alaz.glintwork.mechanic.RageEffects;
import so.alaz.glintwork.mechanic.RageStore;
import so.alaz.glintwork.mechanic.RepairEffects;
import so.alaz.glintwork.mechanic.RepairStats;
import so.alaz.glintwork.mechanic.SummonEffects;

/** The built-in engine types, with the server names the enchantment files inside the plugin jar use. */
public final class ShippedTypes {

    /** The block groups of the shipped {@code groups.yml}. */
    public static final Set<String> BLOCK_GROUPS = Set.of("ores", "tree_logs", "fungus_stems", "tree_leaves",
        "fungus_caps", "blast_blocks", "farm_crops", "tillable", "soil", "glass");
    /** The entity groups of the shipped {@code groups.yml}. */
    public static final Set<String> ENTITY_GROUPS = Set.of("end_mobs", "nether_mobs", "allure_spared");
    /** The potion effects the shipped files may name. */
    public static final List<String> POTIONS = List.of("night_vision", "health_boost", "poison", "water_breathing",
        "fire_resistance", "speed", "strength", "resistance", "slowness", "mining_fatigue", "jump_boost", "haste",
        "blindness", "nausea", "wither", "hunger", "weakness", "regeneration", "absorption", "darkness",
        "levitation", "luck");
    /** The potion effects of {@link #POTIONS} the server counts as beneficial. */
    public static final Set<String> BENEFICIAL = Set.of("night_vision", "health_boost", "water_breathing",
        "fire_resistance", "speed", "strength", "resistance", "jump_boost", "haste", "regeneration", "absorption",
        "luck");

    private ShippedTypes() {
    }

    /**
     * The registries with every built-in type, as the plugin registers them, over a host that only records. A file
     * may name the block and entity groups of the parse in progress, as in the plugin, and {@link #BLOCK_GROUPS}
     * and {@link #ENTITY_GROUPS} outside one.
     *
     * @param groups the ids of the item groups a condition may name
     */
    public static EngineTypes of(Set<String> groups) {
        EngineTypes types = EngineTypes.empty();
        RecordingHost host = new RecordingHost();
        host.beneficial.addAll(BENEFICIAL);
        Names names = new Names(() -> POTIONS, () -> List.of("zombie", "player"),
            () -> List.of("entity.generic.explode", "entity.generic.extinguish_fire", "item.firecharge.use"),
            () -> List.of("explosion"),
            () -> List.of("entity_attack", "entity_sweep_attack", "fall", "fire_tick", "projectile"), () -> groups,
            () -> Vocabulary.parsing().map(Vocabulary::blockGroups).orElse(BLOCK_GROUPS),
            () -> Vocabulary.parsing().map(Vocabulary::entityGroups).orElse(ENTITY_GROUPS),
            () -> new TestMaterials().items());
        BuiltInTriggers.register(types.triggers());
        BuiltInPassives.register(types.passives(), names.potions(), () -> List.of("max_health"));
        BuiltInTargets.register(types.targets());
        ProjectileStats projectiles = new ProjectileStats();
        BuiltInEffects.register(types, host, names, new RecordingProtection(host.calls), Relations.NONE,
            projectiles);
        BuiltInConditions.register(types, host, names, Relations.NONE);
        BuiltInState.register(types, new Marks(() -> 0L), host);
        MiningEffects.register(types, names, new BlockEffect.Context(new RecordingProtection(host.calls),
            new FakeWorld(), () -> ItemGroups.EMPTY, new MiningLimit(() -> 64, () -> 0L), new MiningStats()));
        FakeWorld world = new FakeWorld();
        FarmStats farming = new FarmStats();
        FarmEffects.register(types, names, new FarmEffect.Context(new RecordingProtection(host.calls), world,
            new FakeFarm(world), () -> ItemGroups.EMPTY, new MiningLimit(() -> 64, () -> 0L), farming),
            new BlockEffect.Context(new RecordingProtection(host.calls), world, () -> ItemGroups.EMPTY,
                new MiningLimit(() -> 64, () -> 0L), farming.harvests()));
        FakeWebs webs = new FakeWebs();
        ProjectileEffects.register(types, new ProjectileEffects.Context(new FakeVolleys(),
            new RecordingProtection(host.calls), webs, webs.ledger(projectiles), projectiles));
        DropStats dropStats = new DropStats();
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
        DropEffects.register(types, scripted, dropStats, new PendingXp(dropStats), new FakeBreakXp());
        CatchEffects.register(types, names);
        DeathEffects.register(types, scripted, () -> new HeadTable(Map.of()));
        PvpEffects.register(types, names, new PvpEffects.Context(new FakePvp(host.calls), () -> ItemGroups.EMPTY,
            scripted, new PvpStats()));
        RageEffects.register(types, new RageEffects.Context(host, new RageStore(() -> 0L), new FakeRageView(),
            event -> true));
        RepairEffects.register(types, new RepairEffects.Context(new FakeRepair(host.calls), new RepairStats()));
        AuraEffects.register(types, names, new AuraEffects.Context(host, new RecordingProtection(host.calls),
            Relations.NONE, new AuraStats()));
        FlightEffects.register(types, new FlightKeeper(new FlightKeeper.Context(new FakeFlight(host.calls), host,
            Relations.NONE, new RecordingProtection(host.calls), FlightView.NONE, new FlightStats(), id -> true,
            () -> 0L)));
        AllyStats allyStats = new AllyStats();
        Allies allies = new Allies(() -> 0L, allyStats);
        RecordingProtection allyProtection = new RecordingProtection(host.calls);
        SummonEffects.register(types, new SummonEffects.Context(host, allyProtection,
            new AllyGuard(host, allies, Relations.NONE, allyProtection, id -> null), allies, new FakeAllyServer(),
            () -> new SummonEffects.Caps(16, 24), allyStats));
        return types;
    }
}
