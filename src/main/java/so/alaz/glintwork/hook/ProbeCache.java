package so.alaz.glintwork.hook;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongSupplier;
import org.jspecify.annotations.Nullable;

/**
 * The answers of probes per ordered pair of actor and target, each held for a set time. A pair is reserved before
 * its probe fires, so a second question about it while the probe runs finds it pending. Thread-safe: every method
 * holds one lock briefly, and no event fires under it.
 */
public final class ProbeCache {

    /** How long an allowed answer is held. */
    public static final Duration ALLOWED_HELD = Duration.ofSeconds(1);
    /** How long a cancelled answer is held. */
    public static final Duration DENIED_HELD = Duration.ofSeconds(5);
    /** The most pairs held at once. */
    public static final int MOST = 4096;

    /** What is held for a pair. */
    public enum State {
        /** The probe was not cancelled. */
        ALLOWED,
        /** A plugin cancelled the probe. */
        DENIED,
        /** The probe is running. */
        PENDING
    }

    private record Pair(UUID actor, UUID target) {
    }

    private record Entry(State state, long until) {
    }

    private final Object lock = new Object();
    private final Map<Pair, Entry> entries = new HashMap<>();
    private final LongSupplier nanos;

    /** @param nanos the clock, in nanoseconds, such as {@code System::nanoTime} */
    public ProbeCache(LongSupplier nanos) {
        this.nanos = nanos;
    }

    /** The state held for the pair, or {@code null} when none is held or it ran out. */
    public @Nullable State held(UUID actor, UUID target) {
        synchronized (lock) {
            Entry entry = live(new Pair(actor, target), nanos.getAsLong());
            return entry == null ? null : entry.state();
        }
    }

    /**
     * Holds {@link State#PENDING} for the pair, for {@link #ALLOWED_HELD} at most.
     *
     * @return {@code false} when the pair already has a live entry, or when {@link #MOST} live pairs are held after
     *     the expired ones are removed
     */
    public boolean reserve(UUID actor, UUID target) {
        synchronized (lock) {
            long now = nanos.getAsLong();
            Pair pair = new Pair(actor, target);
            if (live(pair, now) != null) {
                return false;
            }
            if (entries.size() >= MOST) {
                entries.values().removeIf(entry -> entry.until() - now <= 0);
                if (entries.size() >= MOST) {
                    return false;
                }
            }
            entries.put(pair, new Entry(State.PENDING, now + ALLOWED_HELD.toNanos()));
            return true;
        }
    }

    /** Holds the answer for the pair, for {@link #ALLOWED_HELD} or {@link #DENIED_HELD} from now. */
    public void complete(UUID actor, UUID target, boolean allowed) {
        synchronized (lock) {
            long now = nanos.getAsLong();
            entries.put(new Pair(actor, target), allowed ? new Entry(State.ALLOWED, now + ALLOWED_HELD.toNanos())
                : new Entry(State.DENIED, now + DENIED_HELD.toNanos()));
        }
    }

    /** The number of pairs held that have not run out. Removes the expired ones. */
    public int size() {
        synchronized (lock) {
            long now = nanos.getAsLong();
            entries.values().removeIf(entry -> entry.until() - now <= 0);
            return entries.size();
        }
    }

    /** The entry of {@code pair} while it lasts; an expired one is removed. */
    private @Nullable Entry live(Pair pair, long now) {
        Entry entry = entries.get(pair);
        if (entry != null && entry.until() - now <= 0) {
            entries.remove(pair);
            return null;
        }
        return entry;
    }
}
