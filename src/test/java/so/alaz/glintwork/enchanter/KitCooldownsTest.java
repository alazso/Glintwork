package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.enchanter.KitStorageFixture.ALEX;
import static so.alaz.glintwork.enchanter.KitStorageFixture.NOON;
import static so.alaz.glintwork.enchanter.KitStorageFixture.STEVE;

import java.time.Duration;
import java.util.Map;
import java.util.OptionalLong;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.enchanter.KitCooldowns.Key;
import so.alaz.glintwork.enchanter.KitStorageFixture.HandClock;

class KitCooldownsTest {

    private static final long HOUR = Duration.ofHours(1).toMillis();

    private final HandClock clock = new HandClock(NOON);
    private final long now = NOON.toEpochMilli();
    private final MemoryKitCooldowns cooldowns = new MemoryKitCooldowns(clock);

    @Test
    void aNewStoreIsReadyAndHoldsNoWait() {
        assertThat(cooldowns.ready()).isTrue();
        assertThat(cooldowns.endsAt(STEVE, "scout")).isEmpty();
        assertThat(cooldowns.size()).isZero();
    }

    @Test
    void beginReturnsTheEarlierValue() {
        assertThat(cooldowns.begin(STEVE, "scout", now + HOUR)).isEmpty();
        assertThat(cooldowns.begin(STEVE, "scout", now + 2 * HOUR)).hasValue(now + HOUR);

        assertThat(cooldowns.endsAt(STEVE, "scout")).hasValue(now + 2 * HOUR);
        assertThat(cooldowns.endsAt(ALEX, "scout")).isEmpty();
        assertThat(cooldowns.endsAt(STEVE, "miner")).isEmpty();
    }

    @Test
    void beginReturnsAnEarlierValueThatHasEnded() {
        cooldowns.begin(STEVE, "scout", now - 1);

        assertThat(cooldowns.begin(STEVE, "scout", now + HOUR)).hasValue(now - 1);
    }

    @Test
    void revertPutsTheEarlierValueBack() {
        OptionalLong none = cooldowns.begin(STEVE, "scout", now + HOUR);
        OptionalLong first = cooldowns.begin(STEVE, "scout", now + 2 * HOUR);

        cooldowns.revert(STEVE, "scout", first);
        assertThat(cooldowns.endsAt(STEVE, "scout")).hasValue(now + HOUR);
        cooldowns.revert(STEVE, "scout", none);

        assertThat(cooldowns.endsAt(STEVE, "scout")).isEmpty();
        assertThat(cooldowns.size()).isZero();
    }

    @Test
    void anEndedEntryIsAbsent() {
        cooldowns.begin(STEVE, "scout", now + HOUR);

        clock.advance(Duration.ofMillis(HOUR - 1));
        assertThat(cooldowns.endsAt(STEVE, "scout")).hasValue(now + HOUR);
        clock.advance(Duration.ofMillis(1));

        assertThat(cooldowns.endsAt(STEVE, "scout")).isEmpty();
    }

    @Test
    void aClockSetBackShowsTheWaitAgain() {
        cooldowns.begin(STEVE, "scout", now + HOUR);

        clock.advance(Duration.ofDays(3));
        assertThat(cooldowns.endsAt(STEVE, "scout")).isEmpty();
        clock.set(NOON);

        assertThat(cooldowns.endsAt(STEVE, "scout")).hasValue(now + HOUR);
    }

    @Test
    void resetIsTrueOnlyForARunningWait() {
        cooldowns.begin(STEVE, "scout", now + HOUR);
        cooldowns.begin(ALEX, "scout", now - 1);

        assertThat(cooldowns.reset(STEVE, "scout")).isTrue();
        assertThat(cooldowns.reset(STEVE, "scout")).isFalse();
        assertThat(cooldowns.reset(ALEX, "scout")).isFalse();
        assertThat(cooldowns.reset(ALEX, "miner")).isFalse();

        assertThat(cooldowns.endsAt(STEVE, "scout")).isEmpty();
        assertThat(cooldowns.size()).isZero();
    }

