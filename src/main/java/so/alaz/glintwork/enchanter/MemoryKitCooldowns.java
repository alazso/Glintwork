package so.alaz.glintwork.enchanter;

import java.time.Clock;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Kit cooldowns held in memory and nowhere else: {@link #save} always goes through, and a restart forgets every
 * wait. {@link SqlKitCooldowns} keeps its waits in one of these.
 *
 * <p>Thread-safe: every method may be called from any thread.
 */
public final class MemoryKitCooldowns implements KitCooldowns {

    private final Clock clock;
    private final ConcurrentHashMap<Key, Long> ends = new ConcurrentHashMap<>();
    private final Set<Key> unsaved = ConcurrentHashMap.newKeySet();

    /**
     * An empty store.
     *
     * @param clock the clock a wait is measured against
     */
    public MemoryKitCooldowns(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
    }

    @Override
    public boolean ready() {
        return unsaved.isEmpty();
    }

    @Override
    public OptionalLong endsAt(UUID player, String kit) {
        Long end = ends.get(new Key(player, kit));
        return end == null || end <= clock.millis() ? OptionalLong.empty() : OptionalLong.of(end);
    }

    @Override
    public OptionalLong begin(UUID player, String kit, long endsAt) {
        Long earlier = ends.put(new Key(player, kit), endsAt);
        return earlier == null ? OptionalLong.empty() : OptionalLong.of(earlier);
    }

    @Override
    public void revert(UUID player, String kit, OptionalLong earlier) {
        Key key = new Key(player, kit);
        if (earlier.isPresent()) {
            ends.put(key, earlier.getAsLong());
        } else {
            ends.remove(key);
        }
    }

    @Override
    public void save(UUID player, String kit) {
        unsaved.remove(new Key(player, kit));
    }

    @Override
    public void failed(UUID player, String kit) {
        unsaved.add(new Key(player, kit));
    }

    @Override
    public boolean reset(UUID player, String kit) {
        boolean running = remove(new Key(player, kit));
        save(player, kit);
        return running;
    }

    /** The number of pairs with an end in memory, ended ones included. */
    public int size() {
        return ends.size();
    }

    /** The number of pairs marked by {@link #failed} and not saved since. */
    public int unsaved() {
        return unsaved.size();
    }

    /** The end held for {@code key}, one that has ended included. */
    OptionalLong stored(Key key) {
        Long end = ends.get(key);
        return end == null ? OptionalLong.empty() : OptionalLong.of(end);
    }

    /** Removes the end of {@code key} and returns whether it was still running. */
    boolean remove(Key key) {
        Long end = ends.remove(key);
        return end != null && end > clock.millis();
    }

    /** Adds each end of {@code loaded} whose pair holds none yet. */
    void load(Map<Key, Long> loaded) {
        loaded.forEach(ends::putIfAbsent);
    }
}
