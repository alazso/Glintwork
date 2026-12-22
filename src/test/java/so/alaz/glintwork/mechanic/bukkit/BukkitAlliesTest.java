package so.alaz.glintwork.mechanic.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.destroystokyo.paper.entity.ai.MobGoals;
import com.destroystokyo.paper.entity.ai.VanillaGoal;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.io.IOException;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.Chunk;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.Particle;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.entity.Bee;
import org.bukkit.entity.Creature;
import org.bukkit.entity.Endermite;
import org.bukkit.entity.Entity;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Silverfish;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import so.alaz.glintwork.engine.bukkit.CopiedData;
import so.alaz.glintwork.mechanic.Allies;
import so.alaz.glintwork.mechanic.AllyProfile;
import so.alaz.glintwork.mechanic.AllyRig;
import so.alaz.taffy.platform.Scheduler;

class BukkitAlliesTest {

    private static final Duration LIFETIME = Duration.ofSeconds(30);

    /**
     * A task scheduled on an entity: what it runs at the tick it is due, what it runs when the entity left the world
     * before, and after how long it is due, or {@code null} for the next tick.
     */
    private record Task(Entity entity, Runnable due, Runnable retired, @Nullable Duration delay) {
    }

    /** A task scheduled on the thread that owns a place. */
    private record Regional(Location place, Runnable task) {
    }

    private final AllyRig rig = new AllyRig();
    private final Scheduler scheduler = mock(Scheduler.class);
    private final Server server = mock(Server.class);
    private final List<Task> tasks = new ArrayList<>();
    private final List<Runnable> global = new ArrayList<>();
    private final List<Regional> regional = new ArrayList<>();
    /** Whether the scheduler refuses a delayed task, as it does for a plugin that is not enabled. */
    private boolean refusing;
    private final MobGoals goals = mock(MobGoals.class);
    private final BukkitAllies summons = new BukkitAllies(rig.host, rig.allies, rig.stats, scheduler, server, goals);
    private final BukkitAllyListener listener = new BukkitAllyListener(rig.allies, rig.guard, rig.stats, rig.host,
        summons);
    private final Player steve = rig.at(rig.player("Steve"), 50, 0);
    private final Player alex = rig.at(rig.player("Alex"), 0, 3);
    private final Mob golem = leaving(rig.at(rig.ally(steve, AllyProfile.IRON_GOLEM, "golem"), 0, 0));
    private final Mob zombie = leaving(rig.at(rig.ally(steve, AllyProfile.ZOMBIE, "zombie"), 2, 0));
    private final Mob wolf = leaving(rig.at(rig.ally(alex, AllyProfile.WOLF, "wolf"), 0, 2));

    BukkitAlliesTest() {
        when(scheduler.mode()).thenReturn(Scheduler.Mode.PAPER);
        doAnswer(call -> tasks.add(new Task(call.getArgument(0), call.getArgument(1), call.getArgument(2), null)))
            .when(scheduler).entity(any(Entity.class), any(Runnable.class), any(Runnable.class));
        doAnswer(call -> tasks.add(new Task(call.getArgument(0), call.getArgument(1), () -> { }, null)))
            .when(scheduler).entity(any(Entity.class), any(Runnable.class));
        when(scheduler.delayedEntity(any(Entity.class), any(Runnable.class), any(Runnable.class),
            any(Duration.class))).thenAnswer(call -> {
                Runnable retired = call.getArgument(2);
                if (refusing) {
                    retired.run();
                    return null;
                }
                tasks.add(new Task(call.getArgument(0), call.getArgument(1), retired, call.getArgument(3)));
                return mock(ScheduledTask.class);
            });
        when(scheduler.global(any(Runnable.class))).thenAnswer(call -> global.add(call.getArgument(0)));
        when(scheduler.region(any(Location.class), any(Runnable.class))).thenAnswer(call -> {
            regional.add(new Regional(call.getArgument(0), call.getArgument(1)));
            return mock(ScheduledTask.class);
        });
        when(server.getWorlds()).thenReturn(List.of(rig.world));
    }

    /** {@code entity}, whose removal the listener hears as the server tells it: while the removal is under way. */
    private <T extends LivingEntity> T leaving(T entity) {
        doAnswer(call -> {
            listener.onRemove(new EntityRemoveFromWorldEvent(entity, rig.world));
            return null;
        }).when(entity).remove();
        return entity;
    }

