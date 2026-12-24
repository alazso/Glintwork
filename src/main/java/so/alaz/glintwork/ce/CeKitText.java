package so.alaz.glintwork.ce;

import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.ParsingException;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import so.alaz.taffy.platform.LegacyText;

/**
 * Turns a name or a lore line of a kit of CrazyEnchantments into the MiniMessage text of a kit file. A text with a
 * colour code has its codes turned into tags and every other character shown as written; a text without a code is
 * kept when it holds a tag MiniMessage knows, and is shown as written otherwise.
 */
final class CeKitText {

    private static final MiniMessage MINI = MiniMessage.miniMessage();
    /** A hex colour as {@code x} and six codes of one hex digit each. */
    private static final Pattern PAIRED = Pattern.compile(
        "[&\u00a7]x[&\u00a7]([0-9a-f])[&\u00a7]([0-9a-f])[&\u00a7]([0-9a-f])[&\u00a7]([0-9a-f])[&\u00a7]([0-9a-f])"
            + "[&\u00a7]([0-9a-f])", Pattern.CASE_INSENSITIVE);

    private CeKitText() {
    }

    /**
     * The MiniMessage text of {@code raw}.
     *
     * @return empty when a code of {@code raw} has no tag, such as {@code &x} without six hex codes after it; the
     *     text of {@link #plain} stands in for it then
     */
    static Optional<String> tags(String raw) {
        String bare = CeText.bare(raw, false).text();
        if (bare.equals(raw)) {
            return Optional.of(MINI.stripTags(raw).equals(raw) ? escape(raw) : raw);
        }
        Matcher paired = PAIRED.matcher(escape(raw));
        StringBuilder hashed = new StringBuilder();
        while (paired.find()) {
            StringBuilder hex = new StringBuilder("&#");
            for (int digit = 1; digit <= paired.groupCount(); digit++) {
                hex.append(paired.group(digit));
            }
            paired.appendReplacement(hashed, Matcher.quoteReplacement(hex.toString()));
        }
        paired.appendTail(hashed);
        String tags = LegacyText.toMiniMessage(hashed.toString());
        try {
            String shown = PlainTextComponentSerializer.plainText().serialize(MINI.deserialize(tags));
            return shown.equals(bare) ? Optional.of(tags) : Optional.empty();
        } catch (ParsingException refused) {
            return Optional.empty();
        }
    }

    /** MiniMessage text that shows {@code raw} without its colour codes, without a colour and as written otherwise. */
    static String plain(String raw) {
        String text = raw;
        String bare = CeText.bare(text, false).text();
        while (!bare.equals(text)) {
            text = bare;
            bare = CeText.bare(text, false).text();
        }
        return escape(text);
    }

    /** {@code text} with each backslash and each {@code <} escaped, so that MiniMessage shows it as written. */
    private static String escape(String text) {
        return text.replace("\\", "\\\\").replace("<", "\\<");
    }
}
