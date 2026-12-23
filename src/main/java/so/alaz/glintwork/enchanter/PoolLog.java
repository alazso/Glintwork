package so.alaz.glintwork.enchanter;

import com.zaxxer.hikari.HikariDataSource;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.core.config.Configurator;

/**
 * The log level of the connection pool. HikariCP writes a line at {@code INFO} for each pool that starts, gets its
 * first connection and stops; {@link #quiet} keeps those out of the server log and lets warnings and errors
 * through.
 */
public final class PoolLog {

    private PoolLog() {
    }

    /**
     * The name every logger of HikariCP starts with: the package HikariCP has in the jar this class is loaded
     * from.
     *
     * @return the logger name
     */
    static String logger() {
        return HikariDataSource.class.getPackageName();
    }

    /**
     * Sets the level of the loggers of HikariCP to {@code WARN} in the Log4j configuration of the server. The
     * level stays until the server stops. Never throws: on a server without Log4j Core the level stays as it is.
     *
     * @return whether the level was set
     */
    public static boolean quiet() {
        try {
            Configurator.setLevel(logger(), Level.WARN);
            return true;
        } catch (LinkageError | RuntimeException unavailable) {
            return false;
        }
    }
}