    /** A mob named {@code name} that is no ally, and that carries the mark of one when {@code marked}. */
    private <T extends LivingEntity> T loaded(Class<T> type, String name, boolean marked) {
        T mob = leaving(rig.at(AllyRig.mob(type, name), 0, 0));
        CopiedData data = new CopiedData();
        if (marked) {
            data.set(BukkitAllies.MARK, PersistentDataType.STRING, steve.getUniqueId().toString());
        }
        when(mob.getPersistentDataContainer()).thenReturn(data);
        return mob;
    }

    /** Gives {@code ally} the mark every ally carries. */
    private void mark(Mob ally) {
        CopiedData data = new CopiedData();
        data.set(BukkitAllies.MARK, PersistentDataType.STRING, steve.getUniqueId().toString());
        when(ally.getPersistentDataContainer()).thenReturn(data);
    }

    /** An event of {@code type}, which keeps whether it was cancelled. */
    private static <T extends Event & Cancellable> T cancellable(Class<T> type) {
        T event = mock(type);
        AtomicBoolean cancelled = new AtomicBoolean();
        when(event.isCancelled()).thenAnswer(read -> cancelled.get());
        doAnswer(set -> {
            cancelled.set(set.getArgument(0));
            return null;
        }).when(event).setCancelled(anyBoolean());
        return event;
    }

    private static PlayerDeathEvent death(Player dead) {
        PlayerDeathEvent event = cancellable(PlayerDeathEvent.class);
        when(event.getEntity()).thenReturn(dead);
        return event;
    }

    private static PlayerGameModeChangeEvent mode(Player player, GameMode mode) {
        PlayerGameModeChangeEvent event = cancellable(PlayerGameModeChangeEvent.class);
        when(event.getPlayer()).thenReturn(player);
        when(event.getNewGameMode()).thenReturn(mode);
        return event;
    }

    private static PlayerQuitEvent quit(Player player) {
        PlayerQuitEvent event = mock(PlayerQuitEvent.class);
        when(event.getPlayer()).thenReturn(player);
        return event;
    }

    /** A hit {@code damager} dealt to {@code victim}, which keeps whether it was cancelled. */
    private static EntityDamageByEntityEvent hit(Entity damager, Entity victim) {
        EntityDamageByEntityEvent event = cancellable(EntityDamageByEntityEvent.class);
        when(event.getDamager()).thenReturn(damager);
        when(event.getEntity()).thenReturn(victim);
        return event;
    }

    /**
     * Passes {@code event} to the handlers of the listener as the server does: in the order of their priorities, and
     * a cancelled event not to a handler that ignores cancelled events.
     */
    private void fire(Event event) {
        List<Method> handlers = Arrays.stream(BukkitAllyListener.class.getMethods())
            .filter(method -> method.isAnnotationPresent(EventHandler.class)
                && method.getParameterTypes()[0].isInstance(event))
            .sorted(Comparator.comparing(method -> method.getAnnotation(EventHandler.class).priority())).toList();
        for (Method handler : handlers) {
            if (event instanceof Cancellable cancellable && cancellable.isCancelled()
                && handler.getAnnotation(EventHandler.class).ignoreCancelled()) {
                continue;
            }
            try {
                handler.invoke(listener, event);
            } catch (IllegalAccessException | InvocationTargetException failed) {
                throw new AssertionError(failed);
            }
        }
    }

    /** Runs every task scheduled so far as due, in order, and forgets them. */
    private void tick() {
        List<Task> due = List.copyOf(tasks);
        tasks.clear();
        due.forEach(task -> task.due().run());
    }

    /** The entities the tasks scheduled so far are on, in order. */
    private List<Entity> scheduled() {
        return tasks.stream().map(Task::entity).toList();
    }

    private String removed() {
        return rig.line("Allies removed");
    }

    private boolean known(Entity entity) {
        return rig.allies.known(entity.getUniqueId());
    }

