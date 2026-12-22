package so.alaz.glintwork.ce;

import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Changes single lines of the text of a definition file and leaves every other byte as it was, comments and line
 * endings included. It changes a value only where the value is written on the line of its key, and keeps a comment
 * that follows the value.
 */
final class DefinitionEdit {

    private static final Pattern BEHAVIOUR = Pattern.compile("^(triggers|passive|mechanic):.*");
    private static final Pattern CHANCE = Pattern.compile("^(\\s+(?:-\\s+)?)chance:.*");

    private DefinitionEdit() {
    }

    /**
     * {@code text} with the root key {@code key} set to {@code value}. A key the text lacks is added on a line of its
     * own before the first of {@code triggers}, {@code passive} and {@code mechanic}.
     *
     * @return empty when the value of the key is written over several lines, or when the text lacks the key and has
     *     none of the three keys to add it before
     */
    static Optional<String> root(String text, String key, String value) {
        TextLines lines = TextLines.of(text);
        String start = key + ":";
        int behaviour = -1;
        for (int index = 0; index < lines.size(); index++) {
            String line = lines.get(index);
            if (line.startsWith(start)) {
                String written = uncommented(line.substring(start.length())).strip();
                if (written.isEmpty() || written.equals("|") || written.equals(">")
                    || (written.startsWith("[") && !written.endsWith("]"))) {
                    return Optional.empty();
                }
                lines.set(index, start + " " + value + comment(line.substring(start.length())));
                return Optional.of(lines.text());
            }
            if (behaviour < 0 && BEHAVIOUR.matcher(line).matches()) {
                behaviour = index;
            }
        }
        if (behaviour < 0) {
            return Optional.empty();
        }
        lines.add(behaviour, start + " " + value);
        return Optional.of(lines.text());
    }

    /**
     * {@code text} with the one {@code chance} of its trigger entries set to {@code value}.
     *
     * @return empty when the text holds no such line or several, or when the value is written over several lines
     */
    static Optional<String> chance(String text, String value) {
        TextLines lines = TextLines.of(text);
        int found = -1;
        for (int index = 0; index < lines.size(); index++) {
            if (CHANCE.matcher(lines.get(index)).matches()) {
                if (found >= 0) {
                    return Optional.empty();
                }
                found = index;
            }
        }
        if (found < 0) {
            return Optional.empty();
        }
        String line = lines.get(found);
        int colon = line.indexOf("chance:") + "chance:".length();
        String written = uncommented(line.substring(colon)).strip();
        if (written.isEmpty() || (written.startsWith("{") && !written.endsWith("}"))) {
            return Optional.empty();
        }
        lines.set(found, line.substring(0, colon) + " " + value + comment(line.substring(colon)));
        return Optional.of(lines.text());
    }

    /** {@code value} without a comment that follows it. */
    private static String uncommented(String value) {
        return value.substring(0, value.length() - comment(value).length());
    }

    /** The comment that follows {@code value} with the space before it, or an empty text. */
    private static String comment(String value) {
        int space = value.indexOf(" #");
        int tab = value.indexOf("\t#");
        int start = space < 0 ? tab : tab < 0 ? space : Math.min(space, tab);
        if (start < 0) {
            return "";
        }
        while (start > 0 && Character.isWhitespace(value.charAt(start - 1))) {
            start--;
        }
        return value.substring(start);
    }
}
