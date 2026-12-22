package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import org.junit.jupiter.api.Test;

class StagedFileTest {

    private final MemoryFile file = new MemoryFile("groups.yml", "a: 1\n");
    private final StagedFile staged = new StagedFile(file);

    @Test
    void aWriteChangesOnlyTheTextHeld() throws IOException {
        assertThat(staged.name()).isEqualTo("groups.yml");
        assertThat(staged.read()).isEqualTo("a: 1\n");
        assertThat(staged.changed()).isFalse();

        assertThat(staged.write("a: 1\n", "a: 2\n")).isTrue();

        assertThat(staged.changed()).isTrue();
        assertThat(staged.read()).isEqualTo("a: 2\n");
        assertThat(file.text).isEqualTo("a: 1\n");
        assertThat(file.writes).isZero();
        assertThat(file.reads).isEqualTo(1);
    }

    @Test
    void theSecondStepReadsWhatTheFirstWrote() throws IOException {
        String first = staged.read();
        staged.write(first, first + "b: 2\n");

        String second = staged.read();
        assertThat(second).isEqualTo("a: 1\nb: 2\n");
        assertThat(staged.write(second, second + "c: 3\n")).isTrue();

        assertThat(staged.read()).isEqualTo("a: 1\nb: 2\nc: 3\n");
    }

    @Test
    void aWriteWithAnotherBeforeIsRefused() throws IOException {
        assertThat(staged.write("a: 1\n", "a: 2\n")).isFalse();
        staged.read();

        assertThat(staged.write("a: 9\n", "a: 2\n")).isFalse();

        assertThat(staged.read()).isEqualTo("a: 1\n");
        assertThat(staged.changed()).isFalse();
    }

    @Test
    void commitWritesOnceOverTheTextFirstRead() throws IOException {
        staged.write(staged.read(), "a: 2\n");
        staged.write(staged.read(), "a: 3\n");

        assertThat(staged.commit()).isTrue();

        assertThat(file.text).isEqualTo("a: 3\n");
        assertThat(file.writes).isEqualTo(1);
    }

    @Test
    void commitWithoutAChangeWritesNothing() throws IOException {
        assertThat(staged.commit()).isTrue();
        staged.read();
        staged.write("a: 1\n", "a: 2\n");
        staged.write("a: 2\n", "a: 1\n");

        assertThat(staged.commit()).isTrue();

        assertThat(file.writes).isZero();
    }

    @Test
    void commitFailsWhenTheFileChanged() throws IOException {
        staged.write(staged.read(), "a: 2\n");
        file.text = "a: 7\n";

        assertThat(staged.commit()).isFalse();

        assertThat(file.text).isEqualTo("a: 7\n");
        assertThat(staged.changed()).isTrue();
    }

    @Test
    void aMissingFileReadsAsNull() throws IOException {
        StagedFile missing = new StagedFile(new MemoryFile("groups.yml", null));

        assertThat(missing.read()).isNull();
        assertThat(missing.changed()).isFalse();
        assertThat(missing.write("", "a: 1\n")).isFalse();
        assertThat(missing.commit()).isTrue();
    }
}
