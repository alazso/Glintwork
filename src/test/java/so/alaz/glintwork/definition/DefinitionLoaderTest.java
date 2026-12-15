package so.alaz.glintwork.definition;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.logging.Logger;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.taffy.config.ConfigProblem;

class DefinitionLoaderTest {

    @TempDir
    Path folder;

    private DefinitionLoader loader() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        return new DefinitionLoader(folder, Fixtures.parser(), logger);
    }

    private void write(String id, String text) throws Exception {
        Files.writeString(folder.resolve(id + ".yml"), text);
    }

    @Test
    void loadsTheValidFileAndReportsTheOthersWithFileAndPath() throws Exception {
        write("stormguard", Fixtures.VALID);
        write("typo", Fixtures.minimal("").replace("type: heal", "type: hael"));
        write("lonely", Fixtures.minimal("conflicts: [nowhere]\n"));

        DefinitionLoader.Result result = loader().load();

        assertThat(result.registry().ids()).containsExactly("stormguard");
        assertThat(result.failedFiles()).isEqualTo(2);
        assertThat(result.lines()).containsExactly(
            "typo.yml: triggers[0].effects[0].type is \"hael\", which is not an effect; use heal.",
            "lonely.yml: conflicts lists nowhere, which is not an enchantment that loaded;"
                + " use the id of an enchantment that loads, or remove it.");
        assertThat(result.problems())
            .filteredOn(problem -> problem.path() != null)
            .extracting(ConfigProblem::file, ConfigProblem::path)
            .containsExactly(
                org.assertj.core.groups.Tuple.tuple("typo.yml", "triggers[0].effects[0].type"),
                org.assertj.core.groups.Tuple.tuple("lonely.yml", "conflicts"));
    }

    @Test
    void appliesAConflictInBothDirections() throws Exception {
        write("first", Fixtures.minimal("conflicts: [second]\n"));
        write("second", Fixtures.minimal(""));

        EnchantmentRegistry registry = loader().load().registry();

        assertThat(registry.conflict("first", "second")).isTrue();
        assertThat(registry.conflict("second", "first")).isTrue();
        assertThat(registry.conflictsOf("second")).containsExactly("first");
    }

    @Test
    void leavesOutAFileWhoseConflictDidNotLoad() throws Exception {
        write("a", Fixtures.minimal("conflicts: [b]\n"));
        write("b", Fixtures.minimal("conflicts: [c]\n"));
        write("c", Fixtures.minimal("").replace("max-level: 1", "max-level: none"));
        write("d", Fixtures.minimal(""));

        DefinitionLoader.Result result = loader().load();

        assertThat(result.registry().ids()).containsExactly("d");
        assertThat(result.failedFiles()).isEqualTo(3);
        assertThat(result.lines()).hasSize(3).anySatisfy(line -> assertThat(line).startsWith("a.yml: conflicts lists b"));
    }

    @Test
    void reportsAFileThatIsNotYamlOnce() throws Exception {
        write("broken", "max-level: [1\n");
        Files.writeString(folder.resolve("other.yaml"), Fixtures.minimal(""));

        DefinitionLoader.Result result = loader().load();

        assertThat(result.registry().size()).isZero();
        assertThat(result.failedFiles()).isEqualTo(2);
        assertThat(result.lines()).hasSize(2)
            .anySatisfy(line -> assertThat(line).contains("broken.yml"))
            .anySatisfy(line -> assertThat(line).isEqualTo("other.yaml: rename it to other.yml to have it read"));
    }

    @Test
    void reportsAFileNameThatIsNotAnIdOnce() throws Exception {
        write("_shot", Fixtures.minimal(""));

        DefinitionLoader.Result result = loader().load();

        assertThat(result.failedFiles()).isEqualTo(1);
        assertThat(result.lines()).singleElement().asString()
            .startsWith("_shot.yml: the file name without .yml is the id of the enchantment")
            .endsWith("such as sticky_shot.yml; rename the file.");
    }

    @Test
    void keepsTheEarlierDefinitionOfAFileWithAnError() throws Exception {
        write("first", Fixtures.minimal(""));
        write("second", Fixtures.minimal(""));
        EnchantmentRegistry previous = loader().load().registry();

        write("first", Fixtures.minimal("").replace("max-level: 1", "max-level: none"));
        write("second", Fixtures.minimal("conflicts: [first]\n"));
        write("third", Fixtures.minimal("").replace("max-level: 1", "max-level: none"));

        DefinitionLoader.Result result = loader().load(previous);

        assertThat(result.registry().ids()).containsExactly("first", "second");
        assertThat(result.registry().find("first").orElseThrow()).isSameAs(previous.find("first").orElseThrow());
        assertThat(result.registry().conflict("first", "second")).isTrue();
        assertThat(result.kept()).containsExactly("first");
        assertThat(result.failedFiles()).isEqualTo(2);
        assertThat(result.lines()).hasSize(2)
            .anySatisfy(line -> assertThat(line).startsWith("first.yml: max-level"))
            .anySatisfy(line -> assertThat(line).startsWith("third.yml: max-level"));
    }

    @Test
    void doesNotKeepAnEarlierDefinitionWhoseConflictIsGone() throws Exception {
        write("first", Fixtures.minimal("conflicts: [second]\n"));
        write("second", Fixtures.minimal(""));
        EnchantmentRegistry previous = loader().load().registry();

        write("first", Fixtures.minimal("").replace("max-level: 1", "max-level: none"));
        Files.delete(folder.resolve("second.yml"));

        DefinitionLoader.Result result = loader().load(previous);

        assertThat(result.registry().size()).isZero();
        assertThat(result.kept()).isEmpty();
        assertThat(result.failedFiles()).isEqualTo(1);
        assertThat(result.lines()).singleElement().asString().startsWith("first.yml: max-level");
    }

    @Test
    void keepsTheEarlierDefinitionOfAFileWhoseNewConflictDidNotLoad() throws Exception {
        write("first", Fixtures.minimal(""));
        EnchantmentRegistry previous = loader().load().registry();

        write("first", Fixtures.minimal("conflicts: [nowhere]\n"));

        DefinitionLoader.Result result = loader().load(previous);

        assertThat(result.registry().find("first").orElseThrow()).isSameAs(previous.find("first").orElseThrow());
        assertThat(result.kept()).containsExactly("first");
        assertThat(result.failedFiles()).isEqualTo(1);
        assertThat(result.lines()).singleElement().asString().startsWith("first.yml: conflicts lists nowhere");
    }

    @Test
    void doesNotReadAFileOfANewerLayout() throws Exception {
        write("future", Fixtures.minimal("").replace("config-version: 1", "config-version: 2"));

        DefinitionLoader.Result result = loader().load();

        assertThat(result.registry().size()).isZero();
        assertThat(result.lines()).singleElement().asString().contains("newer than the version 1");
    }

    @Test
    void givesAnEmptySnapshotForAFolderThatDoesNotExist() throws Exception {
        Logger logger = Logger.getAnonymousLogger();
        DefinitionLoader.Result result =
            new DefinitionLoader(folder.resolve("missing"), Fixtures.parser(), logger).load();

        assertThat(result.registry().size()).isZero();
        assertThat(result.lines()).isEmpty();
        assertThat(result.failedFiles()).isZero();
    }
}
