package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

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
}
