package so.alaz.glintwork.editor;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.ShippedTypes;

/** The chance of the trigger entries, as {@link DefinitionEdits} reads and sets it in the text of a file. */
class DefinitionChanceEditsTest {

    private static final Set<String> GROUPS = Set.of("armor", "helmet", "sword", "boots");
    private static final Set<String> CATEGORIES = Set.of("common", "rare", "legendary");
    private static final String HEAD = """
        config-version: 1
        max-level: 3
        groups: [sword]
        triggers:
        """;
    private static final String HIT = """
          - trigger: melee_hit
            effects:
              - {type: heal, amount: 1}
        """;
    private static final String FLIGHT = """
          - trigger: interval
            chance: 50
            effects:
              - type: flight
                worlds: [world]
                regions: []
                enemy-radius: 25
                warning: 3s
        """;

    @TempDir
    Path data;

    private Path folder;
    private DefinitionEdits edits;

    @BeforeEach
    void setUp() throws IOException {
        folder = Files.createDirectories(data.resolve("enchantments"));
        DefinitionParser parser = new DefinitionParser(ShippedTypes.of(GROUPS),
            () -> new Vocabulary(GROUPS, ShippedTypes.BLOCK_GROUPS, CATEGORIES));
        edits = new DefinitionEdits(folder, data.resolve("backups"), parser::parse);
    }

    @Test
    void everyShippedEntryTakesItsChanceOnOneLineAndOnlyTheFlightOfWingsTakesNone() throws Exception {
        int entries = 0;
        for (String file : shippedFiles()) {
            String shipped = shipped(file);
            write(file, shipped);
            DefinitionText text = edits.read(file);
            DefinitionValues values = edits.chanceless(text, edits.values(text));
            for (TriggerChance entry : values.chances()) {
                entries++;
                if (file.equals("wings.yml")) {
                    assertThat(entry.state()).as(file).isEqualTo(TriggerChance.State.NONE);
                    assertThatThrownBy(() -> edits.edit(text, chance(entry.index(), entry.shown().baseMoved(-1))))
                        .isInstanceOfSatisfying(DefinitionRefusal.class, refusal -> assertThat(refusal.reason())
                            .isEqualTo(DefinitionRefusal.Reason.ERROR));
                    continue;
                }
                assertThat(entry.state()).as(file + " " + entry.index()).isEqualTo(TriggerChance.State.EDITABLE);
                String edited = edits.edit(text, chance(entry.index(), entry.shown().perLevelMoved(1)));
                assertThat(oneLineApart(shipped, edited)).as(file + " " + entry.index()).isTrue();
            }
        }
        assertThat(entries).isGreaterThan(100);
    }

    @Test
    void aChanceOnTheLineOfItsKeyIsReplacedThereAndTheRestOfTheFileStays() throws Exception {
        String shipped = shipped("acidrain.yml");
        write("acidrain.yml", shipped);
        DefinitionText text = edits.read("acidrain.yml");
        TriggerChance entry = edits.values(text).chances().getFirst();

        assertThat(entry.trigger()).isEqualTo("interval");
        assertThat(entry.effects()).containsExactly("aura_potion");
        assertThat(entry.chance()).isEqualTo(new DefinitionChance(5, 5, null));

        assertThat(edits.edit(text, chance(0, new DefinitionChance(7.5, 0, null)))).isEqualTo(shipped.replace(
            "    chance: {base: 5, per-level: 5}\n", "    chance: {base: 7.5, per-level: 0}\n"));
    }

    @Test
    void aNumberStaysANumberWhileTheChanceHasNoPerLevel() throws Exception {
        String shipped = shipped("sandstorm.yml");
        write("sandstorm.yml", shipped);
        DefinitionText text = edits.read("sandstorm.yml");
        assertThat(edits.values(text).chances().getFirst().chance()).isEqualTo(new DefinitionChance(5, 0, null));

        assertThat(edits.edit(text, chance(0, new DefinitionChance(8, 0, null))))
            .isEqualTo(shipped.replace("    chance: 5\n", "    chance: 8\n"));
        assertThat(edits.edit(text, chance(0, new DefinitionChance(8, 2, null))))
            .isEqualTo(shipped.replace("    chance: 5\n", "    chance: {base: 8, per-level: 2}\n"));
    }

