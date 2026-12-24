package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static so.alaz.glintwork.enchanter.KitStorageFixture.ALEX;
import static so.alaz.glintwork.enchanter.KitStorageFixture.NOON;
import static so.alaz.glintwork.enchanter.KitStorageFixture.STEVE;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.logging.Level;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.enchanter.KitCooldowns.Key;
import so.alaz.glintwork.enchanter.KitStorageFixture.HandClock;
import so.alaz.taffy.platform.DiagnosticReport;
import so.alaz.taffy.storage.Storage;
import so.alaz.taffy.test.CapturedLog;
import so.alaz.taffy.test.FaultyDataSource;

class SqlKitCooldownsTest {

    private static final long HOUR = Duration.ofHours(1).toMillis();
    private static final long DAY = Duration.ofDays(1).toMillis();
    private static final Duration DRAIN = Duration.ofSeconds(10);

    @TempDir
    Path folder;

    private final HandClock clock = new HandClock(NOON);
    private final long now = NOON.toEpochMilli();
    private final CapturedLog log = new CapturedLog();
    private final List<SqlKitCooldowns> opened = new ArrayList<>();
    private final List<Storage> storages = new ArrayList<>();

    @AfterEach
    void close() {
        opened.forEach(store -> store.close(DRAIN));
        storages.forEach(storage -> storage.close(DRAIN));
    }

    /** A store on the database of the folder, opened as the plugin opens it and loaded. */
    private SqlKitCooldowns open() {
        CompletableFuture<Storage> start = KitStorageFixture.start(folder, log.logger, clock);
        SqlKitCooldowns store = SqlKitCooldowns.open(() -> start, clock, log.logger);
        opened.add(store);
        assertThat(store.opened().join()).isTrue();
        return store;
    }

    private Storage storage(SqlKitCooldowns store) {
        return store.start().join();
    }

    /** A loaded store over {@code source} on the migrated database of the folder. */
    private SqlKitCooldowns over(FaultyDataSource source) {
        Storage storage = KitStorageFixture.over(source, log.logger, clock);
        storages.add(storage);
        SqlKitCooldowns store = SqlKitCooldowns.open(() -> CompletableFuture.completedFuture(storage), clock,
            log.logger);
        assertThat(store.opened().join()).isTrue();
        return store;
    }

    private List<String> warnings() {
        return log.records.stream().filter(line -> line.getLevel().intValue() >= Level.WARNING.intValue())
            .map(line -> line.getMessage()).toList();
    }

    @Test
    void anOpenedStoreIsReadyAndLogsNothing() {
        SqlKitCooldowns store = open();

        assertThat(store.ready()).isTrue();
        assertThat(store.endsAt(STEVE, "scout")).isEmpty();
        assertThat(warnings()).isEmpty();
        assertThat(Files.isRegularFile(folder.resolve("glintwork.db"))).isTrue();
    }

    @Test
    void aSavedPairIsOneRowWithTheUuidAndTheEndInMilliseconds() throws SQLException {
        SqlKitCooldowns store = open();

        assertThat(store.begin(STEVE, "scout", now + HOUR)).isEmpty();
        store.save(STEVE, "scout");
        KitStorageFixture.settle(storage(store));

        assertThat(KitStorageFixture.rows(folder)).containsExactly(
            Map.entry(new Key(STEVE, "scout"), now + HOUR));
        assertThat(store.ready()).isTrue();
        assertThat(store.unsaved()).isZero();
    }

    @Test
    void aSaveAfterResetDeletesTheRow() throws SQLException {
        SqlKitCooldowns store = open();
        store.begin(STEVE, "scout", now + HOUR);
        store.save(STEVE, "scout");
        store.begin(ALEX, "scout", now + HOUR);
        store.save(ALEX, "scout");

        assertThat(store.reset(STEVE, "scout")).isTrue();
        assertThat(store.reset(STEVE, "scout")).isFalse();
        KitStorageFixture.settle(storage(store));

        assertThat(store.endsAt(STEVE, "scout")).isEmpty();
        assertThat(KitStorageFixture.rows(folder)).containsOnlyKeys(new Key(ALEX, "scout"));
    }

