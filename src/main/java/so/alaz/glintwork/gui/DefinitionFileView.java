package so.alaz.glintwork.gui;

import java.util.Objects;

/**
 * What the page of one enchantment file shows.
 *
 * @param file the name of the file, as {@link so.alaz.glintwork.definition.DefinitionFile#file()} gives it
 * @param page the index of the page of its problems, counting from 0
 */
public record DefinitionFileView(String file, int page) {

    /** Checks that a file name is present. */
    public DefinitionFileView {
        Objects.requireNonNull(file, "file");
    }

    /** The same view on the page {@code index}. */
    public DefinitionFileView atPage(int index) {
        return new DefinitionFileView(file, index);
    }
}
