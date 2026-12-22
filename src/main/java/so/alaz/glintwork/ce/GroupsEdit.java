package so.alaz.glintwork.ce;

import java.util.List;
import java.util.Optional;

/**
 * Adds item ids to a list of an item group in the text of {@code groups.yml} and leaves every other byte as it was,
 * comments and line endings included. It only adds to the end of a list and never touches {@code block-groups}.
 */
final class GroupsEdit {

    private static final String SECTION = "groups";
    private static final int WIDTH = 120;

    private GroupsEdit() {
    }

    /**
     * {@code text} with {@code ids} added to the end of the list {@code key} of the item group {@code group}. A
     * list the group lacks is added on the line below the name of the group. A list in brackets goes on below its
     * last line where that line would pass 120 characters.
     *
     * @param key {@code materials} or {@code exclude}
     * @return empty when the text has no such group, writes the group on one line, writes the list as one value,
     *     holds a quote or a comment inside a list in brackets, closes such a list on a line of its own, or holds a
     *     tab in an indent
     */
    static Optional<String> add(String text, String group, String key, List<String> ids) {
        TextLines lines = TextLines.of(text);
        int section = -1;
        for (int index = 0; index < lines.size() && section < 0; index++) {
            if (TextLines.opens(lines.get(index), SECTION, 0)) {
                section = index;
            }
        }
        if (section < 0) {
            return Optional.empty();
        }
        int sectionEnd = TextLines.end(lines, section, 0);
        int first = TextLines.real(lines, section + 1, sectionEnd);
        if (first < 0) {
            return Optional.empty();
        }
        int groupIndent = TextLines.indent(lines.get(first));
        int name = -1;
        for (int index = first; index < sectionEnd && name < 0; index++) {
            String line = lines.get(index);
            if (TextLines.real(line) && TextLines.indent(line) == groupIndent
                && line.startsWith(group + ":", groupIndent)) {
                name = index;
            }
        }
        if (name < 0 || !TextLines.opens(lines.get(name), group, groupIndent) || tabbed(lines.get(name))) {
            return Optional.empty();
        }
        int blockEnd = TextLines.end(lines, name, groupIndent);
        int child = TextLines.real(lines, name + 1, blockEnd);
        int keyIndent = child < 0 ? groupIndent + 2 : TextLines.indent(lines.get(child));
        int found = -1;
        for (int index = Math.max(child, name + 1); child >= 0 && index < blockEnd && found < 0; index++) {
            String line = lines.get(index);
            if (tabbed(line)) {
                return Optional.empty();
            }
            if (TextLines.real(line) && TextLines.indent(line) == keyIndent
                && line.startsWith(key + ":", keyIndent)) {
                found = index;
            }
        }
        if (found < 0) {
            lines.addAfter(name, " ".repeat(keyIndent) + key + ": [" + String.join(", ", ids) + "]");
            return Optional.of(lines.text());
        }
        int colon = keyIndent + key.length() + 1;
        String written = lines.get(found).substring(colon).strip();
        boolean changed;
        if (written.startsWith("[")) {
            changed = flow(lines, found, lines.get(found).indexOf('[', colon), blockEnd, ids);
        } else if (written.isEmpty() || written.startsWith("#")) {
            changed = block(lines, found, keyIndent, blockEnd, ids);
        } else {
            changed = false;
        }
        return changed ? Optional.of(lines.text()) : Optional.empty();
    }

    private static boolean tabbed(String line) {
        return line.substring(0, TextLines.indent(line)).indexOf('\t') >= 0;
    }

    /**
     * Adds {@code ids} before the bracket that closes the list opened at {@code open} on the line {@code start}.
     *
     * @return {@code false} when the list is in a form this does not change, and {@code lines} is as it was
     */
    private static boolean flow(TextLines lines, int start, int open, int blockEnd, List<String> ids) {
        int closing = -1;
        int close = -1;
        for (int index = start; index < blockEnd && closing < 0; index++) {
            String line = lines.get(index);
            int from = index == start ? open + 1 : 0;
            close = line.indexOf(']', from);
            String span = close < 0 ? line.substring(from) : line.substring(from, close);
            if (span.indexOf('"') >= 0 || span.indexOf('\'') >= 0 || span.indexOf('#') >= 0
                || span.indexOf('[') >= 0 || span.indexOf('{') >= 0) {
                return false;
            }
            if (close >= 0) {
                closing = index;
            }
        }
        if (closing < 0) {
            return false;
        }
        String line = lines.get(closing);
        String tail = line.substring(close + 1);
        if (!tail.isBlank() && !(Character.isWhitespace(tail.charAt(0)) && tail.strip().startsWith("#"))) {
            return false;
        }
        String head = line.substring(0, close).stripTrailing();
        if (closing > start && head.isBlank()) {
            return false;
        }
        boolean empty = closing == start && head.length() == open + 1;
        String indent = " ".repeat(closing == start ? open + 1 : TextLines.indent(line));
        StringBuilder current = new StringBuilder(head.endsWith(",") ? head.substring(0, head.length() - 1) : head);
        int at = closing;
        boolean replaced = false;
        for (String id : ids) {
            if (empty) {
                current.append(id);
                empty = false;
                continue;
            }
            if (current.length() + 2 + id.length() + 1 <= WIDTH) {
                current.append(", ").append(id);
                continue;
            }
            current.append(',');
            if (replaced) {
                lines.addAfter(at++, current.toString());
            } else {
                lines.set(closing, current.toString());
                replaced = true;
            }
            current = new StringBuilder(indent).append(id);
        }
        current.append(']').append(tail);
        if (replaced) {
            lines.addAfter(at, current.toString());
        } else {
            lines.set(closing, current.toString());
        }
        return true;
    }

    /**
     * Adds {@code ids} as items below the last item of the list that starts below the line {@code start}.
     *
     * @return {@code false} when no item follows the line, and {@code lines} is as it was
     */
    private static boolean block(TextLines lines, int start, int keyIndent, int blockEnd, List<String> ids) {
        int last = -1;
        int itemIndent = -1;
        for (int index = start + 1; index < blockEnd; index++) {
            String line = lines.get(index);
            if (!TextLines.real(line)) {
                continue;
            }
            int indent = TextLines.indent(line);
            boolean item = line.startsWith("- ", indent) && indent >= keyIndent
                && (itemIndent < 0 || indent == itemIndent);
            if (!item && (itemIndent < 0 || indent <= itemIndent)) {
                break;
            }
            if (item) {
                itemIndent = indent;
                last = index;
            }
        }
        if (last < 0) {
            return false;
        }
        for (String id : ids) {
            lines.addAfter(last++, " ".repeat(itemIndent) + "- " + id);
        }
        return true;
    }
}
