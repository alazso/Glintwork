package so.alaz.glintwork.mechanic.bukkit;

import com.destroystokyo.paper.entity.ai.MobGoals;
import com.destroystokyo.paper.entity.ai.VanillaGoal;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;
import org.bukkit.Chunk;
import org.bukkit.Difficulty;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Bee;
import org.bukkit.entity.Creature;
import org.bukkit.entity.Entity;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.BoundingBox;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.item.ItemData;
import so.alaz.glintwork.mechanic.Allies;
import so.alaz.glintwork.mechanic.AllyProfile;
import so.alaz.glintwork.mechanic.AllyServer;
import so.alaz.glintwork.mechanic.AllyStats;
import so.alaz.taffy.platform.Scheduler;

/**
 * The allies of summons on the server: the spots where one may appear, what makes a mob an ally and sends it to
 * fight, the mark each one carries, the tasks that take them out of the world and the sweeps that remove a mob that
 * carries the mark without being an ally.
 *
 * <p>An ally appears on one of 8 spots around the block its owner stands in: the middle of each block that lies 2
 * blocks from it to the east, south, west or north, or 2 blocks along two of those at once, at the height of that
 * block, else one block higher, else one lower. So an ally never stands in its owner, whom it would push. A spot is
 * free when the calling thread owns every chunk the box of the kind touches there and each is loaded, nothing
 * collides with the box, the block at its feet is no liquid and, for a kind that walks, something to stand on lies
 * within one block below.
 *
 * <p>A mob is made an ally before it is in the world: it carries the mark, is never saved, picks up no item and
 * loses the goal that turns its kind on whoever hurts one of them, which would call every other mob of the kind
 * near it, the ones that are no allies too. A golem counts as not built by a player, so it fights players. A zombie
 * is an adult that breaks no door and does not burn by day. A bee has no hive and enters none.
 *
 * <p>An ally is removed only on the thread that owns it. A removal is a task of the ally, which runs at its next
 * tick. Where no task runs, as at the disable of the plugin, an ally is removed at once, and only when the calling
 * thread owns it. The registry forgets an ally in the same step that removes it, under the reason of that removal,
 * and not before: until then the ally keeps its guards. The registry counts an ally under the first reason it is
 * forgotten for, so an ally that several removals reach is counted once. A task whose ally left the world before it
 * ran only has the registry forget the ally.
 *
 * <p>An ally is never saved, so none outlasts its chunk or the server. A mob that carries the mark and that the
 * registry does not know is a stray, as a save of another plugin or of a server that crashed may hold: the sweeps
 * remove it. A mob that lies dead is no stray, since the server removes it.
 */
public final class BukkitAllies implements AllyServer {

    /** The persistent data key of the mark of an ally: the id of its owner, as a string. */
    static final NamespacedKey MARK = new NamespacedKey(ItemData.NAMESPACE, "ally");

    /** The particles of the puff an ally leaves when its lifetime ends. */
    static final int PUFF = 20;

    /** How fast the particles of the puff drift apart, as the ones of a mob that dies. */
    private static final double DRIFT = 0.02;

    /** How far above and below y 0 a chunk is searched for strays: no entity is farther from it. */
    private static final double HEIGHT = 30_000_000;

    /**
     * The columns of the spots, each as blocks east and blocks south of the block the owner stands in. No box of an
     * ally in one of them reaches the box of the owner: they are 1.5 blocks apart or more on one axis, and the widest
     * ally and a player reach 1 block together.
     */
    private static final int[][] RING = {{2, 0}, {2, 2}, {0, 2}, {-2, 2}, {-2, 0}, {-2, -2}, {0, -2}, {2, -2}};

    /** The heights tried in each column, in blocks above the block the owner stands in. */
    private static final int[] RISE = {0, 1, -1};

    private final Host host;
    private final Allies allies;
    private final AllyStats stats;
    private final Scheduler scheduler;
    private final Server server;
    private final MobGoals goals;

    /**
     * @param host tells which entities the calling thread owns
     * @param allies the allies and their owners
     * @param stats counts the strays removed
     * @param scheduler runs a removal on the thread of its ally
     * @param server gives the worlds and their loaded chunks, and tells which chunks the calling thread owns
     * @param goals removes a goal from a mob
     */
    public BukkitAllies(Host host, Allies allies, AllyStats stats, Scheduler scheduler, Server server,
                        MobGoals goals) {
        this.host = host;
        this.allies = allies;
        this.stats = stats;
        this.scheduler = scheduler;
        this.server = server;
        this.goals = goals;
    }

    @Override
    public boolean fighting(Player owner) {
        GameMode mode = owner.getGameMode();
        return mode == GameMode.SURVIVAL || mode == GameMode.ADVENTURE;
    }

    @Override
    public boolean peaceful(Player owner) {
        return owner.getWorld().getDifficulty() == Difficulty.PEACEFUL;
    }

