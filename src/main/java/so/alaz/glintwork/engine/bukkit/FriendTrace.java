package so.alaz.glintwork.engine.bukkit;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.LongSupplier;
import java.util.function.Supplier;
import org.bukkit.Bukkit;
import org.bukkit.FluidCollisionMode;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Tameable;
import org.bukkit.entity.Trident;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.util.RayTraceResult;
import org.bukkit.util.Vector;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.engine.Attempt;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Execution;
import so.alaz.glintwork.engine.FriendPath;
import so.alaz.glintwork.engine.Held;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Pipeline;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.taffy.platform.Scheduler;

/**
 * Finds the friends the arrows and tridents of a player's shot reach, for projectile_friend. A trace follows each
 * projectile on its own entity scheduler, one step a tick, and reaches the players whose box its path crosses. The
 * damage path cancels the damage such a projectile deals to a friend and reaches the friend instead. Each friend is
 * reached at most once per shot; a reach that the {@code per} option refused for every binding, such as that of a
 * Multishot side arrow under {@code per: shot}, does not count. Neither changes the projectile. The tamed animals of
 * the shooter are kept off a friend whose arrow hit the damage path cancelled for as long as the server may count that
 * friend as the last entity the shooter hurt: until another arrow of the shooter strikes, a melee hit of the shooter
 * on a living entity other than an armor stand stands, the shooter or the friend leaves, or the friend dies. Each
 * method runs on the thread that owns the entities it reads; the traces and records are safe to share between
 * threads.
 */
public final class FriendTrace {

    /**
     * How old a trace grows, in steps, one a tick, whether or not its projectile moves or ages meanwhile: the step
     * after ends it.
     */
    static final int OLDEST = 200;
    /** How often explain records that a player with no friends shot, at most. */
    static final Duration NOTE_EVERY = Duration.ofSeconds(10);
    /** The start of the detail explain records for a shot of a player with no friends. */
    static final String FRIENDLESS = "the player has no friends: ";
    /** The most players whose tamed animals are kept off a friend at once. */
    static final int MOST_KEPT_OFF = 4096;

    private static final Duration TICK = Duration.ofMillis(50);
    private static final String TRIGGER = BuiltInTriggers.PROJECTILE_FRIEND;

    /**
     * The trace of one projectile. Its position, its count of steps and the friends it reached are read and written
     * only by its steps, on the projectile's thread.
     */
    private static final class Trace {

        private final AbstractArrow projectile;
        private final Player shooter;
        private final Set<UUID> reached = new HashSet<>();
        private FriendPath.Place last;
        private int steps;
        private volatile @Nullable ScheduledTask task;

        private Trace(AbstractArrow projectile, Player shooter, FriendPath.Place last) {
            this.projectile = projectile;
            this.shooter = shooter;
            this.last = last;
        }
    }

    private final Pipeline pipeline;
    private final Relations relations;
    private final Scheduler scheduler;
    private final Supplier<EnchantmentRegistry> registry;
    private final ProjectileStats stats;
    private final LongSupplier nanos;
    private final ShotFriends friends;
    private final Map<UUID, Trace> traces = new ConcurrentHashMap<>();
    private final AtomicInteger running = new AtomicInteger();
    private final Map<UUID, Long> notes = new ConcurrentHashMap<>();
    /**
     * The friend the tamed animals of each player are kept off, by their ids. An entry is put on the thread that owns
     * the player, read on the thread that owns an animal and removed on the thread of the player or of the friend.
     */
    private final Map<UUID, UUID> keptOff = new ConcurrentHashMap<>();

    /**
     * @param pipeline runs the enchantments
     * @param relations tells friends apart
     * @param scheduler runs the steps of each trace on the scheduler of its projectile
     * @param registry gives the enchantments in effect
     * @param stats counts what the traces and hits did
     */
    public FriendTrace(Pipeline pipeline, Relations relations, Scheduler scheduler,
                       Supplier<EnchantmentRegistry> registry, ProjectileStats stats) {
        this(pipeline, relations, scheduler, registry, stats, System::nanoTime);
    }

    /** As the public constructor, with {@code nanos} as the clock, in nanoseconds. */
    FriendTrace(Pipeline pipeline, Relations relations, Scheduler scheduler, Supplier<EnchantmentRegistry> registry,
                ProjectileStats stats, LongSupplier nanos) {
        this.pipeline = pipeline;
        this.relations = relations;
        this.scheduler = scheduler;
        this.registry = registry;
        this.stats = stats;
        this.nanos = nanos;
        this.friends = new ShotFriends(nanos, stats);
    }