    @Test
    void twoSavesOfOnePairLeaveTheLaterMemoryValue() throws SQLException {
        SqlKitCooldowns store = open();

        store.begin(STEVE, "scout", now + HOUR);
        store.save(STEVE, "scout");
        store.begin(STEVE, "scout", now + 2 * HOUR);
        store.save(STEVE, "scout");
        KitStorageFixture.settle(storage(store));

        assertThat(KitStorageFixture.rows(folder)).containsExactly(
            Map.entry(new Key(STEVE, "scout"), now + 2 * HOUR));
    }

    @Test
    void aQueuedSaveWritesWhatMemoryHoldsWhenItRuns() throws SQLException, InterruptedException {
        SqlKitCooldowns store = open();
        CountDownLatch release = KitStorageFixture.hold(storage(store));

        store.begin(STEVE, "scout", now + HOUR);
        store.save(STEVE, "scout");
        store.begin(STEVE, "scout", now + 3 * HOUR);
        store.begin(ALEX, "scout", now + HOUR);
        store.save(ALEX, "scout");
        store.revert(ALEX, "scout", OptionalLong.empty());
        release.countDown();
        KitStorageFixture.settle(storage(store));

        assertThat(KitStorageFixture.rows(folder)).containsExactly(
            Map.entry(new Key(STEVE, "scout"), now + 3 * HOUR));
    }

    @Test
    void aWriteInFlightLeavesTheStoreReady() throws InterruptedException {
        SqlKitCooldowns store = open();
        CountDownLatch release = KitStorageFixture.hold(storage(store));

        store.begin(STEVE, "scout", now + HOUR);
        store.save(STEVE, "scout");

        assertThat(storage(store).queuedWrites()).isEqualTo(1);
        assertThat(store.ready()).isTrue();
        assertThat(store.unsaved()).isZero();
        release.countDown();
        KitStorageFixture.settle(storage(store));
        assertThat(store.ready()).isTrue();
    }

    @Test
    void theLoadReadsTheRunningWaits() throws SQLException {
        KitStorageFixture.migrate(folder, clock);
        KitStorageFixture.insert(folder, STEVE, "scout", now + HOUR);
        KitStorageFixture.insert(folder, ALEX, "miner", now + 1);

        SqlKitCooldowns store = open();

        assertThat(store.endsAt(STEVE, "scout")).hasValue(now + HOUR);
        assertThat(store.endsAt(ALEX, "miner")).hasValue(now + 1);
        assertThat(store.endsAt(ALEX, "scout")).isEmpty();
        assertThat(store.waits()).isEqualTo(2);
    }

    @Test
    void aRowThatEndedYesterdayIsNoWaitAndStaysInTheTable() throws SQLException {
        KitStorageFixture.migrate(folder, clock);
        KitStorageFixture.insert(folder, STEVE, "scout", now - DAY);
        KitStorageFixture.insert(folder, STEVE, "miner", now);
        KitStorageFixture.insert(folder, ALEX, "scout", now - 7 * DAY);

        SqlKitCooldowns store = open();

        assertThat(store.waits()).isEqualTo(3);
        assertThat(store.endsAt(STEVE, "scout")).isEmpty();
        assertThat(store.endsAt(STEVE, "miner")).isEmpty();
        assertThat(store.endsAt(ALEX, "scout")).isEmpty();
        assertThat(store.ready()).isTrue();
        assertThat(KitStorageFixture.rows(folder)).containsOnlyKeys(new Key(STEVE, "scout"), new Key(STEVE, "miner"),
            new Key(ALEX, "scout"));
    }

    @Test
    void theLoadDeletesARowThatEndedEightDaysAgo() throws SQLException {
        KitStorageFixture.migrate(folder, clock);
        KitStorageFixture.insert(folder, STEVE, "scout", now - 8 * DAY);
        KitStorageFixture.insert(folder, STEVE, "miner", now - 7 * DAY - 1);
        KitStorageFixture.insert(folder, ALEX, "scout", now + HOUR);

        SqlKitCooldowns store = open();

        assertThat(store.endsAt(ALEX, "scout")).hasValue(now + HOUR);
        assertThat(store.waits()).isEqualTo(1);
        assertThat(KitStorageFixture.rows(folder)).containsOnlyKeys(new Key(ALEX, "scout"));
    }

