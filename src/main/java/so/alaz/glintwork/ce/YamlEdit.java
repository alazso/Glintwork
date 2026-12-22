package so.alaz.glintwork.ce;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/** Sets the value of one key of a YAML text on the line of the key, and leaves every other byte as it was. */
final class YamlEdit {

    private static final String MARK = "\uFEFF";
    private static final int STEP = 2;
    private static final int TWICE = -2;

    private YamlEdit() {
    }

    /**
     * {@code text} with the key at {@code path} set to {@code value}. Each key of the path is looked for among the
     * lines of the block of the key before it. A key that has one plain or quoted scalar on its line, or one flow
     * map or list that closes on that line and holds no quote and no {@code #}, gets {@code value} in its place,
     * with one space after the colon and its comment kept. A key may have spaces or tabs before its colon. A key
     * its block lacks is added after the last line of that block, indented as the keys of the block are, with the
     * rest of the path beneath it, each key two spaces deeper than the one before.
     *
     * @param value the new value as YAML writes it on one line
     * @return empty when a key of the path before the last holds a value on its line, when a key is there twice or
     *     in quotes, when an indent on the way holds a tab, or when the key holds its value in another form, such
     *     as keys beneath it
     */
    static Optional<String> set(String text, List<String> path, String value) {
        boolean marked = text.startsWith(MARK);
        TextLines lines = TextLines.of(marked ? text.substring(1) : text);
        int from = 0;
        int to = lines.size();
        int parent = -1;
        for (int depth = 0; depth < path.size(); depth++) {
            String key = path.get(depth);
            boolean last = depth == path.size() - 1;
            int first = TextLines.real(lines, from, to);
            int indent = first < 0 ? (parent < 0 ? 0 : TextLines.indent(lines.get(parent)) + STEP)
                : TextLines.indent(lines.get(first));
            if (parent < 0 && indent != 0) {
                return Optional.empty();
            }
            int found = find(lines, from, to, indent, key);
            if (found == TWICE) {
                return Optional.empty();
            }
            if (found < 0) {
                List<String> added = new ArrayList<>();
                for (int rest = depth; rest < path.size(); rest++) {
                    added.add(" ".repeat(indent + (rest - depth) * STEP) + path.get(rest)
                        + (rest == path.size() - 1 ? ": " + value : ":"));
                }
                add(lines, from, to, parent, added);
                return Optional.of((marked ? MARK : "") + lines.text());
            }
            if (last) {
                Optional<String> line = replace(lines, found, indent, key, value);
                if (line.isEmpty()) {
                    return Optional.empty();
                }
                lines.set(found, line.get());
                return Optional.of((marked ? MARK : "") + lines.text());
            }
            String rest = lines.get(found).substring(TextLines.colon(lines.get(found), key, indent) + 1).strip();
            if (!rest.isEmpty() && !rest.startsWith("#")) {
                return Optional.empty();
            }
            parent = found;
            from = found + 1;
            to = TextLines.end(lines, found, indent);
        }
        return Optional.empty();
    }

    /**
     * The index of the line from {@code from} to before {@code to} that holds {@code key} at {@code indent}, -1
     * when none does, and {@link #TWICE} when two do, the key is in quotes or an indent holds a tab.
     */
    private static int find(TextLines lines, int from, int to, int indent, String key) {
        int found = -1;
        for (int index = from; index < to; index++) {
            String line = lines.get(index);
            if (!TextLines.real(line)) {
                continue;
            }
            int own = TextLines.indent(line);
            if (line.substring(0, own).indexOf('\t') >= 0) {
                return TWICE;
            }
            if (own != indent) {
                continue;
            }
            if (line.startsWith("\"" + key + "\"", indent) || line.startsWith("'" + key + "'", indent)) {
                return TWICE;
            }
            if (TextLines.colon(line, key, indent) >= 0) {
                if (found >= 0) {
                    return TWICE;
                }
                found = index;
            }
        }
        return found;
    }

    /** Puts {@code added} after the last line of the block from {@code from} to before {@code to}. */
    private static void add(TextLines lines, int from, int to, int parent, List<String> added) {
        int last = -1;
        for (int index = from; index < to; index++) {
            if (TextLines.real(lines.get(index))) {
                last = index;
            }
        }
        if (last < 0 && parent < 0) {
            added.forEach(lines::append);
        } else {
            for (String line : added.reversed()) {
                lines.addAfter(last < 0 ? parent : last, line);
            }
        }
    }

    /** The line at {@code index}, which holds {@code key} at {@code indent}, with {@code value} as its value. */
    private static Optional<String> replace(TextLines lines, int index, int indent, String key, String value) {
        String line = lines.get(index);
        int start = TextLines.colon(line, key, indent) + 1;
        int at = start;
        while (at < line.length() && Character.isWhitespace(line.charAt(at))) {
            at++;
        }
        if (at == line.length() || line.charAt(at) == '#' || "|>&*!".indexOf(line.charAt(at)) >= 0) {
            return Optional.empty();
        }
        int next = TextLines.real(lines, index + 1, lines.size());
        if (next >= 0 && TextLines.indent(lines.get(next)) > indent) {
            return Optional.empty();
        }
        int end = end(line, at);
        if (end < 0) {
            return Optional.empty();
        }
        String rest = line.substring(end);
        if (!rest.isBlank() && !(Character.isWhitespace(rest.charAt(0)) && rest.strip().startsWith("#"))) {
            return Optional.empty();
        }
        return Optional.of(line.substring(0, start) + " " + value + rest);
    }

    /** The index after the value that starts at {@code at} in {@code line}, or -1 when it does not end there. */
    private static int end(String line, int at) {
        char open = line.charAt(at);
        if (open == '{' || open == '[') {
            return flow(line, at);
        }
        if (open == '"' || open == '\'') {
            return quoted(line, at, open);
        }
        int end = line.length();
        for (int index = at + 1; index < line.length(); index++) {
            if (line.charAt(index) == '#' && Character.isWhitespace(line.charAt(index - 1))) {
                end = index;
                break;
            }
        }
        while (end > at && Character.isWhitespace(line.charAt(end - 1))) {
            end--;
        }
        return end;
    }

    private static int flow(String line, int at) {
        int depth = 0;
        for (int index = at; index < line.length(); index++) {
            char letter = line.charAt(index);
            if (letter == '"' || letter == '\'' || letter == '#') {
                return -1;
            }
            if (letter == '{' || letter == '[') {
                depth++;
            } else if ((letter == '}' || letter == ']') && --depth == 0) {
                return index + 1;
            }
        }
        return -1;
    }

    private static int quoted(String line, int at, char quote) {
        for (int index = at + 1; index < line.length(); index++) {
            char letter = line.charAt(index);
            if (quote == '"' && letter == '\\') {
                index++;
            } else if (letter == quote) {
                if (quote == '\'' && index + 1 < line.length() && line.charAt(index + 1) == '\'') {
                    index++;
                } else {
                    return index + 1;
                }
            }
        }
        return -1;
    }
}
