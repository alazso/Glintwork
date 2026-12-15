package so.alaz.glintwork.hook;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.List;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;

/**
 * The file {@code transactions.log}: UTF-8, one line for each listing and each resolution, only ever added to.
 * A read or a write that fails is reported as {@code exchange:log} and throws nothing.
 */
public final class TransactionLog {

    /** The name of the file in the folder of the plugin. */
    public static final String FILE_NAME = "transactions.log";

    private static final String SOURCE = "exchange:log";

    private final Path file;
    private final Executor writer;
    private final BiConsumer<String, Throwable> errors;
    private final Object lock = new Object();

    /**
     * @param file the file
     * @param writer runs each write
     * @param errors takes a failure with the name of its source
     */
    public TransactionLog(Path file, Executor writer, BiConsumer<String, Throwable> errors) {
        this.file = file;
        this.writer = writer;
        this.errors = errors;
    }

    /**
     * The lines of the file. None when the file is missing or cannot be read. Bytes that are not UTF-8 are read
     * as U+FFFD, in their own line only.
     */
    public List<String> read() {
        try {
            return new String(Files.readAllBytes(file), StandardCharsets.UTF_8).lines().toList();
        } catch (NoSuchFileException missing) {
            return List.of();
        } catch (IOException failure) {
            errors.accept(SOURCE, failure);
            return List.of();
        }
    }

    /**
     * Adds {@code line} to the end of the file, on the writer. The line starts on a line of its own, also when the
     * file does not end with a line feed.
     */
    public void append(String line) {
        writer.execute(() -> {
            synchronized (lock) {
                try {
                    Files.writeString(file, (endsMidLine() ? "\n" : "") + line + "\n", StandardCharsets.UTF_8,
                        StandardOpenOption.CREATE, StandardOpenOption.APPEND);
                } catch (IOException failure) {
                    errors.accept(SOURCE, failure);
                }
            }
        });
    }

    private boolean endsMidLine() throws IOException {
        try (FileChannel channel = FileChannel.open(file, StandardOpenOption.READ)) {
            long size = channel.size();
            if (size == 0) {
                return false;
            }
            ByteBuffer last = ByteBuffer.allocate(1);
            return channel.read(last, size - 1) == 1 && last.get(0) != '\n';
        } catch (NoSuchFileException missing) {
            return false;
        }
    }
}
