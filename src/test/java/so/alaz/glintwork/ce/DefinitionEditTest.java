package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class DefinitionEditTest {

    private static final String FILE = """
        # A hit may poison the victim.
        config-version: 1
        max-level: 3
        groups: [sword]
        categories: [common, rare, legendary]
        triggers:
          - trigger: melee_hit
            chance: {base: 10, per-level: 5}
            effects:
              - {type: potion, potion: poison}
        """;

    @Test
    void aRootValueIsReplacedOnItsLineAndEveryOtherLineStays() {
        assertThat(DefinitionEdit.root(FILE, "max-level", "5")).contains(FILE.replace("max-level: 3", "max-level: 5"));
        assertThat(DefinitionEdit.root(FILE, "categories", "[mythical]"))
            .contains(FILE.replace("categories: [common, rare, legendary]", "categories: [mythical]"));
    }

    @Test
    void aRootKeyTheFileLacksIsAddedBeforeTheBehaviour() {
        assertThat(DefinitionEdit.root(FILE, "enabled", "false"))
            .contains(FILE.replace("triggers:", "enabled: false\ntriggers:"));
        assertThat(DefinitionEdit.root("max-level: 1\npassive:\n  - {type: potion}\n", "conflicts", "[blast]"))
            .contains("max-level: 1\nconflicts: [blast]\npassive:\n  - {type: potion}\n");
        assertThat(DefinitionEdit.root("max-level: 1\n", "enabled", "false")).isEmpty();
    }

    @Test
    void aValueWrittenOverSeveralLinesIsNotChanged() {
        String block = FILE.replace("groups: [sword]", "groups:\n  - sword");
        assertThat(DefinitionEdit.root(block, "groups", "[axe]")).isEmpty();
        assertThat(DefinitionEdit.root(FILE.replace("groups: [sword]", "groups: [sword,\n  axe]"), "groups", "[axe]"))
            .isEmpty();
        assertThat(DefinitionEdit.root(block, "max-level", "4"))
            .contains(block.replace("max-level: 3", "max-level: 4"));
    }

    @Test
    void theLineEndingsOfTheFileAreKept() {
        String windows = FILE.replace("\n", "\r\n");

        assertThat(DefinitionEdit.root(windows, "max-level", "5"))
            .contains(windows.replace("max-level: 3", "max-level: 5"));
        assertThat(DefinitionEdit.root(windows, "enabled", "false"))
            .contains(windows.replace("triggers:", "enabled: false\r\ntriggers:"));
        assertThat(DefinitionEdit.chance(windows, "{base: 1, per-level: 2}"))
            .contains(windows.replace("{base: 10, per-level: 5}", "{base: 1, per-level: 2}"));
    }

    @Test
    void theOneChanceIsReplacedInEitherFormAndInTheFirstLineOfAnEntry() {
        assertThat(DefinitionEdit.chance(FILE, "{base: 20, per-level: 0}"))
            .contains(FILE.replace("{base: 10, per-level: 5}", "{base: 20, per-level: 0}"));
        assertThat(DefinitionEdit.chance(FILE.replace("{base: 10, per-level: 5}", "5"), "{base: 7, per-level: 1}"))
            .contains(FILE.replace("{base: 10, per-level: 5}", "{base: 7, per-level: 1}"));
        assertThat(DefinitionEdit.chance("triggers:\n  - chance: 5\n    trigger: melee_hit\n",
            "{base: 9, per-level: 0}"))
            .contains("triggers:\n  - chance: {base: 9, per-level: 0}\n    trigger: melee_hit\n");
    }

    @Test
    void aCommentAfterTheValueIsKept() {
        String commented = FILE.replace("max-level: 3", "max-level: 3 # lowered in season 2")
            .replace("per-level: 5}", "per-level: 5}  # tuned");

        assertThat(DefinitionEdit.root(commented, "max-level", "5"))
            .contains(commented.replace("max-level: 3 #", "max-level: 5 #"));
        assertThat(DefinitionEdit.chance(commented, "{base: 1, per-level: 2}"))
            .contains(commented.replace("{base: 10, per-level: 5}  # tuned", "{base: 1, per-level: 2}  # tuned"));
        assertThat(DefinitionEdit.root(commented.replace("groups: [sword]", "groups: # the items\n  - sword"),
            "groups", "[axe]")).isEmpty();
    }

    @Test
    void noChanceSeveralChancesOrAChanceOverSeveralLinesIsNotChanged() {
        assertThat(DefinitionEdit.chance(FILE.replace("    chance: {base: 10, per-level: 5}\n", ""), "5")).isEmpty();
        assertThat(DefinitionEdit.chance(FILE + "  - trigger: kill\n    chance: 5\n", "5")).isEmpty();
        assertThat(DefinitionEdit.chance(FILE.replace("{base: 10, per-level: 5}", "\n      base: 10"), "5")).isEmpty();
        assertThat(DefinitionEdit.chance(FILE.replace("per-level: 5}", "\n      per-level: 5}"), "5")).isEmpty();
    }
}