    @Test
    void quitRemovesEveryAllyOnItsOwnThread() {
        rig.allies.foe(steve.getUniqueId(), alex.getUniqueId());
        rig.allies.foe(alex.getUniqueId(), steve.getUniqueId());

        fire(quit(steve));

        assertThat(scheduled()).containsExactlyInAnyOrder(golem, zombie);
        assertThat(tasks).allSatisfy(task -> assertThat(task.delay()).isNull());
        verify(golem, never()).remove();
        verify(zombie, never()).remove();
        assertThat(known(golem)).as("an ally keeps its guards until it is removed").isTrue();
        assertThat(known(zombie)).isTrue();
        assertThat(rig.allies.isFoe(steve.getUniqueId(), alex.getUniqueId())).isFalse();
        assertThat(rig.allies.isFoe(alex.getUniqueId(), steve.getUniqueId())).isTrue();

        tick();

        verify(golem).remove();
        verify(zombie).remove();
        verify(wolf, never()).remove();
        assertThat(known(golem)).isFalse();
        assertThat(known(zombie)).isFalse();
        assertThat(known(wolf)).isTrue();
        assertThat(rig.allies.leads(steve.getUniqueId())).isFalse();
        assertThat(removed()).contains("quit 2,").endsWith("other 0");
    }

    @Test
    void aRetiredTaskDropsTheRecord() {
        fire(quit(steve));
        summons.stung(wolf);
        summons.expire(wolf, LIFETIME);

        List.copyOf(tasks).forEach(task -> task.retired().run());

        assertThat(rig.allies.size()).isZero();
        assertThat(removed()).contains("quit 0,").contains("stung 0,").startsWith("lifetime 0,").endsWith("other 3");
        verify(golem, never()).remove();
        verify(zombie, never()).remove();
        verify(wolf, never()).remove();
    }

    @Test
    void deathWorldChangeAndCreativeRemove() {
        Player herobrine = rig.player("Herobrine");
        Player notch = rig.player("Notch");
        Mob bee = leaving(rig.ally(herobrine, AllyProfile.BEE, "bee"));
        Mob silverfish = leaving(rig.ally(notch, AllyProfile.SILVERFISH, "silverfish"));

        fire(death(steve));
        assertThat(scheduled()).containsExactlyInAnyOrder(golem, zombie);
        tick();
        assertThat(removed()).contains("death 2,");

        fire(new PlayerChangedWorldEvent(alex, mock(World.class)));
        assertThat(scheduled()).containsExactly(wolf);
        tick();
        assertThat(removed()).contains("world change 1,");

        fire(mode(herobrine, GameMode.SURVIVAL));
        fire(mode(herobrine, GameMode.ADVENTURE));
        assertThat(tasks).isEmpty();
        fire(mode(herobrine, GameMode.CREATIVE));
        fire(mode(notch, GameMode.SPECTATOR));
        assertThat(scheduled()).containsExactly(bee, silverfish);
        tick();

        assertThat(removed()).contains("death 2,").contains("world change 1,").contains("game mode 2,")
            .endsWith("other 0");
        assertThat(rig.allies.size()).isZero();
        for (Mob ally : List.of(golem, zombie, wolf, bee, silverfish)) {
            verify(ally).remove();
        }
    }

    @Test
    void aCancelledOwnerDeathRemovesNothing() throws NoSuchMethodException {
        PlayerDeathEvent revived = death(steve);
        revived.setCancelled(true);
        PlayerGameModeChangeEvent refused = mode(steve, GameMode.CREATIVE);
        refused.setCancelled(true);

        fire(revived);
        fire(refused);

        assertThat(tasks).isEmpty();
        assertThat(rig.allies.size()).isEqualTo(3);
        for (Map.Entry<String, Class<? extends Event>> end : Map.<String, Class<? extends Event>>of(
            "onOwnerDeath", PlayerDeathEvent.class, "onGameMode", PlayerGameModeChangeEvent.class,
            "onQuit", PlayerQuitEvent.class, "onWorldChange", PlayerChangedWorldEvent.class,
            "onLoad", EntitiesLoadEvent.class).entrySet()) {
            EventHandler handler = BukkitAllyListener.class.getMethod(end.getKey(), end.getValue())
                .getAnnotation(EventHandler.class);
            assertThat(handler.priority()).as(end.getKey()).isEqualTo(EventPriority.MONITOR);
            assertThat(handler.ignoreCancelled()).as(end.getKey())
                .isEqualTo(Cancellable.class.isAssignableFrom(end.getValue()));
        }
    }

