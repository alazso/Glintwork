package so.alaz.glintwork.ce;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.Context;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.Tag;
import net.kyori.adventure.text.minimessage.tag.resolver.ArgumentQueue;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import net.kyori.adventure.text.minimessage.tag.standard.StandardTags;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.jspecify.annotations.Nullable;

/**
 * Turns one line of a text of CrazyEnchantments into a line of a language file of Glintwork: without colour codes,
 * with the placeholders of Glintwork in place of those of CrazyEnchantments, with every other tag written so that
 * it shows as text, and behind the style tags the line of Glintwork starts with.
 */
final class CeLangText {

    private static final Pattern TOKEN = Pattern.compile("%[A-Za-z][^%\\s]*%");
    private static final Pattern BRACES = Pattern.compile("\\{[A-Za-z0-9_-]+\\}");
    private static final Pattern TAG = Pattern.compile("<[^<>]*>");
    private static final char OPEN = '\uE000';
    private static final char CLOSE = '\uE001';
    private static final char SECTION = '\u00a7';
    private static final String DESCRIPTION = "description";
    private static final String PROBE = "x";
    private static final PlainTextComponentSerializer PLAIN = PlainTextComponentSerializer.plainText();
    private static final TagResolver STANDARD = StandardTags.defaults();
    private static final MiniMessage STYLES = MiniMessage.builder().tags(TagResolver.resolver(StandardTags.color(),
        StandardTags.decorations(), StandardTags.gradient(), StandardTags.rainbow(), StandardTags.transition()))
        .build();
    private static final MiniMessage MARKED = marked(List.of());

    private CeLangText() {
    }

    /** Why a line is not carried over. */
    enum Refusal {
        /** It holds a placeholder of CrazyEnchantments the key of Glintwork has no equal for. */
        PLACEHOLDER,
        /** It holds a word in braces, which the messages of Glintwork read as a placeholder. */
        BRACES,
        /** It holds a letter outside ASCII and its file was read as Latin-1. */
        ENCODING,
        /** No text of a language file shows exactly its words. */
        PLAIN,
        /** It keeps its spaces and holds nothing but a placeholder and spaces. */
        ALONE
    }

    /**
     * One line of a text of CrazyEnchantments.
     *
     * @param words the line as a language file writes it, without a style, or {@code null} for a refused line
     * @param plain the text the line shows, where each placeholder is its name between the two marks
     * @param coloured whether the line held a code other than one {@code &7} at its start
     * @param extra whether the line is the description and held other words
     * @param placeholders the names of the placeholders of Glintwork in the line, in its order
     * @param refusal why the line is refused, or {@code null}
     * @param detail the piece of the line the refusal names, or an empty text
     */
    record Line(@Nullable String words, String plain, boolean coloured, boolean extra, List<String> placeholders,
                @Nullable Refusal refusal, String detail) {

        /** Whether the line is carried over and shows nothing but spaces. */
        boolean blank() {
            return refusal == null && plain.isBlank();
        }
    }

    /**
     * Converts the line {@code raw}.
     *
     * @param hex whether {@code #} and six hex digits is a colour code without a lead as well
     * @param keepSpaces whether the spaces of the line stay as they are; otherwise each run of whitespace becomes
     *     one space and the ends have none
     * @param placeholders the name of the placeholder of Glintwork for each spelling of a placeholder of
     *     CrazyEnchantments, such as {@code %category%}
     * @param latin1 whether the file of the line was read as Latin-1
     */
    static Line line(String raw, boolean hex, boolean keepSpaces, Map<String, String> placeholders, boolean latin1) {
        CeText.Plain plain = keepSpaces ? CeText.bare(raw, hex) : CeText.plain(raw, hex);
        String text = plain.text();
        List<String> parts = new ArrayList<>();
        List<String> names = new ArrayList<>();
        List<String> tokens = new ArrayList<>();
        Matcher token = TOKEN.matcher(text);
        int from = 0;
        while (token.find()) {
            String name = placeholders.get(token.group());
            if (name == null) {
                return refused(plain, Refusal.PLACEHOLDER, token.group());
            }
            parts.add(text.substring(from, token.start()));
            names.add(name);
            tokens.add(token.group());
            from = token.end();
        }
        parts.add(text.substring(from));
        if (names.contains(DESCRIPTION)) {
            boolean extra = names.size() > 1 || parts.stream().anyMatch(part -> !part.isBlank());
            return new Line("<" + DESCRIPTION + ">", mark(DESCRIPTION), plain.coloured(), extra,
                List.of(DESCRIPTION), null, "");
        }
        StringBuilder words = new StringBuilder();
        StringBuilder shown = new StringBuilder();
        for (int index = 0; index < parts.size(); index++) {
            String part = parts.get(index);
            Matcher braces = BRACES.matcher(part);
            if (braces.find()) {
                return refused(plain, Refusal.BRACES, braces.group());
            }
            if (latin1 && part.chars().anyMatch(character -> character > 0x7E)) {
                return refused(plain, Refusal.ENCODING, "");
            }
            Optional<String> escaped = escaped(part);
            if (escaped.isEmpty()) {
                return refused(plain, Refusal.PLAIN, "");
            }
            words.append(escaped.get());
            shown.append(part);
            if (index < names.size()) {
                words.append('<').append(names.get(index)).append('>');
                shown.append(mark(names.get(index)));
            }
        }
        if (keepSpaces && !names.isEmpty() && parts.stream().allMatch(String::isBlank)) {
            return refused(plain, Refusal.ALONE, tokens.getFirst());
        }
        return new Line(words.toString(), shown.toString(), plain.coloured(), false, List.copyOf(names), null, "");
    }

