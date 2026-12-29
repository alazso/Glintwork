package so.alaz.glintwork.ce;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * Changes single lines of the text of a definition file and leaves every other byte as it was, comments and line
 * endings included. It changes a value only where the value is written on the line of its key, and keeps a comment
 * that follows the value.
 */
public final class DefinitionEdit {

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
    public static Optional<String> root(String text, String key, String value) {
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

    /**
     * {@code text} with the key {@code key} of each effect of the type {@code type} set to {@code value}. An effect
     * counts when it is an entry of a list written as a block, with {@code type} on the line of its dash or on a line
     * of its own. The value is set on the line of the key as {@link YamlEdit#replace} sets it; an effect that lacks
     * the key gets it on a new line after its type, indented as its keys are.
     *
     * @param value the new value as YAML writes it on one line
     * @return empty when the text holds no such effect, when one of them is not an entry of a block list, holds the
     *     key twice, in quotes or behind an indent with a tab, or holds its value in another form
     */
    static Optional<String> effect(String text, String type, String key, String value) {
        TextLines lines = TextLines.of(text);
        List<Integer> types = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            if (typeColumn(lines.get(index), type) >= 0) {
                types.add(index);
            }
        }
        if (types.isEmpty()) {
            return Optional.empty();
        }
        for (int at = types.size() - 1; at >= 0; at--) {
            if (!set(lines, types.get(at), typeColumn(lines.get(types.get(at)), type), key, value)) {
                return Optional.empty();
            }
        }
        return Optional.of(lines.text());
    }

    /**
     * Sets {@code key} of the effect whose type is on the line {@code typeLine}, with its keys at {@code column}.
     *
     * @return whether the key was set
     */
    private static boolean set(TextLines lines, int typeLine, int column, String key, String value) {
        int start = typeLine;
        if (!dash(lines.get(typeLine), column)) {
            start = -1;
            for (int index = typeLine - 1; index >= 0 && start < 0; index--) {
                String line = lines.get(index);
                if (!TextLines.real(line) || TextLines.indent(line) >= column) {
                    continue;
                }
                if (!dash(line, column)) {
                    return false;
                }
                start = index;
            }
            if (start < 0) {
                return false;
            }
        }
        int end = TextLines.end(lines, start, column - 1);
        int found = -1;
        for (int index = start; index < end; index++) {
            String line = lines.get(index);
            if (!TextLines.real(line)) {
                continue;
            }
            int own = TextLines.indent(line);
            if (line.substring(0, own).indexOf('\t') >= 0) {
                return false;
            }
            if (index != start && own != column) {
                continue;
            }
            if (line.startsWith("\"" + key + "\"", column) || line.startsWith("'" + key + "'", column)) {
                return false;
            }
            if (TextLines.colon(line, key, column) >= 0) {
                if (found >= 0) {
                    return false;
                }
                found = index;
            }
        }
        if (found < 0) {
            lines.addAfter(typeLine, " ".repeat(column) + key + ": " + value);
            return true;
        }
        Optional<String> line = YamlEdit.replace(lines, found, column, key, value);
        if (line.isEmpty()) {
            return false;
        }
        lines.set(found, line.get());
        return true;
    }

    /**
     * The column of the keys of the list entry whose key {@code type} on {@code line} names {@code type}, or -1 when
     * the line holds no such key.
     */
    private static int typeColumn(String line, String type) {
        int column = TextLines.indent(line);
        if (line.startsWith("-", column)) {
            int dash = column;
            column++;
            while (column < line.length() && line.charAt(column) == ' ') {
                column++;
            }
            if (column == dash + 1) {
                return -1;
            }
        }
        int colon = TextLines.colon(line, "type", column);
        if (colon < 0) {
            return -1;
        }
        String written = uncommented(line.substring(colon + 1)).strip();
        if (written.length() > 1 && (written.startsWith("'") && written.endsWith("'")
            || written.startsWith("\"") && written.endsWith("\""))) {
            written = written.substring(1, written.length() - 1);
        }
        return written.equals(type) ? column : -1;
    }

    /** Whether {@code line} opens a list entry with a dash and puts the first key of the entry at {@code column}. */
    private static boolean dash(String line, int column) {
        int indent = TextLines.indent(line);
        return indent + 1 < column && column < line.length() && line.charAt(indent) == '-'
            && line.substring(indent + 1, column).isBlank();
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
