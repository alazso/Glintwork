package so.alaz.glintwork.ce;

import java.util.regex.Pattern;

/** The heading a line of the import stands under in the report file. */
enum CeLineKind {

    /** A value the import writes. */
    IMPORTED("Imported:", "+"),
    /** A value that is not imported, with the key of Glintwork to set. */
    BY_HAND("Set by hand:", "-"),
    /** A value that another import writes once a file is fixed. */
    AGAIN("Fix, then import again:", "-"),
    /** A value that is not imported, without a key to set. */
    NOT_IMPORTED("Not imported:", "-"),
    /** A line that counts no value. */
    NOTE("Notes:", "!");

    private static final Pattern HAND = Pattern.compile("by hand|[.,:] (?:[Ss]et|To hide|To match|To use)\\b");

    private final String heading;
    private final String mark;

    CeLineKind(String heading, String mark) {
        this.heading = heading;
        this.mark = mark;
    }

    /** The heading as the report file shows it. */
    String heading() {
        return heading;
    }

    /** The sign in front of each line under the heading. */
    String mark() {
        return mark;
    }

    /**
     * Whether a skipped line or a warning names something to fix before the import can write a value: a file with
     * errors, a file that could not be read or written, or a value that another import writes.
     */
    static boolean open(String line) {
        return line.contains("mport again") || line.contains(" has errors") || line.contains(" could not be read");
    }

    /** The kind of a skipped line ({@code skipped} true) or of a warning, read from its wording. */
    static CeLineKind of(boolean skipped, String line) {
        if (line.contains("mport again")) {
            return AGAIN;
        }
        if (HAND.matcher(line).find()) {
            return BY_HAND;
        }
        return skipped ? NOT_IMPORTED : NOTE;
    }
}