    @Override
    public Allies.ChunkKey chunk(Player owner) {
        Location place = owner.getLocation();
        return new Allies.ChunkKey(owner.getWorld().getUID(), place.getBlockX() >> 4, place.getBlockZ() >> 4);
    }

    @Override
    public List<Location> spots(Player owner, AllyProfile profile) {
        World world = owner.getWorld();
        Location feet = owner.getLocation();
        List<Location> spots = new ArrayList<>(RING.length);
        for (int[] column : RING) {
            for (int rise : RISE) {
                Location spot = new Location(world, feet.getBlockX() + column[0] + 0.5, feet.getBlockY() + rise,
                    feet.getBlockZ() + column[1] + 0.5);
                if (free(world, spot, profile)) {
                    spots.add(spot);
                    break;
                }
            }
        }
        return spots;
    }

    @Override
    public void prepare(Mob mob, Player owner, Duration lifetime) {
        mob.getPersistentDataContainer().set(MARK, PersistentDataType.STRING, owner.getUniqueId().toString());
        mob.setPersistent(false);
        mob.setCanPickupItems(false);
        if (mob instanceof Bee bee) {
            goals.removeGoal(bee, VanillaGoal.BEE_HURT_BY_OTHER);
            bee.setHive(null);
            bee.setCannotEnterHiveTicks(ticks(lifetime));
        } else if (mob instanceof Creature creature) {
            goals.removeGoal(creature, VanillaGoal.HURT_BY);
        }
        if (mob instanceof IronGolem golem) {
            golem.setPlayerCreated(false);
        }
        if (mob instanceof Zombie zombie) {
            zombie.setAdult();
            zombie.setCanBreakDoors(false);
            zombie.setShouldBurnInDay(false);
        }
    }

    /**
     * Sets the end of {@code ally} first, so that it holds whatever becomes of the rest. The server fires no target
     * event for a target set this way. A wolf and a bee attack only while they are angry.
     */
    @Override
    public void fight(Mob ally, LivingEntity foe, Duration lifetime) {
        expire(ally, lifetime);
        ally.setTarget(foe);
        if (ally instanceof Wolf wolf) {
            wolf.setAngry(true);
        }
        if (ally instanceof Bee bee) {
            bee.setAnger(ticks(lifetime));
        }
    }

    /**
     * Removes every ally of {@code owner}, each at its next tick, counted under {@code reason}, and forgets the foes
     * of the owner at once. Callable from any thread.
     */
    public void dismiss(UUID owner, Allies.Removal reason) {
        allies.forgetFoes(owner);
        allies.of(owner).forEach(ally -> retire(ally.id(), ally.entity(), reason));
    }

    /** Removes every ally, each at its next tick, counted under {@code reason}. Callable from any thread. */
    public void dismissAll(Allies.Removal reason) {
        allies.all().forEach(ally -> retire(ally.id(), ally.entity(), reason));
    }

    /**
     * Removes every ally called by an enchantment whose id {@code gone} accepts, each at its next tick, counted under
     * {@code reason}. Callable from any thread.
     */
    public void dismissWhere(Predicate<String> gone, Allies.Removal reason) {
        for (Allies.Ally ally : allies.all()) {
            if (gone.test(ally.enchantment())) {
                retire(ally.id(), ally.entity(), reason);
            }
        }
    }

    /**
     * Removes the ally bee {@code bee} at its next tick, counted as stung: a bee stings once. The removal waits for
     * the next tick because the sting that calls this is still under way. Callable from any thread.
     */
    public void stung(LivingEntity bee) {
        retire(bee.getUniqueId(), bee, Allies.Removal.STUNG);
    }

    /**
     * Ends {@code ally} after {@code lifetime}: it goes in a puff, counted under its lifetime. The task removes the
     * mob also when the registry forgot it before, as it does an ally that reached another world. A mob no task can
     * be scheduled for is removed at once when the calling thread owns it.
     */
    public void expire(LivingEntity ally, Duration lifetime) {
        UUID id = ally.getUniqueId();
        ScheduledTask task = scheduler.delayedEntity(ally, () -> {
            if (ally.isValid()) {
                puff(ally);
            }
            remove(id, ally, Allies.Removal.LIFETIME);
        }, () -> allies.drop(id, Allies.Removal.OTHER), lifetime);
        if (task == null && host.owned(ally)) {
            ally.remove();
        }
    }

    /**
     * Schedules the removal of the strays among {@code loaded}, the entities of a chunk the server read from disk,
     * each at its next tick: the server refuses a removal while it loads the entities. Runs on the thread that loads
     * them.
     */
    public void loaded(Collection<Entity> loaded) {
        for (Entity entity : loaded) {
            if (entity instanceof LivingEntity living && stray(living)) {
                scheduler.entity(living, () -> discard(living));
            }
        }
    }

