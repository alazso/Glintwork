package so.alaz.glintwork.definition;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.Set;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.StrictYaml;

class BlockGroupsTest {

    private static final String ITEMS = "groups:\n  sword: {materials: [diamond_sword]}\n";

    /** Items and blocks kept apart, as on a server: wall_torch is only a block and diamond_sword only an item. */
    private static final MaterialSource APART = new MaterialSource() {
        @Override
        public Set<String> items() {
            return Set.of("diamond_sword", "diamond_pickaxe", "stone", "torch");
        }

        @Override
        public Optional<Set<String>> tag(String name) {
            return name.equals("swords") ? Optional.of(Set.of("diamond_sword")) : Optional.empty();
        }

        @Override
        public Set<String> blocks() {
            return Set.of("stone", "granite", "torch", "wall_torch", "oak_log");
        }

        @Override
        public Optional<Set<String>> blockTag(String name) {
            return name.equals("logs") ? Optional.of(Set.of("oak_log")) : Optional.empty();
        }

        @Override
        public Set<String> entities() {
            return Set.of();
        }

        @Override
        public Optional<Set<String>> entityTag(String name) {
            return Optional.empty();
        }
    };

    private static ItemGroups read(String text, MaterialSource source, String defaults) throws Exception {
        return ItemGroups.read(StrictYaml.parse(text, "groups.yml"), "groups.yml", source,
            defaults == null ? null : StrictYaml.parse(defaults, "groups.yml"));
    }

    private static List<String> errors(String text, String defaults) {
        ConfigLoadException failure = catchThrowableOfType(ConfigLoadException.class,
            () -> read(text, APART, defaults));
        assertThat(failure).as("the file loads").isNotNull();
        return failure.problems().stream().map(ConfigProblem::message).toList();
    }

    @Test
    void theShippedFileHoldsTheTenBlockGroups() throws Exception {
        ItemGroups groups = read(ItemGroupsTest.shipped(), new TestMaterials(), null);

        assertThat(groups.blockIds()).containsExactly("ores", "tree_logs", "fungus_stems", "tree_leaves",
            "fungus_caps", "blast_blocks", "farm_crops", "tillable", "soil", "glass");
        assertThat(groups.blocks("ores")).hasSize(18).contains("nether_gold_ore", "nether_quartz_ore",
            "deepslate_diamond_ore");
        assertThat(groups.blocks("tree_logs")).contains("oak_log", "mangrove_log")
            .doesNotContain("oak_wood", "stripped_oak_log", "crimson_stem");
        assertThat(groups.blocks("fungus_stems")).containsExactlyInAnyOrder("crimson_stem", "warped_stem");
        assertThat(groups.blocks("tree_leaves")).contains("oak_leaves", "azalea_leaves", "mangrove_leaves")
            .doesNotContain("shroomlight", "nether_wart_block");
        assertThat(groups.blocks("fungus_caps")).containsExactlyInAnyOrder("nether_wart_block", "warped_wart_block");
        assertThat(groups.blockIds()).noneMatch(id -> groups.holdsBlock(id, "shroomlight"));
        assertThat(groups.blocks("blast_blocks")).contains("stone", "netherrack", "cobblestone", "end_stone",
            "white_terracotta", "diamond_ore").doesNotContain("oak_log");
        assertThat(groups.blocks("farm_crops")).containsExactlyInAnyOrder("wheat", "carrots", "potatoes",
            "beetroots", "nether_wart");
        assertThat(groups.blocks("tillable")).containsExactlyInAnyOrder("grass_block", "dirt");
        assertThat(groups.blocks("soil")).containsExactlyInAnyOrder("farmland", "soul_sand");
        List<String> glass = Arrays.stream(Material.values()).map(Material::name)
            .filter(name -> !name.startsWith("LEGACY_") && !name.equals("SPYGLASS")
                && (name.endsWith("GLASS") || name.endsWith("GLASS_PANE")))
            .map(name -> name.toLowerCase(Locale.ROOT)).toList();
        assertThat(glass).hasSize(35).contains("glass", "tinted_glass", "glass_pane", "white_stained_glass",
            "black_stained_glass_pane");
        assertThat(groups.blocks("glass")).containsExactlyInAnyOrderElementsOf(glass);
        assertThat(groups.blockIds()).filteredOn(id -> !id.equals("glass"))
            .noneMatch(id -> glass.stream().anyMatch(block -> groups.holdsBlock(id, block)));
        assertThat(groups.holdsBlock("tree_logs", "oak_log")).isTrue();
        assertThat(groups.holdsBlock("tree_logs", "stone")).isFalse();
        assertThat(groups.holdsBlock("nowhere", "stone")).isFalse();
        assertThat(groups.defaulted()).isEmpty();
        assertThat(groups.ids()).doesNotContain("ores");
    }

