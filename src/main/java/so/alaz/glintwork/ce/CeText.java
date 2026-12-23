package so.alaz.glintwork.ce;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.jspecify.annotations.Nullable;

/**
 * Reads the texts of the {@code Enchantments.yml} of CrazyEnchantments as plain text. A colour code is {@code &} or
 * the section sign followed by a colour or format letter, by {@code #} and six hex digits, or by {@code x} and six
 * more codes of one hex digit each.
 */
final class CeText {

    private static final String LEAD = "[&\u00a7]";
    private static final String CODES = LEAD + "x(?:" + LEAD + "[0-9a-f]){6}|" + LEAD + "#[0-9a-f]{6}|" + LEAD
        + "[0-9a-fk-orx]";
    private static final Pattern CODE = Pattern.compile(CODES, Pattern.CASE_INSENSITIVE);
    private static final Pattern CODE_OR_HEX = Pattern.compile(CODES + "|#[0-9a-f]{6}", Pattern.CASE_INSENSITIVE);
    private static final Pattern SPACES = Pattern.compile("\\s+");
    private static final Pattern LEVELS = Pattern.compile("\\s*\\([^()]*\\)$");
    private static final String PLAIN_CODE = "&7";
    private static final List<String> TRAILER = List.of("found in", "enchantable items");
    private static final String ITEM = "- ";
    /** Reads {@code <prefix>} as a tag, as the messages of the plugin do. */
    private static final MiniMessage MESSAGES = MiniMessage.builder()
        .editTags(tags -> tags.resolver(Placeholder.unparsed("prefix", ""))).build();

    private CeText() {
    }

    /**
     * A text without its colour codes.
     *
     * @param text the text
     * @param coloured whether the text held a code other than one {@code &7} at its start
     */
    record Plain(String text, boolean coloured) {
    }

    /**
     * The body of a description.
     *
     * @param text the lines of the body, joined by one space
     * @param coloured whether a line of the body held a code other than one {@code &7} at its start
     * @param extra whether a line below the body is neither empty, nor a heading of the trailer, nor one of its items
     */
    record Body(String text, boolean coloured, boolean extra) {
    }

    /**
     * {@code raw} without its colour codes, with each run of whitespace as one space and none at its ends.
     *
     * @param bareHex whether {@code #} and six hex digits is a code without a lead as well
     */
    static Plain plain(String raw, boolean bareHex) {
        Plain bare = bare(raw, bareHex);
        return new Plain(SPACES.matcher(bare.text()).replaceAll(" ").strip(), bare.coloured());
    }

    /**
     * {@code raw} without its colour codes and with every other character as it is.
     *
     * @param bareHex whether {@code #} and six hex digits is a code without a lead as well
     */
    static Plain bare(String raw, boolean bareHex) {
        Matcher codes = (bareHex ? CODE_OR_HEX : CODE).matcher(raw);
        StringBuilder text = new StringBuilder();
        int lead = 0;
        while (lead < raw.length() && Character.isWhitespace(raw.charAt(lead))) {
            lead++;
        }
        boolean coloured = false;
        while (codes.find()) {
            coloured |= codes.start() != lead || !codes.group().equals(PLAIN_CODE);
            codes.appendReplacement(text, "");
        }
        codes.appendTail(text);
        return new Plain(text.toString(), coloured);
    }

    /** Whether {@code raw} is the name the default file gives {@code key}, or no name at all. */
    static boolean defaultName(String key, @Nullable String raw) {
        return raw == null || raw.isEmpty() || raw.equals(defaultName(key));
    }

    /** The name the default file gives {@code key}, with its colour code. */
    static String defaultName(String key) {
        return PLAIN_CODE + key.replace("-", "");
    }

    /**
     * The body of the description {@code lines}: the lines before the first one that is empty or starts with
     * {@code Found in} or {@code Enchantable Items}, or all of them when there is no such line.
     */
    static Body body(List<String> lines) {
        List<String> body = new ArrayList<>();
        boolean coloured = false;
        boolean extra = false;
        boolean cut = false;
        for (String line : lines) {
            Plain plain = plain(line, true);
            boolean heading = heading(plain.text());
            if (!cut && !plain.text().isEmpty() && !heading) {
                body.add(plain.text());
                coloured |= plain.coloured();
                continue;
            }
            cut = true;
            extra |= !plain.text().isEmpty() && !heading && !plain.text().startsWith(ITEM);
        }
        return new Body(String.join(" ", body), coloured, extra);
    }

    private static boolean heading(String plain) {
        String lower = plain.toLowerCase(Locale.ROOT);
        return TRAILER.stream().anyMatch(lower::startsWith);
    }

    /** The first 16 hex digits, in lower case, of the SHA-256 of {@code text} as UTF-8. */
    static String hash(String text) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(text.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest, 0, 8);
        } catch (NoSuchAlgorithmException failure) {
            throw new IllegalStateException(failure);
        }
    }

    /** The letters and digits of {@code text}, in lower case. */
    static String reduce(String text) {
        StringBuilder reduced = new StringBuilder();
        text.toLowerCase(Locale.ROOT).codePoints().filter(Character::isLetterOrDigit)
            .forEach(reduced::appendCodePoint);
        return reduced.toString();
    }

    /**
     * The title of the {@code Info.Name} text {@code infoName}: its plain text without one group in brackets at its
     * end.
     */
    static String title(String infoName) {
        return LEVELS.matcher(plain(infoName, true).text()).replaceFirst("").strip();
    }

    /**
     * MiniMessage text that shows as exactly {@code plain}, without a colour, a decoration or another style, also
     * where {@code plain} holds {@code <prefix>}.
     *
     * @return empty when no such text is found
     */
    static Optional<String> escaped(String plain) {
        String escaped = MESSAGES.escapeTags(plain);
        Component shown = MESSAGES.deserialize(escaped);
        return PlainTextComponentSerializer.plainText().serialize(shown).equals(plain) && unstyled(shown)
            ? Optional.of(escaped) : Optional.empty();
    }

    private static boolean unstyled(Component component) {
        return component.style().isEmpty() && component.children().stream().allMatch(CeText::unstyled);
    }
}
