package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.Set;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.ce.CeLangText.Line;
import so.alaz.glintwork.ce.CeLangText.Refusal;

class CeLangTextTest {

    private static final Map<String, String> NONE = Map.of();
    private static final Map<String, String> CATEGORY = Map.of("%category%", "category", "%Category%", "category");
    private static final Map<String, String> AMOUNT = Map.of("%amount%", "count", "%Amount%", "count");

    private static Line line(String raw, Map<String, String> placeholders) {
        return CeLangText.line(raw, false, false, placeholders, false);
    }

    /** What a player reads when the messages of the plugin show {@code written} with {@code category} as Rare. */
    private static String shown(String written) {
        return PlainTextComponentSerializer.plainText().serialize(MiniMessage.miniMessage().deserialize(written,
            Placeholder.unparsed("category", "Rare"), Placeholder.unparsed("currency", "levels"),
            Placeholder.unparsed("prefix", "[GW]")));
    }

    @Test
    void bothSpellingsOfEveryPlaceholderBecomeThePlaceholderOfGlintwork() {
        for (CeLangImport.Entry entry : CeLangImport.entries(CeKeys.CONFIG)) {
            for (Map.Entry<String, String> spelling : entry.placeholders().entrySet()) {
                Line line = CeLangText.line("&7Now " + spelling.getKey() + " here", entry.hex(), false,
                    entry.placeholders(), false);

                assertThat(line.refusal()).as(entry.pattern()).isNull();
                assertThat(line.placeholders()).containsExactly(spelling.getValue());
                assertThat(line.words()).isEqualTo(spelling.getValue().equals("description") ? "<description>"
                    : "Now <" + spelling.getValue() + "> here");
            }
        }
        assertThat(CeLangImport.entries(CeKeys.CONFIG).stream().flatMap(entry -> entry.placeholders().keySet()
            .stream()).distinct()).containsExactlyInAnyOrder("%category%", "%Category%", "%percent%", "%Percent%",
            "%amount%", "%Amount%", "%cost%", "%Cost%", "%success_rate%", "%Success_Rate%", "%destroy_rate%",
            "%Destroy_Rate%", "%description%", "%Description%");
        assertThat(CeLangImport.entries(CeKeys.TINKER).stream().flatMap(entry -> entry.placeholders().keySet()
            .stream()).distinct()).containsExactlyInAnyOrder("%total%", "%Total%");
    }

    @Test
    void anotherSpellingAndAnotherPlaceholderRefuseTheLine() {
        Map<String, String> rates = Map.of("%success_rate%", "success", "%Success_Rate%", "success");

        Line spelled = line("&a%Success_rate%% Success", rates);
        Line other = line("&7Hello %player_name%, a %category% book", CATEGORY);

        assertThat(spelled.refusal()).isEqualTo(Refusal.PLACEHOLDER);
        assertThat(spelled.detail()).isEqualTo("%Success_rate%");
        assertThat(spelled.words()).isNull();
        assertThat(other.refusal()).isEqualTo(Refusal.PLACEHOLDER);
        assertThat(other.detail()).isEqualTo("%player_name%");
        assertThat(line("%category%", NONE).detail()).isEqualTo("%category%");
    }

    @Test
    void aPercentSignThatIsNoPlaceholderStays() {
        Map<String, String> rates = Map.of("%success_rate%", "success");

        assertThat(line("&650% off, 100% safe", NONE).words()).isEqualTo("50% off, 100% safe");
        assertThat(line("&a%success_rate%% Success", rates).words()).isEqualTo("<success>% Success");
        assertThat(line("100%", NONE).words()).isEqualTo("100%");
        assertThat(line("% %", NONE).words()).isEqualTo("% %");
        assertThat(line("Sale 10%-20%", NONE).words()).isEqualTo("Sale 10%-20%");
        assertThat(line("50%/50% of %success_rate%", rates).words()).isEqualTo("50%/50% of <success>");
        assertThat(line("50%/50% of %x-1%", rates).detail()).isEqualTo("%x-1%");
    }

    @Test
    void aWordInBracesRefusesTheLine() {
        assertThat(line("&7{prefix} Lost book", NONE).refusal()).isEqualTo(Refusal.BRACES);
        assertThat(line("&7{prefix} Lost book", NONE).detail()).isEqualTo("{prefix}");
        assertThat(line("A {category} book", CATEGORY).detail()).isEqualTo("{category}");
        assertThat(line("A { b } c {} d", NONE).words()).isEqualTo("A { b } c {} d");
    }