    /** Whether projectile_friend may fire at all: an enchantment in effect answers it and nothing stands by. */
    private boolean listening() {
        return pipeline.listens(TRIGGER) && !pipeline.standingBy();
    }

    /** The shooter of {@code projectile} when it is a player online whom the calling thread owns. */
    private static @Nullable Player shooter(AbstractArrow projectile) {
        return projectile.getShooter() instanceof Player shooter && Bukkit.isOwnedByCurrentRegion(shooter)
            && shooter.isOnline() ? shooter : null;
    }

    /**
     * Whether {@code shot} may fire projectile_friend for {@code shooter}: projectile_friend may fire and one of the
     * enchantments of the shot is active, not denied to the shooter and binds it.
     */
    boolean answers(Player shooter, List<StoredEnchant> shot) {
        return listening() && pipeline.answers(shooter, shot, TRIGGER);
    }

    /**
     * Starts the trace of {@code projectile}, whose launch stands, when its shot may fire projectile_friend, its
     * shooter has a friend and fewer than {@link FriendPath#MOST_TRACES} traces run. When the shooter has no friend,
     * no trace starts and, at most once in {@link #NOTE_EVERY} for each player, explain records why for each
     * enchantment of the shot that answers projectile_friend. Runs on the thread of the launch.
     *
     * <p>A trace ends when the projectile sticks, when its shooter leaves, after {@link #OLDEST} steps, and when the
     * server removes the projectile, which retires the projectile's scheduler. A projectile that a portal or an end
     * gateway moves keeps its scheduler, also when it changes world, so its trace goes on and starts over where the
     * projectile arrives.
     */
    public void start(AbstractArrow projectile) {
        if (!listening() || !ShotData.has(projectile)) {
            return;
        }
        Player shooter = shooter(projectile);
        if (shooter == null) {
            return;
        }
        ShotData.Captured shot = ShotData.read(projectile, registry.get());
        if (!answers(shooter, shot.enchants())) {
            return;
        }
        String reason = relations.friendless(shooter);
        if (reason != null) {
            if (!shot.shot().extra()) {
                stats.friendless();
            }
            note(shooter, shot.enchants(), reason);
            return;
        }
        if (!reserve()) {
            stats.untraced();
            return;
        }
        Location launch = projectile.getLocation();
        Trace trace = new Trace(projectile, shooter, new FriendPath.Place(launch.getWorld().getUID(),
            launch.toVector()));
        traces.put(projectile.getUniqueId(), trace);
        stats.traceStarted();
        ScheduledTask task = scheduler.repeatingEntity(projectile, () -> step(trace), () -> end(trace), TICK, TICK);
        if (task == null) {
            end(trace);
        } else {
            trace.task = task;
        }
    }

    private boolean reserve() {
        int now;
        do {
            now = running.get();
            if (now >= FriendPath.MOST_TRACES) {
                return false;
            }
        } while (!running.compareAndSet(now, now + 1));
        return true;
    }

    private void note(Player shooter, List<StoredEnchant> shot, String reason) {
        long now = nanos.getAsLong();
        Long last = notes.get(shooter.getUniqueId());
        if (last != null && now - last < NOTE_EVERY.toNanos()) {
            return;
        }
        notes.put(shooter.getUniqueId(), now);
        for (StoredEnchant stored : shot) {
            EnchantmentDefinition definition = stored.definition();
            if (definition == null || !pipeline.answers(shooter, List.of(stored), TRIGGER)) {
                continue;
            }
            int bindings = definition.bindings(TRIGGER).size();
            for (int index = 0; index < bindings; index++) {
                pipeline.unstarted(shooter, TRIGGER, stored, index, Attempt.Outcome.CONDITION, FRIENDLESS + reason);
            }
        }
    }

    /** One step of {@code trace}, on the thread of its projectile. */
    private void step(Trace trace) {
        AbstractArrow projectile = trace.projectile;
        Player shooter = trace.shooter;
        if (++trace.steps > OLDEST || !projectile.isValid() || projectile.isInBlock() || !shooter.isOnline()) {
            stop(trace);
            return;
        }
        if (!Bukkit.isOwnedByCurrentRegion(shooter)) {
            return;
        }
        Location location = projectile.getLocation();
        World world = location.getWorld();
        FriendPath.Place here = new FriendPath.Place(world.getUID(), location.toVector());
        FriendPath.Plan plan = FriendPath.plan(trace.last, here, projectile.getVelocity());
        trace.last = here;
        if (plan.restart()) {
            stats.traceRestarted();
            return;
        }
        for (FriendPath.Segment part : plan.parts()) {
            if (readable(world, part)) {
                follow(trace, world, cut(world, part));
            }
        }
    }

