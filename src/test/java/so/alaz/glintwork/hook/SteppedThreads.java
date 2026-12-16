package so.alaz.glintwork.hook;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.Dispatcher;
import so.alaz.taffy.platform.ThreadTag;

/**
 * A dispatcher that holds each task until the test runs it, so a test can act between two steps of an exchange.
 * It takes tasks from any thread. {@link #stop} refuses the held tasks and every later one, as the scheduler does
 * when the plugin is disabled, and {@link #leave} refuses the tasks of a player who left.
 *
 * <p>In an inline mode it runs a task on a thread the caller owns at once, on the stack of the caller, and holds
 * only the others, as {@code OwnedThreads} does: {@link #paper} has the caller own every thread, as the one main
 * thread of Paper does, and {@link #folia} has the test own the thread of one tag and a held task the thread of its
 * own tag, as the regions of Folia do. In {@link #paper} a task for {@link ThreadTag#ASYNC} is held, as
 * {@code OwnedThreads} never owns that thread. {@link #later} always holds its task, as a task handed to the
 * scheduler for the next tick. A task that throws, an error included, fails its future.
 */
final class SteppedThreads implements Dispatcher {

    private record Held<T>(ThreadTag tag, Supplier<T> task, CompletableFuture<T> result) {

        void run() {
            try {
                result.complete(task.get());
            } catch (Throwable thrown) {
                result.completeExceptionally(thrown);
            }
        }

        void refuse() {
            result.completeExceptionally(new RejectedExecutionException("refused"));
        }
    }

    /** Which threads the caller owns. */
    private enum Mode {
        /** None: every task is held. */
        STEPPED,
        /** Every thread but the one of {@link ThreadTag#ASYNC}. */
        PAPER,
        /** The thread of the tag the test acts on, or the thread of the held task that runs. */
        FOLIA
    }

    private final ConcurrentLinkedQueue<Held<?>> held = new ConcurrentLinkedQueue<>();
    private final Set<ThreadTag> gone = ConcurrentHashMap.newKeySet();
    private final ThreadLocal<@Nullable ThreadTag> running = new ThreadLocal<>();
    final List<ThreadTag> ran = new ArrayList<>();
    private volatile boolean stopped;
    private volatile Mode mode = Mode.STEPPED;
    private volatile ThreadTag caller = ThreadTag.GLOBAL;

    /**
     * Runs every task at once on the stack of the caller, as on the one main thread of Paper, and holds a task for
     * {@link ThreadTag#ASYNC}.
     */
    void paper() {
        mode = Mode.PAPER;
    }

    /**
     * Runs a task at once when the caller owns its thread, as on Folia: the test owns the thread of {@code test},
     * and a held task, while it runs, the thread of its own tag. Any other task is held.
     */
    void folia(ThreadTag test) {
        caller = test;
        mode = Mode.FOLIA;
    }

    @Override
    public <T> CompletableFuture<T> dispatch(ThreadTag tag, Supplier<T> task) {
        Held<T> step = new Held<>(tag, task, new CompletableFuture<>());
        if (refused(tag)) {
            step.refuse();
        } else if (owned(tag)) {
            run(step);
        } else {
            held.add(step);
        }
        return step.result();
    }

    /** Holds {@code task} until the test runs it, whatever thread the caller owns. */
    <T> CompletableFuture<T> later(ThreadTag tag, Supplier<T> task) {
        Held<T> step = new Held<>(tag, task, new CompletableFuture<>());
        if (refused(tag)) {
            step.refuse();
        } else {
            held.add(step);
        }
        return step.result();
    }

    private boolean refused(ThreadTag tag) {
        return stopped || gone.contains(tag);
    }

    private boolean owned(ThreadTag tag) {
        return switch (mode) {
            case STEPPED -> false;
            case PAPER -> !tag.equals(ThreadTag.ASYNC);
            case FOLIA -> {
                ThreadTag current = running.get();
                yield tag.equals(current == null ? caller : current);
            }
        };
    }

    private void run(Held<?> step) {
        ThreadTag outer = running.get();
        running.set(step.tag());
        try {
            synchronized (ran) {
                ran.add(step.tag());
            }
            step.run();
        } finally {
            running.set(outer);
        }
    }

    /** The number of tasks waiting. */
    int waiting() {
        return held.size();
    }

    /** Runs the oldest waiting task, and answers whether there was one. */
    boolean step() {
        Held<?> next = held.poll();
        if (next == null) {
            return false;
        }
        if (gone.contains(next.tag())) {
            next.refuse();
        } else {
            run(next);
        }
        return true;
    }

    /** Runs tasks until none waits, the ones they hand over included. */
    void drain() {
        int guard = 0;
        while (step()) {
            if (++guard > 10_000) {
                throw new IllegalStateException("the tasks never end");
            }
        }
    }

    /** Refuses every waiting task and every later one. */
    void stop() {
        stopped = true;
        Held<?> next;
        while ((next = held.poll()) != null) {
            next.refuse();
        }
    }

    /** Refuses every task, waiting or later, on the thread of {@code player}. */
    void leave(UUID player) {
        gone.add(ThreadTag.entity(player));
    }
}