    @Test
    void anEntryWithNoChanceGetsOneUnderItsDashLineWithItsLineEnding() throws Exception {
        String crlf = (HEAD + HIT + HIT.replace("amount: 1", "amount: 2")).replace("\n", "\r\n");
        write("glow.yml", crlf);
        DefinitionText text = edits.read("glow.yml");
        assertThat(edits.values(text).chances()).extracting(TriggerChance::chance).containsExactly(null, null);

        TreeMap<Integer, DefinitionChance> both = new TreeMap<>(Map.of(0, new DefinitionChance(10, 0, null),
            1, new DefinitionChance(20, 5, null)));
        String edited = edits.edit(text, new DefinitionChange(4, null, null, both));

        assertThat(edited).isEqualTo((HEAD.replace("max-level: 3", "max-level: 4")
            + HIT.replace("melee_hit\n", "melee_hit\n    chance: 10\n")
            + HIT.replace("amount: 1", "amount: 2")
                .replace("melee_hit\n", "melee_hit\n    chance: {base: 20, per-level: 5}\n"))
            .replace("\n", "\r\n"));
    }

    @Test
    void anUpgradedFileTakesItsBlockChanceOnOneLine() throws Exception {
        String upgraded = """
            max-level: 3
            groups:
            - sword
            triggers:
            - trigger: melee_hit
              chance:
                base: 5
                per-level: 5
              effects:
              - type: heal
                amount: 1
            conflicts:
            - viper
            config-version: 1
            """;
        write("glow.yml", upgraded);
        DefinitionText text = edits.read("glow.yml");
        TriggerChance entry = edits.values(text).chances().getFirst();
        assertThat(edits.values(text).chances()).hasSize(1);
        assertThat(entry.state()).isEqualTo(TriggerChance.State.EDITABLE);

        assertThat(edits.edit(text, chance(0, entry.shown().baseMoved(2)))).isEqualTo(upgraded.replace(
            "  chance:\n    base: 5\n    per-level: 5\n", "  chance: {base: 7, per-level: 5}\n"));
    }

    @Test
    void theLinesUnderABlockChanceStayByteForByte() throws Exception {
        String commented = HEAD + """
              - trigger: melee_hit
                chance: # how often
                  base: 5
                  per-level: 5
                # at most once every 5 seconds

                cooldown: 5s
                effects:
                  - {type: heal, amount: 1}
            """;
        write("glow.yml", commented);
        DefinitionText text = edits.read("glow.yml");

        assertThat(edits.edit(text, chance(0, new DefinitionChance(6, 5, null)))).isEqualTo(commented.replace(
            "    chance: # how often\n      base: 5\n      per-level: 5\n",
            "    chance: {base: 6, per-level: 5} # how often\n"));

        write("split.yml", commented.replace("      base: 5\n", "      base: 5\n      # five more each level\n"));
        assertThat(edits.values(edits.read("split.yml")).chances().getFirst().state())
            .isEqualTo(TriggerChance.State.FIXED);
    }

    @Test
    void aChanceALoadWouldNotReadIsShownFixedAndTheOtherKeysStillSave() throws Exception {
        for (String held : List.of("{base: 10, increase: 5}", "{base: 10, Max: 40}", "150", "{base: 30, max: 20}",
            "5%", "{per-level: 5}", ".inf", "\"5\"", "{base: 5, per-level: five}")) {
            write("glow.yml", HEAD + HIT.replace("melee_hit\n", "melee_hit\n    chance: " + held + "\n"));
            DefinitionText text = edits.read("glow.yml");
            DefinitionValues values = edits.values(text);

            assertThat(values.chances()).as(held).singleElement().satisfies(entry -> {
                assertThat(entry.state()).isEqualTo(TriggerChance.State.FIXED);
                assertThat(entry.chance()).isNull();
            });
            assertThat(edits.edit(text, new DefinitionChange(4, null, null))).as(held).contains("max-level: 4\n");
            assertThatThrownBy(() -> edits.edit(text, chance(0, new DefinitionChance(10, 0, null)))).as(held)
                .isInstanceOf(DefinitionRefusal.class);
        }
    }

