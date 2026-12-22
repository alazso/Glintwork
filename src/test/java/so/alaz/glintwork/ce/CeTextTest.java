package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class CeTextTest {

    @Test
    void theDefaultGrayAtTheStartIsNotAColourOfItsOwn() {
        assertThat(CeText.plain("&7Viper", false)).isEqualTo(new CeText.Plain("Viper", false));
        assertThat(CeText.plain("Viper", false)).isEqualTo(new CeText.Plain("Viper", false));
        assertThat(CeText.plain("  &7Sticky   Shot ", false)).isEqualTo(new CeText.Plain("Sticky Shot", false));
        assertThat(CeText.plain("&7Vi&7per", false)).isEqualTo(new CeText.Plain("Viper", true));
        assertThat(CeText.plain("V&7iper", false)).isEqualTo(new CeText.Plain("Viper", true));
    }

    @ParameterizedTest
    @ValueSource(strings = {"&c&lViper", "&#ff0000Viper", "&x&f&f&0&0&0&0Viper", "\u00a7cViper", "\u00a7#FF0000Viper",
        "\u00a7x\u00a7f\u00a7f\u00a70\u00a70\u00a70\u00a70Viper", "&CVi&rper", "&7&lViper"})
    void everyFormOfAColourCodeIsRemoved(String raw) {
        assertThat(CeText.plain(raw, false)).isEqualTo(new CeText.Plain("Viper", true));
    }

    @Test
    void aHexColourWithoutALeadIsACodeOnlyInInfoTexts() {
        assertThat(CeText.plain("#ff0000Viper", true)).isEqualTo(new CeText.Plain("Viper", true));
        assertThat(CeText.plain("#ff0000Viper", false)).isEqualTo(new CeText.Plain("#ff0000Viper", false));
        assertThat(CeText.plain("Rank #1", true).text()).isEqualTo("Rank #1");
    }

    @Test
    void anAmpersandBeforeACodeLetterIsReadAsCrazyEnchantmentsShowsIt() {
        assertThat(CeText.plain("R&D", false).text()).isEqualTo("R");
        assertThat(CeText.plain("Salt & Pepper", false)).isEqualTo(new CeText.Plain("Salt & Pepper", false));
        assertThat(CeText.plain("&7&l", false).text()).isEmpty();
    }

    @Test
    void theDefaultNameIsTheKeyWithoutItsHyphenInGray() {
        assertThat(CeText.defaultName("Sticky-Shot", "&7StickyShot")).isTrue();
        assertThat(CeText.defaultName("Viper", null)).isTrue();
        assertThat(CeText.defaultName("Viper", "")).isTrue();
        assertThat(CeText.defaultName("Viper", "&cViper")).isFalse();
        assertThat(CeText.defaultName("Viper", "&7Venom")).isFalse();
        assertThat(CeText.defaultName("Sticky-Shot", "&7Sticky-Shot")).isFalse();
    }

    @Test
    void theBodyOfADescriptionEndsAtTheBlankLine() {
        CeText.Body body = CeText.body(List.of("&7Bites the one", "&7 you   hit.", "", "&6Found in:",
            "&7 - &a&l&nCommon"));

        assertThat(body).isEqualTo(new CeText.Body("Bites the one you hit.", false, false));
    }

    @Test
    void theBodyEndsAtTheHeadingOfTheTrailerWhenTheBlankLineIsGone() {
        assertThat(CeText.body(List.of("&7Bites.", "&6Found in:", "&7 - Common")).text()).isEqualTo("Bites.");
        assertThat(CeText.body(List.of("&7Bites.", "&7ENCHANTABLE ITEMS:", "&a- Sword")).text()).isEqualTo("Bites.");
    }

    @Test
    void aDescriptionWithoutATrailerIsAllBody() {
        assertThat(CeText.body(List.of("&cBites", "the one you hit."))).isEqualTo(
            new CeText.Body("Bites the one you hit.", true, false));
        assertThat(CeText.body(List.of("#00ff00Bites.")).coloured()).isTrue();
    }

    @Test
    void aLineBelowTheTrailerThatIsNoItemOfItIsExtra() {
        assertThat(CeText.body(List.of("&7Bites.", "", "&6Found in:", "&7 - Common", "&7Ask an admin.")))
            .isEqualTo(new CeText.Body("Bites.", false, true));
        assertThat(CeText.body(List.of("&7Bites.", "", "&7More text.")).extra()).isTrue();
    }

    @Test
    void aDescriptionOfOnlyATrailerHasNoBody() {
        assertThat(CeText.body(List.of("", "&6Found in:", "&7 - Common")))
            .isEqualTo(new CeText.Body("", false, false));
        assertThat(CeText.body(List.of()).text()).isEmpty();
    }

    @Test
    void theHashIsSixteenHexDigitsOfTheSha256() {
        assertThat(CeText.hash("A hit may poison the victim.")).isEqualTo("148dbb8a7354ebf9");
        assertThat(CeText.hash("")).isEqualTo("e3b0c44298fc1c14");
    }

    @Test
    void theTitleOfAnInfoNameDropsItsLevels() {
        assertThat(CeText.title("&e&lBurn Shield &7(&bI-&bV&7)")).isEqualTo("Burn Shield");
        assertThat(CeText.reduce(CeText.title("&e&lBurn Shield &7(&bI-&bV&7)"))).isEqualTo(CeText.reduce("BurnShield"));
        assertThat(CeText.title("&e&lViper")).isEqualTo("Viper");
        assertThat(CeText.reduce("Sticky-Shot 2 \u00c9")).isEqualTo("stickyshot2\u00e9");
    }

    @ParameterizedTest
    @ValueSource(strings = {"<red>Boss", "a \\ b <bold>", "Plain text", "1 < 2 > 0", "<click:run_command:/op me>x",
        "tail \\"})
    void anEscapedTextShowsAsWrittenWithoutAStyle(String plain) {
        String escaped = CeText.escaped(plain).orElseThrow();
        Component shown = MiniMessage.miniMessage().deserialize(escaped);

        assertThat(PlainTextComponentSerializer.plainText().serialize(shown)).isEqualTo(plain);
        assertThat(shown.style().isEmpty()).isTrue();
        assertThat(shown.children()).allSatisfy(child -> assertThat(child.style().isEmpty()).isTrue());
        assertThat(shown.clickEvent()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"A <prefix> B", "<PREFIX>", "<prefix:x>y</prefix>"})
    void anEscapedTextShowsThePrefixTagAsWritten(String plain) {
        MiniMessage messages = MiniMessage.builder()
            .editTags(tags -> tags.resolver(Placeholder.parsed("prefix", "<red>[GW]"))).build();

        Component shown = messages.deserialize(CeText.escaped(plain).orElseThrow());

        assertThat(PlainTextComponentSerializer.plainText().serialize(shown)).isEqualTo(plain);
    }
}
