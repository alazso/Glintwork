package so.alaz.glintwork.ce;

import java.util.ArrayList;
import java.util.List;

/** The lines of a text, which keeps the line ending of each. */
final class TextLines {

    private final List<String> lines = new ArrayList<>();
    private final List<String> endings = new ArrayList<>();
    private final String ending;

    private TextLines(String ending) {
        this.ending = ending;
    }

    static TextLines of(String text) {
        TextLines lines = new TextLines(text.contains("\r\n") ? "\r\n" : "\n");
        int from = 0;
        while (from < text.length()) {
            int end = text.indexOf('\n', from);
            if (end < 0) {
                lines.lines.add(text.substring(from));
                lines.endings.add("");
                break;
            }
            boolean carriage = end > from && text.charAt(end - 1) == '\r';
            lines.lines.add(text.substring(from, carriage ? end - 1 : end));
            lines.endings.add(carriage ? "\r\n" : "\n");
            from = end + 1;
        }
        return lines;
    }

    int size() {
        return lines.size();
    }

    String get(int index) {
        return lines.get(index);
    }

    void set(int index, String line) {
        lines.set(index, line);
    }

    /** Puts {@code line} before the line at {@code index}, with the line ending of the text. */
    void add(int index, String line) {
        lines.add(index, line);
        endings.add(index, ending);
    }

    /**
     * Puts {@code line} after the line at {@code index}. The new line takes the line ending of that line, which
     * takes the line ending of the text when it had none.
     */
    void addAfter(int index, String line) {
        String own = endings.get(index);
        if (own.isEmpty()) {
            endings.set(index, ending);
        }
        lines.add(index + 1, line);
        endings.add(index + 1, own);
    }

    /** Puts {@code line} after the last line, which gets the line ending of the text when it has none. */
    void append(String line) {
        if (!endings.isEmpty() && endings.getLast().isEmpty()) {
            endings.set(endings.size() - 1, ending);
        }
        lines.add(line);
        endings.add(ending);
    }

    /**
     * Drops the line at {@code index} with its line ending. The line before it loses its line ending when the
     * dropped line was the last and had none.
     */
    void remove(int index) {
        lines.remove(index);
        String own = endings.remove(index);
        if (own.isEmpty() && index > 0 && index == lines.size()) {
            endings.set(index - 1, "");
        }
    }

    String text() {
        StringBuilder text = new StringBuilder();
        for (int index = 0; index < lines.size(); index++) {
            text.append(lines.get(index)).append(endings.get(index));
        }
        return text.toString();
    }

    /** Whether {@code line} is the key {@code key} at {@code indent} with no value on its line. */
    static boolean opens(String line, String key, int indent) {
        if (indent(line) != indent || !line.startsWith(key + ":", indent)) {
            return false;
        }
        String rest = line.substring(indent + key.length() + 1).strip();
        return rest.isEmpty() || rest.startsWith("#");
    }

    /**
     * The index of the colon of the key {@code key} that {@code line} holds at {@code indent}, or -1 when the line
     * does not hold the key there. Spaces and tabs may stand before the colon, and the line ends or goes on with
     * whitespace after it.
     */
    static int colon(String line, String key, int indent) {
        if (!line.startsWith(key, indent)) {
            return -1;
        }
        int colon = indent + key.length();
        while (colon < line.length() && (line.charAt(colon) == ' ' || line.charAt(colon) == '\t')) {
            colon++;
        }
        if (colon >= line.length() || line.charAt(colon) != ':') {
            return -1;
        }
        return colon + 1 == line.length() || Character.isWhitespace(line.charAt(colon + 1)) ? colon : -1;
    }

    /** The index after the last line beneath the line at {@code start}, which is indented by {@code indent}. */
    static int end(TextLines lines, int start, int indent) {
        for (int index = start + 1; index < lines.size(); index++) {
            if (real(lines.get(index)) && indent(lines.get(index)) <= indent) {
                return index;
            }
        }
        return lines.size();
    }

    /** The index of the first line from {@code from} to before {@code to} that holds more than a comment, or -1. */
    static int real(TextLines lines, int from, int to) {
        for (int index = from; index < to; index++) {
            if (real(lines.get(index))) {
                return index;
            }
        }
        return -1;
    }

    /** Whether {@code line} holds more than whitespace and a comment. */
    static boolean real(String line) {
        String content = line.strip();
        return !content.isEmpty() && !content.startsWith("#");
    }

    /** The number of spaces and tabs {@code line} starts with. */
    static int indent(String line) {
        int indent = 0;
        while (indent < line.length() && (line.charAt(indent) == ' ' || line.charAt(indent) == '\t')) {
            indent++;
        }
        return indent;
    }
}
