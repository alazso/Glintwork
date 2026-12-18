package so.alaz.glintwork.drop;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.DiagnosticReport;

class PendingXpTest {

    private static final HandlerList HANDLERS = new HandlerList();
    private static final int THREADS = 8;

    private final DropStats stats = new DropStats();
    private final PendingXp pending = new PendingXp(stats);

    static class Break extends Event {

        @Override
        public HandlerList getHandlers() {
            return HANDLERS;
        }
    }

    /** A break equal to every other one, as an event class with its own equals could be. */
    static final class AlwaysEqual extends Break {

        @Override
        public boolean equals(Object other) {
            return other instanceof AlwaysEqual;
        }

        @Override
        public int hashCode() {
            return 0;
        }
    }

    private String experience() {
        return stats.lines(() -> 0).stream().filter(line -> line.label().equals("Experience"))
            .map(DiagnosticReport.Line::value).findFirst().orElseThrow();
    }

    @Test
    void aBreakSettledAsCancelledCountsNothing() {
        Break event = new Break();
        pending.hold(event, 5);

        pending.settle(event, true);

        assertThat(experience()).isEqualTo("0 points on 0 blocks");
        assertThat(pending.size()).isZero();
        pending.settle(event, false);
        assertThat(experience()).isEqualTo("0 points on 0 blocks");
    }

    @Test
    void aBreakThatStandsCountsWhatItHeldAsOneBlockOnce() {
        Break event = new Break();
        pending.hold(event, 3);
        pending.hold(event, 4);
        assertThat(experience()).isEqualTo("0 points on 0 blocks");

        pending.settle(event, false);
        pending.settle(event, false);

        assertThat(experience()).isEqualTo("7 points on 1 blocks");
        assertThat(pending.size()).isZero();
    }

    @Test
    void anEventWithNothingHeldChangesNothing() {
        pending.settle(new Break(), false);
        assertThat(experience()).isEqualTo("0 points on 0 blocks");

        Break held = new Break();
        pending.hold(held, 2);
        pending.settle(new Break(), false);
        pending.settle(new Break(), true);
        assertThat(experience()).isEqualTo("0 points on 0 blocks");
        assertThat(pending.size()).isEqualTo(1);

        pending.settle(held, false);
        assertThat(experience()).isEqualTo("2 points on 1 blocks");
    }

    @Test
    void eventsAreToldApartByIdentity() {
        AlwaysEqual cancelled = new AlwaysEqual();
        AlwaysEqual stands = new AlwaysEqual();
        pending.hold(cancelled, 3);
        pending.hold(stands, 4);
        assertThat(pending.size()).isEqualTo(2);

        pending.settle(cancelled, true);
        pending.settle(stands, false);

        assertThat(experience()).isEqualTo("4 points on 1 blocks");
    }

    @Test
    void theSumOfAHeldBreakStopsAtTheLargestInt() {
        Break event = new Break();
        pending.hold(event, Integer.MAX_VALUE);
        pending.hold(event, 1);

        pending.settle(event, false);

        assertThat(experience()).isEqualTo(Integer.MAX_VALUE + " points on 1 blocks");
    }

    @Test
    void pastTheCapacityTheBreakHeldLongestIsDroppedUncounted() {
        List<Break> events = new ArrayList<>();
        for (int index = 0; index < PendingXp.CAPACITY + 10; index++) {
            Break event = new Break();
            events.add(event);
            pending.hold(event, 1);
            assertThat(pending.size()).isLessThanOrEqualTo(PendingXp.CAPACITY);
        }
        pending.hold(events.getLast(), 1);
        assertThat(pending.size()).isEqualTo(PendingXp.CAPACITY);

        events.subList(0, 10).forEach(event -> pending.settle(event, false));
        assertThat(experience()).isEqualTo("0 points on 0 blocks");
        events.subList(10, events.size()).forEach(event -> pending.settle(event, false));

        assertThat(experience()).isEqualTo((PendingXp.CAPACITY + 1) + " points on " + PendingXp.CAPACITY
            + " blocks");
        assertThat(pending.size()).isZero();
    }

    private static void onThreads(Runnable work) throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(THREADS);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> runs = new ArrayList<>();
        try {
            for (int thread = 0; thread < THREADS; thread++) {
                runs.add(pool.submit(() -> {
                    start.await();
                    work.run();
                    return null;
                }));
            }
            start.countDown();
            for (Future<?> run : runs) {
                run.get(30, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }
    }

    @Test
    void breaksOnManyThreadsAtOnceAreEachCountedOnlyWhenTheyStand() throws Exception {
        onThreads(() -> {
            for (int index = 0; index < 2000; index++) {
                Break event = new Break();
                pending.hold(event, 1);
                pending.hold(event, 2);
                pending.settle(event, index % 2 == 0);
            }
        });

        assertThat(experience()).isEqualTo(THREADS * 1000 * 3 + " points on " + THREADS * 1000 + " blocks");
        assertThat(pending.size()).isZero();
    }

    @Test
    void breaksThatNeverSettleOnManyThreadsStayWithinTheCapacity() throws Exception {
        onThreads(() -> {
            for (int index = 0; index < 1000; index++) {
                pending.hold(new Break(), 1);
            }
        });

        assertThat(pending.size()).isLessThanOrEqualTo(PendingXp.CAPACITY);
    }
}