    @Test
    void standbyRemovesAll() {
        summons.dismissAll(Allies.Removal.STANDBY);

        assertThat(scheduled()).containsExactlyInAnyOrder(golem, zombie, wolf);
        assertThat(rig.allies.size()).isEqualTo(3);

        tick();

        assertThat(rig.allies.size()).isZero();
        assertThat(removed()).contains("standby 3,").endsWith("other 0");
        for (Mob ally : List.of(golem, zombie, wolf)) {
            verify(ally).remove();
        }
    }

    @Test
    void aReloadRemovesOnlyAlliesOfDroppedKeys() {
        Mob guard = leaving(AllyRig.mob(AllyProfile.IRON_GOLEM.type(), "guard"));
        Mob bee = leaving(AllyRig.mob(AllyProfile.BEE.type(), "bee"));
        rig.allies.enlist(guard.getUniqueId(), steve.getUniqueId(), AllyRig.HOME, "guards", AllyProfile.IRON_GOLEM,
            guard);
        rig.allies.enlist(bee.getUniqueId(), alex.getUniqueId(), AllyRig.HOME, "beekeeper", AllyProfile.BEE, bee);
        List<String> asked = new ArrayList<>();

        summons.dismissWhere(id -> {
            asked.add(id);
            return !id.equals("tamer");
        }, Allies.Removal.RELOAD);

        assertThat(asked).containsExactlyInAnyOrder("tamer", "tamer", "tamer", "guards", "beekeeper");
        assertThat(scheduled()).containsExactlyInAnyOrder(guard, bee);

        tick();

        assertThat(removed()).contains("reload 2,").endsWith("other 0");
        assertThat(known(guard)).isFalse();
        assertThat(known(bee)).isFalse();
        assertThat(rig.allies.size()).isEqualTo(3);
        for (Mob kept : List.of(golem, zombie, wolf)) {
            verify(kept, never()).remove();
        }
    }

    @Test
    void disableRemovesOwnedAlliesAndSkipsOthers() {
        rig.elsewhere.add(zombie);

        summons.close();

        verify(golem).remove();
        verify(wolf).remove();
        verify(zombie, never()).remove();
        assertThat(rig.allies.size()).isZero();
        assertThat(removed()).contains("disable 3,").endsWith("other 0");
        verifyNoInteractions(scheduler);
    }

    @Test
    void theLoadSweepRemovesAMarkedUnknownMob() {
        Zombie stray = loaded(Zombie.class, "stray", true);
        Zombie wild = loaded(Zombie.class, "wild", false);
        Item item = mock(Item.class);

        fire(new EntitiesLoadEvent(mock(Chunk.class), List.of(wild, item, stray)));

        assertThat(scheduled()).as("the server refuses a removal while it loads the entities")
            .containsExactly(stray);
        verify(stray, never()).remove();
        verifyNoInteractions(item);

        tick();

        verify(stray).remove();
        verify(wild, never()).remove();
        assertThat(rig.line("Stray allies removed")).isEqualTo("1");
        assertThat(removed()).endsWith("other 0");
        assertThat(BukkitAllies.MARK).hasToString("glintwork:ally");
    }

    @Test
    void theLoadSweepKeepsAKnownAlly() {
        Zombie dead = loaded(Zombie.class, "dead", true);
        Player marked = loaded(Player.class, "marked", true);
        Zombie taken = loaded(Zombie.class, "taken", true);
        Zombie killed = loaded(Zombie.class, "killed", true);
        when(dead.isDead()).thenReturn(true);
        mark(golem);

        fire(new EntitiesLoadEvent(mock(Chunk.class), List.of(golem, dead, marked, taken, killed)));

        assertThat(scheduled()).containsExactly(taken, killed);

        rig.elsewhere.add(taken);
        when(killed.isDead()).thenReturn(true);
        tick();

        for (LivingEntity kept : List.of(golem, dead, marked, taken, killed)) {
            verify(kept, never()).remove();
        }
        assertThat(known(golem)).isTrue();
        assertThat(rig.line("Stray allies removed")).isEqualTo("0");
    }