    @Test
    void aStartWithTheClockDaysAheadKeepsTheWaitsForACorrectedClock() throws SQLException {
        SqlKitCooldowns first = open();
        first.begin(STEVE, "scout", now + HOUR);
        first.save(STEVE, "scout");
        first.close(DRAIN);

        clock.advance(Duration.ofDays(3));
        SqlKitCooldowns ahead = open();
        assertThat(ahead.endsAt(STEVE, "scout")).isEmpty();
        ahead.close(DRAIN);
        assertThat(KitStorageFixture.rows(folder)).containsOnlyKeys(new Key(STEVE, "scout"));
        clock.set(NOON);
        SqlKitCooldowns corrected = open();

        assertThat(corrected.endsAt(STEVE, "scout")).hasValue(now + HOUR);
    }

    @Test
    void aClockCorrectedWhileTheServerRunsBringsTheWaitBack() throws SQLException {
        SqlKitCooldowns first = open();
        first.begin(STEVE, "scout", now + HOUR);
        first.save(STEVE, "scout");
        first.close(DRAIN);
        clock.advance(Duration.ofDays(2));
        SqlKitCooldowns ahead = open();
        assertThat(ahead.endsAt(STEVE, "scout")).isEmpty();

        clock.set(NOON.plusSeconds(60));

        assertThat(ahead.endsAt(STEVE, "scout")).hasValue(now + HOUR);
        assertThat(ahead.ready()).isTrue();
        assertThat(KitStorageFixture.rows(folder)).containsExactly(Map.entry(new Key(STEVE, "scout"), now + HOUR));
    }

    @Test
    void aResetOfAWaitThatEndedBeforeTheStartDeletesItsRow() throws SQLException {
        KitStorageFixture.migrate(folder, clock);
        KitStorageFixture.insert(folder, STEVE, "scout", now - DAY);
        SqlKitCooldowns store = open();

        assertThat(store.reset(STEVE, "scout")).isFalse();
        KitStorageFixture.settle(storage(store));
        clock.set(NOON.minus(Duration.ofDays(2)));

        assertThat(store.endsAt(STEVE, "scout")).isEmpty();
        assertThat(KitStorageFixture.rows(folder)).isEmpty();
    }

    @Test
    void savesFromManyThreadsAllReachTheTable() throws SQLException, InterruptedException {
        SqlKitCooldowns store = open();
        int threads = 8;
        int each = 25;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch go = new CountDownLatch(1);
        try {
            for (int thread = 0; thread < threads; thread++) {
                UUID player = new UUID(7, thread);
                pool.execute(() -> {
                    try {
                        go.await();
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                    for (int kit = 0; kit < each; kit++) {
                        store.begin(player, "kit" + kit, now + HOUR + kit);
                        store.save(player, "kit" + kit);
                        store.begin(STEVE, "shared", now + HOUR + kit);
                        store.save(STEVE, "shared");
                    }
                });
            }
            go.countDown();
        } finally {
            pool.shutdown();
        }
        assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).isTrue();
        KitStorageFixture.settle(storage(store));

        assertThat(KitStorageFixture.rows(folder)).hasSize(threads * each + 1)
            .containsEntry(new Key(new UUID(7, 3), "kit24"), now + HOUR + 24)
            .containsEntry(new Key(STEVE, "shared"), store.endsAt(STEVE, "shared").getAsLong());
        assertThat(store.ready()).isTrue();
        assertThat(store.unsaved()).isZero();
        assertThat(store.pending()).isZero();
    }

    @Test
    void aFailedWriteRefusesClaimsUntilASaveSucceeds() throws SQLException {
        KitStorageFixture.migrate(folder, clock);
        FaultyDataSource source = KitStorageFixture.faulty(folder);
        SqlKitCooldowns store = over(source);
        Storage storage = storage(store);
        store.begin(STEVE, "scout", now + HOUR);

        source.faults().failMatching("kit_cooldowns", 1);
        store.save(STEVE, "scout");
        KitStorageFixture.settle(storage);

        assertThat(store.ready()).isFalse();
        assertThat(store.unsaved()).isEqualTo(1);
        assertThat(store.endsAt(STEVE, "scout")).hasValue(now + HOUR);
        assertThat(KitStorageFixture.rows(folder)).isEmpty();
        assertThat(warnings()).singleElement().asString()
            .startsWith("Kit cooldowns could not be saved: injected failure of kit_cooldowns.");

        clock.advance(Duration.ofSeconds(5));
        assertThat(store.ready()).isFalse();
        KitStorageFixture.settle(storage);

        assertThat(store.ready()).isTrue();
        assertThat(store.unsaved()).isZero();
        assertThat(KitStorageFixture.rows(folder)).containsOnlyKeys(new Key(STEVE, "scout"));
        assertThat(warnings()).hasSize(1);
        assertThat(log.lines()).last().asString().contains("Kit cooldowns are saved again.");
    }

