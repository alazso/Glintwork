package so.alaz.glintwork.engine;

import java.time.Duration;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.LongSupplier;

/**
 * Named marks on entities that end by themselves, which is the state an enchantment keeps between two activations.
 * A mark belongs to the name alone, so two enchantments that use one name share it. Safe to use from any thread.
 */
public final class Marks {

    private final Map<UUID, Map<String, Long>> ends = new ConcurrentHashMap<>();
    private final LongSupplier nanos;

    /** Marks timed by the system clock. */
    public Marks() {
        this(System::nanoTime);
    }

    /** @param nanos the clock, in nanoseconds from any fixed point */
    public Marks(LongSupplier nanos) {
        this.nanos = nanos;
    }

    /** Puts the mark {@code name} on {@code entity} for {@code time}, in place of an earlier one of that name. */
    public void set(UUID entity, String name, Duration time) {
        ends.computeIfAbsent(entity, id -> new ConcurrentHashMap<>()).put(name, nanos.getAsLong() + time.toNanos());
    }

    /** Whether {@code entity} has the mark {@code name} and its time has not run out. */
    public boolean has(UUID entity, String name) {
        Map<String, Long> marks = ends.get(entity);
        if (marks == null) {
            return false;
        }
        Long end = marks.get(name);
        if (end == null) {
            return false;
        }
        if (end - nanos.getAsLong() > 0) {
            return true;
        }
        marks.remove(name, end);
        ends.computeIfPresent(entity, (id, left) -> left.isEmpty() ? null : left);
        return false;
    }

    /** Drops every mark of {@code entity}. */
    public void forget(UUID entity) {
        ends.remove(entity);
    }

    /** The number of entities with a mark that was not found run out yet. */
    public int tracked() {
        return ends.size();
    }
}
