package so.alaz.glintwork.enchanter;

import java.sql.SQLException;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Supplier;
import java.util.logging.Logger;
import org.jetbrains.annotations.Nullable;
import so.alaz.taffy.platform.DiagnosticReport;
import so.alaz.taffy.storage.Migration;
import so.alaz.taffy.storage.Storage;
import so.alaz.taffy.storage.StorageSettings;
import so.alaz.taffy.storage.Tx;

/**
 * Kit cooldowns kept in the SQLite database of the plugin. Every row of the table is loaded into memory when the
 * database opens, the questions are answered from memory, and {@link #save} queues a write on the database
 * thread. A wait that ended up to {@link #KEPT} ago stays in the table and in memory, so it runs again once a
 * clock that was ahead is set back. The ends an import recorded are kept in a second table, which only
 * {@link #imported} and {@link #merge} read and write, and its rows leave it {@link #KEPT} after their end too.
 *
 * <p>Until the database has opened and its waits are loaded, and for good when either fails, {@link #ready} is
 * false. A write that fails makes {@link #ready} false until a later write of the same pair goes through, and
 * {@link #ready} itself queues those writes again, at most once in {@link #RETRY}.
 *
 * <p>Thread-safe: every method may be called from any thread, except that {@link #close} must not be called from
 * a database thread. No method waits for the database but {@link #close}. The storage has one database thread
 * beside the writer, on which the futures of its work complete: a stage chained onto such a future must not wait
 * for other work of the storage, since that wait would never end.
 */
public final class SqlKitCooldowns implements KitCooldowns {

    /** The database file, in the data folder of the plugin. */
    public static final String FILE = "glintwork.db";

    /** The migrations of the database, whose scripts are under {@code db/migration/sqlite}. */
    public static final List<Migration> MIGRATIONS = List.of(new Migration(1, "kit_cooldowns"),
        new Migration(2, "kit_cooldown_imports"));

    /** How long a row stays in the table after its wait ended, so a clock that was ahead can be set back. */
    static final Duration KEPT = Duration.ofDays(7);

    /** The shortest time between two rounds of writes for the pairs whose last write failed. */
    static final Duration RETRY = Duration.ofSeconds(5);

    private static final String TABLE = "kit_cooldowns";
    private static final String IMPORTS = "kit_cooldown_imports";
    private static final String NOT_OPEN = "the kit cooldown store is not open";

    private final Clock clock;
    private final Logger logger;
    private final MemoryKitCooldowns memory;
    private final CompletableFuture<Storage> start;
    private final CompletableFuture<Boolean> opened = new CompletableFuture<>();
    private final ConcurrentHashMap<Key, Track> tracks = new ConcurrentHashMap<>();
    private final AtomicLong sequence = new AtomicLong();
    private final AtomicInteger unsaved = new AtomicInteger();
    private final AtomicLong lastAttempt = new AtomicLong();
    private final AtomicBoolean failing = new AtomicBoolean();
    private final AtomicBoolean closed = new AtomicBoolean();
    private volatile @Nullable Storage loaded;

    /**
     * The writes of one pair.
     *
     * @param running the writes queued or running
     * @param newest the highest sequence number among the writes that ended and the marks of {@link #failed}
     * @param failed whether that newest one failed
     */
    private record Track(int running, long newest, boolean failed) {
    }

    private SqlKitCooldowns(CompletableFuture<Storage> start, Clock clock, Logger logger) {
        this.start = start;
        this.clock = clock;
        this.logger = logger;
        this.memory = new MemoryKitCooldowns(clock);
    }

    /**
     * The settings of the database: the file {@link #FILE} and one database thread beside the writer, so the
     * futures of two writes complete in the order of the writes.
     *
     * @return the settings
     */
    public static StorageSettings settings() {
        return StorageSettings.sqlite(FILE).asyncThreads(1);
    }