    @Test
    void aWriteInFlightLeavesTheStoreReady() {
        cooldowns.begin(STEVE, "scout", now + HOUR);
        cooldowns.save(STEVE, "scout");

        assertThat(cooldowns.ready()).isTrue();
    }

    @Test
    void failedMakesTheStoreUnreadyUntilASaveSucceeds() {
        cooldowns.begin(STEVE, "scout", now + HOUR);

        cooldowns.failed(STEVE, "scout");
        assertThat(cooldowns.ready()).isFalse();
        assertThat(cooldowns.unsaved()).isEqualTo(1);
        cooldowns.save(ALEX, "scout");
        assertThat(cooldowns.ready()).isFalse();
        cooldowns.save(STEVE, "scout");

        assertThat(cooldowns.ready()).isTrue();
        assertThat(cooldowns.unsaved()).isZero();
        assertThat(cooldowns.endsAt(STEVE, "scout")).hasValue(now + HOUR);
    }

    @Test
    void failedNeverThrows() {
        cooldowns.failed(null, null);
        cooldowns.failed(STEVE, "scout");
        cooldowns.failed(STEVE, "scout");

        assertThat(cooldowns.unsaved()).isEqualTo(2);
    }

    @Test
    void mergeKeepsTheLaterEndOfEachPair() {
        cooldowns.begin(STEVE, "scout", now + 2 * HOUR);
        cooldowns.begin(ALEX, "scout", now + HOUR);

        cooldowns.merge(Map.of(new Key(STEVE, "scout"), now + HOUR, new Key(ALEX, "scout"), now + 3 * HOUR,
            new Key(ALEX, "miner"), now + HOUR), Map.of()).join();

        assertThat(cooldowns.endsAt(STEVE, "scout")).hasValue(now + 2 * HOUR);
        assertThat(cooldowns.endsAt(ALEX, "scout")).hasValue(now + 3 * HOUR);
        assertThat(cooldowns.endsAt(ALEX, "miner")).hasValue(now + HOUR);
        assertThat(cooldowns.imported().join()).isEmpty();
    }

    @Test
    void mergeRecordsTheLaterImportedEndWithoutStartingAWait() {
        cooldowns.merge(Map.of(), Map.of(new Key(STEVE, "scout"), now + 2 * HOUR)).join();
        cooldowns.merge(Map.of(), Map.of(new Key(STEVE, "scout"), now + HOUR, new Key(ALEX, "scout"),
            now + HOUR)).join();

        assertThat(cooldowns.imported().join()).containsOnly(Map.entry(new Key(STEVE, "scout"), now + 2 * HOUR),
            Map.entry(new Key(ALEX, "scout"), now + HOUR));
        assertThat(cooldowns.endsAt(STEVE, "scout")).isEmpty();
        assertThat(cooldowns.size()).isZero();
    }

    @Test
    void aResetLeavesTheImportedEndsAsTheyAre() {
        cooldowns.merge(Map.of(new Key(STEVE, "scout"), now + HOUR), Map.of(new Key(STEVE, "scout"),
            now + HOUR)).join();

        assertThat(cooldowns.reset(STEVE, "scout")).isTrue();

        assertThat(cooldowns.endsAt(STEVE, "scout")).isEmpty();
        assertThat(cooldowns.imported().join()).containsOnly(Map.entry(new Key(STEVE, "scout"), now + HOUR));
    }

    @Test
    void ofManyBeginsAtOnceOneSeesNoEarlierValue() throws InterruptedException {
        int contenders = 16;
        ExecutorService pool = Executors.newFixedThreadPool(contenders);
        CountDownLatch go = new CountDownLatch(1);
        AtomicInteger first = new AtomicInteger();
        try {
            for (int i = 0; i < contenders; i++) {
                long end = now + HOUR + i;
                pool.execute(() -> {
                    try {
                        go.await();
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                    if (cooldowns.begin(STEVE, "scout", end).isEmpty()) {
                        first.incrementAndGet();
                    }
                });
            }
            go.countDown();
        } finally {
            pool.shutdown();
        }

        assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).isTrue();
        assertThat(first).hasValue(1);
        assertThat(cooldowns.size()).isEqualTo(1);
    }
}
