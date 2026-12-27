package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.TestMaterials;

class GroupsEditTest {

    private static final String SHIPPED = shipped();
    private static final String BLAST = """
          blast_blocks:
            tags: [base_stone_overworld, base_stone_nether, terracotta]
            materials: [cobblestone, cobbled_deepslate, calcite, dripstone_block, smooth_basalt, end_stone, sandstone,
                        red_sandstone]
            include: [ores]
        """;

    /** The text of the {@code groups.yml} of the plugin jar. */
    static String shipped() {
        try (InputStream stream = GroupsEditTest.class.getResourceAsStream("/groups.yml")) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

    /**
     * {@code text} with {@code lines} put in front of the comment that opens its section {@code entity-groups}, which
     * it holds once. In the shipped file that is the end of the section {@code block-groups}.
     */
    static String beforeEntityGroups(String text, String lines) {
        String entities = "\n# The mobs and other entities";
        int at = text.indexOf(entities);
        assertThat(at).as("the comment that opens entity-groups").isPositive().isEqualTo(text.lastIndexOf(entities));
        return text.substring(0, at) + lines + text.substring(at);
    }

    /** The groups of {@code text}, which must load. */
    static ItemGroups groups(String text) {
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(text);
            return ItemGroups.read(yaml, "groups.yml", new TestMaterials());
        } catch (Exception failure) {
            throw new AssertionError(text, failure);
        }
    }

    private static String add(String text, String group, String key, String... ids) {
        String changed = GroupsEdit.add(text, group, key, List.of(ids)).orElseThrow();
        groups(changed);
        return changed;
    }

    @Test
    void idsGoToTheEndOfAListOnOneLine() {
        String changed = add(SHIPPED, "axe", "materials", "stick", "bone");

        assertThat(changed).isEqualTo(SHIPPED.replace("diamond_axe, netherite_axe]",
            "diamond_axe, netherite_axe, stick, bone]"));
        assertThat(groups(changed).materials("axe")).contains("stick", "bone", "wooden_axe");
        assertThat(groups(changed).materials("damaged_items")).contains("stick");
    }

    @Test
    void idsGoToTheEndOfAListOverTwoLines() {
        String changed = add(SHIPPED, "helmet", "materials", "carved_pumpkin");

        assertThat(changed).isEqualTo(SHIPPED.replace("netherite_helmet, turtle_helmet]",
            "netherite_helmet, turtle_helmet, carved_pumpkin]"));
    }

    @Test
    void aLineThatWouldPassTheWidthIsEndedAndTheListGoesOnBelow() {
        String changed = add(SHIPPED, "helmet", "materials", "carved_pumpkin", "player_head", "zombie_head",
            "creeper_head", "skeleton_skull", "wither_skeleton_skull", "dragon_head", "piglin_head", "jack_o_lantern");

        String indent = " ".repeat(16);
        assertThat(changed).contains(indent + "netherite_helmet, turtle_helmet, carved_pumpkin, player_head,"
            + " zombie_head, creeper_head, skeleton_skull,\n" + indent + "wither_skeleton_skull, dragon_head,"
            + " piglin_head, jack_o_lantern]\n  chestplate:\n");
        assertThat(changed.lines()).allSatisfy(line -> assertThat(line.length()).isLessThanOrEqualTo(120));
        assertThat(groups(changed).materials("helmet")).contains("jack_o_lantern", "leather_helmet").hasSize(17);
    }

    @Test
    void aListOnOneLineGoesOnBelowWhereItWouldPassTheWidth() {
        String changed = add(SHIPPED, "sword", "materials", "mace", "trident", "stick");

        assertThat(changed).isEqualTo(SHIPPED.replace("diamond_sword, netherite_sword]",
            "diamond_sword, netherite_sword, mace,\n                trident, stick]"));
    }

    @Test
    void anEmptyListTakesItsFirstIds() {
        String empty = SHIPPED.replace("  bow:\n    materials: [bow]",
            "  bow:\n    materials: [bow]\n    exclude: [ ]");

        assertThat(add(empty, "bow", "exclude", "stick", "arrow")).isEqualTo(
            empty.replace("exclude: [ ]", "exclude: [stick, arrow]"));
        assertThat(add(SHIPPED.replace("materials: [bow]", "materials: [bow,]"), "bow", "materials", "stick"))
            .contains("materials: [bow, stick]");
    }

