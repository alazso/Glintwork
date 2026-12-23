package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import org.apache.logging.log4j.Level;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.junit.jupiter.api.Test;

class PoolLogTest {

    private static final String CONFIGURATOR = "org.apache.logging.log4j.core.config.Configurator";

    @Test
    void theLoggerIsThePackageOfThePool() {
        assertThat(PoolLog.logger()).isEqualTo("com.zaxxer.hikari");
    }

    @Test
    void quietLeavesWarningsAndErrorsOfEveryPoolLogger() {
        assertThat(PoolLog.quiet()).isTrue();

        for (String name : new String[] {".HikariDataSource", ".pool.HikariPool", ".HikariConfig"}) {
            Logger logger = LogManager.getLogger(PoolLog.logger() + name);
            assertThat(logger.getLevel()).as(name).isEqualTo(Level.WARN);
            assertThat(logger.isInfoEnabled()).as(name).isFalse();
            assertThat(logger.isWarnEnabled()).as(name).isTrue();
            assertThat(logger.isErrorEnabled()).as(name).isTrue();
        }
    }

    @Test
    void quietLeavesOtherLoggersAlone() {
        Level before = LogManager.getLogger("so.alaz.glintwork.other").getLevel();

        PoolLog.quiet();

        assertThat(LogManager.getLogger("so.alaz.glintwork.other").getLevel()).isEqualTo(before);
        assertThat(LogManager.getLogger("com.zaxxer.hikarious").getLevel()).isEqualTo(before);
    }

    @Test
    void quietReturnsFalseWhereLog4jCoreIsMissing() throws Exception {
        Class<?> isolated = new WithoutLog4jCore(PoolLog.class.getClassLoader()).loadClass(PoolLog.class.getName());
        Method quiet = isolated.getDeclaredMethod("quiet");

        assertThat(isolated).isNotSameAs(PoolLog.class);
        assertThat(quiet.invoke(null)).isEqualTo(false);
    }

    /** Defines {@link PoolLog} itself and finds no {@code Configurator}; every other class comes from the parent. */
    private static final class WithoutLog4jCore extends ClassLoader {

        WithoutLog4jCore(ClassLoader parent) {
            super(parent);
        }

        @Override
        protected Class<?> loadClass(String name, boolean resolve) throws ClassNotFoundException {
            if (name.equals(CONFIGURATOR)) {
                throw new ClassNotFoundException(name);
            }
            if (!name.equals(PoolLog.class.getName())) {
                return super.loadClass(name, resolve);
            }
            synchronized (getClassLoadingLock(name)) {
                Class<?> loaded = findLoadedClass(name);
                return loaded != null ? loaded : define(name);
            }
        }

        private Class<?> define(String name) throws ClassNotFoundException {
            try (InputStream in = getParent().getResourceAsStream(name.replace('.', '/') + ".class")) {
                byte[] bytes = in.readAllBytes();
                return defineClass(name, bytes, 0, bytes.length);
            } catch (IOException e) {
                throw new ClassNotFoundException(name, e);
            }
        }
    }
}