    @Test
    void theEnableSweepRemovesTheMarkedUnknownMobsOfEveryWorldOnPaper() {
        World nether = mock(World.class);
        Zombie stray = loaded(Zombie.class, "stray", true);
        Zombie other = loaded(Zombie.class, "other", true);
        Zombie wild = loaded(Zombie.class, "wild", false);
        Zombie dead = loaded(Zombie.class, "dead", true);
        Player marked = loaded(Player.class, "marked", true);
        when(dead.isDead()).thenReturn(true);
        mark(golem);
        when(server.getWorlds()).thenReturn(List.of(rig.world, nether));
        when(rig.world.getLivingEntities()).thenReturn(List.of(golem, stray, wild, dead, marked));
        when(nether.getLivingEntities()).thenReturn(List.of(other));

        summons.sweep();

        assertThat(global).hasSize(1);
        verify(server, never()).getWorlds();
        global.getFirst().run();

        verify(stray).remove();
        verify(other).remove();
        for (LivingEntity kept : List.of(golem, wild, dead, marked)) {
            verify(kept, never()).remove();
        }
        assertThat(rig.line("Stray allies removed")).isEqualTo("2");
        assertThat(regional).isEmpty();
        assertThat(tasks).isEmpty();
        verify(rig.world, never()).getLoadedChunks();
    }

    private static Chunk chunk(int x, int z) {
        Chunk chunk = mock(Chunk.class);
        when(chunk.getX()).thenReturn(x);
        when(chunk.getZ()).thenReturn(z);
        return chunk;
    }

    @Test
    void theEnableSweepUsesOneTaskPerChunkOnFolia() {
        Zombie stray = loaded(Zombie.class, "stray", true);
        Zombie far = loaded(Zombie.class, "far", true);
        Zombie wild = loaded(Zombie.class, "wild", false);
        Chunk[] chunks = {chunk(3, -2), chunk(0, 0), chunk(5, 5)};
        List<Entity> found = List.of(golem, stray, far, wild, mock(Item.class));
        mark(golem);
        rig.elsewhere.add(far);
        when(scheduler.mode()).thenReturn(Scheduler.Mode.FOLIA);
        when(rig.world.getLoadedChunks()).thenReturn(chunks);
        when(server.isOwnedByCurrentRegion(rig.world, 3, -2)).thenReturn(true);
        when(server.isOwnedByCurrentRegion(rig.world, 0, 0)).thenReturn(true);
        when(rig.world.isChunkLoaded(3, -2)).thenReturn(true);
        when(rig.world.isChunkLoaded(5, 5)).thenReturn(true);
        when(rig.world.getNearbyEntities(any(BoundingBox.class))).thenReturn(found);

        summons.sweep();
        global.getFirst().run();

        assertThat(regional).extracting(Regional::place).containsExactly(new Location(rig.world, 48, 0, -32),
            new Location(rig.world, 0, 0, 0), new Location(rig.world, 80, 0, 80));
        verify(rig.world, never()).getLivingEntities();
        verify(rig.world, never()).getNearbyEntities(any(BoundingBox.class));

        regional.get(1).task().run();
        regional.get(2).task().run();
        verify(rig.world, never()).getNearbyEntities(any(BoundingBox.class));

        regional.get(0).task().run();

        ArgumentCaptor<BoundingBox> column = ArgumentCaptor.forClass(BoundingBox.class);
        verify(rig.world).getNearbyEntities(column.capture());
        assertThat(column.getValue().getMinX()).isEqualTo(48);
        assertThat(column.getValue().getMaxX()).isEqualTo(64);
        assertThat(column.getValue().getMinZ()).isEqualTo(-32);
        assertThat(column.getValue().getMaxZ()).isEqualTo(-16);
        assertThat(column.getValue().getMinY()).isLessThan(-2048);
        assertThat(column.getValue().getMaxY()).isGreaterThan(4096);
        verify(stray).remove();
        for (LivingEntity kept : List.of(golem, far, wild)) {
            verify(kept, never()).remove();
        }
        assertThat(rig.line("Stray allies removed")).isEqualTo("1");
    }