    @Test
    void idsGoBelowTheLastItemOfABlockList() {
        String block = SHIPPED.replace("  bow:\n    materials: [bow]",
            "  bow:\n    materials:\n      # the one\n      - bow\n\n      - stick # second\n    exclude:\n"
                + "    - arrow");

        assertThat(add(block, "bow", "materials", "bone", "flint")).isEqualTo(block.replace("      - stick # second\n",
            "      - stick # second\n      - bone\n      - flint\n"));
        assertThat(add(block, "bow", "exclude", "bone")).isEqualTo(block.replace("    - arrow\n",
            "    - arrow\n    - bone\n"));
    }

    @Test
    void aListTheGroupLacksIsAddedBelowItsName() {
        String changed = add(SHIPPED, "armor", "exclude", "leather_helmet", "turtle_helmet");

        assertThat(changed).isEqualTo(SHIPPED.replace("  armor:\n",
            "  armor:\n    exclude: [leather_helmet, turtle_helmet]\n"));
        assertThat(groups(changed).materials("armor")).doesNotContain("leather_helmet").contains("iron_helmet");
        assertThat(GroupsEdit.add("groups:\n  bow:\n", "bow", "materials", List.of("bow")))
            .contains("groups:\n  bow:\n    materials: [bow]\n");
        assertThat(GroupsEdit.add("groups:\n    bow:", "bow", "materials", List.of("bow")))
            .contains("groups:\n    bow:\n      materials: [bow]");
    }

    @Test
    void aCommentAfterAListAndWindowsLineEndingsStay() {
        String commented = SHIPPED.replace("materials: [bow]", "materials: [bow]  # one").replace("\n", "\r\n");

        assertThat(add(commented, "bow", "materials", "stick")).isEqualTo(
            commented.replace("materials: [bow]  # one", "materials: [bow, stick]  # one"));
        assertThat(add(commented, "armor", "exclude", "stick")).isEqualTo(
            commented.replace("  armor:\r\n", "  armor:\r\n    exclude: [stick]\r\n"));
    }

    @Test
    void aListInAFormItDoesNotChangeGivesNothing() {
        List<String> stick = List.of("stick");

        assertThat(GroupsEdit.add(SHIPPED.replace("diamond_helmet,\n", "diamond_helmet, # best\n"), "helmet",
            "materials", stick)).isEmpty();
        assertThat(GroupsEdit.add(SHIPPED.replace("[leather_helmet,", "['leather_helmet',"), "helmet", "materials",
            stick)).isEmpty();
        assertThat(GroupsEdit.add(SHIPPED.replace("materials: [bow]", "materials: [\"bow\"]"), "bow", "materials",
            stick)).isEmpty();
        assertThat(GroupsEdit.add(SHIPPED.replace("  bow:\n    materials: [bow]", "  bow: {materials: [bow]}"), "bow",
            "materials", stick)).isEmpty();
        assertThat(GroupsEdit.add(SHIPPED.replace("materials: [bow]", "materials: bow"), "bow", "materials", stick))
            .isEmpty();
        assertThat(GroupsEdit.add(SHIPPED.replace("materials: [bow]", "materials: [bow] x"), "bow", "materials",
            stick)).isEmpty();
        assertThat(GroupsEdit.add(SHIPPED.replace("materials: [bow]", "materials: [bow\n    ]"), "bow", "materials",
            stick)).isEmpty();
        assertThat(GroupsEdit.add(SHIPPED.replace("materials: [bow]", "materials: [bow,\n"), "bow", "materials",
            stick)).isEmpty();
        assertThat(GroupsEdit.add(SHIPPED.replace("materials: [bow]", "materials:"), "bow", "materials", stick))
            .isEmpty();
        assertThat(GroupsEdit.add(SHIPPED.replace("    materials: [bow]", "\t  materials: [bow]"), "bow", "materials",
            stick)).isEmpty();
        assertThat(GroupsEdit.add(SHIPPED, "wand", "materials", stick)).isEmpty();
        assertThat(GroupsEdit.add("block-groups:\n  ores:\n    materials: [stone]\n", "ores", "materials", stick))
            .isEmpty();
        assertThat(GroupsEdit.add("groups:\n# none\n", "bow", "materials", stick)).isEmpty();
    }

    @Test
    void aBlockGroupOfTheSameNameIsNotTouched() {
        String twice = SHIPPED.replace("block-groups:\n", "block-groups:\n  bow:\n    materials: [stone]\n");

        assertThat(add(twice, "bow", "materials", "stick")).isEqualTo(
            twice.replace("materials: [bow]", "materials: [bow, stick]"));
        assertThat(GroupsEdit.add(twice, "ores", "materials", List.of("stick"))).isEmpty();
    }