    @Test
    void noRetryRunsBeforeFiveSecondsHavePassed() {
        KitStorageFixture.migrate(folder, clock);
        FaultyDataSource source = KitStorageFixture.faulty(folder);
        SqlKitCooldowns store = over(source);
        Storage storage = storage(store);
        store.begin(STEVE, "scout", now + HOUR);
        source.faults().failMatching("kit_cooldowns", 1);
        store.save(STEVE, "scout");
        KitStorageFixture.settle(storage);
        int statements = source.faults().statements();

        clock.advance(Duration.ofMillis(4999));
        assertThat(store.ready()).isFalse();
        KitStorageFixture.settle(storage);

        assertThat(source.faults().statements()).isEqualTo(statements);
        assertThat(store.ready()).isFalse();
    }

    @Test
    void aRunOfFailuresIsReportedOnce() {
        KitStorageFixture.migrate(folder, clock);
        FaultyDataSource source = KitStorageFixture.faulty(folder);
        SqlKitCooldowns store = over(source);
        Storage storage = storage(store);
        store.begin(STEVE, "scout", now + HOUR);
        store.begin(ALEX, "scout", now + HOUR);
        int statements = source.faults().statements();

        source.faults().failMatching("kit_cooldowns", 4);
        store.save(STEVE, "scout");
        store.save(ALEX, "scout");
        KitStorageFixture.settle(storage);
        clock.advance(Duration.ofSeconds(5));
        store.ready();
        KitStorageFixture.settle(storage);

        assertThat(source.faults().statements()).isEqualTo(statements);
        assertThat(store.unsaved()).isEqualTo(2);
        assertThat(warnings()).hasSize(1);
    }

    @Test
    void theRetryCalledFromEightThreadsQueuesOneRound() throws InterruptedException {
        KitStorageFixture.migrate(folder, clock);
        FaultyDataSource source = KitStorageFixture.faulty(folder);
        SqlKitCooldowns store = over(source);
        Storage storage = storage(store);
        store.begin(STEVE, "scout", now + HOUR);
        store.begin(ALEX, "scout", now + HOUR);
        source.faults().failMatching("kit_cooldowns", 2);
        store.save(STEVE, "scout");
        store.save(ALEX, "scout");
        KitStorageFixture.settle(storage);
        assertThat(store.unsaved()).isEqualTo(2);
        int statements = source.faults().statements();
        clock.advance(Duration.ofSeconds(5));
        CountDownLatch release = KitStorageFixture.hold(storage);

        int threads = 8;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch go = new CountDownLatch(1);
        try {
            for (int thread = 0; thread < threads; thread++) {
                pool.execute(() -> {
                    try {
                        go.await();
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                    }
                    for (int call = 0; call < 50; call++) {
                        store.ready();
                    }
                });
            }
            go.countDown();
        } finally {
            pool.shutdown();
        }
        assertThat(pool.awaitTermination(30, TimeUnit.SECONDS)).isTrue();
        assertThat(storage.queuedWrites()).isEqualTo(2);
        release.countDown();
        KitStorageFixture.settle(storage);

        assertThat(source.faults().statements() - statements).isEqualTo(2);
        assertThat(store.ready()).isTrue();
    }

    @Test
    void aPairMarkedFailedIsSavedByTheRetry() throws SQLException {
        SqlKitCooldowns store = open();
        store.begin(STEVE, "scout", now + HOUR);

        store.failed(STEVE, "scout");
        assertThat(store.ready()).isFalse();
        clock.advance(Duration.ofSeconds(5));
        store.ready();
        KitStorageFixture.settle(storage(store));

        assertThat(store.ready()).isTrue();
        assertThat(KitStorageFixture.rows(folder)).containsOnlyKeys(new Key(STEVE, "scout"));
    }

