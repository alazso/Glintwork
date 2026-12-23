package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class LangEditTest {

    private static final String KEY = "enchant.viper.name";

    private static final String NESTED = """
        # The texts.
        lore:
          enchant: "<name> <level>"
        enchant:
          # Poison.
          venom:
            name: "Venom"
          viper:
            name: "Viper"   # shown on items
            description: "A hit may poison."
        other: 1
        """;

    private static final String LIST = "book.lore";

    private static final String DEEP = """
        # The menus.
        gui:
          shop:
            title: "Shop" # at the top
            blacksmith:
              name: "Smith"
        book:
          name: "Book"
          # What a book shows.
          lore:
            - "one" # the rates
            # between

            - 'two'
            - three
          added: "Added."
        """;

    private static List<String> list(String text, String key) throws InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml.getStringList(key);
    }

    private static String read(String text, String key) throws InvalidConfigurationException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(text);
        return yaml.getString(key);
    }

    @Test
    void aTextBeneathItsSectionsIsSetAndEveryOtherByteStays() {
        assertThat(LangEdit.set(NESTED, KEY, "Cobra")).contains(
            NESTED.replace("name: \"Viper\"   # shown", "name: \"Cobra\"   # shown"));
        assertThat(LangEdit.set(NESTED, "enchant.viper.description", "Bites.")).contains(
            NESTED.replace("\"A hit may poison.\"", "\"Bites.\""));
    }

    @Test
    void lineEndingsAndAByteOrderMarkStay() {
        String windows = "\uFEFF" + NESTED.replace("\n", "\r\n");
        String marked = "\uFEFFenchant:\n  viper:\n    name: Viper";

        assertThat(LangEdit.set(windows, KEY, "Cobra")).contains(windows.replace("\"Viper\"", "\"Cobra\""));
        assertThat(LangEdit.set(marked, KEY, "Cobra")).contains("\uFEFFenchant:\n  viper:\n    name: \"Cobra\"");
        assertThat(LangEdit.set("\uFEFF" + KEY + ": 'a'\n", KEY, "b")).contains("\uFEFF" + KEY + ": \"b\"\n");
    }

    @Test
    void aHashInsideATextIsNotAComment() {
        String hex = NESTED.replace("\"Viper\"   # shown on items", "\"Deals <#ff0000>x # y\" # note");
        String single = NESTED.replace("\"Viper\"   # shown on items", "'It''s #1'  # note");
        String plain = NESTED.replace("\"Viper\"   # shown on items", "Rank#1 # note");
        String escaped = NESTED.replace("\"Viper\"   # shown on items", "\"a \\\" # b\"");

        assertThat(LangEdit.set(hex, KEY, "Cobra")).contains(NESTED.replace("\"Viper\"   # shown on items",
            "\"Cobra\" # note"));
        assertThat(LangEdit.set(single, KEY, "Cobra")).contains(NESTED.replace("\"Viper\"   # shown on items",
            "\"Cobra\"  # note"));
        assertThat(LangEdit.set(plain, KEY, "Cobra")).contains(NESTED.replace("\"Viper\"   # shown on items",
            "\"Cobra\" # note"));
        assertThat(LangEdit.set(escaped, KEY, "Cobra")).contains(NESTED.replace("\"Viper\"   # shown on items",
            "\"Cobra\""));
    }

    @Test
    void aLineWithTheDotsOfTheKeyIsSet() {
        String dotted = "other: 1\n" + KEY + ": Viper # old\n";

        assertThat(LangEdit.set(dotted, KEY, "Cobra")).contains("other: 1\n" + KEY + ": \"Cobra\" # old\n");
    }

    @Test
    void bothFormsOfOneKeyAreSet() throws InvalidConfigurationException {
        String both = NESTED + KEY + ": 'Viper'\n";

        String changed = LangEdit.set(both, KEY, "Cobra").orElseThrow();

        assertThat(changed).isEqualTo(NESTED.replace("\"Viper\"", "\"Cobra\"") + KEY + ": \"Cobra\"\n");
        assertThat(read(changed, KEY)).isEqualTo("Cobra");
    }

    @Test
    void aKeyTheTextLacksIsAddedAtTheEndWithItsDots() throws InvalidConfigurationException {
        String withoutLeaf = "enchant:\n  viper:\n    description: \"Bites.\"\n";
        String withoutSection = "other: 1";
        String windows = "other: 1\r\nmore: 2";

        assertThat(LangEdit.set(withoutLeaf, KEY, "Cobra")).contains(withoutLeaf + KEY + ": \"Cobra\"\n");
        assertThat(LangEdit.set(withoutSection, KEY, "Cobra")).contains("other: 1\n" + KEY + ": \"Cobra\"\n");
        assertThat(LangEdit.set(windows, KEY, "Cobra")).contains(windows + "\r\n" + KEY + ": \"Cobra\"\r\n");
        assertThat(LangEdit.set("", KEY, "Cobra")).contains(KEY + ": \"Cobra\"\n");
        assertThat(read(LangEdit.set(withoutLeaf, KEY, "Cobra").orElseThrow(), KEY)).isEqualTo("Cobra");
        assertThat(LangEdit.set("enchant:\n# nothing yet\nother: 1\n", KEY, "Cobra"))
            .contains("enchant:\n# nothing yet\nother: 1\n" + KEY + ": \"Cobra\"\n");
        assertThat(LangEdit.set("enchant:\n  viper:\n  venom:\n    name: V\n", KEY, "Cobra"))
            .contains("enchant:\n  viper:\n  venom:\n    name: V\n" + KEY + ": \"Cobra\"\n");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "enchant:\n  \"viper\":\n    name: \"Viper\"\n",
        "\"enchant.viper.name\": \"Viper\"\n",
        "enchant:\n  viper:\n    'name': Viper\n",
        "enchant:\n  viper:\n    name : Viper\n",
        "enchant.viper.name : Viper\n",
        "enchant: {viper: {name: Viper}}\n",
        "\uFEFF\"enchant\":\n  viper:\n    name: Viper\n",
        "other: [\n"})
    void aKeyTheTextHoldsInAnotherWritingIsNotAddedASecondTime(String text) {
        assertThat(LangEdit.set(text, KEY, "Cobra")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "enchant:\n  viper:\n    name: |\n      Viper\n",
        "enchant:\n  viper:\n    name: >-\n      Viper\n",
        "enchant:\n  viper:\n    name:\n      - Viper\n",
        "enchant:\n  viper:\n    name: [Viper]\n",
        "enchant:\n  viper:\n    name: \"Vi\n      per\"\n",
        "enchant:\n  viper:\n    name: 'Vi\n      per'\n",
        "enchant:\n  viper:\n    name: &anchor Viper\n",
        "enchant:\n  viper:\n    name: !!str Viper\n",
        "enchant:\n  viper:\n    name: \"Viper\" more\n",
        "enchant:\n  viper:\n    name: \"Viper\"# no comment\n",
        "enchant:\n  viper: {name: Viper}\n",
        "enchant:\n  viper:\n\t  name: Viper\n",
        "other: 1\n...\n",
        "other: 1\n...\n\n"})
    void aTextInAFormItDoesNotChangeGivesNothing(String text) {
        assertThat(LangEdit.set(text, KEY, "Cobra")).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"say \"hi\"", "back\\slash", "key: value", "Rank #1", " #1", "tab\there", "line\nbreak",
        "\u0007bell\r", "\u00e9\u4e2d \uD83D\uDE00", "'single'", "", "\u2028 \uFEFF"})
    void aQuotedValueReadsBackAsItWas(String value) throws InvalidConfigurationException {
        assertThat(LangEdit.quoted(value)).startsWith("\"").endsWith("\"").doesNotContain("\n").doesNotContain("\t");
        assertThat(read(LangEdit.set(NESTED, KEY, value).orElseThrow(), KEY)).isEqualTo(value);
    }

    @Test
    void aTextTwoAndFourLevelsDeepIsSetAndEveryOtherByteStays() {
        assertThat(LangEdit.set(DEEP, "book.name", "Tome")).contains(DEEP.replace("\"Book\"", "\"Tome\""));
        assertThat(LangEdit.set(DEEP, "gui.shop.blacksmith.name", "Forge"))
            .contains(DEEP.replace("\"Smith\"", "\"Forge\""));
        assertThat(LangEdit.set(DEEP, "gui.shop.title", "Store"))
            .contains(DEEP.replace("\"Shop\" # at", "\"Store\" # at"));
    }

    @Test
    void aDeepKeyWrittenWithAllItsDotsIsSet() {
        String dotted = "other: 1\ngui.shop.blacksmith.name: Smith # old\n";

        assertThat(LangEdit.set(dotted, "gui.shop.blacksmith.name", "Forge"))
            .contains("other: 1\ngui.shop.blacksmith.name: \"Forge\" # old\n");
    }

    @Test
    void aDeepKeyTheTextLacksIsAddedWithItsDots() throws InvalidConfigurationException {
        String changed = LangEdit.set(DEEP, "gui.shop.info.name", "Info").orElseThrow();

        assertThat(changed).isEqualTo(DEEP + "gui.shop.info.name: \"Info\"\n");
        assertThat(read(changed, "gui.shop.info.name")).isEqualTo("Info");
        assertThat(read(changed, "gui.shop.title")).isEqualTo("Shop");
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "gui:\n  shop.blacksmith:\n    name: Smith\n",
        "gui.shop:\n  blacksmith:\n    name: Smith\n",
        "gui:\n  shop: {blacksmith: {name: Smith}}\n",
        "gui:\n  shop:\n    blacksmith:\n\t      name: Smith\n"})
    void aDeepKeyWrittenPartlyWithDotsOrInBracesIsNotAddedASecondTime(String text) {
        assertThat(LangEdit.set(text, "gui.shop.blacksmith.name", "Forge")).isEmpty();
        assertThat(LangEdit.setLines(text, "gui.shop.blacksmith.name", List.of("Forge"))).isEmpty();
    }

    @Test
    void aListOfTheSameLengthKeepsItsItemCommentsCommentLinesAndBlankLines() throws InvalidConfigurationException {
        String changed = LangEdit.setLines(DEEP, LIST, List.of("1", "2 # two", "3")).orElseThrow();

        assertThat(changed).isEqualTo(DEEP.replace("- \"one\" # the", "- \"1\" # the")
            .replace("- 'two'", "- \"2 # two\"").replace("- three", "- \"3\""));
        assertThat(list(changed, LIST)).containsExactly("1", "2 # two", "3");
    }

    @Test
    void aLongerListAddsItsLinesBehindTheLastItemWithItsIndent() throws InvalidConfigurationException {
        String changed = LangEdit.setLines(DEEP, LIST, List.of("1", "2", "3", "4", "5")).orElseThrow();

        assertThat(changed).isEqualTo(DEEP.replace("- \"one\" # the", "- \"1\" # the")
            .replace("- 'two'", "- \"2\"").replace("- three\n", "- \"3\"\n    - \"4\"\n    - \"5\"\n"));
        assertThat(list(changed, LIST)).containsExactly("1", "2", "3", "4", "5");
        assertThat(read(changed, "book.added")).isEqualTo("Added.");
    }

    @Test
    void aShorterListDropsTheItemsBeyondItAndKeepsTheComments() throws InvalidConfigurationException {
        String changed = LangEdit.setLines(DEEP, LIST, List.of("only")).orElseThrow();

        assertThat(changed).isEqualTo(DEEP.replace("- \"one\" # the", "- \"only\" # the")
            .replace("    - 'two'\n", "").replace("    - three\n", ""));
        assertThat(changed).contains("    # between\n\n  added:");
        assertThat(list(changed, LIST)).containsExactly("only");
    }

    @Test
    void aListAtTheEndOfATextWithoutALineEndGrowsAndShrinks() throws InvalidConfigurationException {
        String open = "book:\n  lore:\n    - a\n    - b";

        assertThat(LangEdit.setLines(open, LIST, List.of("1", "2", "3")))
            .contains("book:\n  lore:\n    - \"1\"\n    - \"2\"\n    - \"3\"");
        assertThat(LangEdit.setLines(open, LIST, List.of("1"))).contains("book:\n  lore:\n    - \"1\"");
        assertThat(LangEdit.setLines("book.lore:\n- a\n", LIST, List.of("1"))).isEmpty();
        assertThat(list(LangEdit.setLines("book.lore: # shown\n  - a\n", LIST, List.of("1", "2")).orElseThrow(),
            LIST)).containsExactly("1", "2");
    }

    @Test
    void aListTheTextLacksIsAddedAtTheEndWithItsDots() throws InvalidConfigurationException {
        String changed = LangEdit.setLines(DEEP, "gui.shop.info.lore", List.of("a \"b\"", "")).orElseThrow();

        assertThat(changed).isEqualTo(DEEP + "gui.shop.info.lore:\n  - \"a \\\"b\\\"\"\n  - \"\"\n");
        assertThat(list(changed, "gui.shop.info.lore")).containsExactly("a \"b\"", "");
        assertThat(list(changed, LIST)).containsExactly("one", "two", "three");
        assertThat(LangEdit.setLines("", LIST, List.of("a"))).contains("book.lore:\n  - \"a\"\n");
        assertThat(LangEdit.setLines("other: 1\n...\n", LIST, List.of("a"))).isEmpty();
        assertThat(LangEdit.setLines("other: [\n", LIST, List.of("a"))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {
        "book:\n  lore: [a, b]\n",
        "book:\n  lore: []\n",
        "book:\n  lore: a\n",
        "book:\n  lore:\n    - |\n      a\n",
        "book:\n  lore:\n    - - a\n",
        "book:\n  lore:\n    - a: b\n",
        "book:\n  lore:\n    - a:\n",
        "book:\n  lore:\n    -\n",
        "book:\n  lore:\n    - &anchor a\n",
        "book:\n  lore:\n    - \"a\n      b\"\n",
        "book:\n  lore:\n    - a\n      b\n",
        "book:\n  lore:\n    - a\n     - b\n",
        "book:\n  lore:\n\t  - a\n",
        "book:\n  lore:\n  \t- a\n",
        "book:\n  lore:\n    - a\nbook.lore:\n  - b\n",
        "book:\n  lore:\n  other: 1\n",
        "book:\n  lore:\n    name: a\n"})
    void aListInAFormItDoesNotChangeGivesNothing(String text) {
        assertThat(LangEdit.setLines(text, LIST, List.of("x", "y"))).isEmpty();
    }

    @Test
    void anEmptyListOfValuesGivesNothing() {
        assertThat(LangEdit.setLines(DEEP, LIST, List.of())).isEmpty();
    }

    @Test
    void lineEndingsAndAByteOrderMarkStayForAList() {
        String windows = "\uFEFF" + DEEP.replace("\n", "\r\n");

        assertThat(LangEdit.setLines(windows, LIST, List.of("1", "2", "3", "4"))).contains("\uFEFF"
            + DEEP.replace("- \"one\" # the", "- \"1\" # the").replace("- 'two'", "- \"2\"")
                .replace("- three\n", "- \"3\"\n    - \"4\"\n").replace("\n", "\r\n"));
        assertThat(LangEdit.setLines(windows, "gui.shop.info.lore", List.of("a")))
            .contains(windows + "gui.shop.info.lore:\r\n  - \"a\"\r\n");
        assertThat(LangEdit.set(windows, "gui.shop.blacksmith.name", "Forge"))
            .contains(windows.replace("\"Smith\"", "\"Forge\""));
    }
}
