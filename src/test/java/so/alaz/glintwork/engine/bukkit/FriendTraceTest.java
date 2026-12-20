package so.alaz.glintwork.engine.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Fireball;
import org.bukkit.entity.Interaction;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.Trident;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityTargetEvent.TargetReason;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import so.alaz.glintwork.config.RelationSettings;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.engine.Attempt;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Execution;
import so.alaz.glintwork.engine.FriendPath;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Pipeline;
import so.alaz.glintwork.engine.ProjectileLines;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.engine.Relations.Relation;
import so.alaz.glintwork.engine.Scaled;
import so.alaz.glintwork.engine.Shot;
import so.alaz.glintwork.engine.Types;
import so.alaz.glintwork.hook.RelationProvider;
import so.alaz.glintwork.hook.TeamBoard;
import so.alaz.glintwork.hook.TeamRelations;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.taffy.config.ConfigReader;
import so.alaz.taffy.platform.Scheduler;

class FriendTraceTest {

    private static final String FRIEND = BuiltInTriggers.PROJECTILE_FRIEND;
    private static final Duration TICK = Duration.ofMillis(50);

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    private static TriggerBinding noting(String trigger) {
        return new TriggerBinding(trigger, Scaled.constant(100), Duration.ZERO, false, false, Options.NONE, List.of(),
            List.of(new TypeUse("note", Options.NONE)));
    }

    private static EnchantmentRegistry registry(boolean doctorEnabled) {
        return EnchantmentRegistry.of(List.of(
            new EnchantmentDefinition("doctor", doctorEnabled, 3, Set.of("bow"), Set.of(), Set.of(), Set.of(),
                List.of(noting(FRIEND)), List.of(), null),
            new EnchantmentDefinition("venom", true, 5, Set.of("bow"), Set.of(), Set.of(), Set.of(),
                List.of(noting(BuiltInTriggers.PROJECTILE_HIT)), List.of(), null)));
    }

    /** Doctor III, whose projectile_friend binding sets {@code per}. */
    private static EnchantmentRegistry perRegistry(String per) {
        return EnchantmentRegistry.of(List.of(new EnchantmentDefinition("doctor", true, 3, Set.of("bow"), Set.of(),
            Set.of(), Set.of(), List.of(new TriggerBinding(FRIEND, Scaled.constant(100), Duration.ZERO, false, false,
                options(per), List.of(), List.of(new TypeUse("note", Options.NONE)))), List.of(), null)));
    }

