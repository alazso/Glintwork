package so.alaz.glintwork.ce;

import java.io.IOException;
import java.util.Objects;
import org.jspecify.annotations.Nullable;

/**
 * A file of the import that several steps change in one run. A write changes only the text held here;
 * {@link #commit()} writes it to the file once. Not thread-safe.
 */
final class StagedFile implements ImportFile {

    private final ImportFile file;
    private @Nullable String original;
    private @Nullable String current;

    /** @param file the file the text is read from and committed to */
    StagedFile(ImportFile file) {
        this.file = Objects.requireNonNull(file, "file");
    }

    @Override
    public String name() {
        return file.name();
    }

    /** The text as the steps left it; the text of the file until a step wrote. {@code null} when there is no file. */
    @Override
    public @Nullable String read() throws IOException {
        if (current == null) {
            original = file.read();
            current = original;
        }
        return current;
    }

    /**
     * Holds {@code after} in place of {@code before}.
     *
     * @return {@code false}, and nothing held, when {@code before} is not the text held
     */
    @Override
    public boolean write(String before, String after) {
        if (current == null || !current.equals(before)) {
            return false;
        }
        current = Objects.requireNonNull(after, "after");
        return true;
    }

    /** Whether a step changed the text. */
    boolean changed() {
        return current != null && !current.equals(original);
    }

    /**
     * Writes the text held over the text first read.
     *
     * @return {@code true} when nothing changed or it was written; {@code false} when the file no longer holds the
     *     text first read
     * @throws IOException when the file cannot be written
     */
    boolean commit() throws IOException {
        String before = original;
        String after = current;
        if (before == null || after == null || after.equals(before)) {
            return true;
        }
        return file.write(before, after);
    }
}
