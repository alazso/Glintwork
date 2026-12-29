package so.alaz.glintwork.editor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.ShippedTypes;

class DefinitionEditsTest {

    private static final Set<String> GROUPS = Set.of("armor", "helmet", "sword", "boots");
    private static final Set<String> CATEGORIES = Set.of("common", "rare", "legendary", "on");
    private static final String SIMPLE = """
        config-version: 1
        max-level: 3
        groups: [sword]
        categories: [rare]
        triggers:
          - trigger: melee_hit
            effects:
              - {type: heal, amount: 1}
        """;

    @TempDir
    Path data;

    private Path folder;
    private Path backups;
    private DefinitionEdits edits;

    @BeforeEach
    void setUp() throws IOException {
        folder = Files.createDirectories(data.resolve("enchantments"));
        backups = data.resolve("backups").resolve("definitions");
        DefinitionParser parser = new DefinitionParser(ShippedTypes.of(GROUPS),
            () -> new Vocabulary(GROUPS, ShippedTypes.BLOCK_GROUPS, CATEGORIES));
        edits = new DefinitionEdits(folder, backups, parser::parse);
    }

    @Test
    void theEditorWorksOnTheFilesALoadReads() {
        assertThat(DefinitionEdits.editable("glow.yml")).isTrue();
        assertThat(DefinitionEdits.editable("viper.YML")).isTrue();
        assertThat(DefinitionEdits.editable("glow.yaml")).isFalse();
        assertThat(DefinitionEdits.editable(".yml")).isFalse();
        assertThat(DefinitionEdits.editable(".hidden.yml")).isFalse();
        assertThat(DefinitionEdits.editable("../glow.yml")).isFalse();
        assertThat(DefinitionEdits.editable("sub/glow.yml")).isFalse();
        assertThat(DefinitionEdits.editable("sub\\glow.yml")).isFalse();
        assertThatThrownBy(() -> edits.read("../outside.yml")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aShippedFileKeepsEveryLineButTheThreeItSets() throws Exception {
        String shipped = shipped("acidrain.yml");
        write("acidrain.yml", shipped);
        DefinitionText text = edits.read("acidrain.yml");

        DefinitionValues values = edits.values(text);
        assertThat(values.maxLevel()).isEqualTo(3);
        assertThat(values.groups()).containsExactly("armor");
        assertThat(values.categories()).containsExactly("common", "rare", "legendary");
        assertThat(values.fixed()).isEmpty();

        String edited = edits.edit(text, new DefinitionChange(5, List.of("helmet", "boots"), List.of("rare")));

        assertThat(edited).isEqualTo(shipped.replace("max-level: 3\n", "max-level: 5\n")
            .replace("groups: [armor]\n", "groups: [helmet, boots]\n")
            .replace("categories: [common, rare, legendary]\n", "categories: [rare]\n"));
    }

    @Test
    void aSaveReplacesTheFileAndKeepsACopyOfWhatItHeld() throws Exception {
        write("glow.yml", SIMPLE);
        DefinitionText text = edits.read("glow.yml");
        String edited = edits.edit(text, new DefinitionChange(4, null, null));

        edits.write(text, edited);

        assertThat(Files.readString(folder.resolve("glow.yml"))).isEqualTo(SIMPLE.replace("max-level: 3",
            "max-level: 4"));
        try (Stream<Path> kept = Files.walk(backups)) {
            assertThat(kept.filter(Files::isRegularFile).map(path -> {
                try {
                    return Files.readString(path);
                } catch (IOException failure) {
                    throw new AssertionError(failure);
                }
            }).toList()).containsExactly(SIMPLE);
        }
    }

    @Test
    void aFileThatChangedSinceItWasReadIsNotSavedOver() throws Exception {
        write("glow.yml", SIMPLE);
        DefinitionText text = edits.read("glow.yml");
        String edited = edits.edit(text, new DefinitionChange(4, null, null));
        String meanwhile = SIMPLE.replace("max-level: 3", "max-level: 9");
        write("glow.yml", meanwhile);

        assertThatThrownBy(() -> edits.write(text, edited)).isInstanceOfSatisfying(DefinitionRefusal.class,
            refusal -> assertThat(refusal.reason()).isEqualTo(DefinitionRefusal.Reason.CHANGED));
        assertThat(Files.readString(folder.resolve("glow.yml"))).isEqualTo(meanwhile);
    }

    @Test
    void aFileThatWasDeletedSinceItWasReadIsNotWrittenAgain() throws Exception {
        write("glow.yml", SIMPLE);
        DefinitionText text = edits.read("glow.yml");
        String edited = edits.edit(text, new DefinitionChange(4, null, null));
        Files.delete(folder.resolve("glow.yml"));

        assertThatThrownBy(() -> edits.write(text, edited)).isInstanceOf(DefinitionRefusal.class);
        assertThat(folder.resolve("glow.yml")).doesNotExist();
    }

    @Test
    void windowsLineEndingsAndCommentsAfterAValueStay() throws Exception {
        String crlf = SIMPLE.replace("max-level: 3", "max-level: 3 # the highest level").replace("\n", "\r\n");
        write("glow.yml", crlf);
        DefinitionText text = edits.read("glow.yml");

        String edited = edits.edit(text, new DefinitionChange(7, List.of("sword", "armor"), null));

        assertThat(edited).isEqualTo(crlf.replace("max-level: 3 #", "max-level: 7 #")
            .replace("groups: [sword]", "groups: [sword, armor]"));
    }

    @Test
    void aFileWithAByteOrderMarkKeepsIt() throws Exception {
        String marked = "\uFEFF" + SIMPLE;
        write("glow.yml", marked);
        DefinitionText text = edits.read("glow.yml");

        String edited = edits.edit(text, new DefinitionChange(2, null, null));

        assertThat(edited).isEqualTo(marked.replace("max-level: 3", "max-level: 2"));
    }

    @Test
    void categoriesTheFileLacksGoBeforeItsTriggers() throws Exception {
        String bare = SIMPLE.replace("categories: [rare]\n", "");
        write("glow.yml", bare);
        DefinitionText text = edits.read("glow.yml");
        assertThat(edits.values(text).categories()).isEmpty();
        assertThat(edits.values(text).fixed()).isEmpty();

        String edited = edits.edit(text, new DefinitionChange(null, null, List.of("common")));

        assertThat(edited).isEqualTo(bare.replace("triggers:", "categories: [common]\ntriggers:"));
    }

    @Test
    void anEmptyListOfCategoriesIsWrittenAsOne() throws Exception {
        write("glow.yml", SIMPLE);
        DefinitionText text = edits.read("glow.yml");

        String edited = edits.edit(text, new DefinitionChange(null, null, List.of()));

        assertThat(edited).isEqualTo(SIMPLE.replace("categories: [rare]", "categories: []"));
    }

    @Test
    void anIdYamlWouldReadAsAnotherValueIsQuoted() throws Exception {
        write("glow.yml", SIMPLE);
        DefinitionText text = edits.read("glow.yml");

        String edited = edits.edit(text, new DefinitionChange(null, null, List.of("on", "rare")));

        assertThat(edited).contains("categories: [\"on\", rare]\n");
        write("glow.yml", edited);
        assertThat(edits.values(edits.read("glow.yml")).categories()).containsExactly("on", "rare");
    }

    @Test
    void keysWrittenOverSeveralLinesOrQuotedAreNotChanged() throws Exception {
        String blocks = """
            config-version: 1
            "max-level": 3
            groups:
              - sword # the main one
            categories: [rare,
              common]
            triggers:
              - trigger: melee_hit
                effects:
                  - {type: heal, amount: 1}
            """;
        write("glow.yml", blocks);
        DefinitionText text = edits.read("glow.yml");

        DefinitionValues values = edits.values(text);

        assertThat(values.fixed()).containsExactlyInAnyOrder(DefinitionKey.MAX_LEVEL, DefinitionKey.GROUPS,
            DefinitionKey.CATEGORIES);
        assertThat(values.maxLevel()).isEqualTo(3);
        assertThat(values.groups()).containsExactly("sword");
        assertThat(values.categories()).containsExactly("rare", "common");
        for (DefinitionChange change : List.of(new DefinitionChange(4, null, null),
            new DefinitionChange(null, List.of("armor"), null), new DefinitionChange(null, null, List.of()))) {
            assertThatThrownBy(() -> edits.edit(text, change)).isInstanceOfSatisfying(DefinitionRefusal.class,
                refusal -> assertThat(refusal.reason()).isEqualTo(DefinitionRefusal.Reason.FORM));
        }
    }

    @Test
    void aBlockListOfPlainIdsBecomesOneLine() throws Exception {
        String saved = """
            config-version: 1
            max-level: 3
            groups: # where it goes
            - sword
            - armor
            categories:
              - rare
            triggers:
              - trigger: melee_hit
                effects:
                  - {type: heal, amount: 1}
            """.replace("\n", "\r\n");
        write("glow.yml", saved);
        DefinitionText text = edits.read("glow.yml");
        assertThat(edits.values(text).fixed()).isEmpty();
        assertThat(edits.values(text).groups()).containsExactly("sword", "armor");

        String edited = edits.edit(text, new DefinitionChange(null, List.of("boots"), List.of("rare", "common")));

        assertThat(edited).isEqualTo(saved.replace("groups: # where it goes\r\n- sword\r\n- armor\r\n",
            "groups: [boots] # where it goes\r\n").replace("categories:\r\n  - rare\r\n",
            "categories: [rare, common]\r\n"));
    }

    @Test
    void aKeyOnTwoLinesOrInATextThatBreaksLinesOtherwiseIsNotChanged() throws Exception {
        write("twice.yml", SIMPLE.replace("max-level: 3\n", "max-level: 3\nmax-level: 4\n"));
        write("carriage.yml", SIMPLE.replace("categories: [rare]\n", "categories: [rare]\r# a note\r"));

        assertThat(edits.values(edits.read("twice.yml")).fixed()).containsExactly(DefinitionKey.MAX_LEVEL);
        DefinitionValues carriage = edits.values(edits.read("carriage.yml"));
        assertThat(carriage.fixed()).containsExactlyInAnyOrder(DefinitionKey.MAX_LEVEL, DefinitionKey.GROUPS,
            DefinitionKey.CATEGORIES);
        assertThat(carriage.chances()).singleElement()
            .satisfies(entry -> assertThat(entry.state()).isEqualTo(TriggerChance.State.FIXED));
    }

    @Test
    void aKeyWhoseEditWouldChangeAnotherValueIsMarkedWhenTheEditorReadsIt() throws Exception {
        write("glow.yml", SIMPLE.replace("max-level: 3", "enabled: &top true\nmax-level: &top 3")
            .replace("{type: heal, amount: 1}", "{type: heal, amount: *top}"));

        assertThat(edits.values(edits.read("glow.yml")).fixed()).containsExactly(DefinitionKey.MAX_LEVEL);
    }

    @Test
    void aFileOfANewerLayoutIsLeftAloneAsALoadReadsTheVersion() throws Exception {
        for (String version : List.of("2", "\"2\"", "' 7 '")) {
            write("glow.yml", SIMPLE.replace("config-version: 1", "config-version: " + version));
            DefinitionText text = edits.read("glow.yml");

            assertThatThrownBy(() -> edits.values(text)).as(version).isInstanceOfSatisfying(DefinitionRefusal.class,
                refusal -> assertThat(refusal.reason()).isEqualTo(DefinitionRefusal.Reason.NEWER));
        }
        for (String version : List.of("4294967297", "\"1\"", "\"1234567890\"", "soon")) {
            write("glow.yml", SIMPLE.replace("config-version: 1", "config-version: " + version));

            assertThat(edits.values(edits.read("glow.yml")).maxLevel()).as(version).isEqualTo(3);
        }
    }

    @Test
    void anEditThatWouldChangeAnotherValueIsRefused() throws Exception {
        String anchored = SIMPLE.replace("max-level: 3", "enabled: &top true\nmax-level: &top 3")
            .replace("{type: heal, amount: 1}", "{type: heal, amount: *top}");
        write("glow.yml", anchored);
        DefinitionText text = edits.read("glow.yml");

        assertThatThrownBy(() -> edits.edit(text, new DefinitionChange(4, null, null)))
            .isInstanceOfSatisfying(DefinitionRefusal.class,
                refusal -> assertThat(refusal.reason()).isEqualTo(DefinitionRefusal.Reason.FORM));
    }

    @Test
    void anErrorAtAKeyTheEditSetsRefusesIt() throws Exception {
        write("glow.yml", SIMPLE);
        DefinitionText text = edits.read("glow.yml");

        assertThatThrownBy(() -> edits.edit(text, new DefinitionChange(null, List.of("pickaxe"), null)))
            .isInstanceOfSatisfying(DefinitionRefusal.class, refusal -> {
                assertThat(refusal.reason()).isEqualTo(DefinitionRefusal.Reason.ERROR);
                assertThat(refusal.detail()).startsWith("groups[0] ").contains("pickaxe");
            });
    }

    @Test
    void errorsAtOtherKeysDoNotHoldAnEditBack() throws Exception {
        String broken = SIMPLE.replace("groups: [sword]", "groups: [swrod]").replace("trigger: melee_hit",
            "trigger: no_such_trigger");
        write("glow.yml", broken);
        DefinitionText text = edits.read("glow.yml");

        String fixed = edits.edit(text, new DefinitionChange(null, List.of("sword"), null));

        assertThat(fixed).isEqualTo(broken.replace("groups: [swrod]", "groups: [sword]"));
        assertThat(edits.values(text).groups()).containsExactly("swrod");
    }

    @Test
    void whatAFileHoldsIsReadAsTheParserReadsIt() throws Exception {
        String loose = SIMPLE.replace("max-level: 3", "max-level: lots").replace("groups: [sword]", "groups: sword")
            .replace("categories: [rare]", "categories: [rare, rare, common]");
        write("glow.yml", loose);

        DefinitionValues values = edits.values(edits.read("glow.yml"));

        assertThat(values.maxLevel()).isNull();
        assertThat(values.groups()).containsExactly("sword");
        assertThat(values.categories()).containsExactly("rare", "common");
        assertThat(values.fixed()).isEmpty();
    }

    @Test
    void aFileThatIsGoneNotTextOrNotYamlIsRefused() throws Exception {
        assertThatThrownBy(() -> edits.read("missing.yml")).isInstanceOfSatisfying(DefinitionRefusal.class,
            refusal -> assertThat(refusal.reason()).isEqualTo(DefinitionRefusal.Reason.GONE));
        Files.write(folder.resolve("binary.yml"), new byte[] {(byte) 0xC3, (byte) 0x28});
        assertThatThrownBy(() -> edits.read("binary.yml")).isInstanceOfSatisfying(DefinitionRefusal.class,
            refusal -> assertThat(refusal.reason()).isEqualTo(DefinitionRefusal.Reason.NOT_TEXT));
        write("broken.yml", "max-level: [3\n");
        DefinitionText broken = edits.read("broken.yml");
        assertThatThrownBy(() -> edits.values(broken)).isInstanceOfSatisfying(DefinitionRefusal.class,
            refusal -> assertThat(refusal.reason()).isEqualTo(DefinitionRefusal.Reason.NOT_YAML));
    }

    @Test
    void aFileWithNoBehaviourKeyCannotGetMissingCategories() throws Exception {
        write("glow.yml", "config-version: 1\nmax-level: 3\ngroups: [sword]\n");

        DefinitionValues values = edits.values(edits.read("glow.yml"));

        assertThat(values.fixed()).containsExactly(DefinitionKey.CATEGORIES);
    }

    @Test
    void aChangeNamesEachIdOnceAndAtLeastOneItemGroup() {
        assertThat(new DefinitionChange(null, List.of("sword", "sword", "armor"), null).groups())
            .containsExactly("sword", "armor");
        assertThatThrownBy(() -> new DefinitionChange(null, List.of(), null))
            .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DefinitionChange(0, null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new DefinitionChange(256, null, null)).isInstanceOf(IllegalArgumentException.class);
        assertThat(new DefinitionChange(null, null, null).empty()).isTrue();
    }

    private void write(String file, String text) throws IOException {
        Files.writeString(folder.resolve(file), text, StandardCharsets.UTF_8);
    }

    private static String shipped(String file) throws IOException {
        try (InputStream in = DefinitionEditsTest.class.getResourceAsStream("/enchantments/" + file)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
