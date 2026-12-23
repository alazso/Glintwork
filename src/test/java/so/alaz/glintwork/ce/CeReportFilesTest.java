package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CeReportFilesTest {

    @TempDir
    Path data;
    private Instant now = Instant.parse("2026-12-22T15:30:00Z");
    private CeReportFiles files;

    private CeReportFiles files() {
        if (files == null) {
            files = new CeReportFiles(data, () -> now);
        }
        return files;
    }

    private List<String> names() throws IOException {
        try (Stream<Path> listed = Files.list(data.resolve("imports"))) {
            return listed.map(file -> file.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    void theFileIsNamedByKindAndUtcTime() throws IOException {
        Path preview = files().write(true, "first\n");
        Path apply = files().write(false, "second\n");

        assertThat(data.relativize(preview).toString().replace('\\', '/'))
            .isEqualTo("imports/crazyenchantments-20261222-153000-preview.txt");
        assertThat(apply.getFileName()).hasToString("crazyenchantments-20261222-153000-apply.txt");
        assertThat(Files.readString(preview)).isEqualTo("first\n");
        assertThat(Files.readString(apply)).isEqualTo("second\n");
    }

    @Test
    void aSecondFileOfTheSameSecondGetsANumberAndTheFirstIsKept() throws IOException {
        Path first = files().write(true, "first\n");
        Path second = files().write(true, "second\n");
        Path third = files().write(true, "third\n");

        assertThat(names()).containsExactly("crazyenchantments-20261222-153000-2-preview.txt",
            "crazyenchantments-20261222-153000-3-preview.txt", "crazyenchantments-20261222-153000-preview.txt");
        assertThat(Files.readString(first)).isEqualTo("first\n");
        assertThat(Files.readString(second)).isEqualTo("second\n");
        assertThat(Files.readString(third)).isEqualTo("third\n");
    }

    @Test
    void theFolderIsCreatedWhenItIsMissing() throws IOException {
        assertThat(data.resolve("imports")).doesNotExist();

        files().write(true, "text\n");

        assertThat(data.resolve("imports")).isDirectory();
    }

    @Test
    void onlyTheNewestTenPreviewsAreKept() throws IOException {
        for (int run = 0; run < 13; run++) {
            files().write(true, "run " + run + "\n");
            now = now.plusSeconds(run == 5 ? 0 : 1);
        }

        assertThat(names()).hasSize(10).doesNotContain("crazyenchantments-20261222-153000-preview.txt",
            "crazyenchantments-20261222-153001-preview.txt", "crazyenchantments-20261222-153002-preview.txt")
            .contains("crazyenchantments-20261222-153003-preview.txt",
                "crazyenchantments-20261222-153005-2-preview.txt", "crazyenchantments-20261222-153011-preview.txt");
    }

    @Test
    void onlyTheNewestTwentyAppliesAreKept() throws IOException {
        for (int run = 0; run < 22; run++) {
            files().write(false, "run " + run + "\n");
            now = now.plusSeconds(1);
        }

        assertThat(names()).hasSize(20).first().isEqualTo("crazyenchantments-20261222-153002-apply.txt");
        assertThat(names()).last().isEqualTo("crazyenchantments-20261222-153021-apply.txt");
    }

    @Test
    void aNumberedFileIsNewerThanTheFirstOfItsSecond() throws IOException {
        for (int run = 0; run < 11; run++) {
            files().write(true, "run " + run + "\n");
        }

        assertThat(names()).hasSize(10).doesNotContain("crazyenchantments-20261222-153000-preview.txt")
            .contains("crazyenchantments-20261222-153000-2-preview.txt",
                "crazyenchantments-20261222-153000-11-preview.txt");
    }

    @Test
    void previewsNeverPushOutAnApply() throws IOException {
        files().write(false, "apply\n");
        for (int run = 0; run < 15; run++) {
            now = now.plusSeconds(1);
            files().write(true, "run " + run + "\n");
        }

        assertThat(names()).hasSize(11).contains("crazyenchantments-20261222-153000-apply.txt");
    }

    @Test
    void aFileOfAnotherNameInTheFolderIsLeftAlone() throws IOException {
        Files.createDirectories(data.resolve("imports"));
        List<String> others = List.of("notes.txt", "crazyenchantments-20200101-000000-preview.txt.bak",
            "crazyenchantments-2020-preview.txt", "other-20200101-000000-preview.txt");
        for (String other : others) {
            Files.writeString(data.resolve("imports").resolve(other), "keep");
        }
        Files.createDirectories(data.resolve("imports/crazyenchantments-20200101-000000-preview.txt"));

        for (int run = 0; run < 12; run++) {
            now = now.plusSeconds(1);
            files().write(true, "run " + run + "\n");
        }

        assertThat(names()).hasSize(10 + others.size() + 1).containsAll(others)
            .contains("crazyenchantments-20200101-000000-preview.txt");
    }

    @Test
    void aFolderThatIsAFileFailsWithAnIOException() throws IOException {
        Files.writeString(data.resolve("imports"), "");

        assertThatThrownBy(() -> files().write(true, "text\n")).isInstanceOf(IOException.class);
        assertThat(Files.readString(data.resolve("imports"))).isEmpty();
    }

    @Test
    void aFileWithAnOlderTimeThanTheKeptOnesIsNotDeletedWhenItIsWritten() throws IOException {
        for (int run = 0; run < 10; run++) {
            files().write(true, "run " + run + "\n");
            now = now.plusSeconds(60);
        }
        now = Instant.parse("2026-12-22T13:40:00Z");

        Path written = files().write(true, "after the clock went back\n");

        assertThat(written.getFileName()).hasToString("crazyenchantments-20261222-134000-preview.txt");
        assertThat(Files.readString(written)).isEqualTo("after the clock went back\n");
        assertThat(names()).hasSize(10).contains("crazyenchantments-20261222-134000-preview.txt",
            "crazyenchantments-20261222-153900-preview.txt")
            .doesNotContain("crazyenchantments-20261222-153000-preview.txt");
    }
}
