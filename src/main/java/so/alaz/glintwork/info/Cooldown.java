package so.alaz.glintwork.info;

import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** Lets each player through once per period. Safe to use from any thread. */
public final class Cooldown {

    /** The number of players kept before the expired ones are dropped. */
    static final int PRUNE_AT = 256;

    private final InstantSource clock;
    private final Duration period;
    private final Map<UUID, Instant> last = new ConcurrentHashMap<>();

    /**
     * @param clock gives the time
     * @param period how long a player waits after being let through
     */
    public Cooldown(InstantSource clock, Duration period) {
        this.clock = clock;
        this.period = period;
    }

    /** Whether {@code player} may pass now. A player who may is held back for the period from now. */
    public boolean pass(UUID player) {
        Instant now = clock.instant();
        if (last.size() >= PRUNE_AT) {
            last.values().removeIf(at -> !at.plus(period).isAfter(now));
        }
        boolean[] passed = {false};
        last.compute(player, (id, at) -> {
            if (at == null || !at.plus(period).isAfter(now)) {
                passed[0] = true;
                return now;
            }
            return at;
        });
        return passed[0];
    }

    /** Forgets {@code player}, who then passes at once. */
    public void forget(UUID player) {
        last.remove(player);
    }

    /** The number of players held. */
    int size() {
        return last.size();
    }
}
