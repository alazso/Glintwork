package so.alaz.glintwork.editor;

import java.util.Objects;

/**
 * The text of one definition file as it was read.
 *
 * @param file the name of the file in the {@code enchantments} folder
 * @param text the content of the file
 * @param revision the revision of the bytes read, as {@link so.alaz.taffy.config.AtomicWriter#revision} gives it
 */
public record DefinitionText(String file, String text, String revision) {

    /** Checks that every part is present. */
    public DefinitionText {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(text, "text");
        Objects.requireNonNull(revision, "revision");
    }
}
