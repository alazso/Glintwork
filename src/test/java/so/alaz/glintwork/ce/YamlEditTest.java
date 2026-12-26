package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;

class YamlEditTest {

    private static final String TEXT = """
        # The tiers.
        config-version: 1

        categories:
          common:
            rarity: 1
            cost: 20   # books
            success: {min: 40, max: 90}
            levels: 2
            color: gray
          # The rare tier.
          rare:
            cost: "40"
            name: 'It''s rare'  # shown
            color: aqua

        enchanting:
          # The limit.
          limit: 10
          grindstone-removes: false

        # The end.
        """;

    private static Optional<String> set(String text, String path, String value) {
        return YamlEdit.set(text, List.of(path.split("\\.")), value);
    }

    @Test
    void aScalarIsSetAndItsCommentStays() {
        assertThat(set(TEXT, "categories.common.cost", "35")).contains(
            TEXT.replace("cost: 20   # books", "cost: 35   # books"));
        assertThat(set(TEXT, "categories.rare.cost", "45")).contains(TEXT.replace("cost: \"40\"", "cost: 45"));
        assertThat(set(TEXT, "categories.rare.name", "Rare")).contains(
            TEXT.replace("'It''s rare'  # shown", "Rare  # shown"));
        assertThat(set(TEXT, "config-version", "2")).contains(TEXT.replace("version: 1", "version: 2"));
        assertThat(set(TEXT, "enchanting.limit", "5")).contains(TEXT.replace("limit: 10", "limit: 5"));
        assertThat(set("a:   1", "a", "2")).contains("a: 2");
        assertThat(set("a: \"x \\\" # y\" # note\n", "a", "2")).contains("a: 2 # note\n");
        assertThat(set("a: b#c # note\n", "a", "2")).contains("a: 2 # note\n");
    }

    @Test
    void lineEndingsAndAByteOrderMarkStay() {
        String windows = "\uFEFF" + TEXT.replace("\n", "\r\n");

        assertThat(set(windows, "categories.common.cost", "35")).contains(
            windows.replace("cost: 20   # books", "cost: 35   # books"));
        assertThat(set(windows, "enchanting.base-limit", "5")).contains(
            windows.replace("grindstone-removes: false\r\n", "grindstone-removes: false\r\n  base-limit: 5\r\n"));
        assertThat(set("\uFEFFa: 1", "a", "2")).contains("\uFEFFa: 2");
    }

    @Test
    void aFlowValueOnOneLineAndASingleNumberAreReplacedWhole() {
        assertThat(set(TEXT, "categories.common.success", "{min: 30, max: 90}")).contains(
            TEXT.replace("{min: 40, max: 90}", "{min: 30, max: 90}"));
        assertThat(set(TEXT, "categories.common.levels", "{min: 1, max: 2}")).contains(
            TEXT.replace("levels: 2", "levels: {min: 1, max: 2}"));
        assertThat(set("a: [1, [2, 3]] # list\n", "a", "[]")).contains("a: [] # list\n");
    }

    @Test
    void aMissingKeyIsAddedAsTheLastOfItsBlock() {
        assertThat(set(TEXT, "categories.common.lost-book", "{cost: 10}")).contains(
            TEXT.replace("    color: gray\n", "    color: gray\n    lost-book: {cost: 10}\n"));
        assertThat(set(TEXT, "enchanting.base-limit", "5")).contains(
            TEXT.replace("  grindstone-removes: false\n", "  grindstone-removes: false\n  base-limit: 5\n"));
        assertThat(set(TEXT, "categories.rare.rarity", "2")).contains(
            TEXT.replace("    color: aqua\n", "    color: aqua\n    rarity: 2\n"));
        assertThat(set(TEXT, "metrics", "true")).contains(
            TEXT.replace("  grindstone-removes: false\n", "  grindstone-removes: false\nmetrics: true\n"));
        assertThat(set("a:\n   b: 1", "a.c", "2")).contains("a:\n   b: 1\n   c: 2");
        assertThat(set("a: # empty\nb: 1\n", "a.c", "2")).contains("a: # empty\n  c: 2\nb: 1\n");
        assertThat(set("", "a", "1")).contains("a: 1\n");
        assertThat(set("# nothing\n", "a", "1")).contains("# nothing\na: 1\n");
    }