    @Test
    void aStungBeeGoesNextTick() {
        Mob bee = leaving(rig.at(rig.ally(steve, AllyProfile.BEE, "bee"), 0, 1));
        Bee hive = rig.at(AllyRig.mob(Bee.class, "hive bee"), 0, 1);
        Zombie foe = rig.at(AllyRig.mob(Zombie.class, "foe"), 0, 0);
        rig.allies.foe(steve.getUniqueId(), foe.getUniqueId());
        EntityDamageByEntityEvent blocked = hit(bee, foe);
        blocked.setCancelled(true);

        fire(blocked);
        fire(hit(hive, foe));
        fire(hit(golem, foe));
        fire(hit(foe, bee));
        assertThat(tasks).isEmpty();

        fire(hit(bee, foe));

        assertThat(scheduled()).containsExactly(bee);
        assertThat(tasks.getFirst().delay()).isNull();
        verify(bee, never()).remove();
        assertThat(known(bee)).isTrue();

        tick();

        verify(bee).remove();
        assertThat(known(bee)).isFalse();
        assertThat(removed()).contains("stung 1,").endsWith("other 0");
        assertThat(rig.allies.size()).isEqualTo(3);
    }

    @Test
    void theLifetimeEndsWithAPuff() {
        when(golem.getWidth()).thenReturn(1.4);
        when(golem.getHeight()).thenReturn(2.7);

        summons.expire(golem, LIFETIME);

        assertThat(scheduled()).containsExactly(golem);
        assertThat(tasks.getFirst().delay()).isEqualTo(LIFETIME);
        verify(golem, never()).remove();

        tick();

        ArgumentCaptor<Location> place = ArgumentCaptor.forClass(Location.class);
        verify(rig.world).spawnParticle(eq(Particle.POOF), place.capture(), eq(BukkitAllies.PUFF), eq(0.7), eq(1.35),
            eq(0.7), anyDouble());
        assertThat(place.getValue()).isEqualTo(new Location(rig.world, 0, 65.35, 0));
        verify(golem).remove();
        assertThat(known(golem)).isFalse();
        assertThat(removed()).startsWith("lifetime 1,").endsWith("other 0");
    }

    @Test
    void theLifetimeRemovesAnAllyTheRegistryForgotWithoutCountingItAgain() {
        when(zombie.isValid()).thenReturn(false);
        rig.allies.drop(zombie.getUniqueId(), Allies.Removal.KILLED);
        rig.allies.drop(wolf.getUniqueId(), Allies.Removal.OTHER);
        summons.expire(zombie, LIFETIME);
        summons.expire(wolf, LIFETIME);

        tick();

        verify(zombie).remove();
        verify(wolf).remove();
        ArgumentCaptor<Location> place = ArgumentCaptor.forClass(Location.class);
        verify(rig.world).spawnParticle(any(Particle.class), place.capture(), anyInt(), anyDouble(), anyDouble(),
            anyDouble(), anyDouble());
        assertThat(place.getValue()).as("a mob that lies dead leaves no puff").isEqualTo(wolf.getLocation());
        assertThat(removed()).startsWith("lifetime 0,").contains("killed 1,").endsWith("other 1");
    }

    @Test
    void anAllyNoLifetimeCanBeScheduledForIsRemovedAtOnce() {
        refusing = true;
        rig.elsewhere.add(zombie);

        summons.expire(golem, LIFETIME);
        summons.expire(zombie, LIFETIME);

        verify(golem).remove();
        verify(zombie, never()).remove();
        assertThat(tasks).isEmpty();
        assertThat(known(golem)).isFalse();
        assertThat(known(zombie)).isFalse();
        assertThat(removed()).startsWith("lifetime 0,").endsWith("other 2");
    }

    @Test
    void noEndIsCountedTwice() {
        summons.expire(golem, LIFETIME);
        summons.stung(golem);
        fire(death(steve));
        fire(quit(steve));
        summons.dismissAll(Allies.Removal.STANDBY);
        summons.dismissWhere(id -> true, Allies.Removal.RELOAD);
        List<Task> every = List.copyOf(tasks);

        tick();
        summons.close();
        every.forEach(task -> task.retired().run());

        assertThat(rig.allies.size()).isZero();
        assertThat(removed()).isEqualTo("lifetime 1, quit 0, death 1, world change 0, game mode 0, stung 0, standby 1,"
            + " reload 0, disable 0, owner gone 0, killed 0, other 0");
        assertThat(rig.allies.leads(steve.getUniqueId())).isFalse();
        assertThat(rig.allies.leads(alex.getUniqueId())).isFalse();
    }

