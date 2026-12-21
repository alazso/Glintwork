package so.alaz.glintwork.engine;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashSet;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

/**
 * The activations open on the current thread. While one is open, everything the server reports on this thread
 * was caused by Glintwork.
 */
public final class Execution {

    private static final ThreadLocal<Deque<Frame>> OPEN = ThreadLocal.withInitial(ArrayDeque::new);

    private Execution() {
    }

    /**
     * One open activation.
     *
     * @param enchantment the id of the enchantment
     * @param depth 0 for an activation a server event started, 1 for one that an activation started
     * @param budget what it may still affect
     * @param recorded the keys of the attempts already traced while it is open, one for each binding and outcome;
     *     confined to the thread of the frame
     */
    public record Frame(String enchantment, int depth, Budget budget, Set<String> recorded) {

        /** A frame that has traced nothing yet. */
        public Frame(String enchantment, int depth, Budget budget) {
            this(enchantment, depth, budget, new HashSet<>());
        }
    }

    /** The innermost open activation on this thread, or {@code null} when none is open. */
    public static @Nullable Frame current() {
        return OPEN.get().peek();
    }

    /** Whether an activation is open on this thread. */
    public static boolean generated() {
        return current() != null;
    }

    /** Runs {@code task} with {@code frame} open. The frame is closed when the task returns or throws. */
    public static void run(Frame frame, Runnable task) {
        Deque<Frame> open = OPEN.get();
        open.push(frame);
        try {
            task.run();
        } finally {
            open.pop();
        }
    }

    /**
     * A task that runs {@code task} with the activation open now, for an effect that acts later. Outside an
     * activation the task is returned as it is.
     */
    public static Runnable carry(Runnable task) {
        Frame frame = current();
        return frame == null ? task : () -> run(frame, task);
    }

    /**
     * A task that runs {@code task}, on any thread, inside a copy of the activation open now: the same enchantment and
     * depth, with an empty budget and nothing traced yet, since the budget and the traced keys of a frame belong to
     * its own thread. Outside an activation the task is returned as it is.
     */
    public static Runnable away(Runnable task) {
        Frame frame = current();
        if (frame == null) {
            return task;
        }
        String enchantment = frame.enchantment();
        int depth = frame.depth();
        return () -> run(new Frame(enchantment, depth, new Budget(0, 0)), task);
    }
}