    @Test
    void anItemEditAndABlockEditLeaveTheEntityGroupsAsTheyWere() {
        String entities = SHIPPED.substring(SHIPPED.indexOf("\n# The mobs and other entities"));
        String without = SHIPPED.replace("  # What Blast breaks: natural stone of the three dimensions, terracotta and"
            + " the ores.\n" + BLAST, "");
        String named = SHIPPED.replace("entity-groups:\n", "entity-groups:\n  bow:\n    types: [skeleton]\n");

        assertThat(add(SHIPPED, "bow", "materials", "stick")).endsWith(entities);
        assertThat(add(SHIPPED, "armor", "exclude", "stick")).endsWith(entities);
        assertThat(replace(SHIPPED, "stone", "obsidian")).endsWith(entities);
        assertThat(replace(without, "stone", "obsidian")).endsWith(entities);
        assertThat(add(named, "bow", "materials", "stick")).isEqualTo(
            named.replace("materials: [bow]", "materials: [bow, stick]"));
        assertThat(groups(add(named, "bow", "materials", "stick")).entities("bow")).containsExactly("skeleton");
    }

    /** The groups of {@code text}, which must load, with their block groups as a server with blocks has them. */
    private static ItemGroups blocks(String text) {
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString(text);
            return ItemGroups.read(yaml, "groups.yml", new TestBlocks());
        } catch (Exception failure) {
            throw new AssertionError(text, failure);
        }
    }

    private static String replace(String text, String... ids) {
        String changed = GroupsEdit.replaceBlocks(text, "blast_blocks", List.of(ids)).orElseThrow();
        assertThat(blocks(changed).blocks("blast_blocks")).containsExactlyInAnyOrder(ids);
        return changed;
    }

    @Test
    void onlyTheLinesOfTheGroupChangeInTheShippedFile() {
        String changed = replace(SHIPPED, "stone", "obsidian");

        assertThat(changed).isEqualTo(SHIPPED.replace(BLAST, "  blast_blocks:\n    materials: [stone, obsidian]\n"));
        assertThat(changed).contains("  # What Blast breaks: natural stone of the three dimensions, terracotta and the"
            + " ores.\n  blast_blocks:\n    materials: [stone, obsidian]\n  # The crops Harvester breaks");
        assertThat(changed.lines().count()).isEqualTo(SHIPPED.lines().count() - 3);
        assertThat(blocks(changed).blocks("ores")).isEqualTo(blocks(SHIPPED).blocks("ores"));
        assertThat(blocks(changed).materials("helmet")).isEqualTo(blocks(SHIPPED).materials("helmet"));
    }

    @Test
    void theListWrapsBefore120() {
        String[] ids = new TestBlocks().blocks().stream().filter(id -> id.endsWith("_terracotta")).sorted()
            .toArray(String[]::new);

        String changed = replace(SHIPPED, ids);

        assertThat(ids.length).isGreaterThan(20);
        assertThat(changed.lines()).allSatisfy(line -> assertThat(line.length()).isLessThanOrEqualTo(120));
        assertThat(changed).contains("    materials: [" + ids[0] + ", " + ids[1] + ", ");
        assertThat(changed.lines().filter(line -> line.startsWith(" ".repeat(16)) && line.contains("_terracotta")))
            .hasSizeGreaterThan(2).allSatisfy(line -> assertThat(line.charAt(16)).isNotEqualTo(' '));
        assertThat(changed).contains(ids[ids.length - 1] + "]\n  # The crops Harvester breaks");
    }

    @Test
    void windowsLineEndingsStay() {
        String windows = SHIPPED.replace("\n", "\r\n");
        String[] ids = new TestBlocks().blocks().stream().filter(id -> id.endsWith("_terracotta")).sorted()
            .toArray(String[]::new);

        String changed = replace(windows, ids);

        assertThat(changed.replace("\r\n", "")).doesNotContain("\n").doesNotContain("\r");
        assertThat(changed.replace("\r\n", "\n")).isEqualTo(replace(SHIPPED, ids));
    }

    @Test
    void aGroupTheFileLacksIsAddedAtTheEndOfTheSection() {
        String without = SHIPPED.replace("  # What Blast breaks: natural stone of the three dimensions, terracotta and"
            + " the ores.\n" + BLAST, "");
        assertThat(without).isNotEqualTo(SHIPPED);

        assertThat(replace(without, "stone", "obsidian"))
            .isEqualTo(beforeEntityGroups(without, "  blast_blocks:\n    materials: [stone, obsidian]\n"));
        assertThat(replace("groups:\n  a:\n    materials: [stick]\nblock-groups:\n# none yet\n", "stone"))
            .isEqualTo("groups:\n  a:\n    materials: [stick]\nblock-groups:\n  blast_blocks:\n"
                + "    materials: [stone]\n# none yet\n");
    }

    @Test
    void aSectionTheFileLacksIsAddedAtTheEnd() {
        String items = "groups:\n  a:\n    materials: [stick]";

        assertThat(replace(items + "\n", "stone"))
            .isEqualTo(items + "\nblock-groups:\n  blast_blocks:\n    materials: [stone]\n");
        assertThat(replace(items, "stone"))
            .isEqualTo(items + "\nblock-groups:\n  blast_blocks:\n    materials: [stone]\n");
    }

    @Test
    void aGroupWrittenAsABlockListIsReplaced() {
        String text = """
            groups:
              a:
                materials: [stick]
            block-groups:
                blast_blocks: # what Blast breaks
                    materials:
                      - stone

                      - dirt
                    exclude: []

                # Next.
                other:
                    materials: [sand]
            """;

        assertThat(replace(text, "obsidian", "stone")).isEqualTo(text.replace("""
                    materials:
                      - stone

                      - dirt
                    exclude: []
            """, "        materials: [obsidian, stone]\n"));
    }

    @Test
    void theLastGroupOfAFileWithoutAFinalNewline() {
        String start = "groups:\n  a:\n    materials: [stick]\nblock-groups:\n  blast_blocks:\n";

        assertThat(replace(start + "    tags: [terracotta]\n    materials: [dirt]", "stone"))
            .isEqualTo(start + "    materials: [stone]");
        assertThat(replace(start + "    materials: [dirt]", "stone")).isEqualTo(start + "    materials: [stone]");
        assertThat(replace(start.stripTrailing(), "stone")).isEqualTo(start + "    materials: [stone]");
        assertThat(replace(start, "stone")).isEqualTo(start + "    materials: [stone]\n");
    }

    @Test
    void aGroupOnOneLineACommentInsideAQuotedKeyAndATabAreRefused() {
        String start = "groups:\n  a:\n    materials: [stick]\nblock-groups:\n";
        List<String> ids = List.of("stone");

        assertThat(GroupsEdit.replaceBlocks(start + "  blast_blocks: {materials: [dirt]}\n", "blast_blocks", ids))
            .isEmpty();
        assertThat(GroupsEdit.replaceBlocks(start + "  blast_blocks:\n    tags: [terracotta]\n    # more\n"
            + "    materials: [dirt]\n", "blast_blocks", ids)).isEmpty();
        assertThat(GroupsEdit.replaceBlocks(start + "  blast_blocks:\n    materials: [dirt] # soil\n",
            "blast_blocks", ids)).isEmpty();
        assertThat(GroupsEdit.replaceBlocks(start + "  \"blast_blocks\":\n    materials: [dirt]\n", "blast_blocks",
            ids)).isEmpty();
        assertThat(GroupsEdit.replaceBlocks(start + "  'blast_blocks':\n    materials: [dirt]\n", "blast_blocks",
            ids)).isEmpty();
        assertThat(GroupsEdit.replaceBlocks(start + "  blast_blocks:\n\t  materials: [dirt]\n", "blast_blocks", ids))
            .isEmpty();
        assertThat(GroupsEdit.replaceBlocks(start + "  blast_blocks:\n    materials: [dirt]\n  blast_blocks:\n"
            + "    materials: [sand]\n", "blast_blocks", ids)).isEmpty();
        assertThat(GroupsEdit.replaceBlocks("groups:\n  a:\n    materials: [stick]\nblock-groups: {}\n",
            "blast_blocks", ids)).isEmpty();
        assertThat(GroupsEdit.replaceBlocks(start + "  x:\n    materials: [dirt]\nblock-groups:\n", "blast_blocks",
            ids)).isEmpty();
    }

    @Test
    void aSectionInQuotesIsRefused() {
        String items = "groups:\n  a:\n    materials: [stick]\n";
        String group = "  blast_blocks:\n    tags: [terracotta]\n";
        List<String> ids = List.of("stone");

        assertThat(GroupsEdit.replaceBlocks(items + "\"block-groups\":\n" + group, "blast_blocks", ids)).isEmpty();
        assertThat(GroupsEdit.replaceBlocks(items + "'block-groups':\n" + group, "blast_blocks", ids)).isEmpty();
        assertThat(GroupsEdit.replaceBlocks(items + "\"block-groups\" :\n" + group, "blast_blocks", ids)).isEmpty();
    }
}
