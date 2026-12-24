package so.alaz.glintwork.enchanter;

import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.papermc.paper.plugin.configuration.PluginMeta;
import java.nio.ByteBuffer;
import java.nio.file.Path;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Properties;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.logging.Logger;
import org.bukkit.plugin.Plugin;
import so.alaz.taffy.platform.ErrorReports;
import so.alaz.taffy.storage.Dialect;
import so.alaz.taffy.storage.Storage;
import so.alaz.taffy.test.FaultyDataSource;

/** The pieces the kit cooldown tests share: a plugin without a server, a clock that is set by hand, the table. */
final class KitStorageFixture {

    static final UUID STEVE = UUID.fromString("00000000-0000-0001-0000-000000000001");
    static final UUID ALEX = UUID.fromString("00000000-0000-0002-0000-000000000002");
    static final Instant NOON = Instant.parse("2026-06-01T12:00:00Z");

    private KitStorageFixture() {
    }

    /** A plugin named Glintwork with {@code folder} as its data folder and the scripts of the main resources. */
    static Plugin plugin(Path folder, Logger logger) {
        Plugin plugin = mock(Plugin.class);
        PluginMeta meta = mock(PluginMeta.class);
        when(plugin.getName()).thenReturn("Glintwork");
        when(plugin.getPluginMeta()).thenReturn(meta);
        when(meta.getVersion()).thenReturn("0.0.0");
        when(plugin.getDataPath()).thenReturn(folder);
        when(plugin.getLogger()).thenReturn(logger);
        when(plugin.getResource(anyString())).thenAnswer(call ->
            KitStorageFixture.class.getClassLoader().getResourceAsStream(call.<String>getArgument(0)));
        return plugin;
    }

    /** Starts the storage of the plugin in {@code folder}, as the plugin does at enable. */
    static CompletableFuture<Storage> start(Path folder, Logger logger, Clock clock) {
        return Storage.start(plugin(folder, logger), new ErrorReports(), SqlKitCooldowns.settings(),
            SqlKitCooldowns.MIGRATIONS, clock);
    }

    /** Creates the database of {@code folder} with its tables and closes it again. */
    static void migrate(Path folder, Clock clock) {
        start(folder, Logger.getAnonymousLogger(), clock).join().close(Duration.ofSeconds(10));
    }

    static String url(Path folder) {
        return "jdbc:sqlite:" + folder.resolve(SqlKitCooldowns.FILE).toAbsolutePath();
    }

    /** A data source on the database of {@code folder} whose statements fail on demand. */
    static FaultyDataSource faulty(Path folder) {
        Properties pragmas = new Properties();
        pragmas.setProperty("journal_mode", "WAL");
        pragmas.setProperty("synchronous", "FULL");
        pragmas.setProperty("busy_timeout", "5000");
        pragmas.setProperty("foreign_keys", "true");
        pragmas.setProperty("transaction_mode", "IMMEDIATE");
        return new FaultyDataSource(url(folder), pragmas);
    }

    /** Storage over {@code source}, with one database thread. */
    static Storage over(FaultyDataSource source, Logger logger, Clock clock) {
        return Storage.over(plugin(Path.of("unused"), logger), new ErrorReports(), Dialect.SQLITE, source, "", clock);
    }

    /** Returns once every write queued on {@code storage} before this call has ended and its future completed. */
    static void settle(Storage storage) {
        storage.async(tx -> null).join();
    }

    /** Holds the writer of {@code storage} until the returned latch is counted down. */
    static CountDownLatch hold(Storage storage) throws InterruptedException {
        CountDownLatch held = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        storage.async(tx -> {
            held.countDown();
            try {
                release.await(30, TimeUnit.SECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            return null;
        });
        if (!held.await(30, TimeUnit.SECONDS)) {
            throw new IllegalStateException("the writer never started");
        }
        return release;
    }

    /** The rows of the cooldown table, read through a connection of its own. */
    static Map<KitCooldowns.Key, Long> rows(Path folder) throws SQLException {
        return rows(folder, "kit_cooldowns");
    }

    /** The rows of the table of imported ends, read through a connection of its own. */
    static Map<KitCooldowns.Key, Long> imports(Path folder) throws SQLException {
        return rows(folder, "kit_cooldown_imports");
    }

    private static Map<KitCooldowns.Key, Long> rows(Path folder, String table) throws SQLException {
        Map<KitCooldowns.Key, Long> rows = new LinkedHashMap<>();
        try (Connection connection = DriverManager.getConnection(url(folder));
             Statement statement = connection.createStatement();
             ResultSet result = statement.executeQuery("SELECT player, kit, ends_at FROM " + table)) {
            while (result.next()) {
                byte[] player = result.getBytes(1);
                if (player.length != 16) {
                    throw new IllegalStateException("a player of " + player.length + " bytes");
                }
                ByteBuffer bytes = ByteBuffer.wrap(player);
                rows.put(new KitCooldowns.Key(new UUID(bytes.getLong(), bytes.getLong()), result.getString(2)),
                    result.getLong(3));
            }
        }
        return rows;
    }

    /** Writes one row into the cooldown table through a connection of its own. */
    static void insert(Path folder, UUID player, String kit, long endsAt) throws SQLException {
        insert(folder, "kit_cooldowns", player, kit, endsAt);
    }

    /** Writes one row into the table of imported ends through a connection of its own. */
    static void insertImport(Path folder, UUID player, String kit, long endsAt) throws SQLException {
        insert(folder, "kit_cooldown_imports", player, kit, endsAt);
    }

    private static void insert(Path folder, String table, UUID player, String kit, long endsAt) throws SQLException {
        try (Connection connection = DriverManager.getConnection(url(folder));
             PreparedStatement statement = connection.prepareStatement(
                 "INSERT INTO " + table + " (player, kit, ends_at) VALUES (?, ?, ?)")) {
            statement.setBytes(1, ByteBuffer.allocate(16).putLong(player.getMostSignificantBits())
                .putLong(player.getLeastSignificantBits()).array());
            statement.setString(2, kit);
            statement.setLong(3, endsAt);
            statement.executeUpdate();
        }
    }

    /** A clock whose time is set by the test. */
    static final class HandClock extends Clock {

        private volatile Instant now;

        HandClock(Instant now) {
            this.now = now;
        }

        void set(Instant time) {
            now = time;
        }

        void advance(Duration time) {
            now = now.plus(time);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    }
}
