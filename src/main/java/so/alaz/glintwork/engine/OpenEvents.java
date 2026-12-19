package so.alaz.glintwork.engine;

import java.time.Duration;
import java.util.ArrayDeque;
import java.util.Objects;
import java.util.concurrent.atomic.LongAdder;
import java.util.function.Consumer;
import java.util.function.LongSupplier;
import org.jspecify.annotations.Nullable;

/**
 * What triggers keep for each event between the handler that fires them and the MONITOR handler that settles the
 * event, on the thread that dispatches the event. Each thread has its own entries. Events of one thread nest: an
 * event dispatched while another is dispatched ends first.
 *
 * <p>An entry whose MONITOR never came goes to the drop action when an older event of the same thread is taken,
 * when {@link #MOST} entries are held on the thread, or at the next keep or take of the thread once it is older
 * than {@link #STALE}.
 *
 * @param <T> what is kept
 */
public final class OpenEvents<T> {

    /** The most entries one thread holds. */
    public static final int MOST = 16;
    /** The age at which an entry counts as one whose MONITOR never came. */
    public static final Duration STALE = Duration.ofSeconds(10);

    private record Entry<T>(Object event, T value, long kept) {
    }

    private final ThreadLocal<ArrayDeque<Entry<T>>> open = ThreadLocal.withInitial(ArrayDeque::new);
    private final LongAdder held = new LongAdder();
    private final Consumer<? super T> dropped;
    private final LongSupplier nanos;

    /**
     * @param dropped receives each value whose MONITOR never came, on the thread that held it
     * @param nanos the clock of {@link #STALE}, in nanoseconds
     */
    public OpenEvents(Consumer<? super T> dropped, LongSupplier nanos) {
        this.dropped = Objects.requireNonNull(dropped, "dropped");
        this.nanos = Objects.requireNonNull(nanos, "nanos");
    }

    /** Keeps {@code value} for {@code event} on the calling thread until {@link #take}. */
    public void keep(Object event, T value) {
        ArrayDeque<Entry<T>> stack = open.get();
        long now = nanos.getAsLong();
        expire(stack, now);
        while (stack.size() >= MOST) {
            drop(stack.removeLast());
        }
        stack.push(new Entry<>(Objects.requireNonNull(event, "event"), Objects.requireNonNull(value, "value"), now));
        held.increment();
    }

    /**
     * Removes and returns the value the calling thread keeps for {@code event}, compared by identity, or
     * {@code null} when it keeps none. The entries kept after it go to the drop action first.
     */
    public @Nullable T take(Object event) {
        ArrayDeque<Entry<T>> stack = open.get();
        if (stack.isEmpty()) {
            return null;
        }
        expire(stack, nanos.getAsLong());
        if (!holds(stack, event)) {
            return null;
        }
        Entry<T> top = stack.pop();
        while (top.event() != event) {
            drop(top);
            top = stack.pop();
        }
        held.decrement();
        return top.value();
    }

    /** The entries the calling thread holds. */
    public int size() {
        return open.get().size();
    }

    /** The entries every thread holds. */
    public long held() {
        return held.sum();
    }

    /** Whether {@code stack} holds an entry for {@code event}, compared by identity. */
    private static boolean holds(ArrayDeque<? extends Entry<?>> stack, Object event) {
        for (Entry<?> entry : stack) {
            if (entry.event() == event) {
                return true;
            }
        }
        return false;
    }

    /** Drops the oldest entries of {@code stack} kept more than {@link #STALE} before {@code now}. */
    private void expire(ArrayDeque<Entry<T>> stack, long now) {
        long stale = STALE.toNanos();
        while (!stack.isEmpty() && now - stack.peekLast().kept() > stale) {
            drop(stack.removeLast());
        }
    }

    private void drop(Entry<T> entry) {
        held.decrement();
        dropped.accept(entry.value());
    }
}