    @Test
    void aStoreThatCannotOpenStaysClosedWithOneLogLine() throws IOException {
        Files.createDirectory(folder.resolve("glintwork.db"));

        CompletableFuture<Storage> start = KitStorageFixture.start(folder, log.logger, clock);
        SqlKitCooldowns store = SqlKitCooldowns.open(() -> start, clock, log.logger);
        opened.add(store);

        assertThat(store.opened().join()).isFalse();
        assertThat(log.lines()).singleElement().asString()
            .contains("Kit cooldowns could not be opened: ")
            .endsWith(". Kits with a cooldown cannot be claimed until this is fixed and the server restarts.");
        assertThat(store.ready()).isFalse();
        assertThat(store.begin(STEVE, "scout", now + HOUR)).isEmpty();
        store.save(STEVE, "scout");
        assertThat(store.reset(STEVE, "scout")).isTrue();
        assertThat(store.ready()).isFalse();
        assertThat(store.diagnostics()).extracting(DiagnosticReport.Line::value).first().asString()
            .startsWith("failed to start: ");
        store.close(DRAIN);
        assertThat(log.lines()).hasSize(1);
    }

    @Test
    void aStartThatThrowsStaysClosedWithOneLogLine() {
        SqlKitCooldowns store = SqlKitCooldowns.open(() -> {
            throw new IllegalArgumentException("asyncThreads is 9");
        }, clock, log.logger);

        assertThat(store.opened().join()).isFalse();
        assertThat(store.ready()).isFalse();
        assertThat(log.lines()).singleElement().asString().contains("Kit cooldowns could not be opened: "
            + "asyncThreads is 9. Kits with a cooldown cannot be claimed until this is fixed and the server restarts.");
    }

    @Test
    void aLoadThatFailsStaysClosedWithOneLogLine() {
        KitStorageFixture.migrate(folder, clock);
        FaultyDataSource source = KitStorageFixture.faulty(folder);
        source.faults().failMatching("kit_cooldowns", 1);
        Storage storage = KitStorageFixture.over(source, log.logger, clock);
        storages.add(storage);

        SqlKitCooldowns store = SqlKitCooldowns.open(() -> CompletableFuture.completedFuture(storage), clock,
            log.logger);

        assertThat(store.opened().join()).isFalse();
        assertThat(store.ready()).isFalse();
        assertThat(log.lines()).singleElement().asString()
            .contains("Kit cooldowns could not be opened: injected failure of kit_cooldowns.");
    }

    @Test
    void aSaveBeforeTheLoadNeverDeletesARow() throws SQLException, InterruptedException {
        KitStorageFixture.migrate(folder, clock);
        KitStorageFixture.insert(folder, STEVE, "scout", now + HOUR);
        FaultyDataSource source = KitStorageFixture.faulty(folder);
        Storage storage = KitStorageFixture.over(source, log.logger, clock);
        storages.add(storage);
        CountDownLatch release = KitStorageFixture.hold(storage);

        SqlKitCooldowns store = SqlKitCooldowns.open(() -> CompletableFuture.completedFuture(storage), clock,
            log.logger);
        assertThat(store.ready()).isFalse();
        assertThat(store.reset(STEVE, "scout")).isFalse();
        release.countDown();
        assertThat(store.opened().join()).isTrue();
        clock.advance(Duration.ofSeconds(5));
        store.ready();
        KitStorageFixture.settle(storage);

        assertThat(store.ready()).isTrue();
        assertThat(store.endsAt(STEVE, "scout")).hasValue(now + HOUR);
        assertThat(KitStorageFixture.rows(folder)).containsOnlyKeys(new Key(STEVE, "scout"));
    }

    @Test
    void aCloseBeforeTheStartEndsCancelsTheStartAndLogsNothing() {
        CompletableFuture<Storage> start = new CompletableFuture<>();
        SqlKitCooldowns store = SqlKitCooldowns.open(() -> start, clock, log.logger);

        store.close(DRAIN);

        assertThat(start).isCancelled();
        assertThat(store.opened().join()).isFalse();
        assertThat(store.ready()).isFalse();
        assertThat(log.lines()).isEmpty();
        assertThat(store.diagnostics()).extracting(DiagnosticReport.Line::value).first()
            .isEqualTo("start cancelled");
    }

