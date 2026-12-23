package so.alaz.glintwork.ce;

import java.util.Objects;
import so.alaz.taffy.platform.ImportReport;

/**
 * What the import says about one file of CrazyEnchantments.
 *
 * @param file the name of the file, such as {@code config.yml}
 * @param present whether the file is in the folder of CrazyEnchantments
 * @param lines the counts and lines of the file
 * @param nothing the sentence a report shows for a file that is there and has no line
 */
public record CeSection(String file, boolean present, ImportReport lines, String nothing) {

    /** The sentence of a file without a line, unless the file has its own. */
    static final String NOTHING = "Nothing to report.";

    public CeSection {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(lines, "lines");
        Objects.requireNonNull(nothing, "nothing");
    }
}
