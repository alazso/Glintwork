package so.alaz.glintwork.enchanter;

import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/** Holds one purchase or other exchange in flight for each player. Every method can be called on any thread. */
public final class PurchaseGuard {

    private final Map<UUID, Long> held = new ConcurrentHashMap<>();
    private final AtomicLong tokens = new AtomicLong();

    /**
     * Takes the hold of {@code player}.
     *
     * @return the token that releases the hold, or empty while the player has a purchase in flight
     */
    public OptionalLong enter(UUID player) {
        long token = tokens.incrementAndGet();
        return held.putIfAbsent(player, token) == null ? OptionalLong.of(token) : OptionalLong.empty();
    }

    /** Releases the hold of {@code player} when {@code token} is the one that took it. */
    public void leave(UUID player, long token) {
        held.remove(player, token);
    }

    /** Releases the hold of {@code player}, whichever token took it. */
    public void forget(UUID player) {
        held.remove(player);
    }

    /** Whether {@code player} has a purchase in flight. */
    public boolean held(UUID player) {
        return held.containsKey(player);
    }
}
