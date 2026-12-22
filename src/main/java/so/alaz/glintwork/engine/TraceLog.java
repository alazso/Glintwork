package so.alaz.glintwork.engine;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.jspecify.annotations.Nullable;

/**
 * The latest attempts of each actor, for the explain command. The checks of the {@code interval} trigger are kept
 * apart, the latest and the last that fired of each binding, so they never push out the attempts of other triggers.
 * Safe to use from any thread.
 */
public final class TraceLog {

    /** The attempts kept for one actor. */
    public static final int KEPT = 64;
    /** The bindings whose checks are kept for one actor. */
    public static final int CHECKED = 32;

    /**
     * The checks kept for one binding.
     *
     * @param key the binding, {@code id#index#trigger}
     * @param latest its latest check
     * @param lastFired its latest check that ended {@link Attempt.Outcome#FIRED}, or {@code null} when none is kept
     */
    public record Check(String key, Attempt latest, @Nullable Attempt lastFired) {
    }

    /** What is kept for one actor. Each instance is its own lock. */
    private static final class Kept {

        private final Deque<Attempt> attempts = new ArrayDeque<>();
        /** The checks by binding, the binding checked longest ago first. */
        private final LinkedHashMap<String, Check> checks = new LinkedHashMap<>();
    }

    private final Map<UUID, Kept> byActor = new ConcurrentHashMap<>();

    /** Records {@code attempt} for {@code actor}, dropping the oldest when {@link #KEPT} are held. */
    public void record(UUID actor, Attempt attempt) {
        Kept kept = byActor.computeIfAbsent(actor, id -> new Kept());
        synchronized (kept) {
            if (kept.attempts.size() == KEPT) {
                kept.attempts.removeFirst();
            }
            kept.attempts.addLast(attempt);
        }
    }

    /**
     * Keeps {@code attempt} as the latest check of the binding {@code key} of {@code actor}, and as its last fired
     * check when it fired, apart from the attempts {@link #record} keeps. When {@link #CHECKED} bindings are kept, the
     * one checked longest ago is dropped.
     */
    public void latest(UUID actor, String key, Attempt attempt) {
        Kept kept = byActor.computeIfAbsent(actor, id -> new Kept());
        synchronized (kept) {
            Check before = kept.checks.remove(key);
            Attempt fired = attempt.outcome() == Attempt.Outcome.FIRED ? attempt
                : before == null ? null : before.lastFired();
            kept.checks.put(key, new Check(key, attempt, fired));
            if (kept.checks.size() > CHECKED) {
                kept.checks.pollFirstEntry();
            }
        }
    }

    /** The attempts of {@code actor}, oldest first. */
    public List<Attempt> of(UUID actor) {
        Kept kept = byActor.get(actor);
        if (kept == null) {
            return List.of();
        }
        synchronized (kept) {
            return List.copyOf(kept.attempts);
        }
    }

    /** The checks of {@code actor}, one for each binding, the binding checked longest ago first. */
    public List<Check> checks(UUID actor) {
        Kept kept = byActor.get(actor);
        if (kept == null) {
            return List.of();
        }
        synchronized (kept) {
            return List.copyOf(kept.checks.values());
        }
    }

    /** Drops everything recorded for {@code actor}, the checks included. */
    public void forget(UUID actor) {
        byActor.remove(actor);
    }

    /** The number of actors with a recorded attempt or check. */
    public int actors() {
        return byActor.size();
    }
}