    @Test
    void aKeyWithItsValueBeneathItIsNotSet() {
        assertThat(set(TEXT, "categories.common", "1")).isEmpty();
        assertThat(set(TEXT, "enchanting", "1")).isEmpty();
        assertThat(set("a: # note\n  b: 1\n", "a", "1")).isEmpty();
        assertThat(set("a: one\n  two\n", "a", "1")).isEmpty();
    }

    @Test
    void aKeyWithSpaceBeforeItsColonIsSetOnItsLine() {
        assertThat(set("enchanting:\n  limit : 3\n  base-limit: 1\n", "enchanting.limit", "5"))
            .contains("enchanting:\n  limit : 5\n  base-limit: 1\n");
        assertThat(set("enchanting :\n  limit\t:   3 # most\n", "enchanting.limit", "5"))
            .contains("enchanting :\n  limit\t: 5 # most\n");
        assertThat(set("a:\n  lost-book : {enabled: false}\n  c: 1\n", "a.lost-book", "{enabled: true}"))
            .contains("a:\n  lost-book : {enabled: true}\n  c: 1\n");
        assertThat(set("a :\n  b: 1\n", "a.c", "2")).contains("a :\n  b: 1\n  c: 2\n");
        assertThat(set("a : 1\na: 2\n", "a", "3")).isEmpty();
        assertThat(set("a :\n  b: 1\n", "a", "3")).isEmpty();
        assertThat(set("limit x: 1\n", "limit", "3")).contains("limit x: 1\nlimit: 3\n");
    }

    @Test
    void aMissingParentIsAddedWithTheKeysBeneathIt() {
        assertThat(set(TEXT, "metrics.enabled", "false")).contains(TEXT.replace("  grindstone-removes: false\n",
            "  grindstone-removes: false\nmetrics:\n  enabled: false\n"));
        assertThat(set(TEXT, "categories.epic.cost", "5")).contains(
            TEXT.replace("    color: aqua\n", "    color: aqua\n  epic:\n    cost: 5\n"));
        assertThat(set("a:\n   b: 1", "a.c.d.e", "2")).contains("a:\n   b: 1\n   c:\n     d:\n       e: 2");
        assertThat(set("", "a.b", "1")).contains("a:\n  b: 1\n");
        assertThat(set("x: 1\r\n", "a.b", "1")).contains("x: 1\r\na:\r\n  b: 1\r\n");
    }

    @Test
    void aParentThatHoldsAValueOnItsLineIsNotEdited() {
        assertThat(set(TEXT, "categories.common.success.min", "30")).isEmpty();
        assertThat(set(TEXT, "categories.common.cost.more", "30")).isEmpty();
        assertThat(set("  a: 1\n", "a", "2")).isEmpty();
    }

    @Test
    void aKeyThatIsThereTwiceOrInQuotesIsNotSet() {
        assertThat(set("a: 1\nb: 2\na: 3\n", "a", "4")).isEmpty();
        assertThat(set("\"a\": 1\n", "a", "4")).isEmpty();
        assertThat(set("x:\n  'a': 1\n", "x.a", "4")).isEmpty();
        assertThat(set("x:\n  a: 1\ny:\n  a: 2\n", "y.a", "4")).contains("x:\n  a: 1\ny:\n  a: 4\n");
        assertThat(set("ab: 1\na:b\n", "a", "4")).contains("ab: 1\na:b\na: 4\n");
    }

    @Test
    void aTabInAnIndentIsNotEdited() {
        assertThat(set("x:\n\ta: 1\n", "x.a", "4")).isEmpty();
        assertThat(set("x:\n  a: 1\n\t# note\n", "x.a", "4")).contains("x:\n  a: 4\n\t# note\n");
    }

