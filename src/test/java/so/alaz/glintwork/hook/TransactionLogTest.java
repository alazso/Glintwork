package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class TransactionLogTest {

    @TempDir
    Path folder;

    private final List<String> errors = new ArrayList<>();

    private TransactionLog log(Path file) {
        return new TransactionLog(file, Runnable::run, (source, error) -> errors.add(source));
    }

    @Test
    void aMissingFileReadsAsEmpty() {
        assertThat(log(folder.resolve(TransactionLog.FILE_NAME)).read()).isEmpty();
        assertThat(errors).isEmpty();
    }

    @Test
    void aLineIsAddedToTheEndOfTheFile() throws Exception {
        Path file = folder.resolve(TransactionLog.FILE_NAME);
        Files.writeString(file, "first\n");
        TransactionLog log = log(file);

        log.append("second");
        log.append("third");

        assertThat(log.read()).containsExactly("first", "second", "third");
        assertThat(Files.readString(file)).isEqualTo("first\nsecond\nthird\n");
    }

    @Test
    void aLineAfterAnUnfinishedLineStartsOnItsOwnLine() throws Exception {
        Path file = folder.resolve(TransactionLog.FILE_NAME);
        Files.writeString(file, "first\nsecond");
        TransactionLog log = log(file);

        log.append("third");
        log.append("fourth");

        assertThat(Files.readString(file)).isEqualTo("first\nsecond\nthird\nfourth\n");
        assertThat(errors).isEmpty();
    }

    @Test
    void anEmptyFileGetsNoEmptyLine() throws Exception {
        Path file = Files.createFile(folder.resolve(TransactionLog.FILE_NAME));

        log(file).append("first");

        assertThat(Files.readString(file)).isEqualTo("first\n");
    }

    @Test
    void bytesThatAreNotTextSpoilOnlyTheirOwnLine() throws Exception {
        Path file = folder.resolve(TransactionLog.FILE_NAME);
        String first = ReviewLine.open(entry("AAAAAA"));
        String second = ReviewLine.open(entry("BBBBBB"));
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        bytes.write((first + "\n").getBytes(StandardCharsets.UTF_8));
        bytes.write(new byte[] {'O', 'P', 'E', 'N', '\t', (byte) 0xC3, (byte) 0x28, (byte) 0xFF, '\n'});
        bytes.write((second + "\ncut short ").getBytes(StandardCharsets.UTF_8));
        bytes.write(0xC3);
        Files.write(file, bytes.toByteArray());
        TransactionLog log = log(file);

        List<String> lines = log.read();

        assertThat(errors).isEmpty();
        assertThat(lines).hasSize(4).contains(first, second);
        ReviewLine.Replay replay = ReviewLine.replay(lines);
        assertThat(replay.open()).containsExactly(entry("AAAAAA"), entry("BBBBBB"));
        assertThat(replay.unreadable()).isEqualTo(2);
        log.append(ReviewLine.open(entry("CCCCCC")));
        assertThat(ReviewLine.replay(log.read()).open()).hasSize(3);
    }

    private static ReviewEntry entry(String reference) {
        return new ReviewEntry(reference, Instant.parse("2026-03-04T12:00:00Z"), ExchangeOutcome.NEEDS_REVIEW,
            new UUID(1, 2), "Jos\u00e9", "shop", "money", "12.50", "give 1x book", "give: full");
    }

    @Test
    void theFirstLineCreatesTheFile() {
        TransactionLog log = log(folder.resolve(TransactionLog.FILE_NAME));

        log.append("first");

        assertThat(log.read()).containsExactly("first");
    }

    @Test
    void aFailedWriteOrReadIsReportedAndThrowsNothing() throws Exception {
        Path taken = Files.createDirectory(folder.resolve(TransactionLog.FILE_NAME));
        TransactionLog log = log(taken);

        log.append("lost");

        assertThat(errors).containsExactly("exchange:log");
        assertThat(log.read()).isEmpty();
        assertThat(errors).containsExactly("exchange:log", "exchange:log");
    }
}
