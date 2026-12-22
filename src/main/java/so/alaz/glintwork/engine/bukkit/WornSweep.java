package so.alaz.glintwork.engine.bukkit;

import java.time.Duration;
import java.util.concurrent.atomic.LongAdder;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import so.alaz.taffy.platform.Scheduler;

/**
 * Refreshes what worn enchantments give on the entities that are loaded: every online player and every other
 * living entity. Each entity is refreshed on the thread that owns it. {@link #atEnable} refreshes only the online
 * players, and {@link #recheck} only the online players whose deny permissions answer otherwise than at their last
 * refresh.
 */
public final class WornSweep {

    /** How often {@link #recheck} runs. */
    public static final Duration RECHECK = Duration.ofSeconds(2);

    private final LongAdder rechecks = new LongAdder();
    private final WornState worn;
    private final Scheduler scheduler;
    private final Server server;

    /**
     * @param worn applies what worn enchantments give
     * @param scheduler runs a refresh on the thread of its entity
     * @param server gives the online players and the worlds
     */
    public WornSweep(WornState worn, Scheduler scheduler, Server server) {
        this.worn = worn;
        this.scheduler = scheduler;
        this.server = server;
    }

    /** Schedules the refreshes. Callable from any thread. */
    public void run() {
        players();
        scheduler.global(() -> {
            for (World world : server.getWorlds()) {
                if (scheduler.mode() == Scheduler.Mode.FOLIA) {
                    for (Chunk chunk : world.getLoadedChunks()) {
                        int x = chunk.getX();
                        int z = chunk.getZ();
                        scheduler.region(new Location(world, x << 4, 0, z << 4), () -> chunk(world, x, z));
                    }
                } else {
                    world.getLivingEntities().forEach(this::refresh);
                }
            }
        });
    }

    /**
     * Schedules a refresh of each online player, each on the player's own thread, for an enable while players are
     * online. Callable from any thread.
     */
    public void atEnable() {
        players();
    }

    /**
     * Has each online player whose worn enchantments are recorded recheck their deny permissions, each on the
     * player's own thread. Callable from any thread.
     */
    public void recheck() {
        rechecks.increment();
        for (Player player : server.getOnlinePlayers()) {
            if (worn.watches(player.getUniqueId())) {
                scheduler.entity(player, () -> worn.recheck(player));
            }
        }
    }

    /** How often {@link #recheck} ran. */
    public long rechecks() {
        return rechecks.sum();
    }

    private void players() {
        for (Player player : server.getOnlinePlayers()) {
            scheduler.entity(player, () -> worn.refresh(player));
        }
    }

    private void chunk(World world, int x, int z) {
        if (world.isChunkLoaded(x, z)) {
            for (Entity entity : world.getChunkAt(x, z).getEntities()) {
                if (entity instanceof LivingEntity living) {
                    refresh(living);
                }
            }
        }
    }

    private void refresh(LivingEntity entity) {
        if (!(entity instanceof Player) && Bukkit.isOwnedByCurrentRegion(entity)) {
            worn.refresh(entity);
        }
    }
}