    private static Line refused(CeText.Plain plain, Refusal refusal, String detail) {
        return new Line(null, plain.text(), plain.coloured(), false, List.of(), refusal, detail);
    }

    /**
     * Text of a language file that shows as exactly {@code plain} whatever placeholders its key has.
     *
     * @return empty when no such text is found
     */
    private static Optional<String> escaped(String plain) {
        if (plain.chars().anyMatch(character -> character == SECTION || character == OPEN || character == CLOSE
            || Character.isISOControl(character))) {
            return Optional.empty();
        }
        String escaped = MARKED.escapeTags(plain);
        Component shown = MARKED.deserialize(escaped);
        return PLAIN.serialize(shown).equals(plain) && unstyled(shown) ? Optional.of(escaped) : Optional.empty();
    }

    private static boolean unstyled(Component component) {
        return component.style().isEmpty() && component.children().stream().allMatch(CeLangText::unstyled);
    }

    private static String mark(String name) {
        return OPEN + name + CLOSE;
    }

    /**
     * Reads the standard tags as MiniMessage does and every other tag as a placeholder that shows its name between
     * the two marks when it is one of {@code names}, and nothing between them otherwise.
     */
    private static MiniMessage marked(Collection<String> names) {
        TagResolver others = new TagResolver() {
            @Override
            public @Nullable Tag resolve(String name, ArgumentQueue arguments, Context context) {
                return has(name) ? Tag.selfClosingInserting(Component.text(mark(names.contains(name) ? name : "")))
                    : null;
            }

            @Override
            public boolean has(String name) {
                return !STANDARD.has(name);
            }
        };
        return MiniMessage.builder().tags(TagResolver.resolver(STANDARD, others)).build();
    }

    /**
     * The style tags {@code line} starts with: its opening colour, decoration, gradient, rainbow and transition
     * tags up to the first tag of another kind or the first text.
     */
    static String style(String line) {
        Matcher tag = TAG.matcher(line);
        int end = 0;
        while (end < line.length()) {
            tag.region(end, line.length());
            if (!tag.lookingAt() || tag.group().startsWith("</")
                || !PLAIN.serialize(STYLES.deserialize(line.substring(0, tag.end()) + PROBE)).equals(PROBE)) {
                break;
            }
            end = tag.end();
        }
        return line.substring(0, end);
    }

    /**
     * The lines of a list with the styles of the list {@code old} they replace. A line takes the style of the
     * first line of {@code old} that has text and starts with the same placeholder, else of the first that has
     * text and no placeholder, else of the first that has text. A line that shows nothing is empty.
     *
     * @param lines the lines to write, none of them refused
     * @param old the lines the list holds
     * @param names the names of the placeholders of Glintwork the list has
     */
    static List<String> styled(List<Line> lines, List<String> old, Collection<String> names) {
        Pattern placeholder = names.isEmpty() ? null : Pattern.compile("(?<!\\\\)<("
            + String.join("|", names.stream().map(Pattern::quote).toList()) + ")>");
        Map<String, String> byPlaceholder = new HashMap<>();
        String text = null;
        String first = null;
        for (String line : old) {
            String style = style(line);
            String rest = line.substring(style.length());
            if (rest.isEmpty()) {
                continue;
            }
            if (first == null) {
                first = style;
            }
            Matcher named = placeholder == null ? null : placeholder.matcher(rest);
            if (named != null && named.find()) {
                byPlaceholder.putIfAbsent(named.group(1), style);
            } else if (text == null) {
                text = style;
            }
        }
        String fallback = text != null ? text : first != null ? first : "";
        List<String> styled = new ArrayList<>();
        for (Line line : lines) {
            if (line.blank()) {
                styled.add("");
            } else {
                String leading = line.placeholders().isEmpty() ? null : line.placeholders().getFirst();
                styled.add(byPlaceholder.getOrDefault(leading, fallback) + line.words());
            }
        }
        return styled;
    }

    /**
     * Whether the text {@code written} of a language file shows exactly what {@code line} shows, with the
     * placeholders {@code names} of its key.
     */
    static boolean shows(String written, Line line, Collection<String> names) {
        return PLAIN.serialize(marked(names).deserialize(written)).equals(line.plain());
    }
}
