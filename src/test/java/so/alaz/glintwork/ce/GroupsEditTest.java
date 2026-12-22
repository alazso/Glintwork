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

    /** The text of the {@code groups.yml} of the plugin jar. */
    static String shipped() {
        try (InputStream stream = GroupsEditTest.class.getResourceAsStream("/groups.yml")) {
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }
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
}