    /** Whether every chunk the search around {@code part} touches is loaded and owned by the calling thread. */
    private static boolean readable(World world, FriendPath.Segment part) {
        for (FriendPath.Chunk chunk : FriendPath.chunks(part)) {
            if (!Bukkit.isOwnedByCurrentRegion(world, chunk.x(), chunk.z())
                || !world.isChunkLoaded(chunk.x(), chunk.z())) {
                return false;
            }
        }
        return true;
    }

    /** {@code part} up to the first block with a collision box on it. */
    private static FriendPath.Segment cut(World world, FriendPath.Segment part) {
        Vector from = part.from();
        RayTraceResult hit = world.rayTraceBlocks(from.toLocation(world), part.direction(), part.length(),
            FluidCollisionMode.NEVER, true);
        return hit == null ? part : part.cut(hit.getHitPosition().distance(from));
    }

    /**
     * Reaches the friends of the shooter whose box {@code part} crosses, nearest first, except those the trace already
     * reached: a step follows the move the step before it predicted.
     */
    private void follow(Trace trace, World world, FriendPath.Segment part) {
        List<FriendPath.Box<Player>> boxes = new ArrayList<>();
        for (Entity entity : world.getNearbyEntities(part.box(FriendPath.SEARCH), Player.class::isInstance)) {
            if (entity instanceof Player player && Bukkit.isOwnedByCurrentRegion(player)) {
                boxes.add(new FriendPath.Box<>(player, player.getBoundingBox()));
            }
        }
        for (Player friend : FriendPath.crossed(part, boxes)) {
            if (trace.reached.contains(friend.getUniqueId()) || friend.getGameMode() == GameMode.SPECTATOR
                || friend.isDead() || friend.getUniqueId().equals(trace.shooter.getUniqueId())
                || relations.between(trace.shooter, friend) != Relations.Relation.FRIENDLY) {
                continue;
            }
            ShotData.Captured shot = ShotData.read(trace.projectile, registry.get());
            if (answers(trace.shooter, shot.enchants())) {
                trace.reached.add(friend.getUniqueId());
                reached(trace.shooter, friend, trace.projectile, shot, true);
            }
        }
    }

    /**
     * The damage path of projectile_friend: when an arrow or trident a player shot strikes a friend of the player and
     * its shot may fire projectile_friend, cancels the damage and fires projectile_friend, unless the shot already
     * reached the friend. Either way, when the projectile is an arrow, the player's tamed animals are kept off the
     * friend: the server makes the entity an arrow strikes the last entity its shooter hurt before the damage event,
     * also when the event is cancelled, and tamed wolves attack that entity. Any other strike of an arrow the player
     * shot, cancelled or not, ends that, as the entity struck takes the friend's place. The strike of a trident changes
     * neither, as the server does not count it. Runs on the thread of the event, which owns the entity struck and the
     * projectile; the arrows of a shooter another thread owns change neither, as the server counts no entity they
     * strike for that shooter.
     */
    public void hit(EntityDamageByEntityEvent event) {
        if (event instanceof ProtectionProbe || !(event.getDamager() instanceof AbstractArrow projectile)) {
            return;
        }
        if (!healed(event, projectile) && !(projectile instanceof Trident) && !keptOff.isEmpty()) {
            Player shooter = shooter(projectile);
            if (shooter != null) {
                keptOff.remove(shooter.getUniqueId());
            }
        }
    }

    /**
     * Cancels {@code event} and reaches the friend {@code projectile} strikes when the damage path takes the strike,
     * and says whether it did.
     */
    private boolean healed(EntityDamageByEntityEvent event, AbstractArrow projectile) {
        if (!(event.getEntity() instanceof Player friend) || !listening() || !ShotData.has(projectile)) {
            return false;
        }
        Player shooter = shooter(projectile);
        if (shooter == null || shooter.getUniqueId().equals(friend.getUniqueId())) {
            return false;
        }
        ShotData.Captured shot = ShotData.read(projectile, registry.get());
        if (!answers(shooter, shot.enchants()) || relations.between(shooter, friend) != Relations.Relation.FRIENDLY) {
            return false;
        }
        event.setCancelled(true);
        if (!(projectile instanceof Trident)) {
            keepOff(shooter, friend);
        }
        reached(shooter, friend, projectile, shot, false);
        return true;
    }

    private void keepOff(Player owner, Player friend) {
        UUID id = owner.getUniqueId();
        if (keptOff.size() < MOST_KEPT_OFF || keptOff.containsKey(id)) {
            keptOff.put(id, friend.getUniqueId());
        }
    }

