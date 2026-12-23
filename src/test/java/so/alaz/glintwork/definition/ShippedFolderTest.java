package so.alaz.glintwork.definition;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ShippedFolderTest {

    private static final Map<String, String> JAR = Map.of("things/index.txt", "one.yml\n\n  two.yml  \nghost.yml\n",
        "things/one.yml", "first\n", "things/two.yml", "second\n");

    @TempDir
    Path data;

    private Path folder;
    private final ShippedFolder shipped = new ShippedFolder("things/", "received-things.txt",
        List.of("# What this server received.", "# Each is written once."));

    @BeforeEach
    void makeTheFolder() throws Exception {
        folder = Files.createDirectories(data.resolve("things"));
    }

    private static InputStream jar(String name) {
        String text = JAR.get(name);
        return text == null ? null : new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void theFirstWriteCopiesEachFileOfTheIndexAndRecordsIt() throws Exception {
        assertThat(shipped.write(data, folder, ShippedFolderTest::jar)).containsExactly("one.yml", "two.yml");

        assertThat(Files.readString(folder.resolve("one.yml"))).isEqualTo("first\n");
        assertThat(Files.readString(folder.resolve("two.yml"))).isEqualTo("second\n");
        assertThat(folder.resolve("ghost.yml")).doesNotExist();
        assertThat(Files.readAllLines(data.resolve("received-things.txt"))).containsExactly(
            "# What this server received.", "# Each is written once.", "one.yml", "two.yml");
    }

    @Test
    void aFileIsWrittenOnceSoADeletedFileStaysDeleted() throws Exception {
        shipped.write(data, folder, ShippedFolderTest::jar);
        Files.delete(folder.resolve("one.yml"));
        Files.writeString(folder.resolve("two.yml"), "changed\n");

        assertThat(shipped.write(data, folder, ShippedFolderTest::jar)).isEmpty();

        assertThat(folder.resolve("one.yml")).doesNotExist();
        assertThat(Files.readString(folder.resolve("two.yml"))).isEqualTo("changed\n");
    }

    @Test
    void anExistingFileIsNeverReplacedAndIsRecorded() throws Exception {
        Files.writeString(folder.resolve("one.yml"), "my own\n");

        assertThat(shipped.write(data, folder, ShippedFolderTest::jar)).containsExactly("two.yml");

        assertThat(Files.readString(folder.resolve("one.yml"))).isEqualTo("my own\n");
        assertThat(ShippedFolder.names(data.resolve("received-things.txt"))).containsExactly("one.yml", "two.yml");
    }

    @Test
    void aLineRemovedFromTheRecordBringsItsFileBack() throws Exception {
        shipped.write(data, folder, ShippedFolderTest::jar);
        Files.delete(folder.resolve("one.yml"));
        Files.write(data.resolve("received-things.txt"), List.of("# kept", "", "two.yml"));

        assertThat(shipped.write(data, folder, ShippedFolderTest::jar)).containsExactly("one.yml");
        assertThat(folder.resolve("one.yml")).exists();
    }

    @Test
    void theNamesWrittenAreHandedOverBeforeTheRecordIsSaved() throws Exception {
        List<String> seen = new ArrayList<>();

        shipped.write(data, folder, ShippedFolderTest::jar, written -> {
            seen.addAll(written);
            assertThat(data.resolve("received-things.txt")).doesNotExist();
            assertThat(folder.resolve("two.yml")).exists();
        });

        assertThat(seen).containsExactly("one.yml", "two.yml");
    }

    @Test
    void aJarWithoutAnIndexWritesNothing() throws Exception {
        ShippedFolder other = new ShippedFolder("nothing/", "received-nothing.txt", List.of());

        assertThat(other.write(data, folder, ShippedFolderTest::jar)).isEmpty();
        assertThat(other.index(ShippedFolderTest::jar)).isEmpty();
        assertThat(data.resolve("received-nothing.txt")).doesNotExist();
    }

    @Test
    void theIndexListsItsNamesInOrderWithoutEmptyLines() throws Exception {
        assertThat(shipped.index(ShippedFolderTest::jar)).containsExactly("one.yml", "two.yml", "ghost.yml");
    }

    @Test
    void aRecordThatIsNoFileHoldsNoName() throws Exception {
        assertThat(ShippedFolder.names(data.resolve("absent.txt"))).isEmpty();
    }
}
