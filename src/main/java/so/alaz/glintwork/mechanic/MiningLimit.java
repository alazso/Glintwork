package so.alaz.glintwork.mechanic;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.IntSupplier;
import java.util.function.LongSupplier;

/**
 * How many extra blocks each player may break, till, plant or grow in a window of {@link #WINDOW_NANOS}, across
 * activations. Safe to use from any thread.
 */
public final class MiningLimit {

    /** The length of one window: 50 milliseconds. */
    public static final long WINDOW_NANOS = 50_000_000L;

    private final IntSupplier perWindow;
    private final LongSupplier nanos;
    private final Map<UUID, Window> windows = new ConcurrentHashMap<>();

    /**
     * @param perWindow the extra blocks one player may break, till, plant or grow in one window, read at each take
     * @param nanos the clock, in nanoseconds
     */
    public MiningLimit(IntSupplier perWindow, LongSupplier nanos) {
        this.perWindow = perWindow;
        this.nanos = nanos;
    }

    private static final class Window {
        private long start;
        private int used;

        Window(long start) {
            this.start = start;
        }
    }

    /** Takes one block from the allowance of {@code player}, or returns {@code false} when none is left. */
    public boolean take(UUID player) {
        long now = nanos.getAsLong();
        Window window = windows.computeIfAbsent(player, id -> new Window(now));
        synchronized (window) {
            if (now - window.start >= WINDOW_NANOS) {
                window.start = now;
                window.used = 0;
            }
            if (window.used >= perWindow.getAsInt()) {
                return false;
            }
            window.used++;
            return true;
        }
    }

    /** Gives back one block taken from the allowance of {@code player} in the current window, when one was taken. */
    public void giveBack(UUID player) {
        Window window = windows.get(player);
        if (window == null) {
            return;
        }
        synchronized (window) {
            if (nanos.getAsLong() - window.start < WINDOW_NANOS && window.used > 0) {
                window.used--;
            }
        }
    }

    /** Drops the window of {@code player}. */
    public void forget(UUID player) {
        windows.remove(player);
    }

    /** The number of players with a window kept. */
    public int tracked() {
        return windows.size();
    }
}