    @Test
    void closeTriesTheUnsavedPairsOnceMore() throws SQLException {
        KitStorageFixture.migrate(folder, clock);
        FaultyDataSource source = KitStorageFixture.faulty(folder);
        SqlKitCooldowns store = over(source);
        store.begin(STEVE, "scout", now + HOUR);
        source.faults().failMatching("kit_cooldowns", 1);
        store.save(STEVE, "scout");
        KitStorageFixture.settle(storage(store));

        store.close(DRAIN);

        assertThat(KitStorageFixture.rows(folder)).containsOnlyKeys(new Key(STEVE, "scout"));
        assertThat(warnings()).hasSize(1);
    }

    @Test
    void aCloseThatCannotSaveWarnsWithTheNumberOfUnsavedCooldowns() {
        KitStorageFixture.migrate(folder, clock);
        FaultyDataSource source = KitStorageFixture.faulty(folder);
        SqlKitCooldowns store = over(source);
        store.begin(STEVE, "scout", now + HOUR);
        store.begin(ALEX, "scout", now + HOUR);
        source.faults().failMatching("kit_cooldowns", 100);
        store.save(STEVE, "scout");
        store.save(ALEX, "scout");
        KitStorageFixture.settle(storage(store));

        store.close(DRAIN);

        assertThat(warnings()).hasSize(2);
        assertThat(warnings().get(1)).isEqualTo("The last change of 2 kit cooldowns was not saved before the plugin"
            + " stopped.");
    }

    @Test
    void aCloseThatRunsOutWithEveryCooldownSavedNamesNoCooldown() throws InterruptedException {
        SqlKitCooldowns store = open();
        store.begin(STEVE, "scout", now + HOUR);
        store.save(STEVE, "scout");
        KitStorageFixture.settle(storage(store));
        CountDownLatch release = KitStorageFixture.hold(storage(store));

        store.close(Duration.ofMillis(50));
        release.countDown();

        assertThat(store.pending()).isZero();
        assertThat(log.lines()).noneMatch(line -> line.contains("kit cooldown"));
    }

    @Test
    void aSaveAfterCloseMarksThePairUnsavedAndThrowsNothing() {
        SqlKitCooldowns store = open();
        store.close(DRAIN);

        store.begin(STEVE, "scout", now + HOUR);
        store.save(STEVE, "scout");

        assertThat(store.ready()).isFalse();
        assertThat(store.unsaved()).isEqualTo(1);
    }

    @Test
    void importedReadsTheEndsThatImportsRecorded() throws SQLException {
        KitStorageFixture.migrate(folder, clock);
        KitStorageFixture.insertImport(folder, STEVE, "scout", now + HOUR);
        KitStorageFixture.insertImport(folder, ALEX, "miner", now - DAY);

        SqlKitCooldowns store = open();

        assertThat(store.imported().join()).containsOnly(Map.entry(new Key(STEVE, "scout"), now + HOUR),
            Map.entry(new Key(ALEX, "miner"), now - DAY));
        assertThat(store.endsAt(STEVE, "scout")).isEmpty();
        assertThat(KitStorageFixture.rows(folder)).isEmpty();
    }

    @Test
    void theLoadDeletesAnImportedEndThatEndedEightDaysAgo() throws SQLException {
        KitStorageFixture.migrate(folder, clock);
        KitStorageFixture.insertImport(folder, STEVE, "scout", now - 8 * DAY);
        KitStorageFixture.insertImport(folder, ALEX, "scout", now - 7 * DAY);

        SqlKitCooldowns store = open();

        assertThat(store.imported().join()).containsOnlyKeys(new Key(ALEX, "scout"));
        assertThat(KitStorageFixture.imports(folder)).containsOnlyKeys(new Key(ALEX, "scout"));
    }

