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
    private static final boolean AURA = true;
    private static final boolean NOT_AURA = false;

    private final AtomicLong clock = new AtomicLong();
    private final ProbeCache cache = new ProbeCache(clock::get);
    private final UUID actor = new UUID(0, 1);
    private final UUID target = new UUID(0, 2);

    @Test
    void anAllowedAnswerIsHeldForOneSecond() {
        assertThat(cache.held(actor, target, NOT_AURA)).isNull();
        assertThat(cache.reserve(actor, target, NOT_AURA)).isTrue();
        cache.complete(actor, target, NOT_AURA, true);

        clock.set(999 * MILLI);
        assertThat(cache.held(actor, target, NOT_AURA)).isEqualTo(ProbeCache.State.ALLOWED);
        assertThat(cache.held(target, actor, NOT_AURA)).isNull();
        clock.set(1000 * MILLI);
        assertThat(cache.held(actor, target, NOT_AURA)).isNull();
        assertThat(cache.size()).isZero();
    }

    @Test
    void aDeniedAnswerIsHeldForFiveSeconds() {
        cache.reserve(actor, target, NOT_AURA);
        cache.complete(actor, target, NOT_AURA, false);

        clock.set(4999 * MILLI);
        assertThat(cache.held(actor, target, NOT_AURA)).isEqualTo(ProbeCache.State.DENIED);
        assertThat(cache.reserve(actor, target, NOT_AURA)).isFalse();
        clock.set(5000 * MILLI);
        assertThat(cache.reserve(actor, target, NOT_AURA)).isTrue();
        assertThat(cache.held(actor, target, NOT_AURA)).isEqualTo(ProbeCache.State.PENDING);
    }

    @Test
    void anAuraEntryIsHeldApartFromTheOtherActionsOfThePair() {
        assertThat(cache.reserve(actor, target, AURA)).isTrue();
        assertThat(cache.held(actor, target, NOT_AURA)).isNull();
        assertThat(cache.reserve(actor, target, NOT_AURA)).isTrue();
        cache.complete(actor, target, AURA, false);
        cache.complete(actor, target, NOT_AURA, true);
        assertThat(cache.size()).isEqualTo(2);

        assertThat(cache.held(actor, target, AURA)).isEqualTo(ProbeCache.State.DENIED);
        assertThat(cache.held(actor, target, NOT_AURA)).isEqualTo(ProbeCache.State.ALLOWED);
        assertThat(cache.held(target, actor, AURA)).isNull();
        clock.set(1000 * MILLI);
        assertThat(cache.held(actor, target, NOT_AURA)).isNull();
        assertThat(cache.held(actor, target, AURA)).isEqualTo(ProbeCache.State.DENIED);
        assertThat(cache.size()).isEqualTo(1);
    }

    @Test
    void aDeniedAnswerForAnAuraIsHeldForThirtySeconds() {
        cache.reserve(actor, target, AURA);
        cache.complete(actor, target, AURA, false);
        cache.reserve(actor, target, NOT_AURA);
        cache.complete(actor, target, NOT_AURA, false);

        clock.set(5000 * MILLI);
        assertThat(cache.held(actor, target, NOT_AURA)).isNull();
        clock.set(29_999 * MILLI);
        assertThat(cache.held(actor, target, AURA)).isEqualTo(ProbeCache.State.DENIED);
        assertThat(cache.reserve(actor, target, AURA)).isFalse();
        clock.set(30_000 * MILLI);
        assertThat(cache.reserve(actor, target, AURA)).isTrue();
        assertThat(cache.held(actor, target, AURA)).isEqualTo(ProbeCache.State.PENDING);
    }

    @Test
    void anAllowedAnswerForAnAuraIsHeldForOneSecond() {
        cache.reserve(actor, target, AURA);
        cache.complete(actor, target, AURA, true);

        clock.set(999 * MILLI);
        assertThat(cache.held(actor, target, AURA)).isEqualTo(ProbeCache.State.ALLOWED);
        clock.set(1000 * MILLI);
        assertThat(cache.held(actor, target, AURA)).isNull();
    }

    @Test
    void aPendingPairIsNotReservedAgainAndRunsOutWhenNeverCompleted() {
        assertThat(cache.reserve(actor, target, NOT_AURA)).isTrue();
        assertThat(cache.reserve(actor, target, NOT_AURA)).isFalse();
        clock.set(ProbeCache.ALLOWED_HELD.toNanos());
        assertThat(cache.reserve(actor, target, NOT_AURA)).isTrue();
    }

    @Test
    void aFullCacheRefusesUntilEntriesRunOut() {
        for (int index = 0; index < ProbeCache.MOST; index++) {
            assertThat(cache.reserve(new UUID(1, index), target, NOT_AURA)).isTrue();
        }
        assertThat(cache.reserve(actor, target, NOT_AURA)).isFalse();
        assertThat(cache.reserve(actor, target, AURA)).isFalse();
        clock.set(500 * MILLI);
        cache.complete(new UUID(1, 0), target, NOT_AURA, false);
        assertThat(cache.reserve(actor, target, NOT_AURA)).isFalse();

        clock.set(1000 * MILLI);
        assertThat(cache.reserve(actor, target, NOT_AURA)).isTrue();
        assertThat(cache.size()).isEqualTo(2);
    }

    @Test
    void theSizeCountsOnlyPairsThatHaveNotRunOut() {
        UUID third = new UUID(0, 3);
        cache.reserve(actor, target, NOT_AURA);
        cache.complete(actor, target, NOT_AURA, true);
        cache.reserve(target, actor, NOT_AURA);
        cache.complete(target, actor, NOT_AURA, false);
        cache.reserve(third, actor, NOT_AURA);
        assertThat(cache.size()).isEqualTo(3);

        clock.set(1000 * MILLI);
        assertThat(cache.size()).isEqualTo(1);
        assertThat(cache.held(target, actor, NOT_AURA)).isEqualTo(ProbeCache.State.DENIED);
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
                        if (cache.reserve(one, target, NOT_AURA)) {
                            cache.complete(one, target, NOT_AURA, index % 2 == 0);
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
