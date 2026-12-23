package so.alaz.glintwork.ce;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

/**
 * Sets one text or one list of texts of a language file and leaves every other byte as it was, comments and line
 * endings included. It changes a text only where the text is written on the line of its key or of its list item,
 * and keeps a comment that follows the text.
 */
final class LangEdit {

    private static final char MARK = '\uFEFF';
    private static final String UNSET = "|>[{&*!";
    private static final String ITEM = "- ";

    private LangEdit() {
    }

    /**
     * {@code text} with the key {@code dottedKey} set to {@code value}. The key is set where the text writes it, be
     * it on one line at the left edge with its dots, or as keys beneath each other, each key without quotes and
     * with its colon directly behind it. A key the text lacks is added as a line with its dots at the end.
     *
     * @param dottedKey keys joined by dots, such as {@code enchant.viper.name}
     * @return empty when the text writes the value over several lines, as a list, as a block or with an anchor or a
     *     tag, when it holds the key in another writing than those two, when an indent holds a tab, when the text
     *     ends with a document end mark, or when a key is to be added to a text that is not YAML
     */
    static Optional<String> set(String text, String dottedKey, String value) {
        boolean marked = !text.isEmpty() && text.charAt(0) == MARK;
        String body = marked ? text.substring(1) : text;
        TextLines lines = TextLines.of(body);
        Optional<List<Integer>> found = find(lines, dottedKey);
        if (found.isEmpty()) {
            return Optional.empty();
        }
        for (int index : found.get()) {
            String line = lines.get(index);
            int colon = line.indexOf(':', TextLines.indent(line)) + 1;
            Optional<String> tail = tail(line.substring(colon));
            if (tail.isEmpty()) {
                return Optional.empty();
            }
            lines.set(index, line.substring(0, colon) + " " + quoted(value) + tail.get());
        }
        if (found.get().isEmpty()) {
            if (!addable(body, lines, dottedKey)) {
                return Optional.empty();
            }
            lines.append(dottedKey + ": " + quoted(value));
        }
        return Optional.of((marked ? String.valueOf(MARK) : "") + lines.text());
    }

    /**
     * {@code text} with the key {@code dottedKey} set to the list {@code values}. The key is found as {@link #set}
     * finds it. Its list is changed where each item is one text on a line of its own beneath the key: an item
     * keeps its line and the comment behind it, further values follow the last item, and items beyond the values
     * are dropped. A key the text lacks is added at the end with its dots and one item line for each value.
     *
     * @param values the texts of the list, at least one
     * @return empty when the text writes the key more than once, with a value on its line or without an item
     *     beneath it, when an item is no single text on its line, when an indent holds a tab, when the text ends
     *     with a document end mark, or when a key is to be added to a text that is not YAML
     */
    static Optional<String> setLines(String text, String dottedKey, List<String> values) {
        boolean marked = !text.isEmpty() && text.charAt(0) == MARK;
        String body = marked ? text.substring(1) : text;
        TextLines lines = TextLines.of(body);
        Optional<List<Integer>> found = find(lines, dottedKey);
        if (values.isEmpty() || found.isEmpty() || found.get().size() > 1) {
            return Optional.empty();
        }
        if (found.get().isEmpty()) {
            if (!addable(body, lines, dottedKey)) {
                return Optional.empty();
            }
            lines.append(dottedKey + ":");
            values.forEach(value -> lines.append("  " + ITEM + quoted(value)));
            return Optional.of((marked ? String.valueOf(MARK) : "") + lines.text());
        }
        int key = found.get().getFirst();
        String opening = lines.get(key);
        int indent = TextLines.indent(opening);
        String behind = opening.substring(opening.indexOf(':', indent) + 1).strip();
        if (!behind.isEmpty() && !behind.startsWith("#")) {
            return Optional.empty();
        }
        Optional<List<Integer>> items = items(lines, key + 1, TextLines.end(lines, key, indent));
        if (items.isEmpty() || items.get().isEmpty()) {
            return Optional.empty();
        }
        List<Integer> held = items.get();
        String lead = lines.get(held.getFirst()).substring(0, TextLines.indent(lines.get(held.getFirst()))) + ITEM;
        for (int index = 0; index < Math.min(held.size(), values.size()); index++) {
            String line = lines.get(held.get(index));
            lines.set(held.get(index), lead + quoted(values.get(index)) + tail(line.substring(lead.length()))
                .orElseThrow());
        }
        for (int index = held.size() - 1; index >= values.size(); index--) {
            lines.remove(held.get(index));
        }
        int last = held.get(Math.min(held.size(), values.size()) - 1);
        for (int index = held.size(); index < values.size(); index++) {
            lines.addAfter(last++, lead + quoted(values.get(index)));
        }
        return Optional.of((marked ? String.valueOf(MARK) : "") + lines.text());
    }

