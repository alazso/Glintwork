package so.alaz.glintwork.engine;

import java.util.regex.Pattern;

/** The form of every id in definition files: enchantments, groups, categories and engine types. */
public final class Ids {

    /** The accepted form, as it follows {@code expected} in a message. */
    public static final String EXPECTED = "lowercase letters, digits and underscores, starting with a letter";

    private static final Pattern FORM = Pattern.compile("[a-z][a-z0-9_]{0,63}");

    private Ids() {
    }

    /** Whether {@code id} starts with a lowercase letter and holds at most 64 lowercase letters, digits and underscores. */
    public static boolean valid(String id) {
        return FORM.matcher(id).matches();
    }
}
