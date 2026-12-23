package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.attribute.FileTime;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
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
            files = new CeReportFiles(data, ZoneOffset.UTC);
        }
        return files;
    }

    private Path write(boolean dryRun, String text) throws IOException {
        return files().write(dryRun, now, text);
    }

    /** Writes a preview with {@code folder} at {@code now}, which is also the time the file system gives the file. */
    private void writtenAtNow(CeReportFiles folder) throws IOException {
        Files.setLastModifiedTime(folder.write(true, now, "text\n"), FileTime.from(now));
    }

    private List<String> names() throws IOException {
        try (Stream<Path> listed = Files.list(data.resolve("imports"))) {
            return listed.map(file -> file.getFileName().toString()).sorted().toList();
        }
    }

    @Test
    void theFileIsNamedByKindAndTheTimeOfTheServer() throws IOException {
        Path preview = write(true, "first\n");
        Path apply = write(false, "second\n");

        assertThat(data.relativize(preview).toString().replace('\\', '/'))
            .isEqualTo("imports/crazyenchantments-20261222-153000-preview.txt");
        assertThat(apply.getFileName()).hasToString("crazyenchantments-20261222-153000-apply.txt");
        assertThat(Files.readString(preview)).isEqualTo("first\n");
        assertThat(Files.readString(apply)).isEqualTo("second\n");
    }

    @Test
    void theNameUsesTheZoneOfTheServer() throws IOException {
        now = Instant.parse("2026-12-23T05:26:32Z");
        files = new CeReportFiles(data, ZoneId.of("America/Los_Angeles"));

        assertThat(write(true, "text\n").getFileName())
            .hasToString("crazyenchantments-20261222-212632-preview.txt");
    }

    @Test
    void aSecondFileOfTheSameSecondGetsANumberAndTheFirstIsKept() throws IOException {
        Path first = write(true, "first\n");
        Path second = write(true, "second\n");
        Path third = write(true, "third\n");

        assertThat(names()).containsExactly("crazyenchantments-20261222-153000-2-preview.txt",
            "crazyenchantments-20261222-153000-3-preview.txt", "crazyenchantments-20261222-153000-preview.txt");
        assertThat(Files.readString(first)).isEqualTo("first\n");
        assertThat(Files.readString(second)).isEqualTo("second\n");
        assertThat(Files.readString(third)).isEqualTo("third\n");
    }

    @Test
    void theFolderIsCreatedWhenItIsMissing() throws IOException {
        assertThat(data.resolve("imports")).doesNotExist();

        write(true, "text\n");

        assertThat(data.resolve("imports")).isDirectory();
    }

    @Test
    void onlyTheNewestTenPreviewsAreKept() throws IOException {
        for (int run = 0; run < 13; run++) {
            write(true, "run " + run + "\n");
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
            write(false, "run " + run + "\n");
            now = now.plusSeconds(1);
        }

        assertThat(names()).hasSize(20).first().isEqualTo("crazyenchantments-20261222-153002-apply.txt");
        assertThat(names()).last().isEqualTo("crazyenchantments-20261222-153021-apply.txt");
    }

    @Test
    void aNumberedFileIsNewerThanTheFirstOfItsSecond() throws IOException {
        for (int run = 0; run < 11; run++) {
            write(true, "run " + run + "\n");
        }

        assertThat(names()).hasSize(10).doesNotContain("crazyenchantments-20261222-153000-preview.txt")
            .contains("crazyenchantments-20261222-153000-2-preview.txt",
                "crazyenchantments-20261222-153000-11-preview.txt");
    }

    @Test
    void previewsNeverPushOutAnApply() throws IOException {
        write(false, "apply\n");
        for (int run = 0; run < 15; run++) {
            now = now.plusSeconds(1);
            write(true, "run " + run + "\n");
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
            write(true, "run " + run + "\n");
        }

        assertThat(names()).hasSize(10 + others.size() + 1).containsAll(others)
            .contains("crazyenchantments-20200101-000000-preview.txt");
    }

    @Test
    void aFolderThatIsAFileFailsWithAnIOException() throws IOException {
        Files.writeString(data.resolve("imports"), "");

        assertThatThrownBy(() -> write(true, "text\n")).isInstanceOf(IOException.class);
        assertThat(Files.readString(data.resolve("imports"))).isEmpty();
    }

    @Test
    void aFileWithAnOlderTimeThanTheKeptOnesIsNotDeletedWhenItIsWritten() throws IOException {
        for (int run = 0; run < 10; run++) {
            write(true, "run " + run + "\n");
            now = now.plusSeconds(60);
        }
        now = Instant.parse("2026-12-22T13:40:00Z");

        Path written = write(true, "after the clock went back\n");

        assertThat(written.getFileName()).hasToString("crazyenchantments-20261222-134000-preview.txt");
        assertThat(Files.readString(written)).isEqualTo("after the clock went back\n");
        assertThat(names()).hasSize(10).contains("crazyenchantments-20261222-134000-preview.txt",
            "crazyenchantments-20261222-153900-preview.txt")
            .doesNotContain("crazyenchantments-20261222-153000-preview.txt");
    }

    @Test
    void theReportsWrittenLastAreKeptWhenTheClocksGoBackAnHour() throws IOException {
        CeReportFiles losAngeles = new CeReportFiles(data, ZoneId.of("America/Los_Angeles"));
        now = Instant.parse("2026-11-01T08:50:00Z");
        writtenAtNow(losAngeles);
        now = Instant.parse("2026-11-01T09:00:00Z");
        for (int run = 0; run < 10; run++) {
            writtenAtNow(losAngeles);
            now = now.plusSeconds(60);
        }

        assertThat(names()).hasSize(10).doesNotContain("crazyenchantments-20261101-015000-preview.txt")
            .contains("crazyenchantments-20261101-010000-preview.txt", "crazyenchantments-20261101-010900-preview.txt");
    }

    @Test
    void aReportNamedInUtcBeforeTheUpdateIsOlderThanTheReportsWrittenAfterIt() throws IOException {
        CeReportFiles utc = new CeReportFiles(data, ZoneOffset.UTC);
        now = Instant.parse("2026-12-23T00:00:00Z");
        for (int run = 0; run < 10; run++) {
            writtenAtNow(utc);
            now = now.plusSeconds(600);
        }
        CeReportFiles losAngeles = new CeReportFiles(data, ZoneId.of("America/Los_Angeles"));

        writtenAtNow(losAngeles);
        now = now.plusSeconds(60);
        writtenAtNow(losAngeles);

        assertThat(names()).hasSize(10).contains("crazyenchantments-20261222-174000-preview.txt",
            "crazyenchantments-20261222-174100-preview.txt", "crazyenchantments-20261223-002000-preview.txt",
            "crazyenchantments-20261223-013000-preview.txt").doesNotContain(
            "crazyenchantments-20261223-000000-preview.txt", "crazyenchantments-20261223-001000-preview.txt");
    }
}
