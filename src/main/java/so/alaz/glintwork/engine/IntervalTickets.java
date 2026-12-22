package so.alaz.glintwork.engine;

import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import org.jspecify.annotations.Nullable;

/**
 * The interval task of each player, at most one by id: when a refresh starts it, what ends it, and how each start and
 * end is counted. A ticket belongs to one entity object of the player, which a rejoin replaces.
 *
 * <p>The first check of a task comes 20 to 39 ticks after its start, the start after another taking the next tick of
 * the twenty, so that the tasks of many players spread over the ticks of a second. Then a check comes each
 * {@link #PERIOD}.
 *
 * <p>Safe to use from any thread. The changes for one id are made one at a time, and an end is counted only by the
 * call that removed that ticket, so a task stopped at a quit and then retired by the server counts one end.
 * {@link #close} counts no end.
 *
 * @param <P> the entity the tasks run on
 */
public final class IntervalTickets<P> {

    /** The time between two checks of a task. */
    public static final Duration PERIOD = Duration.ofSeconds(1);

    private static final int PHASES = 20;
    private static final long TICK_MILLIS = 50;

    /** A task the server accepted. */
    public interface Handle {

        /** Stops the task. Its retired callback then never runs. Callable from any thread. */
        void cancel();

        /** Whether the task runs no more: cancelled, retired, or ended because its own run removed the entity. */
        boolean cancelled();
    }

    /** Starts the task of a ticket. */
    @FunctionalInterface
    public interface Starter<P> {

        /**
         * Starts the repeating task of {@code ticket} on its owner, first after {@code delay}, then every
         * {@link #PERIOD}.
         *
         * @param retired runs once if the server retires the task, as when the owner leaves the server
         * @return the task, or {@code null} when the server refused it, in which case {@code retired} already ran on
         *     the calling thread
         */
        @Nullable Handle start(Ticket<P> ticket, Runnable retired, Duration delay);
    }

    /**
     * The task of one entity object of a player.
     *
     * @param <P> the entity the task runs on
     */
    public static final class Ticket<P> {

        private final P owner;
        private final MotionTracker motion = new MotionTracker();
        private volatile @Nullable Handle handle;

        private Ticket(P owner) {
            this.owner = owner;
        }

        /** The entity object the task runs on. */
        public P owner() {
            return owner;
        }

        /** Compares the checks of this task, one after the other; each ticket starts with a tracker of its own. */
        public MotionTracker motion() {
            return motion;
        }

        /** Whether the task runs on {@code owner}, the same object, and the server still runs it. */
        private boolean live(P owner) {
            Handle task = handle;
            return this.owner == owner && task != null && !task.cancelled();
        }

        private void cancel() {
            Handle task = handle;
            if (task != null) {
                task.cancel();
            }
        }
    }

    private final Map<UUID, Ticket<P>> tickets = new ConcurrentHashMap<>();
    private final AtomicInteger starts = new AtomicInteger();
    private final Starter<P> starter;
    private final IntervalStats stats;
    private volatile boolean closed;

    /**
     * @param starter starts the task of a ticket on the server
     * @param stats counts the tasks started and ended
     */
    public IntervalTickets(Starter<P> starter, IntervalStats stats) {
        this.starter = Objects.requireNonNull(starter, "starter");
        this.stats = Objects.requireNonNull(stats, "stats");
    }

    /**
     * Brings the task of the player {@code id} in line with what it wears. When {@code wanted}, a ticket whose task
     * runs on {@code owner} stays, and any other is replaced by a new one and counted
     * {@link IntervalStats.Ended#FOUND_STOPPED}; otherwise the ticket ends, counted
     * {@link IntervalStats.Ended#NOTHING_TO_RUN}. Starts nothing after {@link #close}.
     *
     * @param owner the entity object the task runs on
     * @param wanted whether the player wears an enchantment the {@code interval} trigger runs
     */
    public void refresh(UUID id, P owner, boolean wanted) {
        if (!wanted) {
            stop(id, IntervalStats.Ended.NOTHING_TO_RUN);
            return;
        }
        tickets.compute(id, (key, current) -> {
            if (current != null && current.live(owner)) {
                return current;
            }
            Ticket<P> started = closed ? null : start(id, owner);
            if (current != null) {
                current.cancel();
                stats.ended(IntervalStats.Ended.FOUND_STOPPED);
            }
            return started;
        });
    }

    private @Nullable Ticket<P> start(UUID id, P owner) {
        Ticket<P> ticket = new Ticket<>(owner);
        Handle handle = starter.start(ticket, () -> retired(id, ticket), delay(starts.getAndIncrement()));
        if (handle == null) {
            return null;
        }
        ticket.handle = handle;
        stats.started();
        return ticket;
    }

    /** Ends the task of the player {@code id}, if it has one, counted under {@code why}. */
    public void stop(UUID id, IntervalStats.Ended why) {
        Ticket<P> ticket = tickets.remove(id);
        if (ticket != null) {
            ticket.cancel();
            stats.ended(why);
        }
    }

    /**
     * Ends the task of {@code ticket}, as its own check does. The end is counted under {@code why} only while it is
     * still the ticket of the player {@code id}.
     */
    public void stop(UUID id, Ticket<P> ticket, IntervalStats.Ended why) {
        ticket.cancel();
        if (tickets.remove(id, ticket)) {
            stats.ended(why);
        }
    }

    /**
     * Drops {@code ticket}, whose task the server retired, counted {@link IntervalStats.Ended#LEFT_OR_DIED} only while
     * it is still the ticket of the player {@code id}.
     */
    private void retired(UUID id, Ticket<P> ticket) {
        // A start the server refuses runs this inside the compute of refresh, before the ticket has a handle, and the
        // map must not change inside a compute.
        if (ticket.handle != null && tickets.remove(id, ticket)) {
            stats.ended(IntervalStats.Ended.LEFT_OR_DIED);
        }
    }

    /** Cancels every task and drops every ticket, counting no end. Nothing starts afterwards. */
    public void close() {
        closed = true;
        tickets.forEach((id, ticket) -> {
            if (tickets.remove(id, ticket)) {
                ticket.cancel();
            }
        });
    }

    /** The number of players with a task. */
    public int live() {
        return tickets.size();
    }

    /** The delay before the first check of the start numbered {@code start}, from 20 to 39 ticks. */
    private static Duration delay(int start) {
        return Duration.ofMillis(TICK_MILLIS * (PHASES + Math.floorMod(start, PHASES)));
    }
}
