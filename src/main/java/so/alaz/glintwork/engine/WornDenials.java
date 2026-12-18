package so.alaz.glintwork.engine;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.LongSupplier;
import java.util.function.Predicate;

/**
 * The enchantments with worn effects each player wears and which of them a deny permission withholds, so that a
 * changed permission is found without reading the items again. Writes a {@value #TRIGGER} attempt to the trace
 * when a worn enchantment starts or stops being withheld. Safe to use from any thread; the entry of an entity is
 * written on the thread that owns the entity.
 */
public final class WornDenials {

    /** The trigger name of the attempts written to the trace. */
    public static final String TRIGGER = "worn";
    /** The detail of the attempt when an enchantment starts being withheld. */
    public static final String WITHHELD = "the deny permission is set, so nothing it gives while worn applies";
    /** The detail of the attempt when a withheld enchantment that is still worn is given again. */
    public static final String GIVEN =
        "the deny permission is no longer set, so what it gives while worn applies again";

    private record Entry(SortedMap<String, Integer> giving, SortedSet<String> withheld) {
    }

    private final Map<UUID, Entry> entries = new ConcurrentHashMap<>();
    private final LongAdder found = new LongAdder();
    private final TraceLog trace;
    private final LongSupplier millis;

    /** Times attempts by the system clock. */
    public WornDenials(TraceLog trace) {
        this(trace, System::currentTimeMillis);
    }

    /**
     * @param trace receives an attempt when a worn enchantment starts or stops being withheld
     * @param millis the wall clock, in milliseconds
     */
    public WornDenials(TraceLog trace, LongSupplier millis) {
        this.trace = Objects.requireNonNull(trace, "trace");
        this.millis = Objects.requireNonNull(millis, "millis");
    }

    /**
     * Records that {@code entity} wears {@code giving}, the level of each enchantment with worn effects by id, and
     * that the ids of {@code withheld} among them are denied. An id of {@code withheld} that {@code giving} lacks is
     * ignored. An empty {@code giving} drops the entry. Writes a DENIED attempt for each id withheld now and not
     * before, and a FIRED attempt for each id withheld before, not now, and still worn.
     */
    public void record(UUID entity, Map<String, Integer> giving, Set<String> withheld) {
        SortedSet<String> withheldWorn = new TreeSet<>(withheld);
        withheldWorn.retainAll(giving.keySet());
        Entry before = giving.isEmpty() ? entries.remove(entity) : entries.put(entity,
            new Entry(Collections.unmodifiableSortedMap(new TreeMap<>(giving)),
                Collections.unmodifiableSortedSet(withheldWorn)));
        SortedSet<String> withheldBefore = before == null ? Collections.emptySortedSet() : before.withheld();
        for (String id : withheldWorn) {
            if (!withheldBefore.contains(id)) {
                trace(entity, id, giving.get(id), Attempt.Outcome.DENIED, WITHHELD);
            }
        }
        for (String id : withheldBefore) {
            if (!withheldWorn.contains(id) && giving.containsKey(id)) {
                trace(entity, id, giving.get(id), Attempt.Outcome.FIRED, GIVEN);
            }
        }
    }

    private void trace(UUID entity, String id, int level, Attempt.Outcome outcome, String detail) {
        trace.record(entity, new Attempt(millis.getAsLong(), TRIGGER, id, level, outcome, detail, List.of()));
    }

    /**
     * Whether {@code denied} answers otherwise, for an id {@code entity} wore at its last record, than it did then.
     * Asks only those ids, and asks nothing for an entity without an entry.
     */
    public boolean changed(UUID entity, Predicate<String> denied) {
        Entry entry = entries.get(entity);
        if (entry == null) {
            return false;
        }
        for (String id : entry.giving().keySet()) {
            if (denied.test(id) != entry.withheld().contains(id)) {
                found.increment();
                return true;
            }
        }
        return false;
    }

    /** Whether {@code entity} has an entry. */
    public boolean watches(UUID entity) {
        return entries.containsKey(entity);
    }

    /** Drops the entry of {@code entity}. */
    public void forget(UUID entity) {
        entries.remove(entity);
    }

    /** The number of entities with an entry. */
    public int watched() {
        return entries.size();
    }

    /** The number of worn enchantments withheld, over every entry. */
    public int withheld() {
        return entries.values().stream().mapToInt(entry -> entry.withheld().size()).sum();
    }

    /** How often {@link #changed} found a change. */
    public long found() {
        return found.sum();
    }
}
