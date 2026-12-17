package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import org.junit.jupiter.api.Test;

class ProbeCacheTest {

    private static final long MILLI = 1_000_000L;

    private final AtomicLong clock = new AtomicLong();
    private final ProbeCache cache = new ProbeCache(clock::get);
    private final UUID actor = new UUID(0, 1);
    private final UUID target = new UUID(0, 2);

    @Test
    void anAllowedAnswerIsHeldForOneSecond() {
        assertThat(cache.held(actor, target)).isNull();
        assertThat(cache.reserve(actor, target)).isTrue();
        cache.complete(actor, target, true);

        clock.set(999 * MILLI);
        assertThat(cache.held(actor, target)).isEqualTo(ProbeCache.State.ALLOWED);
        assertThat(cache.held(target, actor)).isNull();
        clock.set(1000 * MILLI);
        assertThat(cache.held(actor, target)).isNull();
        assertThat(cache.size()).isZero();
    }

    @Test
    void aDeniedAnswerIsHeldForFiveSeconds() {
        cache.reserve(actor, target);
        cache.complete(actor, target, false);

        clock.set(4999 * MILLI);
        assertThat(cache.held(actor, target)).isEqualTo(ProbeCache.State.DENIED);
        assertThat(cache.reserve(actor, target)).isFalse();
        clock.set(5000 * MILLI);
        assertThat(cache.reserve(actor, target)).isTrue();
        assertThat(cache.held(actor, target)).isEqualTo(ProbeCache.State.PENDING);
    }

    @Test
    void aPendingPairIsNotReservedAgainAndRunsOutWhenNeverCompleted() {
        assertThat(cache.reserve(actor, target)).isTrue();
        assertThat(cache.reserve(actor, target)).isFalse();
        clock.set(ProbeCache.ALLOWED_HELD.toNanos());
        assertThat(cache.reserve(actor, target)).isTrue();
    }

    @Test
    void aFullCacheRefusesUntilEntriesRunOut() {
        for (int index = 0; index < ProbeCache.MOST; index++) {
            assertThat(cache.reserve(new UUID(1, index), target)).isTrue();
        }
        assertThat(cache.reserve(actor, target)).isFalse();
        clock.set(500 * MILLI);
        cache.complete(new UUID(1, 0), target, false);
        assertThat(cache.reserve(actor, target)).isFalse();

        clock.set(1000 * MILLI);
        assertThat(cache.reserve(actor, target)).isTrue();
        assertThat(cache.size()).isEqualTo(2);
    }

    @Test
    void theSizeCountsOnlyPairsThatHaveNotRunOut() {
        UUID third = new UUID(0, 3);
        cache.reserve(actor, target);
        cache.complete(actor, target, true);
        cache.reserve(target, actor);
        cache.complete(target, actor, false);
        cache.reserve(third, actor);
        assertThat(cache.size()).isEqualTo(3);

        clock.set(1000 * MILLI);
        assertThat(cache.size()).isEqualTo(1);
        assertThat(cache.held(target, actor)).isEqualTo(ProbeCache.State.DENIED);
        clock.set(5000 * MILLI);
        assertThat(cache.size()).isZero();
    }

    @Test
    void manyThreadsNeverPassTheBound() throws Exception {
        ExecutorService pool = Executors.newFixedThreadPool(4);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> runs = new ArrayList<>();
        try {
            for (int thread = 0; thread < 4; thread++) {
                int offset = thread;
                runs.add(pool.submit(() -> {
                    start.await();
                    for (int index = 0; index < 2000; index++) {
                        UUID one = new UUID(offset, index);
                        if (cache.reserve(one, target)) {
                            cache.complete(one, target, index % 2 == 0);
                        }
                        if (index % 7 == 0) {
                            clock.addAndGet(100 * MILLI);
                        }
                        assertThat(cache.size()).isLessThanOrEqualTo(ProbeCache.MOST);
                    }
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
        assertThat(cache.size()).isLessThanOrEqualTo(ProbeCache.MOST);
    }
}