    /**
     * The item lines of the block list in the lines from {@code from} to before {@code to}.
     *
     * @return empty when a line of the block that holds more than a comment is no item of one text at the indent
     *     of the first, or when an indent holds a tab
     */
    private static Optional<List<Integer>> items(TextLines lines, int from, int to) {
        List<Integer> items = new ArrayList<>();
        int first = TextLines.real(lines, from, to);
        if (first < 0) {
            return Optional.of(items);
        }
        int indent = TextLines.indent(lines.get(first));
        for (int index = first; index < to; index++) {
            String line = lines.get(index);
            if (!TextLines.real(line)) {
                continue;
            }
            if (TextLines.indent(line) != indent || line.substring(0, indent).indexOf('\t') >= 0
                || !line.startsWith(ITEM, indent)) {
                return Optional.empty();
            }
            String written = line.substring(indent + ITEM.length());
            Optional<String> tail = tail(written);
            if (tail.isEmpty()) {
                return Optional.empty();
            }
            String scalar = written.substring(0, written.length() - tail.get().length()).strip();
            boolean quoted = scalar.startsWith("\"") || scalar.startsWith("'");
            if (!quoted && (scalar.equals("-") || scalar.startsWith(ITEM) || scalar.startsWith("? ")
                || scalar.contains(": ") || scalar.endsWith(":"))) {
                return Optional.empty();
            }
            items.add(index);
        }
        return Optional.of(items);
    }

    /**
     * The lines that write {@code dottedKey}, which may be none: those at the left edge with its dots, and those
     * that write its last key beneath the others.
     *
     * @return empty when the text writes a section of the key on one line or an indent holds a tab
     */
    private static Optional<List<Integer>> find(TextLines lines, String dottedKey) {
        List<Integer> found = new ArrayList<>();
        for (int index = 0; index < lines.size(); index++) {
            if (lines.get(index).startsWith(dottedKey + ":")) {
                found.add(index);
            }
        }
        String[] keys = dottedKey.split("\\.");
        if (keys.length > 1 && !nested(lines, keys, 0, 0, lines.size(), found)) {
            return Optional.empty();
        }
        return Optional.of(found);
    }

    /** Whether the key {@code dottedKey}, which no line of {@code lines} writes, can follow the text {@code body}. */
    private static boolean addable(String body, TextLines lines, String dottedKey) {
        if (holds(body, dottedKey)) {
            return false;
        }
        for (int index = lines.size() - 1; index >= 0; index--) {
            if (!lines.get(index).isBlank()) {
                return !lines.get(index).stripTrailing().equals("...");
            }
        }
        return true;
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
     * Adds to {@code found} the lines from {@code from} to before {@code to} that write the last of {@code keys}
     * beneath the keys before it, where the lines hold the key {@code keys[depth]}.
     *
     * @return {@code false} when the text writes a section beneath the first key on one line or an indent beneath
     *     it holds a tab
     */
    private static boolean nested(TextLines lines, String[] keys, int depth, int from, int to, List<Integer> found) {
        int first = TextLines.real(lines, from, to);
        if (first < 0) {
            return true;
        }
        int indent = depth == 0 ? 0 : TextLines.indent(lines.get(first));
        for (int index = first; index < to; index++) {
            String line = lines.get(index);
            if (!TextLines.real(line)) {
                continue;
            }
            if (depth > 0 && line.substring(0, TextLines.indent(line)).indexOf('\t') >= 0) {
                return false;
            }
            if (TextLines.indent(line) != indent || !line.startsWith(keys[depth] + ":", indent)) {
                continue;
            }
            if (depth == keys.length - 1) {
                found.add(index);
            } else if (TextLines.opens(line, keys[depth], indent)) {
                if (!nested(lines, keys, depth + 1, index + 1, TextLines.end(lines, index, indent), found)) {
                    return false;
                }
            } else if (depth > 0) {
                return false;
            }
        }
        return true;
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