    @Test
    void aChanceKeyWrittenWithADotIsFixedAsALoadReadsItIntoTheChance() throws Exception {
        for (String held : List.of("chance.base: 5", "chance: 5\n    chance.per-level: 2")) {
            write("glow.yml", HEAD + HIT.replace("melee_hit\n", "melee_hit\n    " + held + "\n"));
            DefinitionText text = edits.read("glow.yml");

            assertThat(edits.values(text).chances()).as(held).singleElement().satisfies(entry -> {
                assertThat(entry.state()).isEqualTo(TriggerChance.State.FIXED);
                assertThat(entry.chance()).isNull();
            });
            assertThatThrownBy(() -> edits.edit(text, chance(0, new DefinitionChance(50, 3, null)))).as(held)
                .isInstanceOfSatisfying(DefinitionRefusal.class, refusal -> {
                    assertThat(refusal.reason()).isEqualTo(DefinitionRefusal.Reason.FORM);
                    assertThat(refusal.detail()).isEqualTo("triggers[0].chance");
                });
        }
    }

    @Test
    void aMaxTheFileSetsIsKeptAndReadBackAsANumber() throws Exception {
        write("glow.yml", HEAD + HIT.replace("melee_hit\n", "melee_hit\n    chance: {base: 5, max: 40}\n"));
        DefinitionText text = edits.read("glow.yml");
        TriggerChance entry = edits.values(text).chances().getFirst();
        assertThat(entry.chance()).isEqualTo(new DefinitionChance(5, 0, 40.0));
        assertThat(entry.state()).isEqualTo(TriggerChance.State.EDITABLE);

        assertThat(edits.edit(text, chance(0, entry.shown().baseMoved(50)))).contains(
            "    chance: {base: 40, per-level: 0, max: 40}\n");
    }

    @Test
    void aChanceOfAnEntryTheEditorDoesNotChangeIsRefusedWithItsPath() throws Exception {
        write("glow.yml", HEAD + HIT + HIT.replace("melee_hit\n", "melee_hit\n    chance: !!float 5\n"));
        DefinitionText text = edits.read("glow.yml");
        assertThat(edits.values(text).chances()).extracting(TriggerChance::state)
            .containsExactly(TriggerChance.State.EDITABLE, TriggerChance.State.FIXED);

        assertThatThrownBy(() -> edits.edit(text, chance(1, new DefinitionChance(10, 0, null))))
            .isInstanceOfSatisfying(DefinitionRefusal.class, refusal -> {
                assertThat(refusal.reason()).isEqualTo(DefinitionRefusal.Reason.FORM);
                assertThat(refusal.detail()).isEqualTo("triggers[1].chance");
            });
    }

    @Test
    void decimalsAndSmallNumbersAreWrittenAsTheyReadBack() throws Exception {
        write("glow.yml", HEAD + HIT);
        DefinitionText text = edits.read("glow.yml");

        for (double base : List.of(2.5, 0.0000001, 33.333, 100.0)) {
            String edited = edits.edit(text, chance(0, new DefinitionChance(base, 0, null)));
            write("edited.yml", edited);
            assertThat(edits.values(edits.read("edited.yml")).chances().getFirst().chance()).as("" + base)
                .isEqualTo(new DefinitionChance(base, 0, null));
        }
    }

    @Test
    void aChanceKeyNoLineStartsWithIsNotWrittenTwice() throws Exception {
        write("glow.yml", HEAD + """
              - "chance": 5
                trigger: melee_hit
                effects:
                  - {type: heal, amount: 1}
            """);
        DefinitionText text = edits.read("glow.yml");

        assertThat(edits.values(text).chances().getFirst().state()).isEqualTo(TriggerChance.State.FIXED);
        assertThatThrownBy(() -> edits.edit(text, chance(0, new DefinitionChance(10, 0, null))))
            .isInstanceOf(DefinitionRefusal.class);
    }

