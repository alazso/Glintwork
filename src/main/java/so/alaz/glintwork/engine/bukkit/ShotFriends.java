package so.alaz.glintwork.engine.bukkit;

import java.time.Duration;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;
import so.alaz.glintwork.engine.ProjectileStats;

/**
 * The friends each shot reached and the projectiles of the shot that reached them, so that the projectiles of one shot
 * reach a friend once between them, whether the trace of a path or a hit reached the friend. The projectiles of one
 * shot may run on different threads, so it is safe to use from any thread. A record is kept for {@link #KEPT}, and
 * older ones are dropped whenever a new one is kept. At most {@link #MOST} are kept; a friend reached while that many
 * are kept counts as reached for the first time and is not recorded.
 */
final class ShotFriends {

    /** How long the record of a friend a shot reached is kept. */
    static final Duration KEPT = Duration.ofSeconds(30);
    /** The most records kept. */
    static final int MOST = 4096;

    /** How a projectile that reached a friend stands against the record of its shot. */
    enum Reach {
        /** No projectile of the shot had reached the friend within {@link #KEPT}. */
        FIRST,
        /** Another projectile of the shot had reached the friend within {@link #KEPT}, and this one had not. */
        OTHER,
        /** This projectile had already reached the friend within {@link #KEPT}. */
        SAME
    }

    private record Pair(UUID shot, UUID friend) {
    }

    /** When the shot first reached the friend, and its projectiles that reached them since. */
    private record Reached(long since, Set<UUID> projectiles) {

        private Reached with(UUID projectile) {
            Set<UUID> more = new HashSet<>(projectiles);
            more.add(projectile);
            return new Reached(since, Set.copyOf(more));
        }
    }

    private final Map<Pair, Reached> reached = new ConcurrentHashMap<>();
    private final LongSupplier nanos;
    private final ProjectileStats stats;

    /**
     * @param nanos the clock, in nanoseconds
     * @param stats counts a friend reached while the record is full
     */
    ShotFriends(LongSupplier nanos, ProjectileStats stats) {
        this.nanos = nanos;
        this.stats = stats;
    }

    /**
     * Records that {@code projectile}, a projectile of the shot {@code shot}, reached {@code friend}.
     *
     * @return {@link Reach#FIRST} when the shot had not reached the friend within {@link #KEPT}, {@link Reach#OTHER}
     *     when another of its projectiles had and this one had not, and {@link Reach#SAME} when this one had
     */
    Reach reach(UUID shot, UUID projectile, UUID friend) {
        long now = nanos.getAsLong();
        long kept = KEPT.toNanos();
        Pair pair = new Pair(shot, friend);
        while (true) {
            Reached before = reached.get(pair);
            if (before == null) {
                reached.values().removeIf(old -> now - old.since() >= kept);
                if (reached.size() >= MOST) {
                    stats.friendUnchecked();
                    return Reach.FIRST;
                }
                if (reached.putIfAbsent(pair, new Reached(now, Set.of(projectile))) == null) {
                    return Reach.FIRST;
                }
            } else if (now - before.since() >= kept) {
                if (reached.replace(pair, before, new Reached(now, Set.of(projectile)))) {
                    return Reach.FIRST;
                }
            } else if (before.projectiles().contains(projectile)) {
                return Reach.SAME;
            } else if (reached.replace(pair, before, before.with(projectile))) {
                return Reach.OTHER;
            }
        }
    }

    /** Drops the record that the shot {@code shot} reached {@code friend}, so its projectiles may reach them again. */
    void release(UUID shot, UUID friend) {
        reached.remove(new Pair(shot, friend));
    }

    /** The number of records kept. */
    int size() {
        return reached.size();
    }
}
