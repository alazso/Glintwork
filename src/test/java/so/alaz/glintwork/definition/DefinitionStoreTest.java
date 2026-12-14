package so.alaz.glintwork.definition;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class DefinitionStoreTest {

    @TempDir
    Path folder;

    private final List<String> log = new ArrayList<>();
    private Logger logger;

    @BeforeEach
    void captureTheLog() {
        logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                log.add(record.getLevel() + " " + record.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
    }

    private DefinitionStore store() throws Exception {
        return DefinitionStore.load(new DefinitionLoader(folder, Fixtures.parser(), logger), logger);
    }

    private void write(String id, String text) throws Exception {
        Files.writeString(folder.resolve(id + ".yml"), text);
    }

    @Test
    void startsWithTheFilesThatLoadAndLogsTheOthers() throws Exception {
        write("stormguard", Fixtures.VALID);
        write("typo", Fixtures.minimal("").replace("type: heal", "type: hael"));
        write("lonely", Fixtures.minimal("conflicts: [nowhere]\n"));

        DefinitionStore store = store();

        assertThat(store.get().ids()).containsExactly("stormguard");
        assertThat(log).containsExactly(
            "SEVERE typo.yml: triggers[0].effects[0].type is \"hael\", which is not an effect; use heal.",
            "SEVERE lonely.yml: conflicts lists nowhere, which is not an enchantment that loaded;"
                + " use the id of an enchantment that loads, or remove it.",
            "INFO Loaded 1 enchantment; 2 files have errors and were not loaded.");
    }

    @Test
    void keepsTheSnapshotInEffectWhenAReloadFindsAnError() throws Exception {
        write("stormguard", Fixtures.VALID);
        DefinitionStore store = store();
        EnchantmentRegistry running = store.get();
        log.clear();

        write("extra", Fixtures.minimal(""));
        write("stormguard", Fixtures.VALID.replace("max-level: 3", "max-level: three"));

        assertThat(store.reload()).isFalse();
        assertThat(store.get()).isSameAs(running);
        assertThat(store.get().ids()).containsExactly("stormguard");
        assertThat(log).hasSize(2);
        assertThat(log.getFirst()).startsWith("SEVERE stormguard.yml: max-level is \"three\"");
        assertThat(log.get(1)).startsWith("WARNING The reload failed, so the settings in effect stay active")
            .endsWith("1 enchantment file has errors, listed above");
    }

    @Test
    void putsAReloadWithoutErrorsInEffect() throws Exception {
        write("stormguard", Fixtures.VALID);
        DefinitionStore store = store();
        log.clear();

        write("extra", Fixtures.minimal(""));

        assertThat(store.reload()).isTrue();
        assertThat(store.get().ids()).containsExactly("extra", "stormguard");
        assertThat(log).containsExactly("INFO Loaded 2 enchantments.");
    }

    @Test
    void startsEmptyWithoutFiles() throws Exception {
        assertThat(store().get().size()).isZero();
        assertThat(log).containsExactly("INFO Loaded 0 enchantments.");
    }
}