    /**
     * Opens the store on the storage {@code starter} starts, without waiting for it. When the start or the load
     * fails, one warning is logged and the store stays closed: it keeps answering from an empty memory and
     * {@link #ready} stays false.
     *
     * @param starter starts the storage with {@link #settings} and {@link #MIGRATIONS}; what it throws is taken
     *     as a failed start
     * @param clock the clock a wait is measured against
     * @param logger receives the warnings
     * @return the store
     */
    public static SqlKitCooldowns open(Supplier<CompletableFuture<Storage>> starter, Clock clock, Logger logger) {
        Objects.requireNonNull(starter, "starter");
        Objects.requireNonNull(clock, "clock");
        Objects.requireNonNull(logger, "logger");
        CompletableFuture<Storage> start;
        try {
            start = Objects.requireNonNull(starter.get(), "start");
        } catch (RuntimeException | LinkageError failure) {
            start = CompletableFuture.failedFuture(failure);
        }
        SqlKitCooldowns store = new SqlKitCooldowns(start, clock, logger);
        start.whenComplete((storage, failure) -> {
            if (failure == null) {
                store.load(storage);
                return;
            }
            if (!store.start.isCancelled()) {
                store.refuse(failure);
            }
            store.opened.complete(false);
        });
        return store;
    }

    // Queued before any write of this store, since save hands nothing to the storage until the load has ended.
    private void load(Storage storage) {
        CompletableFuture<Void> load;
        try {
            load = storage.async(tx -> {
                long oldest = clock.millis() - KEPT.toMillis();
                String table = tx.table(TABLE);
                Map<Key, Long> kept = new HashMap<>();
                tx.query("SELECT player, kit, ends_at FROM " + table, Tx.Binder.NONE, row -> {
                    UUID player = row.uuid("player");
                    String kit = row.text("kit");
                    Long end = row.integer("ends_at");
                    if (player != null && kit != null && end != null && end >= oldest) {
                        kept.put(new Key(player, kit), end);
                    }
                    return null;
                });
                tx.update("DELETE FROM " + table + " WHERE ends_at < ?",
                    params -> params.integer(oldest));
                tx.update("DELETE FROM " + tx.table(IMPORTS) + " WHERE ends_at < ?",
                    params -> params.integer(oldest));
                tx.afterCommit(() -> {
                    memory.load(kept);
                    loaded = storage;
                });
                return null;
            });
        } catch (RuntimeException failure) {
            load = CompletableFuture.failedFuture(failure);
        }
        load.whenComplete((none, failure) -> {
            if (failure != null) {
                refuse(failure);
            }
            opened.complete(failure == null);
        });
    }

    private void refuse(Throwable failure) {
        logger.warning("Kit cooldowns could not be opened: " + reason(failure) + ". Kits with a cooldown cannot be"
            + " claimed until this is fixed and the server restarts.");
    }

    private static String reason(Throwable failure) {
        Throwable cause = failure;
        while ((cause instanceof CompletionException || cause instanceof ExecutionException)
            && cause.getCause() != null) {
            cause = cause.getCause();
        }
        String message = cause.getMessage();
        String shown = message == null || message.isBlank() ? cause.getClass().getName() : message.strip();
        return shown.endsWith(".") ? shown.substring(0, shown.length() - 1) : shown;
    }

    @Override
    public boolean ready() {
        if (loaded == null) {
            return false;
        }
        if (unsaved.get() == 0) {
            return true;
        }
        long now = clock.millis();
        long last = lastAttempt.get();
        // A clock that was set back counts as time passed.
        if ((now - last >= RETRY.toMillis() || now < last) && lastAttempt.compareAndSet(last, now)) {
            saveUnsaved();
        }
        return false;
    }

    private void saveUnsaved() {
        List<Key> again = new ArrayList<>();
        tracks.forEach((key, track) -> {
            if (track.failed()) {
                again.add(key);
            }
        });
        again.forEach(key -> save(key.player(), key.kit()));
    }

    @Override
    public OptionalLong endsAt(UUID player, String kit) {
        return memory.endsAt(player, kit);
    }

    @Override
    public OptionalLong begin(UUID player, String kit, long endsAt) {
        return memory.begin(player, kit, endsAt);
    }

    @Override
    public void revert(UUID player, String kit, OptionalLong earlier) {
        memory.revert(player, kit, earlier);
    }

