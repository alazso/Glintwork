package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class CeMirrorTest {

    @TempDir
    Path plugins;

    private final List<IOException> failures = new ArrayList<>();

    private CeMirror detect() {
        return CeMirror.detect(plugins.resolve("Glintwork"), plugins.resolve("CrazyEnchantments"), failures::add);
    }

    @Test
    void aServerThatNeverHadCrazyEnchantmentsDoesNotMirrorAndWritesNoFile() {
        assertThat(detect().active()).isFalse();
        assertThat(plugins.resolve("Glintwork")).doesNotExist();
        assertThat(failures).isEmpty();
    }

    @Test
    void mirroringStartsWithTheFolderAndStaysOnWhenItIsGone() throws IOException {
        Files.createDirectories(plugins.resolve("CrazyEnchantments"));

        assertThat(detect().active()).isTrue();
        assertThat(plugins.resolve("Glintwork").resolve(CeMirror.FILE)).hasContent("mirror\n");

        Files.delete(plugins.resolve("CrazyEnchantments"));
        assertThat(detect().active()).isTrue();
    }

    @Test
    void aStoredModeThatIsNotMirrorStaysOffWhenTheFolderExists() throws IOException {
        Files.createDirectories(plugins.resolve("CrazyEnchantments"));
        Files.createDirectories(plugins.resolve("Glintwork"));
        Files.writeString(plugins.resolve("Glintwork").resolve(CeMirror.FILE), "finalized\n");

        assertThat(detect().active()).isFalse();
    }

    @Test
    void anEmptyFileCountsAsNoStoredMode() throws IOException {
        Files.createDirectories(plugins.resolve("CrazyEnchantments"));
        Files.createDirectories(plugins.resolve("Glintwork"));
        Files.writeString(plugins.resolve("Glintwork").resolve(CeMirror.FILE), "\n");

        assertThat(detect().active()).isTrue();
        assertThat(plugins.resolve("Glintwork").resolve(CeMirror.FILE)).hasContent("mirror\n");
    }

    @Test
    void aFileThatCannotBeReadKeepsMirroringOnAndIsReported() throws IOException {
        Files.createDirectories(plugins.resolve("Glintwork"));
        Files.write(plugins.resolve("Glintwork").resolve(CeMirror.FILE), new byte[] {(byte) 0xff, (byte) 0xfe});

        assertThat(detect().active()).isTrue();
        assertThat(failures).hasSize(1);
    }

    @Test
    void finishStoresFinalizedAndEndsMirroring() throws IOException {
        Files.createDirectories(plugins.resolve("CrazyEnchantments"));
        CeMirror mirror = detect();

        assertThat(mirror.finalized()).isFalse();
        assertThat(mirror.finish(failures::add)).isTrue();

        assertThat(mirror.active()).isFalse();
        assertThat(mirror.finalized()).isTrue();
        assertThat(plugins.resolve("Glintwork").resolve(CeMirror.FILE)).hasContent("finalized\n");
        assertThat(plugins.resolve("Glintwork").resolve(CeMirror.FILE + ".tmp")).doesNotExist();
        assertThat(failures).isEmpty();
    }

    @Test
    void aFinalizedServerStaysFinalizedAfterARestart() throws IOException {
        Files.createDirectories(plugins.resolve("CrazyEnchantments"));
        detect().finish(failures::add);
        Files.delete(plugins.resolve("CrazyEnchantments"));

        CeMirror restarted = detect();

        assertThat(restarted.finalized()).isTrue();
        assertThat(restarted.active()).isFalse();
    }

    @Test
    void aFinalizedServerStaysFinalizedWhenTheCrazyEnchantmentsFolderIsBack() throws IOException {
        detect().finish(failures::add);
        Files.createDirectories(plugins.resolve("CrazyEnchantments"));

        CeMirror restarted = detect();

        assertThat(restarted.finalized()).isTrue();
        assertThat(restarted.active()).isFalse();
        assertThat(plugins.resolve("Glintwork").resolve(CeMirror.FILE)).hasContent("finalized\n");
    }

    @Test
    void finishOnAServerThatNeverMirroredWorks() {
        CeMirror mirror = detect();

        assertThat(mirror.active()).isFalse();
        assertThat(mirror.finish(failures::add)).isTrue();

        assertThat(mirror.finalized()).isTrue();
        assertThat(plugins.resolve("Glintwork").resolve(CeMirror.FILE)).hasContent("finalized\n");
    }

    @Test
    void aMirroringServerIsNotFinalized() throws IOException {
        Files.createDirectories(plugins.resolve("CrazyEnchantments"));

        assertThat(detect().finalized()).isFalse();
        assertThat(detect().finalized()).isFalse();
    }

    @Test
    void aStateFileThatCannotBeWrittenChangesNothingAndIsReported() throws IOException {
        CeMirror mirror = detect();
        Path state = Files.createDirectories(plugins.resolve("Glintwork").resolve(CeMirror.FILE));
        Files.writeString(state.resolve("kept.txt"), "kept");

        assertThat(mirror.finish(failures::add)).isFalse();

        assertThat(mirror.finalized()).isFalse();
        assertThat(mirror.active()).isFalse();
        assertThat(failures).hasSize(1);
        assertThat(state.resolve("kept.txt")).hasContent("kept");
        assertThat(plugins.resolve("Glintwork").resolve(CeMirror.FILE + ".tmp")).doesNotExist();
    }
}