    @Test
    void eachEntryOfAFileOfTwoIsSetAlone() throws Exception {
        String shipped = shipped("rocket.yml");
        write("rocket.yml", shipped);
        DefinitionText text = edits.read("rocket.yml");
        List<TriggerChance> entries = edits.values(text).chances();
        assertThat(entries).extracting(TriggerChance::trigger).containsExactly("damage_taken", "damage_taken");
        assertThat(entries).extracting(TriggerChance::chance).containsExactly(new DefinitionChance(15, 5, null),
            null);

        assertThat(edits.edit(text, chance(0, new DefinitionChance(20, 5, null)))).isEqualTo(shipped.replace(
            "    chance: {base: 15, per-level: 5}\n", "    chance: {base: 20, per-level: 5}\n"));
        List<String> lines = shipped.lines().toList();
        int second = lines.lastIndexOf("  - trigger: damage_taken");
        List<String> expected = new ArrayList<>(lines);
        expected.add(second + 1, "    chance: 50");
        assertThat(edits.edit(text, chance(1, new DefinitionChance(50, 0, null))).lines().toList())
            .isEqualTo(expected);
    }

    @Test
    void anEntryOfAnEffectThatRunsAtEachActivationTakesNoChance() throws Exception {
        write("glow.yml", HEAD.replace("[sword]", "[boots]") + FLIGHT + HIT);
        DefinitionText text = edits.read("glow.yml");
        DefinitionValues values = edits.values(text);
        assertThat(values.chances()).extracting(TriggerChance::state)
            .containsExactly(TriggerChance.State.EDITABLE, TriggerChance.State.EDITABLE);

        assertThat(edits.chanceless(text, values).chances()).extracting(TriggerChance::state)
            .containsExactly(TriggerChance.State.NONE, TriggerChance.State.EDITABLE);
        assertThat(edits.edit(text, chance(1, new DefinitionChance(10, 0, null))))
            .contains("  - trigger: melee_hit\n    chance: 10\n");
        assertThatThrownBy(() -> edits.edit(text, chance(0, new DefinitionChance(10, 0, null))))
            .isInstanceOfSatisfying(DefinitionRefusal.class, refusal -> {
                assertThat(refusal.reason()).isEqualTo(DefinitionRefusal.Reason.ERROR);
                assertThat(refusal.detail()).startsWith("triggers[0].chance ");
            });
    }

    @Test
    void anEntryInAnotherFormIsFixedAndTheOthersStillTakeTheirChance() throws Exception {
        write("bare.yml", HEAD + """
              -
                trigger: melee_hit
                effects:
                  - {type: heal, amount: 1}
            """ + HIT);
        write("flow.yml", HEAD + "  - {trigger: melee_hit, effects: [{type: heal, amount: 1}]}\n" + HIT);

        for (String file : List.of("bare.yml", "flow.yml")) {
            assertThat(edits.values(edits.read(file)).chances()).as(file).extracting(TriggerChance::state)
                .containsExactly(TriggerChance.State.FIXED, TriggerChance.State.EDITABLE);
        }
    }

    @Test
    void aFileWithoutTriggersHoldsNoChance() throws Exception {
        write("glow.yml", HEAD.replace("triggers:\n", "passive:\n  - {type: potion, potion: speed}\n"));

        assertThat(edits.values(edits.read("glow.yml")).chances()).isEmpty();
    }

    private static DefinitionChange chance(int index, DefinitionChance chance) {
        return new DefinitionChange(null, null, null, new TreeMap<>(Map.of(index, chance)));
    }

    /** Whether {@code edited} is {@code text} with one line replaced or one line added. */
    private static boolean oneLineApart(String text, String edited) {
        List<String> before = text.lines().toList();
        List<String> after = edited.lines().toList();
        if (before.size() == after.size()) {
            int apart = 0;
            for (int index = 0; index < before.size(); index++) {
                apart += before.get(index).equals(after.get(index)) ? 0 : 1;
            }
            return apart == 1;
        }
        if (after.size() != before.size() + 1) {
            return false;
        }
        for (int index = 0; index < after.size(); index++) {
            List<String> without = new ArrayList<>(after);
            without.remove(index);
            if (without.equals(before)) {
                return true;
            }
        }
        return false;
    }

    private void write(String file, String text) throws IOException {
        Files.writeString(folder.resolve(file), text, StandardCharsets.UTF_8);
    }

    private static List<String> shippedFiles() throws IOException {
        try (InputStream in = DefinitionChanceEditsTest.class.getResourceAsStream("/enchantments/index.txt")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).lines().map(String::strip)
                .filter(line -> line.endsWith(".yml")).toList();
        }
    }

    private static String shipped(String file) throws IOException {
        try (InputStream in = DefinitionChanceEditsTest.class.getResourceAsStream("/enchantments/" + file)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
