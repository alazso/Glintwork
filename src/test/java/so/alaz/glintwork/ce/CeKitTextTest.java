package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.TextComponent;
import net.kyori.adventure.text.format.NamedTextColor;
import net.kyori.adventure.text.format.Style;
import net.kyori.adventure.text.format.TextDecoration;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CeKitTextTest {

    private static final MiniMessage MINI = MiniMessage.miniMessage();

    private static Component shown(String miniMessage) {
        return MINI.deserialize(miniMessage);
    }

    private static String plain(String miniMessage) {
        return PlainTextComponentSerializer.plainText().serialize(shown(miniMessage));
    }

    @Test
    void colourAndFormatCodesBecomeTags() {
        assertThat(CeKitText.tags("&6&lGold Cap")).contains("<gold><bold>Gold Cap");
        assertThat(CeKitText.tags("&bLight &7and &nlined")).contains("<aqua>Light <gray>and <underlined>lined");
        assertThat(CeKitText.tags("\u00a7cRed")).contains("<red>Red");
        assertThat(CeKitText.tags("&CUpper")).contains("<red>Upper");
    }

    @Test
    void aColourCodeEndsTheFormatsBeforeItAndAResetEndsEveryStyle() {
        assertThat(styles(CeKitText.tags("&l&cX").orElseThrow())).containsExactly(
            Map.entry("X", Style.style(NamedTextColor.RED)));
        assertThat(styles(CeKitText.tags("&c&lX").orElseThrow())).containsExactly(
            Map.entry("X", Style.style(NamedTextColor.RED, TextDecoration.BOLD)));
        List<Map.Entry<String, Style>> reset = styles(CeKitText.tags("&lA &rB").orElseThrow());
        assertThat(reset).containsExactly(Map.entry("A ", Style.style(TextDecoration.BOLD)),
            Map.entry("B", Style.empty()));
    }

    /** Each text of {@code miniMessage} as shown, with the style it is shown in, unset decorations left out. */
    private static List<Map.Entry<String, Style>> styles(String miniMessage) {
        List<Map.Entry<String, Style>> styles = new ArrayList<>();
        styles(shown(miniMessage), Style.empty(), styles);
        return styles;
    }

    private static void styles(Component component, Style parent, List<Map.Entry<String, Style>> styles) {
        Style style = parent.merge(component.style());
        if (component instanceof TextComponent text && !text.content().isEmpty()) {
            Style.Builder shown = Style.style().color(style.color());
            style.decorations().forEach((decoration, state) -> {
                if (state == TextDecoration.State.TRUE) {
                    shown.decoration(decoration, true);
                }
            });
            styles.add(Map.entry(text.content(), shown.build()));
        }
        component.children().forEach(child -> styles(child, style, styles));
    }

    @Test
    void everyFormOfAHexColourBecomesOneTag() {
        assertThat(CeKitText.tags("&#12ab56Hex")).contains("<#12ab56>Hex");
        assertThat(CeKitText.tags("&x&1&2&a&b&5&6Paired")).contains("<#12ab56>Paired");
        assertThat(CeKitText.tags("\u00a7x\u00a71\u00a72\u00a7a\u00a7b\u00a75\u00a76Paired")).contains(
            "<#12ab56>Paired");
        assertThat(shown(CeKitText.tags("&x&1&2&a&b&5&6Paired").orElseThrow()))
            .isEqualTo(shown("<#12ab56>Paired"));
    }

    @Test
    void aTagInAColouredTextIsShownAsWritten() {
        String tags = CeKitText.tags("&cLess <bold>than</bold> \\ more").orElseThrow();

        assertThat(tags).isEqualTo("<red>Less \\<bold>than\\</bold> \\\\ more");
        assertThat(plain(tags)).isEqualTo("Less <bold>than</bold> \\ more");
        assertThat(shown(tags)).isEqualTo(shown("<red>Less \\<bold>than\\</bold> \\\\ more"));
    }

    @Test
    void aTextWithoutACodeThatHoldsATagIsKeptAsWritten() {
        assertThat(CeKitText.tags("<aqua>Scout <b>Cap")).contains("<aqua>Scout <b>Cap");
        assertThat(CeKitText.tags("<#ff8800>Ember")).contains("<#ff8800>Ember");
    }

    @Test
    void anyOtherTextIsEscapedSoThatItShowsAsWritten() {
        for (String raw : new String[] {"Scout Cap", "I <3 kits", "a <wobble> b", "back\\slash", "\\<red>", ""}) {
            String tags = CeKitText.tags(raw).orElseThrow();

            assertThat(plain(tags)).as(raw).isEqualTo(raw);
            assertThat(shown(tags).style().isEmpty()).as(raw).isTrue();
        }
        assertThat(CeKitText.tags("Scout Cap")).contains("Scout Cap");
    }

    @ParameterizedTest
    @ValueSource(strings = {"&6&lGold Cap", "&#12ab56Hex", "&x&1&2&a&b&5&6Paired", "&cLess <bold>than</bold>",
        "&7R&D", "&rReset &kHidden", "&c\\<b>", "Salt & Pepper", "&aOne,&bTwo"})
    void aConvertedTextShowsTheTextWithoutItsCodes(String raw) {
        assertThat(plain(CeKitText.tags(raw).orElseThrow())).isEqualTo(CeText.bare(raw, false).text());
    }

    @Test
    void aCodeThatHasNoTagCannotBeTurnedIntoTags() {
        assertThat(CeKitText.tags("&xOdd &cRed")).isEmpty();
        assertThat(CeKitText.tags("\u00a7xOdd")).isEmpty();
    }

    @Test
    void thePlainFormShowsTheTextWithoutItsCodesAndWithoutAStyle() {
        for (String raw : new String[] {"&xOdd &cRed <b>", "&6&lGold", "\u00a7xOdd\u00a7c", "Plain \\ text"}) {
            String plain = CeKitText.plain(raw);

            assertThat(plain(plain)).as(raw).isEqualTo(CeText.bare(raw, false).text());
            assertThat(shown(plain).style().isEmpty()).as(raw).isTrue();
            assertThat(plain).as(raw).doesNotContain("\u00a7");
        }
        assertThat(CeKitText.plain("&xOdd &cRed <b>")).isEqualTo("Odd Red \\<b>");
    }
}
