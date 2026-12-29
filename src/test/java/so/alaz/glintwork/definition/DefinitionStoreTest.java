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

        assertThat(store.get().ids()).containsExactly("lonely", "stormguard");
        assertThat(log).containsExactly(
            "SEVERE typo.yml: triggers[0].effects[0].type is \"hael\", which is not an effect; use heal.",
            "WARNING lonely.yml: conflicts lists nowhere, which is not an enchantment that loaded, so the conflict"
                + " does not apply; use the id of an enchantment that loads, or remove it.",
            "INFO Loaded 2 enchantments; 1 file has errors and was not loaded.");
    }

    @Test
    void aReloadWithABrokenFilePutsTheOtherFilesInEffect() throws Exception {
        write("stormguard", Fixtures.VALID);
        write("lifesteal", Fixtures.minimal(""));
        DefinitionStore store = store();
        EnchantmentDefinition running = store.get().find("stormguard").orElseThrow();
        log.clear();

        write("extra", Fixtures.minimal(""));
        write("lifesteal", Fixtures.minimal("").replace("max-level: 1", "max-level: 4"));
        write("stormguard", Fixtures.VALID.replace("max-level: 3", "max-level: three"));

        assertThat(store.reload()).isFalse();
        assertThat(store.get().ids()).containsExactly("extra", "lifesteal", "stormguard");
        assertThat(store.get().find("lifesteal").orElseThrow().maxLevel()).isEqualTo(4);
        assertThat(store.get().find("stormguard").orElseThrow()).isSameAs(running);
        assertThat(log).hasSize(2);
        assertThat(log.getFirst()).startsWith("SEVERE stormguard.yml: max-level is \"three\"");
        assertThat(log.get(1)).isEqualTo(
            "INFO Loaded 3 enchantments; 1 file has errors and keeps what was in effect before.");
    }

    @Test
    void aReloadLeavesOutABrokenFileThatWasNotInEffect() throws Exception {
        write("stormguard", Fixtures.VALID);
        DefinitionStore store = store();
        log.clear();

        write("typo", Fixtures.minimal("").replace("type: heal", "type: hael"));
        write("stormguard", Fixtures.VALID.replace("max-level: 3", "max-level: three"));

        assertThat(store.reload()).isFalse();
        assertThat(store.get().ids()).containsExactly("stormguard");
        assertThat(log).last().isEqualTo("INFO Loaded 1 enchantment; 2 files have errors:"
            + " 1 keeps what was in effect before, 1 was not loaded.");
    }

    @Test
    void aReloadAfterTheBrokenFileIsMendedAnswersTrue() throws Exception {
        write("stormguard", Fixtures.VALID);
        DefinitionStore store = store();
        write("stormguard", Fixtures.VALID.replace("max-level: 3", "max-level: three"));
        store.reload();

        write("stormguard", Fixtures.VALID.replace("max-level: 3", "max-level: 2"));

        assertThat(store.reload()).isTrue();
        assertThat(store.get().find("stormguard").orElseThrow().maxLevel()).isEqualTo(2);
    }

    @Test
    void aReloadDropsAnEnchantmentWhoseFileIsGone() throws Exception {
        write("stormguard", Fixtures.VALID);
        write("extra", Fixtures.minimal(""));
        DefinitionStore store = store();

        Files.delete(folder.resolve("extra.yml"));

        assertThat(store.reload()).isTrue();
        assertThat(store.get().ids()).containsExactly("stormguard");
    }

    @Test
    void theLastLoadHoldsTheSnapshotInEffectAndWhatItMadeOfEachFile() throws Exception {
        write("stormguard", Fixtures.VALID);
        write("extra", Fixtures.minimal(""));
        DefinitionStore store = store();
        DefinitionLoader.Result first = store.last();

        write("extra", Fixtures.minimal("").replace("max-level: 1", "max-level: none"));
        Files.delete(folder.resolve("stormguard.yml"));
        assertThat(store.reload()).isFalse();

        assertThat(first.files()).extracting(DefinitionFile::state)
            .containsExactly(DefinitionFile.State.ACTIVE, DefinitionFile.State.ACTIVE);
        assertThat(store.last()).isNotSameAs(first);
        assertThat(store.last().registry()).isSameAs(store.get());
        assertThat(store.last().files()).extracting(DefinitionFile::file, DefinitionFile::state).containsExactly(
            org.assertj.core.groups.Tuple.tuple("extra.yml", DefinitionFile.State.KEPT),
            org.assertj.core.groups.Tuple.tuple("stormguard.yml", DefinitionFile.State.REMOVED));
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
