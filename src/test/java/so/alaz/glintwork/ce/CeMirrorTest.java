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
}