    /**
     * Removes the strays among the living entities that are loaded: directly on Paper, and on Folia with one task
     * per loaded chunk on the thread that owns it. Callable from any thread.
     */
    public void sweep() {
        scheduler.global(() -> {
            for (World world : server.getWorlds()) {
                if (scheduler.mode() == Scheduler.Mode.FOLIA) {
                    for (Chunk chunk : world.getLoadedChunks()) {
                        int x = chunk.getX();
                        int z = chunk.getZ();
                        scheduler.region(new Location(world, x << 4, 0, z << 4), () -> swept(world, x, z));
                    }
                } else {
                    world.getLivingEntities().forEach(this::discard);
                }
            }
        });
    }

    /**
     * Forgets every ally, counted as removed by the disable of the plugin, and removes the ones the calling thread
     * owns. For the disable, when no task runs any more. An ally another thread owns stays until its chunk unloads.
     */
    public void close() {
        for (Allies.Ally ally : allies.all()) {
            if (host.owned(ally.entity())) {
                remove(ally.id(), ally.entity(), Allies.Removal.DISABLE);
            } else {
                allies.drop(ally.id(), Allies.Removal.DISABLE);
            }
        }
    }

    /** {@code time} in ticks, 1 at least. */
    private static int ticks(Duration time) {
        return (int) Math.max(1, time.toMillis() / 50);
    }

    /** Whether an ally of {@code profile} fits with its feet at {@code spot}, the middle of the floor of a block. */
    private boolean free(World world, Location spot, AllyProfile profile) {
        double side = profile.width() / 2;
        double floor = spot.getY();
        BoundingBox box = new BoundingBox(spot.getX() - side, floor, spot.getZ() - side, spot.getX() + side,
            floor + profile.height(), spot.getZ() + side);
        for (int x = (int) Math.floor(box.getMinX()) >> 4; x <= (int) Math.floor(box.getMaxX()) >> 4; x++) {
            for (int z = (int) Math.floor(box.getMinZ()) >> 4; z <= (int) Math.floor(box.getMaxZ()) >> 4; z++) {
                if (!server.isOwnedByCurrentRegion(world, x, z) || !world.isChunkLoaded(x, z)) {
                    return false;
                }
            }
        }
        if (world.hasCollisionsIn(box) || world.getBlockAt(spot).isLiquid()) {
            return false;
        }
        return !profile.ground() || world.hasCollisionsIn(new BoundingBox(box.getMinX(), floor - 1, box.getMinZ(),
            box.getMaxX(), floor, box.getMaxZ()));
    }

    /** Whether {@code entity} carries the mark of an ally. Runs on the thread that owns it. */
    static boolean marked(LivingEntity entity) {
        return entity.getPersistentDataContainer().has(MARK);
    }

    /**
     * Has {@code entity}, the ally {@code id}, removed at its next tick and counted under {@code reason}. When it
     * left the world before, the registry only forgets it.
     */
    private void retire(UUID id, LivingEntity entity, Allies.Removal reason) {
        scheduler.entity(entity, () -> remove(id, entity, reason), () -> allies.drop(id, Allies.Removal.OTHER));
    }

    /**
     * Removes {@code entity}, the ally {@code id}, which the calling thread owns. The registry forgets it first: the
     * event of the removal would count it under another reason.
     */
    private void remove(UUID id, LivingEntity entity, Allies.Removal reason) {
        allies.drop(id, reason);
        entity.remove();
    }

    /** Shows the puff of {@code ally} around the middle of its body. */
    private static void puff(LivingEntity ally) {
        double side = ally.getWidth() / 2;
        double half = ally.getHeight() / 2;
        ally.getWorld().spawnParticle(Particle.POOF, ally.getLocation().add(0, half, 0), PUFF, side, half, side,
            DRIFT);
    }

    /** Removes the strays among the entities of the chunk, when it is loaded and the calling thread owns it. */
    private void swept(World world, int x, int z) {
        if (!server.isOwnedByCurrentRegion(world, x, z) || !world.isChunkLoaded(x, z)) {
            return;
        }
        int west = x << 4;
        int north = z << 4;
        for (Entity entity : world.getNearbyEntities(new BoundingBox(west, -HEIGHT, north, west + 16, HEIGHT,
            north + 16))) {
            if (entity instanceof LivingEntity living) {
                discard(living);
            }
        }
    }

    /** Removes {@code entity} when the calling thread owns it and it is a stray, and counts it. */
    private void discard(LivingEntity entity) {
        if (host.owned(entity) && stray(entity)) {
            entity.remove();
            stats.stray();
        }
    }

    /**
     * Whether {@code entity} is a stray: a mob that carries the mark, that the registry does not know and that does
     * not lie dead. Runs on the thread that owns it.
     */
    private boolean stray(LivingEntity entity) {
        return !(entity instanceof Player) && !allies.known(entity.getUniqueId()) && !entity.isDead()
            && marked(entity);
    }
}
