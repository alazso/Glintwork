package so.alaz.glintwork.engine;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/** The latest attempts of each actor, for the explain command. Safe to use from any thread. */
public final class TraceLog {

    /** The attempts kept for one actor. */
    public static final int KEPT = 64;

    private final Map<UUID, Deque<Attempt>> attempts = new ConcurrentHashMap<>();

    /** Records {@code attempt} for {@code actor}, dropping the oldest when {@link #KEPT} are held. */
    public void record(UUID actor, Attempt attempt) {
        Deque<Attempt> kept = attempts.computeIfAbsent(actor, id -> new ArrayDeque<>());
        synchronized (kept) {
            if (kept.size() == KEPT) {
                kept.removeFirst();
            }
            kept.addLast(attempt);
        }
    }

    /** The attempts of {@code actor}, oldest first. */
    public List<Attempt> of(UUID actor) {
        Deque<Attempt> kept = attempts.get(actor);
        if (kept == null) {
            return List.of();
        }
        synchronized (kept) {
            return List.copyOf(kept);
        }
    }

    /** Drops everything recorded for {@code actor}. */
    public void forget(UUID actor) {
        attempts.remove(actor);
    }

    /** The number of actors with a recorded attempt. */
    public int actors() {
        return attempts.size();
    }
}