    /**
     * Cancels {@code event} when a tamed animal turns on a friend of its owner because the owner hurt them, while
     * {@link #hit} keeps the owner's tamed animals off that friend. Runs on the thread of the event, which owns the
     * animal.
     */
    public void target(EntityTargetLivingEntityEvent event) {
        if (keptOff.isEmpty() || event.getReason() != EntityTargetEvent.TargetReason.OWNER_ATTACKED_TARGET
            || !(event.getEntity() instanceof Tameable pet) || !(event.getTarget() instanceof Player friend)) {
            return;
        }
        UUID owner = pet.getOwnerUniqueId();
        if (owner != null && friend.getUniqueId().equals(keptOff.get(owner))) {
            event.setCancelled(true);
        }
    }

    /**
     * Ends keeping the tamed animals of a player off a friend once a melee hit of the player on a living entity other
     * than an armor stand stands: the server then makes the entity hit the last entity the player hurt. A melee hit is
     * a damage event the player causes as an entity attack. A cancelled one, one whose damage a shield blocks, one an
     * enchantment deals and one on any other entity, such as an interaction box or a fireball the player punches
     * back, end nothing. A damage event another plugin raises as a melee hit of the player ends it too. Runs on the
     * thread of the event, which owns the player.
     */
    @SuppressWarnings("deprecation")
    public void melee(EntityDamageByEntityEvent event) {
        // A negative BLOCKING modifier is the damage a shield blocks.
        if (keptOff.isEmpty() || event.isCancelled()
            || event.getCause() != EntityDamageEvent.DamageCause.ENTITY_ATTACK
            || !(event.getDamager() instanceof Player attacker) || Execution.generated()
            || !(event.getEntity() instanceof LivingEntity hurt) || hurt instanceof ArmorStand
            || event.getDamage(EntityDamageEvent.DamageModifier.BLOCKING) < 0) {
            return;
        }
        keptOff.remove(attacker.getUniqueId());
    }

    /**
     * Ends keeping the tamed animals of {@code player} off a friend, and those of every player off {@code player},
     * who left: the server makes a player who joins again a new entity. Runs on the thread of the quit.
     */
    public void left(Player player) {
        keptOff.remove(player.getUniqueId());
        spare(player.getUniqueId());
    }

    /**
     * Ends keeping the tamed animals of every player off {@code player}, who died: the server stops counting a dead
     * entity as the last one a player hurt. The tamed animals of {@code player} stay kept off its friend, as the
     * server keeps the last entity a dead player hurt. Runs on the thread of the death.
     */
    public void died(Player player) {
        spare(player.getUniqueId());
    }

    /** Ends keeping the tamed animals of every player off {@code friend}. */
    private void spare(UUID friend) {
        for (Map.Entry<UUID, UUID> kept : keptOff.entrySet()) {
            if (kept.getValue().equals(friend)) {
                keptOff.remove(kept.getKey(), friend);
            }
        }
    }

    private void reached(Player shooter, Player friend, AbstractArrow projectile, ShotData.Captured shot,
                         boolean traced) {
        UUID id = shot.shot().id();
        ShotFriends.Reach reach = friends.reach(id, projectile.getUniqueId(), friend.getUniqueId());
        if (reach != ShotFriends.Reach.FIRST) {
            if (reach == ShotFriends.Reach.OTHER) {
                stats.friendReachedAgain();
            }
            return;
        }
        boolean allowed = pipeline.fire(TRIGGER, shooter, List.of(new Held(null, shot.enchants())), activation ->
            activation.set(Keys.VICTIM, friend).set(Keys.PROJECTILE, projectile).set(Keys.SHOT, shot.shot())
                .set(Keys.TURNS, ShotData.turns(projectile)).set(Keys.PLACE, projectile.getLocation()));
        if (allowed) {
            stats.friendReached(traced);
        } else {
            friends.release(id, friend.getUniqueId());
        }
    }

    private void stop(Trace trace) {
        ScheduledTask task = trace.task;
        if (task != null) {
            task.cancel();
        }
        end(trace);
    }

    private void end(Trace trace) {
        if (traces.remove(trace.projectile.getUniqueId(), trace)) {
            running.decrementAndGet();
            stats.traceEnded();
        }
    }

    /** Drops what is kept of {@code actor}: when the last note that it had no friends was recorded. */
    public void forget(UUID actor) {
        notes.remove(actor);
    }

    /** The number of projectiles traced now. */
    int tracing() {
        return running.get();
    }
}
