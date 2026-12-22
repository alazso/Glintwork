package so.alaz.glintwork.hook;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;
import java.util.function.LongSupplier;
import org.jspecify.annotations.Nullable;

/**
 * The answers of probes per ordered pair of actor and target, each held for a set time. The answer for an aura is
 * held apart from the answer for every other action of the pair: neither is read for the other. A pair is reserved
 * before its probe fires, so a second question about it while the probe runs finds it pending. Thread-safe: every
 * method holds one lock briefly, and no event fires under it.
 */
public final class ProbeCache {

    /** How long an allowed answer is held. */
    public static final Duration ALLOWED_HELD = Duration.ofSeconds(1);
    /** How long a cancelled answer is held for every action but an aura. */
    public static final Duration DENIED_HELD = Duration.ofSeconds(5);
    /** How long a cancelled answer is held for an aura. */
    public static final Duration AURA_DENIED_HELD = Duration.ofSeconds(30);
    /** The most answers held at once, those for auras and for other actions together. */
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

    private record Pair(UUID actor, UUID target, boolean aura) {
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

    /**
     * The state held for the pair, or {@code null} when none is held or it ran out.
     *
     * @param aura whether the question is for an aura
     */
    public @Nullable State held(UUID actor, UUID target, boolean aura) {
        synchronized (lock) {
            Entry entry = live(new Pair(actor, target, aura), nanos.getAsLong());
            return entry == null ? null : entry.state();
        }
    }

    /**
     * Holds {@link State#PENDING} for the pair, for {@link #ALLOWED_HELD} at most.
     *
     * @param aura whether the probe is for an aura
     * @return {@code false} when the pair already has a live entry for {@code aura}, or when {@link #MOST} live
     *     entries are held after the expired ones are removed
     */
    public boolean reserve(UUID actor, UUID target, boolean aura) {
        synchronized (lock) {
            long now = nanos.getAsLong();
            Pair pair = new Pair(actor, target, aura);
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

    /**
     * Holds the answer for the pair from now: {@link #ALLOWED_HELD} when allowed, otherwise {@link #AURA_DENIED_HELD}
     * for an aura and {@link #DENIED_HELD} for any other action.
     *
     * @param aura whether the probe was for an aura
     */
    public void complete(UUID actor, UUID target, boolean aura, boolean allowed) {
        synchronized (lock) {
            long now = nanos.getAsLong();
            Duration denied = aura ? AURA_DENIED_HELD : DENIED_HELD;
            entries.put(new Pair(actor, target, aura), allowed ? new Entry(State.ALLOWED, now + ALLOWED_HELD.toNanos())
                : new Entry(State.DENIED, now + denied.toNanos()));
        }
    }

    /**
     * The number of entries held that have not run out, a pair's entry for auras counted apart from its other one.
     * Removes the expired ones.
     */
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