    @Test
    void aTagInATextOfCrazyEnchantmentsShowsAsWritten() {
        for (String text : List.of("<red>Hot", "A <category> book", "Pay in <currency>", "<prefix> hello",
            "a <b> c </b> <#ff0000> <3> <Red>", "x < y > z", "<gradient:red:blue>fade", "<newline>")) {
            Line line = line(text, CATEGORY);

            assertThat(line.refusal()).as(text).isNull();
            assertThat(shown(line.words())).as(line.words()).isEqualTo(text);
            assertThat(CeLangText.shows(line.words(), line, Set.of("category"))).as(text).isTrue();
        }
        assertThat(shown(line("A <category> book of %category%", CATEGORY).words()))
            .isEqualTo("A <category> book of Rare");
    }

    @Test
    void aTextNoLineOfALanguageFileShowsIsRefused() {
        assertThat(line("back\\<red>", NONE).refusal()).isEqualTo(Refusal.PLAIN);
        assertThat(line("a \u00a7 b", NONE).refusal()).isEqualTo(Refusal.PLAIN);
        assertThat(line("a \uE000 b", NONE).refusal()).isEqualTo(Refusal.PLAIN);
        assertThat(CeLangText.line("a\tb", false, true, NONE, false).refusal()).isEqualTo(Refusal.PLAIN);
        assertThat(line("a\tb", NONE).words()).isEqualTo("a b");
    }

    @Test
    void aLetterOutsideAsciiIsRefusedOnlyForAFileReadAsLatin1() {
        assertThat(CeLangText.line("Vip\u00e8re", false, false, NONE, true).refusal()).isEqualTo(Refusal.ENCODING);
        assertThat(CeLangText.line("Vip\u00e8re", false, false, NONE, false).words()).isEqualTo("Vip\u00e8re");
        assertThat(CeLangText.line("Viper ~", false, false, NONE, true).words()).isEqualTo("Viper ~");
    }

    @Test
    void aBareHexColourIsRemovedOnlyWhereTheTextReadsIt() {
        assertThat(CeLangText.line("#ff0000Shop &#00ff00now", true, false, NONE, false).words())
            .isEqualTo("Shop now");
        assertThat(CeLangText.line("#ff0000Shop &#00ff00now", false, false, NONE, false).words())
            .isEqualTo("#ff0000Shop now");
        assertThat(CeLangText.line("#ff0000Shop", true, false, NONE, false).coloured()).isTrue();
        assertThat(line("&7Shop", NONE).coloured()).isFalse();
        assertThat(line("&cShop", NONE).coloured()).isTrue();
    }

    @Test
    void aDescriptionLineBecomesTheDescriptionAlone() {
        Map<String, String> book = Map.of("%description%", "description", "%Description%", "description",
            "%success_rate%", "success");

        Line alone = line("&7%description%", book);
        Line worded = line("&7About: %Description%", book);
        Line mixed = line("%success_rate%%description%", book);

        assertThat(alone.words()).isEqualTo("<description>");
        assertThat(alone.extra()).isFalse();
        assertThat(alone.placeholders()).containsExactly("description");
        assertThat(worded.words()).isEqualTo("<description>");
        assertThat(worded.extra()).isTrue();
        assertThat(mixed.words()).isEqualTo("<description>");
        assertThat(mixed.extra()).isTrue();
        assertThat(line("{prefix} %description%", book).refusal()).isNull();
        assertThat(CeLangText.shows("<gray><description>", worded, Set.of("description", "success"))).isTrue();
        assertThat(CeLangText.shows("<gray>About: <description>", worded, Set.of("description"))).isFalse();
    }

    @Test
    void aSuffixKeepsItsSpacesAndNeedsTextBesideItsPlaceholder() {
        Line suffix = CeLangText.line(" &7(%amount%  enchants) ", false, true, AMOUNT, false);

        assertThat(suffix.words()).isEqualTo(" (<count>  enchants) ");
        assertThat(CeLangText.shows("<!italic><gray> (<count>  enchants) ", suffix, Set.of("count"))).isTrue();
        assertThat(CeLangText.shows("<!italic><gray>(<count>  enchants)", suffix, Set.of("count"))).isFalse();
        assertThat(line(" &7(%amount%  enchants) ", AMOUNT).words()).isEqualTo("(<count> enchants)");
        assertThat(CeText.bare(" &7 x  &ly ", false)).isEqualTo(new CeText.Plain("  x  y ", true));
        assertThat(CeText.bare("&7x", false).coloured()).isFalse();
        Line alone = CeLangText.line(" &7%Amount% ", false, true, AMOUNT, false);
        assertThat(alone.refusal()).isEqualTo(Refusal.ALONE);
        assertThat(alone.detail()).isEqualTo("%Amount%");
        assertThat(CeLangText.line("&7 ", false, true, AMOUNT, false).blank()).isTrue();
        assertThat(CeLangText.line(" items", false, true, AMOUNT, false).words()).isEqualTo(" items");
        assertThat(alone.blank()).isFalse();
    }