    @Test
    void theImportBatchKeepsTheLargerValueInBothTables() throws SQLException {
        SqlKitCooldowns store = open();
        KitStorageFixture.insert(folder, STEVE, "scout", now + 5 * HOUR);
        KitStorageFixture.insertImport(folder, STEVE, "scout", now + 5 * HOUR);

        store.merge(Map.of(new Key(STEVE, "scout"), now + HOUR, new Key(ALEX, "scout"), now + 2 * HOUR),
            Map.of(new Key(STEVE, "scout"), now + HOUR, new Key(ALEX, "scout"), now + 2 * HOUR)).join();
        store.merge(Map.of(new Key(ALEX, "scout"), now + 3 * HOUR), Map.of(new Key(ALEX, "scout"),
            now + 3 * HOUR)).join();

        assertThat(KitStorageFixture.rows(folder)).containsOnly(Map.entry(new Key(STEVE, "scout"), now + 5 * HOUR),
            Map.entry(new Key(ALEX, "scout"), now + 3 * HOUR));
        assertThat(KitStorageFixture.imports(folder)).containsOnly(
            Map.entry(new Key(STEVE, "scout"), now + 5 * HOUR), Map.entry(new Key(ALEX, "scout"), now + 3 * HOUR));
        assertThat(store.endsAt(ALEX, "scout")).hasValue(now + 3 * HOUR);
        assertThat(store.ready()).isTrue();
    }

    @Test
    void theImportBatchNeverLowersALaterEnd() throws SQLException, InterruptedException {
        SqlKitCooldowns store = open();
        CountDownLatch release = KitStorageFixture.hold(storage(store));

        store.begin(STEVE, "scout", now + 3 * HOUR);
        store.save(STEVE, "scout");
        store.begin(ALEX, "scout", now + HOUR);
        store.save(ALEX, "scout");
        CompletableFuture<Void> merge = store.merge(Map.of(new Key(STEVE, "scout"), now + HOUR,
            new Key(ALEX, "scout"), now + 2 * HOUR), Map.of(new Key(STEVE, "scout"), now + HOUR));
        store.begin(STEVE, "miner", now + 4 * HOUR);
        store.save(STEVE, "miner");
        CompletableFuture<Void> late = store.merge(Map.of(new Key(STEVE, "miner"), now + HOUR), Map.of());
        release.countDown();
        merge.join();
        late.join();
        KitStorageFixture.settle(storage(store));

        assertThat(KitStorageFixture.rows(folder)).containsOnly(Map.entry(new Key(STEVE, "scout"), now + 3 * HOUR),
            Map.entry(new Key(ALEX, "scout"), now + 2 * HOUR), Map.entry(new Key(STEVE, "miner"), now + 4 * HOUR));
        assertThat(store.endsAt(STEVE, "scout")).hasValue(now + 3 * HOUR);
        assertThat(store.endsAt(ALEX, "scout")).hasValue(now + 2 * HOUR);
        assertThat(store.endsAt(STEVE, "miner")).hasValue(now + 4 * HOUR);
        assertThat(KitStorageFixture.imports(folder)).containsOnly(Map.entry(new Key(STEVE, "scout"), now + HOUR));
    }

    @Test
    void aShorterClaimSavedAfterTheImportBatchWasQueuedEndsWithTheImportedEnd() throws SQLException,
        InterruptedException {
        SqlKitCooldowns store = open();
        CountDownLatch release = KitStorageFixture.hold(storage(store));

        store.begin(ALEX, "scout", now + HOUR);
        CompletableFuture<Void> merge = store.merge(Map.of(new Key(ALEX, "scout"), now + 2 * HOUR),
            Map.of(new Key(ALEX, "scout"), now + 2 * HOUR));
        store.save(ALEX, "scout");
        release.countDown();
        merge.join();
        KitStorageFixture.settle(storage(store));

        assertThat(KitStorageFixture.rows(folder)).containsOnly(Map.entry(new Key(ALEX, "scout"), now + 2 * HOUR));
        assertThat(store.endsAt(ALEX, "scout")).hasValue(now + 2 * HOUR);
        assertThat(store.ready()).isTrue();
    }

