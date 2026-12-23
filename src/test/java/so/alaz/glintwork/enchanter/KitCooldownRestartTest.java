package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.enchanter.KitStorageFixture.ALEX;
import static so.alaz.glintwork.enchanter.KitStorageFixture.NOON;
import static so.alaz.glintwork.enchanter.KitStorageFixture.STEVE;

import java.nio.file.Path;
import java.time.Duration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.enchanter.KitStorageFixture.HandClock;
import so.alaz.taffy.test.CapturedLog;

class KitCooldownRestartTest {

    private static final Duration DRAIN = Duration.ofSeconds(10);

    @TempDir
    Path folder;

    private final HandClock clock = new HandClock(NOON);
    private final CapturedLog log = new CapturedLog();

    private SqlKitCooldowns start() {
        SqlKitCooldowns store = SqlKitCooldowns.open(() -> KitStorageFixture.start(folder, log.logger, clock), clock,
            log.logger);
        assertThat(store.opened().join()).isTrue();
        return store;
    }

    @Test
    void aRestartBetweenAClaimAndTheNextAttemptKeepsTheCooldown() {
        long end = NOON.plus(Duration.ofHours(20)).toEpochMilli();
        SqlKitCooldowns before = start();
        assertThat(before.begin(STEVE, "scout", end)).isEmpty();
        before.save(STEVE, "scout");
        before.close(DRAIN);

        clock.advance(Duration.ofMinutes(3));
        SqlKitCooldowns after = start();

        try {
            assertThat(after.ready()).isTrue();
            assertThat(after.endsAt(STEVE, "scout")).hasValue(end);
            assertThat(after.endsAt(ALEX, "scout")).isEmpty();
            assertThat(log.records).noneMatch(line -> line.getLevel().intValue() >= 900);
        } finally {
            after.close(DRAIN);
        }
    }

    @Test
    void aResetBeforeARestartStaysReset() {
        long end = NOON.plus(Duration.ofHours(20)).toEpochMilli();
        SqlKitCooldowns before = start();
        before.begin(STEVE, "scout", end);
        before.save(STEVE, "scout");
        before.close(DRAIN);
        SqlKitCooldowns between = start();
        assertThat(between.reset(STEVE, "scout")).isTrue();
        between.close(DRAIN);

        SqlKitCooldowns after = start();

        try {
            assertThat(after.endsAt(STEVE, "scout")).isEmpty();
        } finally {
            after.close(DRAIN);
        }
    }
}
