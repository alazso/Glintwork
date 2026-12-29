package so.alaz.glintwork.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeFalse;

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

        assertThat(result.registry().ids()).containsExactly("lonely", "stormguard");
        assertThat(result.registry().find("lonely").orElseThrow().conflicts()).isEmpty();
        assertThat(result.failedFiles()).isEqualTo(1);
        assertThat(result.lines()).containsExactly(
            "typo.yml: triggers[0].effects[0].type is \"hael\", which is not an effect; use heal.",
            "lonely.yml: warning: conflicts lists nowhere, which is not an enchantment that loaded, so the conflict"
                + " does not apply; use the id of an enchantment that loads, or remove it.");
        assertThat(result.lines(ConfigProblem.Severity.ERROR)).singleElement().asString().startsWith("typo.yml");
        assertThat(result.lines(ConfigProblem.Severity.WARNING)).singleElement().asString().startsWith("lonely.yml");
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
    void loadsAFileWhoseConflictDidNotLoadWithoutThatConflict() throws Exception {
        write("a", Fixtures.minimal("conflicts: [b]\n"));
        write("b", Fixtures.minimal("conflicts: [c, d]\n"));
        write("c", Fixtures.minimal("").replace("max-level: 1", "max-level: none"));
        write("d", Fixtures.minimal(""));

        DefinitionLoader.Result result = loader().load();

        assertThat(result.registry().ids()).containsExactly("a", "b", "d");
        assertThat(result.registry().conflict("a", "b")).isTrue();
        assertThat(result.registry().conflictsOf("b")).containsExactlyInAnyOrder("a", "d");
        assertThat(result.failedFiles()).isEqualTo(1);
        assertThat(result.lines()).hasSize(2)
            .anySatisfy(line -> assertThat(line).startsWith("c.yml: max-level"))
            .anySatisfy(line -> assertThat(line)
                .startsWith("b.yml: warning: conflicts lists c, which is not an enchantment"));
        assertThat(result.problems()).filteredOn(problem -> "b.yml".equals(problem.file()))
            .extracting(ConfigProblem::severity).containsExactly(ConfigProblem.Severity.WARNING);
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
    void keepsAnEarlierDefinitionWithoutAConflictThatIsGone() throws Exception {
        write("first", Fixtures.minimal("conflicts: [second]\n"));
        write("second", Fixtures.minimal(""));
        EnchantmentRegistry previous = loader().load().registry();

        write("first", Fixtures.minimal("").replace("max-level: 1", "max-level: none"));
        Files.delete(folder.resolve("second.yml"));

        DefinitionLoader.Result result = loader().load(previous);

        assertThat(result.registry().ids()).containsExactly("first");
        assertThat(result.registry().find("first").orElseThrow().conflicts()).isEmpty();
        assertThat(result.kept()).containsExactly("first");
        assertThat(result.failedFiles()).isEqualTo(1);
        assertThat(result.lines()).singleElement().asString().startsWith("first.yml: max-level");
    }

    @Test
    void loadsTheNewDefinitionOfAFileWhoseNewConflictDidNotLoad() throws Exception {
        write("first", Fixtures.minimal(""));
        EnchantmentRegistry previous = loader().load().registry();

        write("first", Fixtures.minimal("conflicts: [nowhere]\n").replace("max-level: 1", "max-level: 2"));

        DefinitionLoader.Result result = loader().load(previous);

        assertThat(result.registry().find("first").orElseThrow().maxLevel()).isEqualTo(2);
        assertThat(result.kept()).isEmpty();
        assertThat(result.failedFiles()).isZero();
        assertThat(result.lines()).singleElement().asString().startsWith("first.yml: warning: conflicts lists nowhere");
    }

    @Test
    void doesNotReadAFileOfANewerLayout() throws Exception {
        write("future", Fixtures.minimal("").replace("config-version: 1", "config-version: 2"));

        DefinitionLoader.Result result = loader().load();

        assertThat(result.registry().size()).isZero();
        assertThat(result.lines()).singleElement().asString().contains("newer than the version 1");
    }

    @Test
    void eachFileSaysWhatTheLoadMadeOfItInTheOrderOfTheNamesWithoutRegardToCase() throws Exception {
        write("kept", Fixtures.minimal(""));
        write("gone", Fixtures.minimal(""));
        EnchantmentRegistry previous = loader().load().registry();
        Files.delete(folder.resolve("gone.yml"));
        write("active", Fixtures.minimal(""));
        write("Bad", Fixtures.minimal(""));
        write("off", Fixtures.minimal("enabled: false\n"));
        write("kept", "max-level: [1\n");
        write("new", Fixtures.minimal("").replace("max-level: 1", "max-level: none"));
        write("lonely", Fixtures.minimal("conflicts: [nowhere]\n"));
        Files.writeString(folder.resolve("other.yaml"), Fixtures.minimal(""));

        DefinitionLoader.Result result = loader().load(previous);

        assertThat(result.files()).extracting(DefinitionFile::file, DefinitionFile::state).containsExactly(
            org.assertj.core.groups.Tuple.tuple("active.yml", DefinitionFile.State.ACTIVE),
            org.assertj.core.groups.Tuple.tuple("Bad.yml", DefinitionFile.State.LEFT_OUT),
            org.assertj.core.groups.Tuple.tuple("gone.yml", DefinitionFile.State.REMOVED),
            org.assertj.core.groups.Tuple.tuple("kept.yml", DefinitionFile.State.KEPT),
            org.assertj.core.groups.Tuple.tuple("lonely.yml", DefinitionFile.State.ACTIVE),
            org.assertj.core.groups.Tuple.tuple("new.yml", DefinitionFile.State.LEFT_OUT),
            org.assertj.core.groups.Tuple.tuple("off.yml", DefinitionFile.State.SWITCHED_OFF),
            org.assertj.core.groups.Tuple.tuple("other.yaml", DefinitionFile.State.LEFT_OUT));
        assertThat(file(result, "kept.yml").definition()).isSameAs(previous.find("kept").orElseThrow());
        assertThat(file(result, "gone.yml").definition()).isSameAs(previous.find("gone").orElseThrow());
        assertThat(file(result, "new.yml").definition()).isNull();
        assertThat(file(result, "off.yml").definition().enabled()).isFalse();
        assertThat(file(result, "active.yml").problems()).isEmpty();
        assertThat(file(result, "gone.yml").problems()).isEmpty();
        assertThat(file(result, "lonely.yml").problems()).singleElement().satisfies(problem -> {
            assertThat(problem.severity()).isEqualTo(ConfigProblem.Severity.WARNING);
            assertThat(problem.text()).startsWith("conflicts lists nowhere");
        });
        assertThat(file(result, "new.yml").problems()).singleElement().satisfies(problem -> {
            assertThat(problem.severity()).isEqualTo(ConfigProblem.Severity.ERROR);
            assertThat(problem.text()).startsWith("max-level ");
        });
        assertThat(file(result, "kept.yml").problems()).singleElement().extracting(DefinitionFile.Problem::text)
            .asString().startsWith("kept.yml is not valid YAML");
        assertThat(file(result, "other.yaml").problems()).extracting(DefinitionFile.Problem::text)
            .containsExactly("rename it to other.yml to have it read");
    }

    @Test
    void theProblemsOfAFileAreThoseValidateShowsForItWithoutItsName() throws Exception {
        write("typo", Fixtures.minimal("").replace("type: heal", "type: hael").replace("max-level: 1",
            "max-level: none"));

        DefinitionLoader.Result result = loader().load();

        assertThat(result.files()).singleElement().satisfies(file -> {
            assertThat(file.state()).isEqualTo(DefinitionFile.State.LEFT_OUT);
            assertThat(file.problems()).extracting(problem -> "typo.yml: " + problem.text())
                .containsExactlyElementsOf(result.lines());
        });
    }

    @Test
    void ofTwoFilesOfOneIdTheLastReadThatLoadsIsInEffectAndAnotherThatLoadsIsAnError() throws Exception {
        write("probe", "");
        assumeFalse(Files.exists(folder.resolve("probe.YML")), "the file system ignores the case of file names");
        Files.delete(folder.resolve("probe.yml"));
        Files.writeString(folder.resolve("viper.YML"), Fixtures.minimal(""));
        write("viper", Fixtures.minimal("enabled: false\n"));
        Files.writeString(folder.resolve("glow.YML"), Fixtures.minimal("").replace("max-level: 1", "max-level: none"));
        write("glow", Fixtures.minimal(""));
        Files.writeString(folder.resolve("lonely.YML"), Fixtures.minimal("conflicts: [nowhere]\n"));
        write("lonely", Fixtures.minimal("").replace("max-level: 1", "max-level: none"));

        DefinitionLoader.Result result = loader().load();

        assertThat(result.files()).extracting(DefinitionFile::file, DefinitionFile::state).containsExactly(
            org.assertj.core.groups.Tuple.tuple("glow.YML", DefinitionFile.State.LEFT_OUT),
            org.assertj.core.groups.Tuple.tuple("glow.yml", DefinitionFile.State.ACTIVE),
            org.assertj.core.groups.Tuple.tuple("lonely.YML", DefinitionFile.State.ACTIVE),
            org.assertj.core.groups.Tuple.tuple("lonely.yml", DefinitionFile.State.LEFT_OUT),
            org.assertj.core.groups.Tuple.tuple("viper.YML", DefinitionFile.State.LEFT_OUT),
            org.assertj.core.groups.Tuple.tuple("viper.yml", DefinitionFile.State.SWITCHED_OFF));
        assertThat(result.registry().find("viper").orElseThrow().enabled()).isFalse();
        assertThat(result.failedFiles()).isEqualTo(3);
        assertThat(file(result, "glow.yml").problems()).isEmpty();
        assertThat(file(result, "glow.YML").problems()).extracting(DefinitionFile.Problem::text).singleElement()
            .asString().startsWith("max-level ");
        assertThat(file(result, "lonely.YML").problems()).extracting(DefinitionFile.Problem::text).singleElement()
            .asString().startsWith("conflicts lists nowhere");
        assertThat(result.lines()).contains("viper.YML: viper.yml gives the same id and is read after this file, so"
            + " this file is not in effect; remove one of the two files, or rename this one.");
        assertThat(result.lines()).filteredOn(line -> line.contains("conflicts lists nowhere"))
            .singleElement().asString().startsWith("lonely.YML: warning: ");
    }

    @Test
    void aFileWhoseNameIsNoIdIsLeftOutWithItsProblem() throws Exception {
        write("_shot", Fixtures.minimal(""));

        DefinitionLoader.Result result = loader().load();

        assertThat(result.files()).singleElement().satisfies(file -> {
            assertThat(file.file()).isEqualTo("_shot.yml");
            assertThat(file.state()).isEqualTo(DefinitionFile.State.LEFT_OUT);
            assertThat(file.problems()).extracting(DefinitionFile.Problem::text).singleElement().asString()
                .startsWith("the file name without .yml is the id of the enchantment");
        });
    }

    private static DefinitionFile file(DefinitionLoader.Result result, String name) {
        return result.files().stream().filter(file -> file.file().equals(name)).findFirst().orElseThrow();
    }

    @Test
    void givesAnEmptySnapshotForAFolderThatDoesNotExist() throws Exception {
        Logger logger = Logger.getAnonymousLogger();
        DefinitionLoader.Result result =
            new DefinitionLoader(folder.resolve("missing"), Fixtures.parser(), logger).load();

        assertThat(result.registry().size()).isZero();
        assertThat(result.lines()).isEmpty();
        assertThat(result.failedFiles()).isZero();
        assertThat(result.files()).isEmpty();
    }
}