    @Test
    void anImportedWaitThatWasResetKeepsItsRecordAfterARestart() throws SQLException {
        SqlKitCooldowns first = open();
        first.merge(Map.of(new Key(STEVE, "scout"), now + HOUR), Map.of(new Key(STEVE, "scout"), now + HOUR)).join();
        assertThat(first.reset(STEVE, "scout")).isTrue();
        first.close(DRAIN);

        SqlKitCooldowns second = open();

        assertThat(second.endsAt(STEVE, "scout")).isEmpty();
        assertThat(second.imported().join()).containsExactly(Map.entry(new Key(STEVE, "scout"), now + HOUR));
        assertThat(KitStorageFixture.rows(folder)).isEmpty();
    }

    @Test
    void aClaimAfterTheImportBatchCommittedEndsAsTheClaimSetIt() throws SQLException {
        SqlKitCooldowns store = open();
        store.merge(Map.of(new Key(STEVE, "scout"), now + 3 * HOUR), Map.of()).join();

        store.begin(STEVE, "scout", now + HOUR);
        store.save(STEVE, "scout");
        KitStorageFixture.settle(storage(store));

        assertThat(KitStorageFixture.rows(folder)).containsOnly(Map.entry(new Key(STEVE, "scout"), now + HOUR));
        assertThat(store.endsAt(STEVE, "scout")).hasValue(now + HOUR);
    }

    @Test
    void anImportBatchThatFailsWritesNoTableAndStartsNoWait() throws SQLException {
        KitStorageFixture.migrate(folder, clock);
        FaultyDataSource source = KitStorageFixture.faulty(folder);
        SqlKitCooldowns store = over(source);
        source.faults().failMatching("kit_cooldowns", 1);

        CompletableFuture<Void> merge = store.merge(Map.of(new Key(STEVE, "scout"), now + HOUR),
            Map.of(new Key(STEVE, "scout"), now + HOUR));

        assertThat(merge).failsWithin(Duration.ofSeconds(10));
        assertThat(store.endsAt(STEVE, "scout")).isEmpty();
        assertThat(KitStorageFixture.rows(folder)).isEmpty();
        assertThat(KitStorageFixture.imports(folder)).isEmpty();
        assertThat(store.ready()).isTrue();
    }

    @Test
    void importedWaitsForTheLoad() throws SQLException, InterruptedException {
        KitStorageFixture.migrate(folder, clock);
        KitStorageFixture.insertImport(folder, STEVE, "scout", now + HOUR);
        FaultyDataSource source = KitStorageFixture.faulty(folder);
        Storage storage = KitStorageFixture.over(source, log.logger, clock);
        storages.add(storage);
        CountDownLatch release = KitStorageFixture.hold(storage);
        SqlKitCooldowns store = SqlKitCooldowns.open(() -> CompletableFuture.completedFuture(storage), clock,
            log.logger);

        CompletableFuture<Map<Key, Long>> imported = store.imported();
        assertThat(imported).isNotDone();
        release.countDown();

        assertThat(imported.join()).containsOnlyKeys(new Key(STEVE, "scout"));
    }

    @Test
    void aStoreThatIsNotOpenFailsTheReadAndTheBatchOfAnImport() throws IOException {
        Files.createDirectory(folder.resolve("glintwork.db"));
        CompletableFuture<Storage> start = KitStorageFixture.start(folder, log.logger, clock);
        SqlKitCooldowns store = SqlKitCooldowns.open(() -> start, clock, log.logger);
        opened.add(store);
        assertThat(store.opened().join()).isFalse();

        assertThat(store.imported()).failsWithin(Duration.ofSeconds(10));
        assertThat(store.merge(Map.of(new Key(STEVE, "scout"), now + HOUR), Map.of()))
            .failsWithin(Duration.ofSeconds(10));
        assertThat(store.endsAt(STEVE, "scout")).isEmpty();
    }

    @Test
    void theDiagnosticsShowTheStoreTheWaitsAndTheUnsavedPairs() {
        SqlKitCooldowns store = open();
        store.begin(STEVE, "scout", now + HOUR);
        store.begin(ALEX, "scout", now + HOUR);
        store.failed(ALEX, "scout");

        assertThat(store.diagnostics()).extracting(DiagnosticReport.Line::label, DiagnosticReport.Line::value)
            .contains(tuple("Database", "SQLite"),
                tuple("State", "open"),
                tuple("Queued writes", "0"),
                tuple("Cooldowns loaded", "yes"),
                tuple("Cooldowns in memory", "2"),
                tuple("Cooldowns not saved", "1"));
    }
}