    @Test
    void aBlockGroupAddsTagsAndIncludesAndTakesTheExcludedBlocksOut() throws Exception {
        ItemGroups groups = read(ITEMS + """
            block-groups:
              wood: {tags: [logs]}
              rock: {materials: [stone, granite], include: [wood], exclude: [granite]}
            """, APART, null);

        assertThat(groups.blocks("rock")).containsExactly("oak_log", "stone");
        assertThat(groups.blockIds()).containsExactly("wood", "rock");
        assertThat(groups.blocks("sword")).isEmpty();
    }

    @Test
    void aShippedBlockGroupTheFileLeavesOutKeepsItsDefault() throws Exception {
        String defaults = ITEMS + "block-groups:\n  wood: {tags: [logs]}\n  rock: {materials: [stone]}\n";

        ItemGroups old = read(ITEMS, APART, defaults);
        ItemGroups own = read(ITEMS + "block-groups:\n  rock: {materials: [granite]}\n", APART, defaults);

        assertThat(old.blockIds()).containsExactly("wood", "rock");
        assertThat(old.defaulted()).containsExactly("wood", "rock");
        assertThat(own.blocks("rock")).containsExactly("granite");
        assertThat(own.defaulted()).containsExactly("wood");
        assertThat(read(ITEMS + "block-groups: {}\n", APART, defaults).defaulted()).containsExactly("wood", "rock");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', value = {
        "block-groups: {rock: {materials: [diamond_pickaxe]}}"
            + " | block-groups.rock.materials[0] is \"diamond_pickaxe\", which is not a block of this server;"
            + " diamond_pickaxe is an item; use the id of a block, such as stone.",
        "block-groups: {rock: {materials: [stnoe]}} | block-groups.rock.materials[0] is \"stnoe\", which is not a"
            + " block of this server; use stone.",
        "block-groups: {rock: {materials: [qqqqqqqq]}} | block-groups.rock.materials[0] is \"qqqqqqqq\", which is"
            + " not a block of this server; use the id of a block, such as stone.",
        "block-groups: {rock: {tags: [swords]}} | block-groups.rock.tags[0] is \"swords\", which is not a block tag"
            + " of this server; swords is an item tag; use a block tag, such as logs.",
        "block-groups: {rock: {tags: [nothing]}} | block-groups.rock.tags[0] is \"nothing\", which is not a block"
            + " tag of this server; use the id of a block tag, such as logs.",
        "block-groups: {rock: {include: [sword]}} | block-groups.rock.include[0] is \"sword\", which is not another"
            + " block group of this file; remove it, because this build has none to choose from.",
        "block-groups: {rock: {materials: [stone], exclude: [stone]}} | block-groups.rock holds no block; add"
            + " materials, tags or include, or remove the group.",
        "block-groups: [stone] | block-groups is [stone], which is not a group of keys; put block groups beneath it.",
        "block-groups: {a: {include: [b]}, b: {include: [a]}} | block-groups.a.include includes itself through a,"
            + " b; remove one of these includes.",
    })
    void aMistakeInABlockGroupNamesItsPath(String text, String expected) {
        assertThat(errors(ITEMS + text + "\n", null)).contains(expected);
    }

    @Test
    void aBlockOnlyIdIsABlockAndAnItemOnlyIdIsNot() throws Exception {
        assertThat(read(ITEMS + "block-groups: {light: {materials: [wall_torch, torch]}}\n", APART, null)
            .blocks("light")).containsExactly("torch", "wall_torch");
        assertThat(errors(ITEMS.replace("diamond_sword", "wall_torch"), null))
            .singleElement().asString().startsWith("groups.sword.materials[0] is \"wall_torch\"");
    }

    @Test
    void aDefaultThatFailsSaysItComesFromThePlugin() {
        List<String> errors = errors(ITEMS, ITEMS + "block-groups:\n  wood: {tags: [poplar_logs]}\n");

        assertThat(errors).containsExactly(
            "block-groups.wood.tags[0] is \"poplar_logs\", which is not a block tag of this server; use the id of a"
                + " block tag, such as logs.",
            "block-groups.wood comes from the plugin's defaults because groups.yml does not define it; add"
                + " block-groups.wood to groups.yml and set it yourself.");
    }
}