    @Override
    public void save(UUID player, String kit) {
        Key key = new Key(player, kit);
        Storage storage = loaded;
        if (storage == null) {
            mark(key);
            return;
        }
        long number = sequence.incrementAndGet();
        tracks.compute(key, (pair, track) -> track == null ? new Track(1, 0, false)
            : new Track(track.running() + 1, track.newest(), track.failed()));
        CompletableFuture<Void> write;
        try {
            write = storage.asyncRetrying(tx -> write(tx, key));
        } catch (RuntimeException failure) {
            write = CompletableFuture.failedFuture(failure);
        }
        write.whenComplete((none, failure) -> ended(key, number, failure));
    }

    private @Nullable Void write(Tx tx, Key key) throws SQLException {
        String table = tx.table(TABLE);
        OptionalLong end = memory.stored(key);
        if (end.isPresent()) {
            tx.update(tx.dialect().upsert(table, List.of("player", "kit", "ends_at"), List.of("player", "kit"),
                List.of("ends_at")), params -> params.uuid(key.player()).text(key.kit()).integer(end.getAsLong()));
        } else {
            tx.update("DELETE FROM " + table + " WHERE player = ? AND kit = ?",
                params -> params.uuid(key.player()).text(key.kit()));
        }
        return null;
    }

    // The futures of two writes of one pair may complete in another order than the writes ran, so only the
    // outcome with the highest sequence number decides whether the pair is unsaved. An entry stays while a write
    // of its pair is running, so that an outcome that arrives late still meets the newer one.
    private void ended(Key key, long number, @Nullable Throwable failure) {
        tracks.compute(key, (pair, track) -> {
            int running = track == null ? 0 : track.running() - 1;
            long newest = track == null ? 0 : track.newest();
            boolean failed = track != null && track.failed();
            if (number > newest) {
                newest = number;
                if (failed != (failure != null)) {
                    failed = failure != null;
                    unsaved.addAndGet(failed ? 1 : -1);
                }
            }
            return running <= 0 && !failed ? null : new Track(Math.max(running, 0), newest, failed);
        });
        if (failure != null) {
            lastAttempt.set(clock.millis());
            if (failing.compareAndSet(false, true)) {
                logger.warning("Kit cooldowns could not be saved: " + reason(failure) + ". Kits with a cooldown"
                    + " cannot be claimed until a save goes through, which Glintwork keeps trying.");
            }
        } else if (unsaved.get() == 0 && failing.compareAndSet(true, false)) {
            logger.info("Kit cooldowns are saved again.");
        }
    }

    private void mark(Key key) {
        long number = sequence.incrementAndGet();
        tracks.compute(key, (pair, track) -> {
            if (track == null || !track.failed()) {
                unsaved.incrementAndGet();
            }
            return new Track(track == null ? 0 : track.running(), number, true);
        });
        lastAttempt.set(clock.millis());
    }

    @Override
    public void failed(UUID player, String kit) {
        mark(new Key(player, kit));
    }

    /**
     * {@inheritDoc}
     *
     * <p>Before the waits of the database are loaded it removes only a wait begun since the start, and the load
     * puts the stored one back.
     */
    @Override
    public boolean reset(UUID player, String kit) {
        boolean running = memory.remove(new Key(player, kit));
        save(player, kit);
        return running;
    }

    /**
     * {@inheritDoc}
     *
     * <p>The future completes on a database thread.
     */
    @Override
    public CompletableFuture<Map<Key, Long>> imported() {
        return opened.thenCompose(open -> {
            Storage storage = loaded;
            if (storage == null) {
                return CompletableFuture.failedFuture(new IllegalStateException(NOT_OPEN));
            }
            return storage.async(tx -> {
                Map<Key, Long> ends = new HashMap<>();
                tx.query("SELECT player, kit, ends_at FROM " + tx.table(IMPORTS), Tx.Binder.NONE, row -> {
                    UUID player = row.uuid("player");
                    String kit = row.text("kit");
                    Long end = row.integer("ends_at");
                    if (player != null && kit != null && end != null) {
                        ends.put(new Key(player, kit), end);
                    }
                    return null;
                });
                return Map.copyOf(ends);
            });
        });
    }

