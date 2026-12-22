package so.alaz.glintwork.ce;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Sets one text of a language file and leaves every other byte as it was, comments and line endings included. It
 * changes a text only where the text is written on the line of its key, and keeps a comment that follows the text.
 */
final class LangEdit {

    private static final char MARK = '\uFEFF';
    private static final String UNSET = "|>[{&*!";

    private LangEdit() {
    }

    /**
     * {@code text} with the key {@code dottedKey} set to {@code value}. The key is set where the text writes it, be
     * it on one line at the left edge with its dots, or as three keys beneath each other, each key without quotes
     * and with its colon directly behind it. A key the text lacks is added as a line with its dots at the end.
     *
     * @param dottedKey three keys joined by dots, such as {@code enchant.viper.name}
     * @return empty when the text writes the value over several lines, as a list, as a block or with an anchor or a
     *     tag, when it holds the key in another writing than those two, when an indent holds a tab, when the text
     *     ends with a document end mark, or when a key is to be added to a text that is not YAML
     */
    static Optional<String> set(String text, String dottedKey, String value) {
        boolean marked = !text.isEmpty() && text.charAt(0) == MARK;
        TextLines lines = TextLines.of(marked ? text.substring(1) : text);
        List<Integer> found = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            if (lines.get(index).startsWith(dottedKey + ":")) {
                found.add(index);
            }
        }
        String[] keys = dottedKey.split("\\.");
        if (keys.length == 3) {
            Optional<List<Integer>> nested = nested(lines, keys);
            if (nested.isEmpty()) {
                return Optional.empty();
            }
            found.addAll(nested.get());
        }
        for (int index : found) {
            String line = lines.get(index);
            int colon = line.indexOf(':', TextLines.indent(line)) + 1;
            Optional<String> tail = tail(line.substring(colon));
            if (tail.isEmpty()) {
                return Optional.empty();
            }
            lines.set(index, line.substring(0, colon) + " " + quoted(value) + tail.get());
        }
        if (found.isEmpty()) {
            if (holds(marked ? text.substring(1) : text, dottedKey)) {
                return Optional.empty();
            }
            for (int index = lines.size() - 1; index >= 0; index--) {
                if (!lines.get(index).isBlank()) {
                    if (lines.get(index).stripTrailing().equals("...")) {
                        return Optional.empty();
                    }
                    break;
                }
            }
            lines.append(dottedKey + ": " + quoted(value));
        }
        return Optional.of((marked ? String.valueOf(MARK) : "") + lines.text());
    }

    /** Whether {@code text} holds {@code dottedKey} as YAML reads it, or is not YAML. */
    private static boolean holds(String text, String dottedKey) {
        YamlConfiguration yaml = new YamlConfiguration();
        try {
            yaml.loadFromString(text);
        } catch (InvalidConfigurationException failure) {
            return true;
        }
        return yaml.contains(dottedKey);
    }

    /**
     * The lines that write the last of {@code keys} beneath the other two, which may be none.
     *
     * @return empty when the text writes one of the two sections on one line or an indent holds a tab
     */
    private static Optional<List<Integer>> nested(TextLines lines, String[] keys) {
        List<Integer> found = new ArrayList<>();
        for (int root = 0; root < lines.size(); root++) {
            if (!TextLines.opens(lines.get(root), keys[0], 0)) {
                continue;
            }
            int end = TextLines.end(lines, root, 0);
            int first = TextLines.real(lines, root + 1, end);
            if (first < 0) {
                continue;
            }
            int childIndent = TextLines.indent(lines.get(first));
            for (int child = first; child < end; child++) {
                String line = lines.get(child);
                if (!TextLines.real(line)) {
                    continue;
                }
                if (line.substring(0, TextLines.indent(line)).indexOf('\t') >= 0) {
                    return Optional.empty();
                }
                if (TextLines.indent(line) != childIndent || !line.startsWith(keys[1] + ":", childIndent)) {
                    continue;
                }
                if (!TextLines.opens(line, keys[1], childIndent)) {
                    return Optional.empty();
                }
                int blockEnd = TextLines.end(lines, child, childIndent);
                int leaf = TextLines.real(lines, child + 1, blockEnd);
                if (leaf < 0) {
                    continue;
                }
                int leafIndent = TextLines.indent(lines.get(leaf));
                for (int index = leaf; index < blockEnd; index++) {
                    String inner = lines.get(index);
                    if (TextLines.real(inner) && TextLines.indent(inner) == leafIndent
                        && inner.startsWith(keys[2] + ":", leafIndent)) {
                        found.add(index);
                    }
                }
            }
        }
        return Optional.of(found);
    }

    /**
     * What follows the one text that {@code written}, the part of a line after the colon of its key, holds: nothing,
     * whitespace or a comment with the whitespace before it.
     *
     * @return empty when {@code written} holds no text on the line or more than one text and a comment
     */
    private static Optional<String> tail(String written) {
        int start = TextLines.indent(written);
        if (start == written.length() || written.charAt(start) == '#' || UNSET.indexOf(written.charAt(start)) >= 0) {
            return Optional.empty();
        }
        char quote = written.charAt(start);
        int end;
        if (quote == '"' || quote == '\'') {
            end = start + 1;
            boolean closed = false;
            while (end < written.length() && !closed) {
                char character = written.charAt(end);
                if (quote == '"' && character == '\\') {
                    end += 2;
                } else if (character != quote) {
                    end++;
                } else if (quote == '\'' && end + 1 < written.length() && written.charAt(end + 1) == quote) {
                    end += 2;
                } else {
                    closed = true;
                }
            }
            if (!closed) {
                return Optional.empty();
            }
            end++;
            String tail = written.substring(end);
            boolean comment = tail.strip().startsWith("#") && Character.isWhitespace(tail.charAt(0));
            return tail.isBlank() || comment ? Optional.of(tail) : Optional.empty();
        }
        end = written.length();
        for (int index = start + 1; index < written.length(); index++) {
            if (written.charAt(index) == '#' && Character.isWhitespace(written.charAt(index - 1))) {
                end = index;
                break;
            }
        }
        while (end > start && Character.isWhitespace(written.charAt(end - 1))) {
            end--;
        }
        return Optional.of(written.substring(end));
    }

    /** {@code value} as a YAML text in double quotes on one line. */
    static String quoted(String value) {
        StringBuilder quoted = new StringBuilder("\"");
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '\\' -> quoted.append("\\\\");
                case '"' -> quoted.append("\\\"");
                case '\n' -> quoted.append("\\n");
                case '\r' -> quoted.append("\\r");
                case '\t' -> quoted.append("\\t");
                default -> {
                    if (Character.isISOControl(character) || Character.isSurrogate(character)
                        && !paired(value, index) || character == '\u2028' || character == '\u2029'
                        || character == MARK) {
                        quoted.append(String.format("\\u%04X", (int) character));
                    } else {
                        quoted.append(character);
                    }
                }
            }
        }
        return quoted.append('"').toString();
    }

    private static boolean paired(String value, int index) {
        return Character.isHighSurrogate(value.charAt(index))
            ? index + 1 < value.length() && Character.isLowSurrogate(value.charAt(index + 1))
            : index > 0 && Character.isHighSurrogate(value.charAt(index - 1));
    }
}