    /** The options of projectile_friend with per set to {@code per}. */
    private static Options options(String per) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("per", per);
        return OptionSchema.of(BuiltInTriggers.PER_FRIEND).read(new ConfigReader(yaml, line -> { }), "");
    }

    /** What the enchantments ran their effect for: the trigger, the victim and the projectile's shot. */
    private final List<String> notes = new ArrayList<>();

    private EngineTypes noteTypes() {
        EngineTypes types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());
        types.effects().register(Types.effect("note", "Records what it ran for.", OptionSchema.NONE,
            (activation, options) -> notes.add(activation.enchantment() + " " + activation.trigger() + " "
                + activation.get(Keys.VICTIM).orElseThrow().getName() + " " + activation.get(Keys.SHOT).orElseThrow()
                .id().equals(activation.get(Keys.PROJECTILE).orElseThrow().getUniqueId()))));
        return types;
    }

    private EnchantmentRegistry registry = registry(true);
    private final Set<String> denied = new HashSet<>();
    private final Pipeline pipeline = new Pipeline(() -> registry, noteTypes(), new Random(7),
        (actor, enchantment) -> denied.contains(enchantment), () -> new Budget(8, 4),
        (source, error) -> notes.add("error " + error), new ProjectileStats());

    private final World world = mock(World.class);
    private final World nether = mock(World.class);
    private final Map<UUID, Player> players = new HashMap<>();
    private final Map<UUID, Vector> feet = new HashMap<>();
    private final Set<UUID> friends = new HashSet<>();
    private final Set<UUID> foreign = new HashSet<>();
    private final Set<List<Integer>> unloaded = new HashSet<>();
    private final Set<List<Integer>> unowned = new HashSet<>();
    private @Nullable BoundingBox wall;
    private @Nullable String friendless;

    /** Friends are the players in {@link #friends}; {@link #friendless} says why no one is. */
    private final Relations byList = new Relations() {
        @Override
        public Relation between(LivingEntity actor, LivingEntity other) {
            return friends.contains(other.getUniqueId()) ? Relation.FRIENDLY : Relation.NEUTRAL;
        }

        @Override
        public @Nullable String friendless(LivingEntity actor) {
            return friendless;
        }
    };
    private Relations relations = byList;

    private final Scheduler scheduler = mock(Scheduler.class);
    private final Map<UUID, Runnable> steps = new HashMap<>();
    private final Map<UUID, Runnable> retirements = new HashMap<>();
    private final Map<UUID, ScheduledTask> tasks = new HashMap<>();
    private final ProjectileStats stats = new ProjectileStats();
    private final AtomicLong clock = new AtomicLong(5_000);
    private final FriendTrace trace = new FriendTrace(pipeline, new Relations() {
        @Override
        public Relation between(LivingEntity actor, LivingEntity other) {
            return relations.between(actor, other);
        }

        @Override
        public @Nullable String friendless(LivingEntity actor) {
            return relations.friendless(actor);
        }
    }, scheduler, () -> registry, stats, clock::get);

    private final Player archer = player("archer", 0, 0);
    private final Map<UUID, Vector> positions = new HashMap<>();
    private final Map<UUID, World> worlds = new HashMap<>();
    private MockedStatic<Bukkit> bukkit;

    @BeforeEach
    void aServer() {
        when(world.getUID()).thenReturn(id("overworld"));
        when(nether.getUID()).thenReturn(id("nether"));
        when(world.isChunkLoaded(anyInt(), anyInt())).thenAnswer(call -> !unloaded.contains(
            List.of(call.getArgument(0, Integer.class), call.getArgument(1, Integer.class))));
        when(world.rayTraceBlocks(any(Location.class), any(Vector.class), anyDouble(), any(FluidCollisionMode.class),
            anyBoolean())).thenAnswer(call -> {
                Location start = call.getArgument(0);
                return wall == null ? null : wall.rayTrace(start.toVector(), call.getArgument(1),
                    call.getArgument(2, Double.class));
            });
        when(world.getNearbyEntities(any(BoundingBox.class), any())).thenAnswer(call -> {
            BoundingBox box = call.getArgument(0);
            Predicate<Entity> filter = call.getArgument(1);
            return players.values().stream().filter(player -> box.overlaps(boxOf(player.getUniqueId())))
                .filter(filter).map(Entity.class::cast).toList();
        });
        when(scheduler.repeatingEntity(any(Entity.class), any(Runnable.class), any(Runnable.class),
            any(Duration.class), any(Duration.class))).thenAnswer(call -> {
                UUID projectile = call.getArgument(0, Entity.class).getUniqueId();
                steps.put(projectile, call.getArgument(1));
                retirements.put(projectile, call.getArgument(2));
                ScheduledTask task = mock(ScheduledTask.class);
                tasks.put(projectile, task);
                return task;
            });
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(any(Entity.class)))
            .thenAnswer(call -> !foreign.contains(call.getArgument(0, Entity.class).getUniqueId()));
        bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(any(World.class), anyInt(), anyInt()))
            .thenAnswer(call -> !unowned.contains(List.of(call.getArgument(1, Integer.class),
                call.getArgument(2, Integer.class))));
    }

    @AfterEach
    void closeTheServer() {
        bukkit.close();
    }

    private BoundingBox boxOf(UUID player) {
        Vector at = feet.get(player);
        return new BoundingBox(at.getX() - 0.3, at.getY(), at.getZ() - 0.3, at.getX() + 0.3, at.getY() + 1.8,
            at.getZ() + 0.3);
    }

    /** A player online in survival mode standing at {@code x} 64 {@code z}. */
    private Player player(String name, double x, double z) {
        Player player = mock(Player.class);
        UUID id = id(name);
        when(player.getUniqueId()).thenReturn(id);
        when(player.getName()).thenReturn(name);
        when(player.isOnline()).thenReturn(true);
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(player.getBoundingBox()).thenAnswer(call -> boxOf(id));
        feet.put(id, new Vector(x, 64, z));
        players.put(id, player);
        return player;
    }

    /** A friend of {@link #archer} standing at {@code x} 64 {@code z}. */
    private Player friend(String name, double x, double z) {
        Player friend = player(name, x, z);
        friends.add(friend.getUniqueId());
        return friend;
    }

    /**
     * An arrow {@link #archer} shot with {@code enchantment} III, the projectile {@code name} of the shot
     * {@code shot}, at {@code x} 65 0 and flying along x at 3 blocks a tick.
     */
    private Arrow arrow(String name, String shot, String enchantment, double x) {
        Arrow arrow = mock(Arrow.class);
        UUID id = id(name);
        when(arrow.getUniqueId()).thenReturn(id);
        when(arrow.getPersistentDataContainer()).thenReturn(new CopiedData());
        when(arrow.getShooter()).thenReturn(archer);
        when(arrow.isValid()).thenReturn(true);
        positions.put(id, new Vector(x, 65, 0));
        worlds.put(id, world);
        when(arrow.getLocation()).thenAnswer(call -> positions.get(id).toLocation(worlds.get(id)));
        when(arrow.getWorld()).thenAnswer(call -> worlds.get(id));
        when(arrow.getVelocity()).thenReturn(new Vector(3, 0, 0));
        ShotData.write(arrow, StoredEnchant.of(ItemState.EMPTY.with(enchantment, 3), registry),
            new Shot(id(shot), id, !shot.equals(name), false, "minecraft:bow"), EquipmentSlot.HAND);
        return arrow;
    }

    private Arrow doctorArrow(String name, double x) {
        return arrow(name, name, "doctor", x);
    }

    /** Moves {@code arrow} to {@code x} 65 0 and runs one step of its trace. */
    private void flyTo(Arrow arrow, double x) {
        positions.put(arrow.getUniqueId(), new Vector(x, 65, 0));
        steps.get(arrow.getUniqueId()).run();
    }

    /** Runs {@code times} steps of the trace of {@code arrow} where it is. */
    private void stepInPlace(Arrow arrow, int times) {
        for (int step = 0; step < times; step++) {
            steps.get(arrow.getUniqueId()).run();
        }
    }

    private String friendsLine() {
        return ProjectileLines.value(stats, "Friends");
    }

    private static String heal(String friend) {
        return "doctor projectile_friend " + friend;
    }

    @Test
    void aTracedArrowReachesAFriendItFliesThroughOnceAndLeavesTheArrowAlone() {
        friend("Alex", 5, 0);
        Arrow arrow = doctorArrow("arrow", 0);

        trace.start(arrow);
        verify(scheduler).repeatingEntity(any(Entity.class), any(Runnable.class), any(Runnable.class), any(), any());
        verify(scheduler).repeatingEntity(arrow, steps.get(arrow.getUniqueId()), retirements.get(arrow.getUniqueId()),
            TICK, TICK);
        assertThat(notes).isEmpty();
        flyTo(arrow, 3);
        flyTo(arrow, 6);
        flyTo(arrow, 9);

        assertThat(notes).containsExactly(heal("Alex") + " true");
        assertThat(friendsLine()).isEqualTo("1 reached by the trace, 0 by a hit, 0 reached again in the same shot,"
            + " 1 projectiles traced now, 0 not traced (at most 256), 0 shots of a player with no friends,"
            + " 0 trace restarts after a jump, 0 reached unchecked while the record of shots was full");
        verify(arrow, never()).setVelocity(any());
        verify(arrow, never()).remove();
        assertThat(pipeline.trace().of(archer.getUniqueId())).singleElement().satisfies(attempt -> {
            assertThat(attempt.trigger()).isEqualTo(FRIEND);
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.FIRED);
        });
    }

    @Test
    void aFriendBothPartsOfAStepCrossIsReachedOnceAndNotCountedAgain() {
        friend("Alex", 3, 0);
        Arrow arrow = doctorArrow("arrow", 0);

        trace.start(arrow);
        flyTo(arrow, 3);
        flyTo(arrow, 6);

        assertThat(notes).containsExactly(heal("Alex") + " true");
        assertThat(friendsLine()).startsWith("1 reached by the trace, 0 by a hit, 0 reached again in the same shot,");
    }

    @Test
    void theMoveOfTheFirstTickIsTracedFromTheLaunch() {
        friend("Alex", 2, 0);
        Arrow arrow = doctorArrow("arrow", 0);
        when(arrow.getVelocity()).thenReturn(new Vector());

        trace.start(arrow);
        flyTo(arrow, 3);

        assertThat(notes).containsExactly(heal("Alex") + " true");
    }

    @Test
    void aMultishotVolleyThroughAFriendReachesThemOnce() {
        friend("Alex", 5, 0);
        Arrow centre = arrow("centre", "centre", "doctor", 0);
        Arrow left = arrow("left", "centre", "doctor", 0);
        Arrow right = arrow("right", "centre", "doctor", 0);

        for (Arrow arrow : List.of(centre, left, right)) {
            trace.start(arrow);
        }
        for (Arrow arrow : List.of(left, centre, right)) {
            flyTo(arrow, 3);
        }

        assertThat(notes).containsExactly(heal("Alex") + " false");
        assertThat(friendsLine()).startsWith("1 reached by the trace, 0 by a hit, 2 reached again in the same shot,"
            + " 3 projectiles traced now");
    }

    @Test
    void underPerShotASideArrowThatReachesAFriendFirstLeavesThemToTheArrowTheShotBeganWith() {
        registry = perRegistry("shot");
        friend("Alex", 5, 0);
        Arrow lead = arrow("lead", "lead", "doctor", 0);
        Arrow side = arrow("side", "lead", "doctor", 0);
        trace.start(lead);
        trace.start(side);

        flyTo(side, 3);
        flyTo(lead, 3);

        assertThat(notes).containsExactly(heal("Alex") + " true");
        assertThat(friendsLine()).startsWith("1 reached by the trace, 0 by a hit, 0 reached again in the same shot,");
        assertThat(pipeline.trace().of(archer.getUniqueId())).extracting(Attempt::outcome)
            .containsExactlyInAnyOrder(Attempt.Outcome.ONCE, Attempt.Outcome.FIRED);
    }

    @Test
    void underPerShotAHitOfASideArrowLeavesTheFriendToTheArrowTheShotBeganWith() {
        registry = perRegistry("shot");
        Player alex = friend("Alex", 5, 0);
        EntityDamageByEntityEvent side = aStrike(arrow("side", "lead", "doctor", 0), alex);
        EntityDamageByEntityEvent lead = aStrike(arrow("lead", "lead", "doctor", 0), alex);

        trace.hit(side);
        trace.hit(lead);

        verify(side).setCancelled(true);
        verify(lead).setCancelled(true);
        assertThat(notes).containsExactly(heal("Alex") + " true");
        assertThat(friendsLine()).startsWith("0 reached by the trace, 1 by a hit, 0 reached again in the same shot,");
    }

    @Test
    void underPerProjectileAnArrowWhoseTurnIsSpentLeavesTheFriendItReachesToAnotherArrowOfTheShot() {
        registry = perRegistry("projectile");
        friend("Alex", 5, 0);
        friend("Sam", 11, 0);
        Arrow first = arrow("first", "first", "doctor", 0);
        Arrow second = arrow("second", "first", "doctor", 0);
        trace.start(first);
        trace.start(second);

        flyTo(first, 3);
        flyTo(first, 9);
        flyTo(second, 9);

        assertThat(notes).containsExactly(heal("Alex") + " true", heal("Sam") + " false");
        assertThat(friendsLine()).startsWith("2 reached by the trace, 0 by a hit, 1 reached again in the same shot,");
    }

    @Test
    void anotherShotReachesTheSameFriendAgain() {
        friend("Alex", 5, 0);
        Arrow first = doctorArrow("first", 0);
        Arrow second = doctorArrow("second", 0);

        trace.start(first);
        trace.start(second);
        flyTo(first, 3);
        flyTo(second, 3);

        assertThat(notes).containsExactly(heal("Alex") + " true", heal("Alex") + " true");
    }

    @Test
    void theFriendsAPathCrossesAreReachedNearestFirst() {
        friend("Sam", 6, 0.4);
        friend("Alex", 2, 0);
        Arrow arrow = doctorArrow("arrow", 0);
        when(arrow.getVelocity()).thenReturn(new Vector());

        trace.start(arrow);
        flyTo(arrow, 9);

        assertThat(notes).containsExactly(heal("Alex") + " true", heal("Sam") + " true");
    }

    @Test
    void onlyAFriendIsReached() {
        player("stranger", 2, 0);
        Player spectator = friend("ghost", 3, 0);
        when(spectator.getGameMode()).thenReturn(GameMode.SPECTATOR);
        Player dead = friend("fallen", 4, 0);
        when(dead.isDead()).thenReturn(true);
        friend("beside", 5, 0.91);
        friends.add(archer.getUniqueId());
        friend("Alex", 6.5, 0);

        Arrow arrow = doctorArrow("arrow", 0);
        trace.start(arrow);
        flyTo(arrow, 3);

        assertThat(notes).containsExactly(heal("Alex") + " true");
    }

    @Test
    void aFriendInsideAHouseIsNotReachedThroughItsWallButIsThroughTheOpenDoor() {
        friend("Alex", 5, 0);
        wall = new BoundingBox(4, 64, -2, 4.0625, 67, 2);

        Arrow walled = doctorArrow("walled", 0);
        trace.start(walled);
        flyTo(walled, 3);
        flyTo(walled, 6);

        assertThat(notes).isEmpty();

        wall = new BoundingBox(4, 66, -2, 4.0625, 67, 2);
        Arrow door = doctorArrow("door", 0);
        trace.start(door);
        flyTo(door, 3);

        assertThat(notes).containsExactly(heal("Alex") + " true");
    }

    @Test
    void aPartThatTouchesAChunkNotLoadedOrOwnedHereIsNotTraced() {
        friend("Alex", 5, 0);
        Arrow arrow = doctorArrow("arrow", 0);
        trace.start(arrow);

        unloaded.add(List.of(0, 0));
        flyTo(arrow, 3);
        unloaded.clear();
        unowned.add(List.of(0, -1));
        flyTo(arrow, 3);

        assertThat(notes).isEmpty();
        verify(world, never()).getNearbyEntities(any(BoundingBox.class), any());

        unowned.clear();
        flyTo(arrow, 3);
        assertThat(notes).containsExactly(heal("Alex") + " true");
    }

    @Test
    void aPlayerAnotherThreadOwnsIsNotRead() {
        Player alex = friend("Alex", 5, 0);
        foreign.add(alex.getUniqueId());
        Arrow arrow = doctorArrow("arrow", 0);

        trace.start(arrow);
        flyTo(arrow, 3);

        assertThat(notes).isEmpty();
        verify(alex, never()).getBoundingBox();
    }

    @Test
    void aJumpThroughAGatewayRestartsTheTraceWithoutReachingAnyone() {
        friend("Alex", 5, 0);
        Arrow arrow = doctorArrow("arrow", -10);
        trace.start(arrow);

        flyTo(arrow, 4);
        assertThat(notes).isEmpty();
        assertThat(friendsLine()).contains(", 1 trace restarts after a jump,");

        flyTo(arrow, 7);
        assertThat(notes).containsExactly(heal("Alex") + " true");
    }

    @Test
    void aPortalToAnotherWorldRestartsTheTrace() {
        friend("Alex", 5, 0);
        Arrow arrow = doctorArrow("arrow", 3);
        trace.start(arrow);

        worlds.put(arrow.getUniqueId(), nether);
        flyTo(arrow, 3.5);

        assertThat(notes).isEmpty();
        assertThat(friendsLine()).contains(", 1 trace restarts after a jump,");
        verify(nether, never()).getNearbyEntities(any(BoundingBox.class), any());
    }

    @Test
    void aStepWhileAnotherThreadOwnsTheShooterTracesNothingAndTheNextGoesOnFromTheLastTrace() {
        friend("Alex", 4, 0);
        Arrow arrow = doctorArrow("arrow", 0);
        when(arrow.getVelocity()).thenReturn(new Vector());
        trace.start(arrow);

        foreign.add(archer.getUniqueId());
        flyTo(arrow, 3);
        flyTo(arrow, 6);
        assertThat(notes).isEmpty();

        foreign.clear();
        flyTo(arrow, 7);
        assertThat(notes).containsExactly(heal("Alex") + " true");
        assertThat(friendsLine()).contains(", 0 trace restarts after a jump,");
    }

    @Test
    void theTraceStopsWhenTheArrowSticksIsRemovedGrowsOldOrItsShooterLeaves() {
        Arrow stuck = doctorArrow("stuck", 0);
        Arrow removed = doctorArrow("removed", 0);
        Arrow old = doctorArrow("old", 0);
        Arrow left = doctorArrow("left", 0);
        Arrow flying = doctorArrow("flying", 0);
        for (Arrow arrow : List.of(stuck, removed, old, left, flying)) {
            trace.start(arrow);
        }
        assertThat(trace.tracing()).isEqualTo(5);

        when(stuck.isInBlock()).thenReturn(true);
        when(removed.isValid()).thenReturn(false);
        stepInPlace(old, FriendTrace.OLDEST);
        for (Arrow arrow : List.of(stuck, removed, old, flying)) {
            flyTo(arrow, 1);
        }
        assertThat(trace.tracing()).isEqualTo(2);
        for (Arrow arrow : List.of(stuck, removed, old)) {
            verify(tasks.get(arrow.getUniqueId())).cancel();
        }
        verify(tasks.get(flying.getUniqueId()), never()).cancel();

        when(archer.isOnline()).thenReturn(false);
        flyTo(left, 1);
        flyTo(flying, 2);

        assertThat(trace.tracing()).isZero();
        assertThat(friendsLine()).contains("0 projectiles traced now");
    }

    @Test
    void theTwoHundredthStepStillReachesAFriend() {
        friend("Alex", 5, 0);
        Arrow arrow = doctorArrow("arrow", 0);
        trace.start(arrow);
        stepInPlace(arrow, FriendTrace.OLDEST - 1);
        assertThat(notes).isEmpty();

        flyTo(arrow, 3);

        assertThat(notes).hasSize(1);
        assertThat(trace.tracing()).isOne();
    }

    @Test
    void aTraceEndsAfter200StepsThoughItsArrowNeverAges() {
        Arrow frozen = doctorArrow("frozen", 0);
        trace.start(frozen);

        stepInPlace(frozen, FriendTrace.OLDEST);
        assertThat(trace.tracing()).isOne();
        verify(tasks.get(frozen.getUniqueId()), never()).cancel();

        stepInPlace(frozen, 1);
        assertThat(trace.tracing()).isZero();
        verify(tasks.get(frozen.getUniqueId())).cancel();
        assertThat(friendsLine()).contains("0 projectiles traced now");
    }

    @Test
    void aRetiredOrStoppedTraceEndsOnce() {
        Arrow retired = doctorArrow("retired", 0);
        Arrow stopped = doctorArrow("stopped", 0);
        trace.start(retired);
        trace.start(stopped);

        retirements.get(retired.getUniqueId()).run();
        retirements.get(retired.getUniqueId()).run();
        when(stopped.isValid()).thenReturn(false);
        flyTo(stopped, 1);
        retirements.get(stopped.getUniqueId()).run();

        assertThat(trace.tracing()).isZero();
        verify(tasks.get(stopped.getUniqueId())).cancel();
        assertThat(friendsLine()).contains(", 0 projectiles traced now");
    }

    @Test
    void atMost256ProjectilesAreTracedAtOnce() {
        List<Arrow> arrows = new ArrayList<>();
        for (int index = 0; index <= FriendPath.MOST_TRACES; index++) {
            arrows.add(doctorArrow("arrow " + index, 0));
        }

        arrows.forEach(trace::start);

        assertThat(trace.tracing()).isEqualTo(FriendPath.MOST_TRACES);
        assertThat(steps).doesNotContainKey(arrows.getLast().getUniqueId());
        assertThat(friendsLine()).contains("256 projectiles traced now, 1 not traced (at most 256)");

        retirements.get(arrows.getFirst().getUniqueId()).run();
        trace.start(arrows.getLast());
        assertThat(steps).containsKey(arrows.getLast().getUniqueId());
    }

    @Test
    void aTraceTheSchedulerRefusesEndsAtOnce() {
        Arrow arrow = doctorArrow("arrow", 0);
        doReturn(null).when(scheduler).repeatingEntity(any(Entity.class), any(Runnable.class), any(Runnable.class),
            any(Duration.class), any(Duration.class));

        trace.start(arrow);

        assertThat(trace.tracing()).isZero();
        assertThat(friendsLine()).contains("0 projectiles traced now");
    }

    @Test
    void aShotThatCannotStartProjectileFriendIsNotTraced() {
        Arrow venom = arrow("venom", "venom", "venom", 0);
        Arrow unrecorded = mock(Arrow.class);
        when(unrecorded.getPersistentDataContainer()).thenReturn(new CopiedData());
        when(unrecorded.getShooter()).thenReturn(archer);
        Arrow mobs = doctorArrow("skeleton's", 0);
        when(mobs.getShooter()).thenReturn(mock(Skeleton.class));
        Arrow elsewhere = doctorArrow("elsewhere", 0);
        Player away = player("away", 50, 50);
        when(elsewhere.getShooter()).thenReturn(away);
        foreign.add(away.getUniqueId());
        Arrow gone = doctorArrow("gone", 0);
        Player quit = player("quit", 0, 0);
        when(quit.isOnline()).thenReturn(false);
        when(gone.getShooter()).thenReturn(quit);

        for (Arrow arrow : List.of(venom, unrecorded, mobs, elsewhere, gone)) {
            trace.start(arrow);
        }

        verify(scheduler, never()).repeatingEntity(any(Entity.class), any(Runnable.class), any(Runnable.class),
            any(Duration.class), any(Duration.class));
    }

    @Test
    void aSwitchedOffOrDeniedDoctorStartsNoTrace() {
        Arrow denial = doctorArrow("denied", 0);
        denied.add("doctor");
        trace.start(denial);
        denied.clear();

        Arrow off = doctorArrow("off", 0);
        registry = registry(false);
        trace.start(off);

        verify(scheduler, never()).repeatingEntity(any(Entity.class), any(Runnable.class), any(Runnable.class),
            any(Duration.class), any(Duration.class));
        assertThat(pipeline.trace().of(archer.getUniqueId())).isEmpty();
    }

    @Test
    void whileEverythingStandsByNoTraceStarts() {
        pipeline.standDown(() -> true);

        trace.start(doctorArrow("arrow", 0));

        verify(scheduler, never()).repeatingEntity(any(Entity.class), any(Runnable.class), any(Runnable.class),
            any(Duration.class), any(Duration.class));
    }

    @Test
    void aDoctorSwitchedOffInFlightReachesNoOne() {
        friend("Alex", 5, 0);
        Arrow arrow = doctorArrow("arrow", 0);
        trace.start(arrow);

        denied.add("doctor");
        flyTo(arrow, 3);

        assertThat(notes).isEmpty();
        assertThat(friendsLine()).startsWith("0 reached by the trace");
    }

    @Test
    void aFriendlessShooterIsNotTracedAndExplainSaysWhyOnceIn10Seconds() {
        friendless = "the player is on no scoreboard team";

        trace.start(doctorArrow("first", 0));
        trace.start(arrow("side", "first", "doctor", 0));
        clock.addAndGet(FriendTrace.NOTE_EVERY.toNanos() - 1);
        trace.start(doctorArrow("second", 0));
        trace.start(arrow("venom", "venom", "venom", 0));

        verify(scheduler, never()).repeatingEntity(any(Entity.class), any(Runnable.class), any(Runnable.class),
            any(Duration.class), any(Duration.class));
        assertThat(pipeline.trace().of(archer.getUniqueId())).singleElement().satisfies(attempt -> {
            assertThat(attempt.trigger()).isEqualTo(FRIEND);
            assertThat(attempt.enchantment()).isEqualTo("doctor");
            assertThat(attempt.level()).isEqualTo(3);
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.CONDITION);
            assertThat(attempt.detail()).isEqualTo("the player has no friends: the player is on no scoreboard team");
        });
        assertThat(friendsLine()).contains("2 shots of a player with no friends");

        clock.addAndGet(1);
        trace.start(doctorArrow("third", 0));
        assertThat(pipeline.trace().of(archer.getUniqueId())).hasSize(2);

        trace.forget(archer.getUniqueId());
        trace.start(doctorArrow("fourth", 0));
        assertThat(pipeline.trace().of(archer.getUniqueId())).hasSize(3);
        assertThat(pipeline.stats().totals().get(FRIEND).attempts()).isEqualTo(3);
        assertThat(friendsLine()).contains("4 shots of a player with no friends");
    }

    /** A hit of {@code arrow} on {@code victim}. */
    private static EntityDamageByEntityEvent aStrike(Entity arrow, Entity victim) {
        EntityDamageByEntityEvent strike = mock(EntityDamageByEntityEvent.class);
        when(strike.getDamager()).thenReturn(arrow);
        when(strike.getEntity()).thenReturn(victim);
        return strike;
    }

    @Test
    void theDamagePathCancelsAHitOnAFriendAndReachesThemOncePerShot() {
        Player alex = friend("Alex", 5, 0);
        EntityDamageByEntityEvent centre = aStrike(arrow("centre", "centre", "doctor", 0), alex);
        EntityDamageByEntityEvent side = aStrike(arrow("side", "centre", "doctor", 0), alex);
        EntityDamageByEntityEvent next = aStrike(doctorArrow("next", 0), alex);

        trace.hit(centre);
        trace.hit(side);
        trace.hit(next);

        verify(centre).setCancelled(true);
        verify(side).setCancelled(true);
        verify(next).setCancelled(true);
        assertThat(notes).containsExactly(heal("Alex") + " true", heal("Alex") + " true");
        assertThat(friendsLine()).startsWith("0 reached by the trace, 2 by a hit, 1 reached again in the same shot");
    }

    @Test
    void aHitAnotherPluginCancelledStillReachesTheFriend() {
        Player alex = friend("Alex", 5, 0);
        EntityDamageByEntityEvent strike = aStrike(doctorArrow("arrow", 0), alex);
        when(strike.isCancelled()).thenReturn(true);

        trace.hit(strike);

        assertThat(notes).containsExactly(heal("Alex") + " true");
    }

    @Test
    void theDamagePathLetsEveryOtherHitThrough() {
        Player alex = friend("Alex", 5, 0);
        Player stranger = player("stranger", 3, 0);
        friends.add(archer.getUniqueId());
        List<EntityDamageByEntityEvent> hits = new ArrayList<>(List.of(aStrike(doctorArrow("a", 0), stranger),
            aStrike(doctorArrow("b", 0), archer), aStrike(arrow("c", "c", "venom", 0), alex),
            aStrike(mock(Snowball.class), alex), aStrike(doctorArrow("d", 0), mock(Skeleton.class))));
        Arrow skeletons = doctorArrow("e", 0);
        when(skeletons.getShooter()).thenReturn(mock(Skeleton.class));
        hits.add(aStrike(skeletons, alex));
        Arrow unrecorded = mock(Arrow.class);
        when(unrecorded.getPersistentDataContainer()).thenReturn(new CopiedData());
        when(unrecorded.getShooter()).thenReturn(archer);
        hits.add(aStrike(unrecorded, alex));
        Arrow elsewhere = doctorArrow("f", 0);
        Player away = player("away", 50, 50);
        friends.add(away.getUniqueId());
        foreign.add(away.getUniqueId());
        when(elsewhere.getShooter()).thenReturn(away);
        hits.add(aStrike(elsewhere, alex));
        Arrow probing = doctorArrow("g", 0);
        ProtectionProbe probe = mock(ProtectionProbe.class);
        when(probe.getDamager()).thenReturn(probing);
        when(probe.getEntity()).thenReturn(alex);
        hits.add(probe);

        hits.forEach(trace::hit);

        for (EntityDamageByEntityEvent hit : hits) {
            verify(hit, never()).setCancelled(anyBoolean());
        }
        assertThat(notes).isEmpty();
    }

    @Test
    void aSwitchedOffOrDeniedDoctorLetsTheHitThrough() {
        Player alex = friend("Alex", 5, 0);
        EntityDamageByEntityEvent denial = aStrike(doctorArrow("denied", 0), alex);
        EntityDamageByEntityEvent off = aStrike(doctorArrow("off", 0), alex);

        denied.add("doctor");
        trace.hit(denial);
        denied.clear();
        registry = registry(false);
        trace.hit(off);

        verify(denial, never()).setCancelled(anyBoolean());
        verify(off, never()).setCancelled(anyBoolean());
        assertThat(notes).isEmpty();
    }

    @Test
    void aFriendTheTraceReachedIsNotReachedAgainWhenTheSameArrowHitsThem() {
        Player alex = friend("Alex", 4, 0);
        Arrow arrow = doctorArrow("arrow", 0);
        trace.start(arrow);
        flyTo(arrow, 3);

        EntityDamageByEntityEvent strike = aStrike(arrow, alex);
        trace.hit(strike);

        verify(strike).setCancelled(true);
        assertThat(notes).containsExactly(heal("Alex") + " true");
        assertThat(friendsLine()).startsWith("1 reached by the trace, 0 by a hit, 0 reached again in the same shot");
    }

    @Test
    void aSideArrowThatReachesAFriendTheShotReachedCountsAgainOnceThoughItAlsoHitsThem() {
        Player alex = friend("Alex", 4, 0);
        Arrow centre = arrow("centre", "centre", "doctor", 0);
        Arrow side = arrow("side", "centre", "doctor", 0);
        trace.start(centre);
        trace.start(side);
        flyTo(centre, 3);
        flyTo(side, 3);

        EntityDamageByEntityEvent strike = aStrike(side, alex);
        trace.hit(strike);

        verify(strike).setCancelled(true);
        assertThat(notes).containsExactly(heal("Alex") + " true");
        assertThat(friendsLine()).startsWith("1 reached by the trace, 0 by a hit, 1 reached again in the same shot");
    }

    /** Scoreboard teams read from a map, the same for every viewer. */
    private static final class Teams implements TeamBoard {

        private final Map<UUID, Team> teams = new HashMap<>();

        @Override
        public @Nullable Team team(LivingEntity viewer, LivingEntity entity) {
            return teams.get(entity.getUniqueId());
        }

        @Override
        public boolean main(LivingEntity viewer) {
            return true;
        }
    }

    private RelationSettings settings = RelationSettings.DEFAULTS;

    /** Puts {@link #archer} and {@code friend} on {@code team}, read by scoreboard teams under {@link #settings}. */
    private void onOneTeam(Player friend, TeamBoard.Team team) {
        Teams board = new Teams();
        board.teams.put(archer.getUniqueId(), team);
        board.teams.put(friend.getUniqueId(), team);
        relations = new RelationProvider(List.of(new TeamRelations(board, () -> settings)), (source, error) -> { },
            Clock.systemUTC());
    }

    @Test
    void aFriendOnATeamWithFriendlyFireOffIsReachedByTheTrace() {
        Player alex = player("Alex", 5, 0);
        onOneTeam(alex, new TeamBoard.Team("red", false));
        Arrow arrow = doctorArrow("arrow", 0);

        trace.start(arrow);
        flyTo(arrow, 3);

        assertThat(notes).containsExactly(heal("Alex") + " true");
    }

    @Test
    void aTeamWithFriendlyFireOnMakesNoFriendsUnderTheDefaultAndExplainSaysWhy() {
        Player alex = player("Alex", 5, 0);
        onOneTeam(alex, new TeamBoard.Team("rank", true));
        Arrow arrow = doctorArrow("arrow", 0);
        EntityDamageByEntityEvent strike = aStrike(arrow, alex);

        trace.start(arrow);
        trace.hit(strike);

        verify(scheduler, never()).repeatingEntity(any(Entity.class), any(Runnable.class), any(Runnable.class),
            any(Duration.class), any(Duration.class));
        verify(strike, never()).setCancelled(anyBoolean());
        assertThat(notes).isEmpty();
        assertThat(pipeline.trace().of(archer.getUniqueId())).singleElement().extracting(Attempt::detail)
            .isEqualTo("the player has no friends: the team rank of the player has friendly fire on, and"
                + " relations.scoreboard-teams counts only teams with friendly fire off");
    }

    @Test
    void underAllAHitOnAFriendOnATeamWithFriendlyFireOnHealsInsteadOfHurting() {
        settings = new RelationSettings(RelationSettings.Teams.ALL);
        Player alex = player("Alex", 5, 0);
        onOneTeam(alex, new TeamBoard.Team("rank", true));
        Arrow arrow = doctorArrow("arrow", 0);
        EntityDamageByEntityEvent strike = aStrike(arrow, alex);

        trace.start(arrow);
        trace.hit(strike);
        flyTo(arrow, 3);

        verify(strike).setCancelled(true);
        assertThat(notes).containsExactly(heal("Alex") + " true");
        assertThat(friendsLine()).startsWith("0 reached by the trace, 1 by a hit, 0 reached again in the same shot");
        verify(scheduler, times(1)).repeatingEntity(any(Entity.class), any(Runnable.class), any(Runnable.class),
            any(Duration.class), any(Duration.class));
    }

    /** The target event of a wolf that {@code owner} tamed, or no one when it is null, turning on {@code target}. */
    private static EntityTargetLivingEntityEvent aPetTurningOn(@Nullable Player owner, LivingEntity target,
                                                               TargetReason reason) {
        UUID tamer = owner == null ? null : owner.getUniqueId();
        Wolf wolf = mock(Wolf.class);
        when(wolf.getOwnerUniqueId()).thenReturn(tamer);
        return new EntityTargetLivingEntityEvent(wolf, target, reason);
    }

    /**
     * Whether the target event of a wolf {@code owner} tamed, turning on {@code friend} because the owner hurt them,
     * ends cancelled.
     */
    private boolean keptOff(Player owner, Player friend) {
        EntityTargetLivingEntityEvent turned = aPetTurningOn(owner, friend, TargetReason.OWNER_ATTACKED_TARGET);
        trace.target(turned);
        return turned.isCancelled();
    }

    /** A zombie, an entity other than a friend for the shooter to strike. */
    private static Zombie zombie() {
        Zombie zombie = mock(Zombie.class);
        when(zombie.getUniqueId()).thenReturn(id("zombie"));
        return zombie;
    }

    /** An arrow without a shot record, the projectile {@code name} that {@code shooter} shot. */
    private static Arrow plainArrow(String name, Player shooter) {
        Arrow arrow = mock(Arrow.class);
        when(arrow.getUniqueId()).thenReturn(id(name));
        when(arrow.getPersistentDataContainer()).thenReturn(new CopiedData());
        when(arrow.getShooter()).thenReturn(shooter);
        return arrow;
    }

    /** An arrow {@code shooter} shot with Doctor III, the projectile {@code name} and a shot of its own. */
    private Arrow doctorArrowOf(Player shooter, String name) {
        Arrow arrow = doctorArrow(name, 0);
        when(arrow.getShooter()).thenReturn(shooter);
        return arrow;
    }

    /** A trident {@link #archer} threw with Doctor III, the projectile {@code name} and a shot of its own. */
    private Trident doctorTrident(String name) {
        Trident trident = mock(Trident.class);
        UUID id = id(name);
        when(trident.getUniqueId()).thenReturn(id);
        when(trident.getPersistentDataContainer()).thenReturn(new CopiedData());
        when(trident.getShooter()).thenReturn(archer);
        when(trident.getLocation()).thenAnswer(call -> new Location(world, 4, 65, 0));
        ShotData.write(trident, StoredEnchant.of(ItemState.EMPTY.with("doctor", 3), registry),
            new Shot(id, id, false, false, "minecraft:trident"), EquipmentSlot.HAND);
        return trident;
    }

    /** The damage event of a hit {@code damager} deals for {@code cause} on {@code victim}, cancelled or not. */
    private static EntityDamageByEntityEvent aHit(Entity damager, Entity victim, DamageCause cause,
                                                  boolean cancelled) {
        EntityDamageByEntityEvent hit = aStrike(damager, victim);
        when(hit.getCause()).thenReturn(cause);
        when(hit.isCancelled()).thenReturn(cancelled);
        return hit;
    }

    @Test
    void underAllTheShootersPetsAreKeptOffAFriendWhoseHitHealedThemWithNoTimeLimit() {
        settings = new RelationSettings(RelationSettings.Teams.ALL);
        Player alex = player("Alex", 5, 0);
        Player sam = player("Sam", 8, 0);
        onOneTeam(alex, new TeamBoard.Team("rank", true));
        EntityDamageByEntityEvent onSam = aStrike(doctorArrow("at Sam", 0), sam);

        trace.hit(onSam);
        trace.hit(aStrike(doctorArrow("at Alex", 0), alex));

        verify(onSam, never()).setCancelled(anyBoolean());
        EntityTargetLivingEntityEvent turned = aPetTurningOn(archer, alex, TargetReason.OWNER_ATTACKED_TARGET);
        trace.target(turned);
        assertThat(turned.isCancelled()).isTrue();
        List<EntityTargetLivingEntityEvent> others = List.of(
            aPetTurningOn(sam, alex, TargetReason.OWNER_ATTACKED_TARGET),
            aPetTurningOn(null, alex, TargetReason.OWNER_ATTACKED_TARGET),
            aPetTurningOn(archer, sam, TargetReason.OWNER_ATTACKED_TARGET),
            aPetTurningOn(archer, alex, TargetReason.TARGET_ATTACKED_OWNER),
            new EntityTargetLivingEntityEvent(mock(Zombie.class), alex, TargetReason.OWNER_ATTACKED_TARGET));
        others.forEach(trace::target);
        assertThat(others).noneMatch(EntityTargetLivingEntityEvent::isCancelled);

        clock.addAndGet(Duration.ofSeconds(30).toNanos());

        assertThat(keptOff(archer, alex)).isTrue();
    }

    @Test
    void thePetsAreKeptOffOnlyTheFriendTheShootersLastArrowStruckAndATridentChangesNothing() {
        Player alex = friend("Alex", 5, 0);
        Player bea = friend("Bea", 8, 0);
        EntityDamageByEntityEvent tridentOnAlex = aStrike(doctorTrident("trident"), alex);

        trace.hit(aStrike(doctorArrow("at Alex", 0), alex));
        trace.hit(aStrike(doctorArrow("at Bea", 0), bea));
        trace.hit(tridentOnAlex);
        trace.hit(aStrike(doctorTrident("thrown"), zombie()));

        verify(tridentOnAlex).setCancelled(true);
        assertThat(notes).containsExactly(heal("Alex") + " true", heal("Bea") + " true", heal("Alex") + " true");
        assertThat(keptOff(archer, alex)).isFalse();
        assertThat(keptOff(archer, bea)).isTrue();
    }

    @Test
    void anotherArrowOfTheShooterStrikingCancelledOrNotLetsThePetsTurnOnTheFriendAgain() {
        Player alex = friend("Alex", 5, 0);
        Player sam = player("Sam", 8, 0);
        EntityDamageByEntityEvent cancelled = aHit(plainArrow("plain", archer), zombie(), DamageCause.PROJECTILE,
            true);

        trace.hit(aStrike(doctorArrow("first", 0), alex));
        trace.hit(aStrike(plainArrow("of Sam", sam), zombie()));
        foreign.add(archer.getUniqueId());
        trace.hit(aStrike(plainArrow("far", archer), zombie()));
        foreign.remove(archer.getUniqueId());
        assertThat(keptOff(archer, alex)).isTrue();
        trace.hit(cancelled);

        verify(cancelled, never()).setCancelled(anyBoolean());
        assertThat(keptOff(archer, alex)).isFalse();

        trace.hit(aStrike(doctorArrow("second", 0), alex));
        assertThat(keptOff(archer, alex)).isTrue();
        trace.hit(aStrike(doctorArrow("at Sam", 0), sam));
        assertThat(keptOff(archer, alex)).isFalse();

        trace.hit(aStrike(doctorArrow("third", 0), alex));
        trace.hit(aStrike(plainArrow("at Alex", archer), alex));
        assertThat(keptOff(archer, alex)).isFalse();
    }

    @Test
    @SuppressWarnings("deprecation")
    void aMeleeHitOfTheShooterThatStandsLetsThePetsTurnOnTheFriendAgain() {
        Player alex = friend("Alex", 5, 0);
        Player sam = player("Sam", 8, 0);
        EntityDamageByEntityEvent blocked = aHit(archer, sam, DamageCause.ENTITY_ATTACK, false);
        when(blocked.getDamage(EntityDamageEvent.DamageModifier.BLOCKING)).thenReturn(-4.0);
        EntityDamageByEntityEvent generated = aHit(archer, zombie(), DamageCause.ENTITY_ATTACK, false);

        trace.hit(aStrike(doctorArrow("arrow", 0), alex));
        trace.melee(aHit(archer, zombie(), DamageCause.ENTITY_ATTACK, true));
        trace.melee(blocked);
        Execution.run(new Execution.Frame("boom", 0, new Budget(8, 4)), () -> trace.melee(generated));
        trace.melee(aHit(archer, zombie(), DamageCause.THORNS, false));
        trace.melee(aHit(sam, zombie(), DamageCause.ENTITY_ATTACK, false));
        assertThat(keptOff(archer, alex)).isTrue();
        trace.melee(aHit(archer, zombie(), DamageCause.ENTITY_ATTACK, false));

        assertThat(keptOff(archer, alex)).isFalse();
    }

    @Test
    void aMeleeHitOfTheShooterOnAnInteractionBoxAFireballOrAnArmorStandKeepsThePetsOffTheFriend() {
        Player alex = friend("Alex", 5, 0);

        trace.hit(aStrike(doctorArrow("arrow", 0), alex));
        trace.melee(aHit(archer, mock(Interaction.class), DamageCause.ENTITY_ATTACK, false));
        trace.melee(aHit(archer, mock(Fireball.class), DamageCause.ENTITY_ATTACK, false));
        trace.melee(aHit(archer, mock(ArmorStand.class), DamageCause.ENTITY_ATTACK, false));
        assertThat(keptOff(archer, alex)).isTrue();
        trace.melee(aHit(archer, zombie(), DamageCause.ENTITY_ATTACK, false));

        assertThat(keptOff(archer, alex)).isFalse();
    }

    @Test
    void thePetsMayTurnOnTheFriendOnceEitherLeavesOrTheFriendDiesButNotWhenTheShooterDies() {
        Player alex = friend("Alex", 5, 0);
        Player sam = player("Sam", 8, 0);

        trace.hit(aStrike(doctorArrow("first", 0), alex));
        trace.hit(aStrike(doctorArrowOf(sam, "of Sam"), alex));
        trace.left(player("Bea", 11, 0));
        trace.died(archer);
        assertThat(keptOff(archer, alex)).isTrue();
        assertThat(keptOff(sam, alex)).isTrue();
        trace.died(alex);
        assertThat(keptOff(archer, alex)).isFalse();
        assertThat(keptOff(sam, alex)).isFalse();

        trace.hit(aStrike(doctorArrow("second", 0), alex));
        trace.hit(aStrike(doctorArrowOf(sam, "again of Sam"), alex));
        trace.left(alex);
        assertThat(keptOff(archer, alex)).isFalse();
        assertThat(keptOff(sam, alex)).isFalse();

        trace.hit(aStrike(doctorArrow("third", 0), alex));
        trace.hit(aStrike(doctorArrowOf(sam, "third of Sam"), alex));
        trace.left(archer);
        assertThat(keptOff(archer, alex)).isFalse();
        assertThat(keptOff(sam, alex)).isTrue();
    }

    @Test
    void aTraceKeepsNoPetOffTheFriendsItReaches() {
        friend("Alex", 5, 0);
        Arrow arrow = doctorArrow("arrow", 0);

        trace.start(arrow);
        flyTo(arrow, 3);
        EntityTargetLivingEntityEvent turned = aPetTurningOn(archer, players.get(id("Alex")),
            TargetReason.OWNER_ATTACKED_TARGET);
        trace.target(turned);

        assertThat(notes).containsExactly(heal("Alex") + " true");
        assertThat(turned.isCancelled()).isFalse();
    }
}
