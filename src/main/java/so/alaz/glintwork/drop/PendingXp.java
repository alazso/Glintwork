package so.alaz.glintwork.drop;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import org.bukkit.event.Event;
import org.jspecify.annotations.Nullable;

/**
 * The XP added to breaks whose outcome is not known yet. It is counted in the {@link DropStats} only once the break
 * stands, so a break that is cancelled after the XP was added counts nothing. Events are told apart by identity.
 * Safe to use from several threads at once. At most {@link #CAPACITY} breaks are held: past that, the break held
 * longest is dropped uncounted.
 */
public final class PendingXp {

    /** The most breaks held at once. */
    public static final int CAPACITY = 1024;

    private final DropStats stats;
    private final Map<Key, Held> held = new ConcurrentHashMap<>();
    private final AtomicLong order = new AtomicLong();

    /** @param stats counts the XP of the breaks that stand */
    public PendingXp(DropStats stats) {
        this.stats = Objects.requireNonNull(stats, "stats");
    }

    /** Holds {@code points} XP added to the break in {@code event}, on top of what that break already holds. */
    public void hold(Event event, int points) {
        held.compute(new Key(event), (key, before) -> before == null
            ? new Held(order.getAndIncrement(), points) : before.plus(points));
        while (held.size() > CAPACITY) {
            dropOldest();
        }
    }

    /**
     * Counts the XP held for the break in {@code event} as one block unless the break was {@code cancelled}, and
     * stops holding it. An event with nothing held changes nothing.
     */
    public void settle(Event event, boolean cancelled) {
        @Nullable Held settled = held.remove(new Key(event));
        if (settled != null && !cancelled) {
            stats.xp(settled.points());
        }
    }

    /** The number of breaks held. */
    public int size() {
        return held.size();
    }

    private void dropOldest() {
        Map.@Nullable Entry<Key, Held> oldest = null;
        for (Map.Entry<Key, Held> entry : held.entrySet()) {
            if (oldest == null || entry.getValue().order() < oldest.getValue().order()) {
                oldest = entry;
            }
        }
        if (oldest != null) {
            held.remove(oldest.getKey(), oldest.getValue());
        }
    }

    private record Key(Event event) {

        @Override
        public boolean equals(Object other) {
            return other instanceof Key key && key.event == event;
        }

        @Override
        public int hashCode() {
            return System.identityHashCode(event);
        }
    }

    /** The XP held for one break, and the place of the break in the order breaks were first held. */
    private record Held(long order, int points) {

        Held plus(int more) {
            return new Held(order, (int) Math.min(Integer.MAX_VALUE, (long) points + more));
        }
    }
}
