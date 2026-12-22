package so.alaz.glintwork.ce;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import org.jspecify.annotations.Nullable;

/** One file of Glintwork that the import reads and changes. */
public interface ImportFile {

    /** The name of the file as a report shows it, such as {@code groups.yml}. */
    String name();

    /**
     * The text of the file, or {@code null} when there is none.
     *
     * @throws CharacterCodingException when the file is not UTF-8 text
     */
    @Nullable String read() throws IOException;

    /**
     * Replaces the text {@code before} of the file with {@code after}.
     *
     * @return {@code false} when the file no longer holds {@code before}, and nothing was written
     */
    boolean write(String before, String after) throws IOException;
}