    @Test
    void theStyleOfALineIsTheStyleTagsItStartsWith() {
        assertThat(CeLangText.style("<!italic><green><success>% success")).isEqualTo("<!italic><green>");
        assertThat(CeLangText.style("<#ff0000><bold>x")).isEqualTo("<#ff0000><bold>");
        assertThat(CeLangText.style("<gradient:red:blue><b>x")).isEqualTo("<gradient:red:blue><b>");
        assertThat(CeLangText.style("<rainbow><color:#00ff00>x <red>y")).isEqualTo("<rainbow><color:#00ff00>");
        assertThat(CeLangText.style("<yellow>")).isEqualTo("<yellow>");
        assertThat(CeLangText.style("<prefix>x")).isEmpty();
        assertThat(CeLangText.style("</red>x")).isEmpty();
        assertThat(CeLangText.style("<red></red>x")).isEqualTo("<red>");
        assertThat(CeLangText.style("x<red>")).isEmpty();
        assertThat(CeLangText.style("<red> <bold>x")).isEqualTo("<red>");
        assertThat(CeLangText.style("<hover:show_text:'a'>x")).isEmpty();
        assertThat(CeLangText.style("\\<red>x")).isEmpty();
        assertThat(CeLangText.style("<red")).isEmpty();
        assertThat(CeLangText.style("")).isEmpty();
    }

    @Test
    void aLineOfAListTakesTheStyleOfTheLineItStandsFor() {
        Map<String, String> rates = Map.of("%success_rate%", "success", "%destroy_rate%", "destroy",
            "%description%", "description");
        List<String> old = List.of("<!italic><green><success>% success", "",
            "<!italic><red><destroy>% destroy if it fails", "<!italic><gray><description>",
            "<!italic><dark_gray>Pick it up and click it on an item.", "<!italic><white>More");
        List<Line> lines = List.of(line("&cFails: %destroy_rate%%", rates), line("&7", rates),
            line("Drag it onto an item", rates), line("%description%", rates),
            line("&a%success_rate%% to %destroy_rate%%", rates));

        assertThat(CeLangText.styled(lines, old, Set.of("success", "destroy", "description"))).containsExactly(
            "<!italic><red>Fails: <destroy>%", "", "<!italic><dark_gray>Drag it onto an item",
            "<!italic><gray><description>", "<!italic><green><success>% to <destroy>%");
        assertThat(CeLangText.styled(lines.subList(0, 3), List.of("<gold>Only <success>"),
            Set.of("success", "destroy"))).containsExactly("<gold>Fails: <destroy>%", "", "<gold>Drag it onto an item");
        assertThat(CeLangText.styled(lines.subList(0, 3), List.of("", "<bold>"), Set.of("destroy")))
            .containsExactly("Fails: <destroy>%", "", "Drag it onto an item");
        assertThat(CeLangText.styled(lines.subList(0, 3), List.of(), Set.of()))
            .containsExactly("Fails: <destroy>%", "", "Drag it onto an item");
        assertThat(CeLangText.styled(lines.subList(2, 3), List.of("<red>\\<destroy> shown", "<blue>b"),
            Set.of("destroy"))).containsExactly("<red>Drag it onto an item");
    }

    @Test
    void theStylesOfAListAreTheSameWhenTheImportRunsOnItsOwnLines() throws Exception {
        YamlConfiguration shipped = CeConfigFixture.parse(CeConfigFixture.shipped("/lang/en.yml"));
        int lists = 0;
        for (String file : List.of(CeKeys.CONFIG, CeKeys.TINKER)) {
            for (CeLangImport.Entry entry : CeLangImport.entries(file)) {
                if (entry.form() != CeLangImport.Form.LINES) {
                    continue;
                }
                lists++;
                String token = entry.placeholders().isEmpty() ? "none" : entry.placeholders().keySet().iterator()
                    .next();
                List<Line> lines = List.of(line("&aFirst words", entry.placeholders()),
                    line("&7Has " + token + " in it", entry.placeholders()), line("", entry.placeholders()),
                    line("&c" + token + " leads", entry.placeholders()), line("Last", entry.placeholders()));
                Set<String> names = entry.names();

                List<String> once = CeLangText.styled(lines, shipped.getStringList(entry.key()), names);
                List<String> twice = CeLangText.styled(lines, once, names);

                assertThat(twice).as(entry.key()).isEqualTo(once);
                for (int index = 0; index < lines.size(); index++) {
                    assertThat(CeLangText.shows(once.get(index), lines.get(index), names)).as(once.get(index))
                        .isTrue();
                    assertThat(CeLangText.style(once.get(index)) + lines.get(index).words()).as(entry.key())
                        .isEqualTo(lines.get(index).blank() ? "" : once.get(index));
                }
            }
        }
        assertThat(lists).isEqualTo(17);
    }
}