    @Test
    void thePluginRemovesTheAlliesAtStandbyAtAReloadAndAtDisableAndSweepsAtEnable() throws IOException {
        Path file = Path.of("src/main/java/so/alaz/glintwork/GlintworkPlugin.java");
        assertThat(file).isRegularFile();
        String plugin = Files.readString(file);
        String standby = plugin.substring(plugin.indexOf("private void detectStandby()"),
            plugin.indexOf("public boolean standby()"));
        String disable = plugin.substring(plugin.indexOf("public void onDisable()"));

        assertThat(plugin)
            .contains("allyServer = new BukkitAllies(host, allies, allyStats, scheduler, getServer(),\n"
                + "            getServer().getMobGoals());")
            .contains("AllyGuard allyGuard = new AllyGuard(host, allies, relations, protection,"
                + " getServer()::getPlayer);")
            .contains("new BukkitAllyListener(allies, allyGuard, allyStats, host, summons), this);")
            .containsSubsequence("wornSweep.run();", "summons.dismissWhere(id -> catalog.enchantments().find(id)"
                + ".filter(EnchantmentDefinition::enabled)", ".isEmpty(), Allies.Removal.RELOAD);")
            .containsSubsequence("wornSweep.atEnable();", "summons.sweep();", "MetricsBuilder");
        assertThat(standby).containsSubsequence("wornSweep.run();", "summons.dismissAll(Allies.Removal.STANDBY);",
            "summons.sweep();");
        assertThat(disable).containsSubsequence("Shutdown.closeQuietly(\"remove the allies\", summons::close,",
            "scheduler::close");
    }

    /** A mob of {@code type} named {@code name} with a data container of its own. */
    private static <T extends Mob> T fresh(Class<T> type, String name) {
        T mob = AllyRig.mob(type, name);
        when(mob.getPersistentDataContainer()).thenReturn(new CopiedData());
        return mob;
    }

