package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.Test;

class OpenEventsTest {

    private final List<Integer> dropped = new ArrayList<>();
    private final long[] clock = {0};
    private final OpenEvents<Integer> open = new OpenEvents<>(dropped::add, () -> clock[0]);
    private final Object a = new Object();
    private final Object b = new Object();
    private final Object c = new Object();

    private static void onAnotherThread(Runnable task) throws InterruptedException {
        AtomicReference<Throwable> failure = new AtomicReference<>();
        Thread thread = new Thread(() -> {
            try {
                task.run();
            } catch (Throwable error) {
                failure.set(error);
            }
        });
        thread.start();
        thread.join();
        assertThat(failure.get()).isNull();
    }

    @Test
    void aKeptValueIsTakenOnceAndTheStackIsEmptyAfter() {
        open.keep(a, 1);

        assertThat(open.take(a)).isEqualTo(1);
        assertThat(open.take(a)).isNull();
        assertThat(open.size()).isZero();
        assertThat(open.held()).isZero();
        assertThat(dropped).isEmpty();
    }

    @Test
    void anEventThatKeptNothingTakesNothingAndLeavesOlderEntries() {
        open.keep(a, 1);

        assertThat(open.take(b)).isNull();
        assertThat(open.size()).isEqualTo(1);
        assertThat(dropped).isEmpty();
    }

    @Test
    void nestedEventsAreTakenInnerFirst() {
        open.keep(a, 1);
        open.keep(b, 2);

        assertThat(open.take(b)).isEqualTo(2);
        assertThat(open.take(a)).isEqualTo(1);
        assertThat(dropped).isEmpty();
    }

    @Test
    void entriesKeptAfterTheOneTakenAreDroppedFirst() {
        open.keep(a, 1);
        open.keep(b, 2);
        open.keep(c, 3);

        assertThat(open.take(a)).isEqualTo(1);
        assertThat(dropped).containsExactly(3, 2);
        assertThat(open.size()).isZero();
        assertThat(open.held()).isZero();
    }

    @Test
    void theOldestEntriesAreDroppedWhileSixteenAreHeld() {
        for (int value = 0; value <= OpenEvents.MOST; value++) {
            open.keep(new Object(), value);
        }

        assertThat(dropped).containsExactly(0);
        assertThat(open.size()).isEqualTo(OpenEvents.MOST);
        assertThat(open.held()).isEqualTo(OpenEvents.MOST);
    }

    @Test
    void anEntryOlderThanTheStaleAgeIsDroppedAtTheNextKeepOrTake() {
        open.keep(a, 1);
        clock[0] = OpenEvents.STALE.toNanos();
        assertThat(open.take(b)).isNull();
        assertThat(dropped).isEmpty();

        clock[0]++;
        assertThat(open.take(b)).isNull();
        assertThat(dropped).containsExactly(1);
        assertThat(open.size()).isZero();

        open.keep(b, 2);
        clock[0] += OpenEvents.STALE.toNanos() + 1;
        open.keep(c, 3);
        assertThat(dropped).containsExactly(1, 2);
        assertThat(open.take(c)).isEqualTo(3);
        assertThat(open.held()).isZero();
    }

    @Test
    void eachThreadHasItsOwnEntries() throws InterruptedException {
        List<Integer> taken = new ArrayList<>();
        onAnotherThread(() -> open.keep(a, 1));

        assertThat(open.take(a)).isNull();
        assertThat(open.size()).isZero();
        onAnotherThread(() -> {
            open.keep(b, 2);
            taken.add(open.size());
            taken.add(open.take(b));
        });
        assertThat(taken).containsExactly(1, 2);
        assertThat(dropped).isEmpty();
    }

    @Test
    void theHeldCountCoversEveryThread() throws InterruptedException {
        open.keep(a, 1);
        Object[] other = {null};
        CountDownLatch kept = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        Thread thread = new Thread(() -> {
            open.keep(b, 2);
            kept.countDown();
            try {
                release.await();
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            other[0] = open.take(b);
        });
        thread.start();
        kept.await();

        assertThat(open.held()).isEqualTo(2);
        assertThat(open.size()).isEqualTo(1);
        release.countDown();
        thread.join();
        assertThat(other[0]).isEqualTo(2);
        assertThat(open.held()).isEqualTo(1);

        for (int value = 0; value < OpenEvents.MOST; value++) {
            open.keep(new Object(), 10 + value);
        }
        assertThat(dropped).containsExactly(1);
        assertThat(open.held()).isEqualTo(OpenEvents.MOST);
    }

    @Test
    void theSameEventKeptTwiceIsTakenNewestFirst() {
        open.keep(a, 1);
        open.keep(a, 2);

        assertThat(open.take(a)).isEqualTo(2);
        assertThat(open.take(a)).isEqualTo(1);
        assertThat(dropped).isEmpty();
    }

    @Test
    void aThreadThatHoldsNothingTakesNothingWithoutReadingTheClock() {
        int[] reads = {0};
        OpenEvents<Integer> counted = new OpenEvents<>(dropped::add, () -> {
            reads[0]++;
            return clock[0];
        });

        assertThat(counted.take(a)).isNull();
        assertThat(reads[0]).isZero();

        counted.keep(a, 1);
        assertThat(counted.take(b)).isNull();
        assertThat(counted.take(a)).isEqualTo(1);
        assertThat(reads[0]).isEqualTo(3);
        assertThat(counted.take(a)).isNull();
        assertThat(reads[0]).isEqualTo(3);
        assertThat(dropped).isEmpty();
    }
}