    @Test
    void aValueInAnotherFormIsNotSet() {
        assertThat(set("a: |\n  text\n", "a", "1")).isEmpty();
        assertThat(set("a: >-\n  text\n", "a", "1")).isEmpty();
        assertThat(set("a: &anchor 1\n", "a", "2")).isEmpty();
        assertThat(set("a: *anchor\n", "a", "2")).isEmpty();
        assertThat(set("a: !!int 1\n", "a", "2")).isEmpty();
        assertThat(set("a: [1, #2\n", "a", "2")).isEmpty();
        assertThat(set("a: {b: 1\n", "a", "2")).isEmpty();
        assertThat(set("a: {b: 1} c\n", "a", "2")).isEmpty();
        assertThat(set("a: \"open\n", "a", "2")).isEmpty();
        assertThat(set("a: 'open\n", "a", "2")).isEmpty();
        assertThat(set("a: \"b\"c\n", "a", "2")).isEmpty();
    }

    @Test
    void aFlowValueWithQuotesIsSetAndAHashOutsideTheQuotesIsNot() {
        assertThat(set("a: {b: \"}\"} # c\n", "a", "2")).contains("a: 2 # c\n");
        assertThat(set("a: [hub, 'spawn world', 'it''s # x']\n", "a", "[hub]")).contains("a: [hub]\n");
        assertThat(set("a: [\"b\\\"]\"]\n", "a", "[c]")).contains("a: [c]\n");
        assertThat(set("a: ['b', c#d]\n", "a", "[e]")).isEmpty();
        assertThat(set("a: ['b]\n", "a", "[e]")).isEmpty();
    }

    private static Optional<String> remove(String text, String path) {
        return YamlEdit.remove(text, List.of(path.split("\\.")));
    }

    @Test
    void aRemovedKeyTakesTheLinesBeneathItAndLeavesTheCommentsAroundIt() {
        assertThat(remove(TEXT, "categories.common")).contains(TEXT.replace("""
              common:
                rarity: 1
                cost: 20   # books
                success: {min: 40, max: 90}
                levels: 2
                color: gray
            """, ""));
        assertThat(remove(TEXT, "categories.rare")).contains(TEXT.replace("""
              rare:
                cost: "40"
                name: 'It''s rare'  # shown
                color: aqua
            """, ""));
        assertThat(remove(TEXT, "categories.common.color")).contains(TEXT.replace("    color: gray\n", ""));
        assertThat(remove(TEXT, "categories.common.success")).contains(
            TEXT.replace("    success: {min: 40, max: 90}\n", ""));
        assertThat(remove(TEXT, "enchanting")).contains(TEXT.replace("""
            enchanting:
              # The limit.
              limit: 10
              grindstone-removes: false
            """, ""));
        assertThat(remove(TEXT, "config-version")).contains(TEXT.replace("config-version: 1\n", ""));
        assertThat(remove("a:\n  b: 1\n  # inside\n  c: 2\n# after\n", "a")).contains("# after\n");
        assertThat(remove("a: 1\nb: 2", "b")).contains("a: 1");
    }

    @Test
    void aRemovalKeepsLineEndingsAndAByteOrderMark() {
        String windows = "\uFEFF" + TEXT.replace("\n", "\r\n");

        assertThat(remove(windows, "categories.common.color")).contains(windows.replace("    color: gray\r\n", ""));
        assertThat(remove("\uFEFFa: 1\nb: 2\n", "a")).contains("\uFEFFb: 2\n");
    }

    @Test
    void aKeyThatIsNotOnItsOwnLinesIsNotRemoved() {
        assertThat(remove(TEXT, "categories.epic")).isEmpty();
        assertThat(remove(TEXT, "other.key")).isEmpty();
        assertThat(remove("\"a\": 1\n", "a")).isEmpty();
        assertThat(remove("a: 1\na: 2\n", "a")).isEmpty();
        assertThat(remove("a:\n\tb: 1\n", "a.b")).isEmpty();
        assertThat(remove("a: {b: 1, c: 2}\n", "a.b")).isEmpty();
        assertThat(remove("  a: 1\n", "a")).isEmpty();
    }
}