    /**
     * A world around Steve, who stands at 50, 64, 0, whose ground is the layer at height 63: a wall fills the column
     * 2 east and 2 south of him, water stands 2 west of him, and another thread owns the chunks south of z 0.
     */
    private void ground() {
        when(server.isOwnedByCurrentRegion(eq(rig.world), anyInt(), anyInt()))
            .thenAnswer(read -> (int) read.getArgument(2) >= 0);
        when(rig.world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(rig.world.hasCollisionsIn(any(BoundingBox.class))).thenAnswer(read -> {
            BoundingBox box = read.getArgument(0);
            if (box.getHeight() == 1 && box.getMinY() == 63) {
                return true;
            }
            return box.getMinY() < 64 || box.contains(52.5, box.getCenterY(), 2.5);
        });
        when(rig.world.getBlockAt(any(Location.class))).thenAnswer(read -> {
            Location place = read.getArgument(0);
            Block block = mock(Block.class);
            when(block.isLiquid()).thenReturn(place.getX() == 48.5 && place.getZ() == 0.5 && place.getY() == 64);
            return block;
        });
    }

    @Test
    void prepareMarksAndKeepsItUnsaved() {
        Mob mob = fresh(Wolf.class, "fresh");

        summons.prepare(mob, steve, LIFETIME);

        assertThat(mob.getPersistentDataContainer().get(BukkitAllies.MARK, PersistentDataType.STRING))
            .isEqualTo(steve.getUniqueId().toString());
        verify(mob).setPersistent(false);
        verify(mob).setCanPickupItems(false);
    }

    @Test
    void prepareRemovesTheHurtByGoal() {
        for (Class<? extends Mob> type : List.of(Zombie.class, Wolf.class, IronGolem.class, Silverfish.class,
            Endermite.class)) {
            Creature mob = (Creature) fresh(type, type.getSimpleName());

            summons.prepare(mob, steve, LIFETIME);

            verify(goals).removeGoal(mob, VanillaGoal.HURT_BY);
        }
        Bee bee = fresh(Bee.class, "bee");

        summons.prepare(bee, steve, LIFETIME);

        verify(goals).removeGoal(bee, VanillaGoal.BEE_HURT_BY_OTHER);
        verify(goals, never()).removeGoal(eq((Creature) bee), eq(VanillaGoal.HURT_BY));
        verify(bee).setHive(null);
        verify(bee).setCannotEnterHiveTicks(600);
    }

    @Test
    void aGolemIsNotPlayerMade() {
        IronGolem golem = fresh(IronGolem.class, "fresh golem");

        summons.prepare(golem, steve, LIFETIME);

        verify(golem).setPlayerCreated(false);
    }

    @Test
    void aZombieIsAnAdultThatDoesNotBurn() {
        Zombie zombie = fresh(Zombie.class, "fresh zombie");

        summons.prepare(zombie, steve, LIFETIME);

        verify(zombie).setAdult();
        verify(zombie).setCanBreakDoors(false);
        verify(zombie).setShouldBurnInDay(false);
    }

    @Test
    void fightSetsTheTargetAndTheAnger() {
        Wolf wolf = fresh(Wolf.class, "fresh wolf");
        Bee bee = fresh(Bee.class, "fresh bee");

        summons.fight(wolf, alex, LIFETIME);
        summons.fight(bee, alex, Duration.ofSeconds(10));

        verify(wolf).setTarget(alex);
        verify(wolf).setAngry(true);
        verify(bee).setTarget(alex);
        verify(bee).setAnger(200);
    }

    @Test
    void spotsSkipWallsLiquidAndOtherThreads() {
        ground();

        List<Location> spots = summons.spots(steve, AllyProfile.WOLF);

        assertThat(spots).extracting(Location::getX, Location::getY, Location::getZ).containsExactly(
            tuple(52.5, 64.0, 0.5), tuple(50.5, 64.0, 2.5), tuple(48.5, 64.0, 2.5));
    }

    @Test
    void aSpotOneBlockUpIsTakenWhenTheFloorIsBlocked() {
        ground();
        when(rig.world.hasCollisionsIn(any(BoundingBox.class))).thenAnswer(read -> {
            BoundingBox box = read.getArgument(0);
            return box.getMinY() < 65 && box.getHeight() != 1 || box.getHeight() == 1 && box.getMinY() == 64;
        });

        List<Location> spots = summons.spots(steve, AllyProfile.WOLF);

        assertThat(spots).isNotEmpty().allSatisfy(spot -> assertThat(spot.getY()).isEqualTo(65));
    }

    @Test
    void theWearersOwnSpotIsNeverASpot() {
        when(server.isOwnedByCurrentRegion(eq(rig.world), anyInt(), anyInt())).thenReturn(true);
        when(rig.world.isChunkLoaded(anyInt(), anyInt())).thenReturn(true);
        when(rig.world.hasCollisionsIn(any(BoundingBox.class)))
            .thenAnswer(read -> ((BoundingBox) read.getArgument(0)).getHeight() == 1);
        when(rig.world.getBlockAt(any(Location.class))).thenAnswer(read -> mock(Block.class));
        BoundingBox wearer = new BoundingBox(49.7, 64, -0.3, 50.3, 65.8, 0.3);

        for (AllyProfile profile : AllyProfile.values()) {
            List<Location> spots = summons.spots(steve, profile);

            assertThat(spots).hasSize(8).allSatisfy(spot -> {
                double side = profile.width() / 2;
                BoundingBox ally = new BoundingBox(spot.getX() - side, spot.getY(), spot.getZ() - side,
                    spot.getX() + side, spot.getY() + profile.height(), spot.getZ() + side);
                assertThat(ally.overlaps(wearer)).as(profile + " at " + spot).isFalse();
            });
        }
    }

    @Test
    void theChunkKeyIsTheWearersChunk() {
        UUID world = UUID.nameUUIDFromBytes(new byte[] {1});
        when(rig.world.getUID()).thenReturn(world);
        Player far = rig.at(rig.player("Far"), -1, -17);

        assertThat(summons.chunk(steve)).isEqualTo(new Allies.ChunkKey(world, 3, 0));
        assertThat(summons.chunk(far)).isEqualTo(new Allies.ChunkKey(world, -1, -2));
    }

    @Test
    void onlySurvivalAndAdventureFight() {
        for (GameMode mode : GameMode.values()) {
            when(steve.getGameMode()).thenReturn(mode);

            assertThat(summons.fighting(steve)).as(mode.name())
                .isEqualTo(mode == GameMode.SURVIVAL || mode == GameMode.ADVENTURE);
        }
    }
}