    /**
     * {@inheritDoc}
     *
     * <p>Both maps go into the tables in one transaction, queued on the writer behind the writes queued before.
     * The later ends of {@code write} go into memory once it commits, before the writes queued after it run, so
     * those write what memory then holds. The future completes on a database thread.
     */
    @Override
    public CompletableFuture<Void> merge(Map<Key, Long> write, Map<Key, Long> record) {
        Map<Key, Long> writes = Map.copyOf(write);
        Map<Key, Long> records = Map.copyOf(record);
        return opened.thenCompose(open -> {
            Storage storage = loaded;
            if (storage == null) {
                return CompletableFuture.failedFuture(new IllegalStateException(NOT_OPEN));
            }
            return storage.async(tx -> {
                later(tx, TABLE, writes);
                later(tx, IMPORTS, records);
                tx.afterCommit(() -> memory.later(writes));
                return null;
            });
        });
    }

    // The larger end stays: the import never lowers an end that a claim or an earlier import wrote.
    private static void later(Tx tx, String table, Map<Key, Long> ends) throws SQLException {
        if (ends.isEmpty()) {
            return;
        }
        List<Tx.Binder> rows = new ArrayList<>(ends.size());
        ends.forEach((key, end) -> rows.add(params -> params.uuid(key.player()).text(key.kit()).integer(end)));
        tx.batch("INSERT INTO " + tx.table(table) + " (player, kit, ends_at) VALUES (?, ?, ?)"
            + " ON CONFLICT (player, kit) DO UPDATE SET ends_at = MAX(ends_at, excluded.ends_at)", rows);
    }

    /** The number of pairs with an end in memory, ended ones included. */
    public int waits() {
        return memory.size();
    }

    /** The number of pairs whose newest write failed, or that {@link #failed} marked, with no write through since. */
    public int unsaved() {
        return unsaved.get();
    }

    /** The number of pairs with a write queued or running, or unsaved. */
    int pending() {
        return tracks.size();
    }

    /** Completes with whether the database opened and its waits were loaded. */
    CompletableFuture<Boolean> opened() {
        return opened;
    }

    /** The start of the storage this store was opened on. */
    CompletableFuture<Storage> start() {
        return start;
    }

    /**
     * The state of the store, as the lines of a diagnostics section: the lines of
     * {@link Storage#diagnostics(CompletableFuture)}, then whether the waits were loaded, the pairs in memory and
     * the unsaved pairs. It reads counters without waiting and never throws.
     *
     * @return the lines
     */
    public List<DiagnosticReport.Line> diagnostics() {
        List<DiagnosticReport.Line> lines = new ArrayList<>(Storage.diagnostics(start));
        lines.add(new DiagnosticReport.Line("Cooldowns loaded", loaded == null ? "no" : "yes"));
        lines.add(new DiagnosticReport.Line("Cooldowns in memory", Integer.toString(waits())));
        lines.add(new DiagnosticReport.Line("Cooldowns not saved", Integer.toString(unsaved())));
        return List.copyOf(lines);
    }

    /**
     * Closes the store while the plugin disables: queues one more write for each unsaved pair, then cancels a
     * start that is still pending, or closes the storage and waits up to {@code drain} for its queued writes. When
     * the last change of a pair did not reach the database, one warning names the number of those pairs. A second
     * call does nothing.
     *
     * @param drain how long to wait for the queued writes
     */
    public void close(Duration drain) {
        Objects.requireNonNull(drain, "drain");
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        if (loaded != null) {
            saveUnsaved();
        }
        if (start.cancel(false) || start.isCompletedExceptionally()) {
            return;
        }
        try {
            start.resultNow().close(drain);
        } finally {
            int left = pending();
            if (left > 0) {
                logger.warning("The last change of " + left + (left == 1 ? " kit cooldown" : " kit cooldowns")
                    + " was not saved before the plugin stopped.");
            }
        }
    }
}
