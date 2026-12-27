package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.MalformedInputException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.TreeSet;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.platform.ImportReport;

class CeBlockImportTest {

    private static final String SHIPPED = GroupsEditTest.shipped();
    private static final String SOURCE = "BlockList.yml of CrazyEnchantments: ";
    private static final String GROUP = """
          blast_blocks:
            tags: [base_stone_overworld, base_stone_nether, terracotta]
            materials: [cobblestone, cobbled_deepslate, calcite, dripstone_block, smooth_basalt, end_stone, sandstone,
                        red_sandstone]
            include: [ores]
        """;
    private static final String THREE = "groups.yml: block-groups.blast_blocks is now the 3 blocks of Block-List";
    private static final String OFF = " To switch Blast off, set enabled: false in enchantments/blast.yml.";

    private final MemoryFile groups = new MemoryFile("groups.yml", SHIPPED);
    private final MemoryFile blast = new MemoryFile("enchantments/blast.yml",
        CeConfigFixture.shipped("/enchantments/blast.yml"));
    private final CeBlockImport importer = new CeBlockImport(CeConfigFixture.DEFAULTS, new TestBlocks());

    private static List<String> standard() {
        return new ArrayList<>(List.of(CeConfigFixture.DEFAULTS.of(CeKeys.BLOCKS, "Block-List").orElseThrow()
            .split(",")));
    }

    private ImportReport run(ImportFile file, Object list) throws IOException {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("Block-List", list);
        ImportReport.Builder report = ImportReport.builder();
        importer.run(yaml, file, blast, report);
        return report.build();
    }

    private ImportReport run(Object list) throws IOException {
        return run(groups, list);
    }

    private static ItemGroups loaded(String text) throws Exception {
        return ItemGroups.read(StrictYaml.parse(text, "groups.yml"), "groups.yml", new TestBlocks(),
            StrictYaml.parse(SHIPPED, "groups.yml"));
    }

    private Set<String> blasted() throws Exception {
        return loaded(String.valueOf(groups.text)).blocks("blast_blocks");
    }

    @Test
    void theDefaultListChangesNothingAndSaysNothing() throws IOException {
        List<String> shuffled = new ArrayList<>(standard().stream().map(name -> name.toLowerCase(Locale.ROOT))
            .toList());
        Collections.reverse(shuffled);

        for (List<String> list : List.of(standard(), shuffled)) {
            ImportReport report = run(list);

            assertThat(report.read()).isEqualTo(1);
            assertThat(report.imported()).isEmpty();
            assertThat(report.skipped()).isEmpty();
            assertThat(report.warnings()).isEmpty();
        }
        assertThat(groups.text).isEqualTo(SHIPPED);
        assertThat(groups.writes).isZero();
        assertThat(groups.reads).isZero();
        assertThat(blast.reads).isZero();
    }

    @Test
    void anEditedListReplacesTheGroupWithItsBlocks() throws Exception {
        ImportReport report = run(List.of("STONE", "GOLD_BLOCK", "DEEPSLATE"));

        assertThat(report.imported()).containsExactly(THREE);
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(report.read()).isEqualTo(1);
        assertThat(groups.text).isEqualTo(SHIPPED.replace(GROUP,
            "  blast_blocks:\n    materials: [stone, gold_block, deepslate]\n"));
        assertThat(blasted()).containsExactlyInAnyOrder("stone", "gold_block", "deepslate");
        assertThat(run(List.of("TNT")).imported())
            .containsExactly("groups.yml: block-groups.blast_blocks is now the 1 block of Block-List");
    }

    @Test
    void aGroupTheFileLeavesToTheDefaultsIsAddedToIt() throws Exception {
        groups.text = SHIPPED.replace("  # What Blast breaks: natural stone of the three dimensions, terracotta and"
            + " the ores.\n" + GROUP, "");
        assertThat(groups.text).isNotEqualTo(SHIPPED);
        assertThat(blasted()).contains("cobblestone", "coal_ore");

        ImportReport report = run(List.of("STONE", "GOLD_BLOCK", "DEEPSLATE"));

        assertThat(report.imported()).containsExactly(THREE);
        String entities = SHIPPED.substring(SHIPPED.indexOf("\n# The mobs and other entities"));
        assertThat(groups.text).contains("red_stained_glass_pane, black_stained_glass_pane]\n  blast_blocks:\n"
            + "    materials: [stone, gold_block, deepslate]\n" + entities).endsWith(entities);
        assertThat(blasted()).containsExactlyInAnyOrder("stone", "gold_block", "deepslate");
    }

    @Test
    void theResultLoadsWithTheLoaderOfThePlugin() throws Exception {
        List<String> list = standard();
        list.remove("TNT");
        list.add("BEDROCK");

        ImportReport report = run(list);

        assertThat(report.imported())
            .containsExactly("groups.yml: block-groups.blast_blocks is now the 108 blocks of Block-List");
        assertThat(blasted()).hasSize(108).contains("stone", "obsidian", "bedrock")
            .doesNotContain("tnt", "stone_bricks", "nether_bricks", "brown_terracotta", "cobbled_deepslate");
        assertThat(String.valueOf(groups.text).lines())
            .allSatisfy(line -> assertThat(line.length()).isLessThanOrEqualTo(120));
        assertThat(loaded(String.valueOf(groups.text)).defaulted()).isEmpty();
    }

    @Test
    void aSecondImportChangesNothing() throws IOException {
        run(List.of("STONE", "GOLD_BLOCK", "DEEPSLATE"));
        String after = groups.text;

        ImportReport again = run(List.of("deepslate", "STONE", "GOLD_BLOCK"));

        assertThat(again.imported()).isEmpty();
        assertThat(again.skipped()).isEmpty();
        assertThat(again.warnings()).isEmpty();
        assertThat(groups.text).isEqualTo(after);
        assertThat(groups.writes).isEqualTo(1);
    }

    @Test
    void previewEqualsApply() throws IOException {
        StagedFile staged = new StagedFile(groups);
        List<String> list = List.of("STONE", "GOLD_BLOCK", "DIAMOND_SWORD", "STONE_BRICK");

        ImportReport preview = run(staged, list);

        assertThat(groups.text).isEqualTo(SHIPPED);
        assertThat(groups.writes).isZero();
        assertThat(staged.changed()).isTrue();
        ImportReport apply = run(list);
        assertThat(preview).isEqualTo(apply);
        assertThat(apply.imported()).hasSize(1);
        assertThat(staged.read()).isEqualTo(groups.text);
    }

    @Test
    void theItemGroupsAndTheOtherBlockGroupsStayByteForByte() throws Exception {
        ItemGroups before = loaded(SHIPPED);

        run(List.of("STONE", "GOLD_BLOCK", "DEEPSLATE"));

        String after = String.valueOf(groups.text);
        assertThat(after.replace("  blast_blocks:\n    materials: [stone, gold_block, deepslate]\n", GROUP))
            .isEqualTo(SHIPPED);
        ItemGroups now = loaded(after);
        assertThat(now.ids()).containsExactlyElementsOf(before.ids());
        assertThat(now.ids()).allSatisfy(id -> assertThat(now.materials(id)).isEqualTo(before.materials(id)));
        assertThat(now.blockIds()).containsExactlyElementsOf(before.blockIds());
        assertThat(now.blockIds()).filteredOn(id -> !id.equals("blast_blocks"))
            .allSatisfy(id -> assertThat(now.blocks(id)).isEqualTo(before.blocks(id)));
        assertThat(now.blocks("ores")).hasSize(18);
    }

    @Test
    void theThreeNamesOfTheDefaultFileThatAreNoBlockAreLeftOutWithOneWarning() throws Exception {
        List<String> list = standard();
        list.add("BEDROCK");

        ImportReport report = run(list);

        assertThat(report.warnings()).containsExactly(SOURCE + "STONE_BRICK, NETHER_BRICK, BROW_TERRACOTTA come from"
            + " the default file and name no block, so they are left out. The blocks they stand for are"
            + " stone_bricks, nether_bricks, brown_terracotta; add them to block-groups.blast_blocks in groups.yml by"
            + " hand to have Blast break them.");
        assertThat(report.skipped()).isEmpty();
        assertThat(blasted()).hasSize(109).doesNotContain("stone_bricks", "nether_bricks", "brown_terracotta",
            "nether_brick");
        assertThat(run(List.of("STONE", "nether_brick")).warnings()).containsExactly(SOURCE + "nether_brick comes"
            + " from the default file and names no block, so it is left out. The block it stands for is"
            + " nether_bricks; add it to block-groups.blast_blocks in groups.yml by hand to have Blast break it.");
    }

    @Test
    void anUnknownNameAndAnItemAreLeftOutWithALine() throws Exception {
        ImportReport report = run(List.of("STONE", "DIAMOND_SWORD", "NOT_A_BLOCK"));

        assertThat(report.skipped()).containsExactly(
            SOURCE + "DIAMOND_SWORD is an item and no block, so Blast never broke it. It is left out.",
            SOURCE + "NOT_A_BLOCK is not a block of this server. CrazyEnchantments reads it as stone. It is left"
                + " out.");
        assertThat(report.imported())
            .containsExactly("groups.yml: block-groups.blast_blocks is now the 1 block of Block-List");
        assertThat(blasted()).containsExactly("stone");
    }

    @Test
    void anEntryWithoutANameIsLeftOutWithOneLine() throws Exception {
        ImportReport report = run(List.of("STONE", "  ", " Not A Block ", ":5", " Diamond_Sword "));

        assertThat(report.skipped()).containsExactly(
            SOURCE + "an entry of Block-List names no block. CrazyEnchantments reads it as stone. It is left out.",
            SOURCE + "Not A Block is not a block of this server. CrazyEnchantments reads it as stone. It is left"
                + " out.",
            SOURCE + "Diamond_Sword is an item and no block, so Blast never broke it. It is left out.");
        assertThat(blasted()).containsExactly("stone");
    }

    @Test
    void aSectionInQuotesIsNotWrittenASecondTime() throws IOException {
        String items = SHIPPED.substring(0, SHIPPED.indexOf("block-groups:"));
        for (String key : List.of("\"block-groups\":", "'block-groups':")) {
            String text = items + key + "\n  blast_blocks:\n    tags: [terracotta]\n";
            MemoryFile quoted = new MemoryFile("groups.yml", text);

            ImportReport report = run(quoted, List.of("STONE", "DIRT"));

            assertThat(report.imported()).isEmpty();
            assertThat(report.skipped()).containsExactly("groups.yml: block-groups.blast_blocks could not be"
                + " replaced, because the file writes the group in a form the import does not change. Set its"
                + " materials to the blocks of Block-List by hand.");
            assertThat(quoted.text).isEqualTo(text);
            assertThat(quoted.writes).isZero();
        }
    }

    @Test
    void namesAreReadWithoutCaseDataAndModel() throws Exception {
        ImportReport report = run(List.of("stone:1", " Gold Block#5 ", "DEEPSLATE", "Stone"));

        assertThat(report.imported()).containsExactly(THREE);
        assertThat(report.skipped()).isEmpty();
        assertThat(blasted()).containsExactlyInAnyOrder("stone", "gold_block", "deepslate");
    }

    @Test
    void aListWithoutABlockAndAValueThatIsNoListAreSkipped() throws IOException {
        String none = SOURCE + "Block-List holds no block of this server, so it is not imported. A block group of"
            + " Glintwork needs a block." + OFF;
        String noList = SOURCE + "Block-List is not a list, so Blast broke no block. It is not imported." + OFF;

        assertThat(run(List.of()).skipped()).containsExactly(none);
        assertThat(run(List.of("DIAMOND_SWORD")).skipped()).hasSize(2).last().isEqualTo(none);
        assertThat(run("STONE").skipped()).containsExactly(noList);
        assertThat(run(null).skipped()).containsExactly(noList);
        assertThat(groups.text).isEqualTo(SHIPPED);
        assertThat(groups.reads).isZero();
    }

    @Test
    void blastThatBreaksAnotherGroupOrHasNoFileIsSkipped() throws IOException {
        String line = "enchantments/blast.yml does not break the block group blast_blocks alone, so the block list is"
            + " not imported. Set the blocks of the group it breaks in groups.yml by hand.";
        String shipped = String.valueOf(blast.text);
        List<String> list = List.of("STONE", "GOLD_BLOCK");

        blast.text = shipped.replace("blocks: blast_blocks", "blocks: ores");
        assertThat(run(list).skipped()).containsExactly(line);
        blast.text = shipped + "      - type: area_break\n        blocks: ores\n        radius: 1\n";
        assertThat(run(list).skipped()).containsExactly(line);
        blast.text = "triggers: [";
        assertThat(run(list).skipped()).containsExactly(line);
        blast.text = "config-version: 1\ntriggers:\n  - trigger: block_mined\n";
        assertThat(run(list).skipped()).containsExactly(line);
        blast.text = null;
        assertThat(run(list).skipped()).containsExactly(line);
        blast.failure = new MalformedInputException(1);
        assertThat(run(list).skipped()).containsExactly(line);
        assertThat(run(list).imported()).isEmpty();
        assertThat(groups.text).isEqualTo(SHIPPED);
        assertThat(groups.writes).isZero();
    }

    @Test
    void aMissingAndABrokenGroupsFileAreSkipped() throws IOException {
        String broken = "groups.yml has errors, so the block list is not imported. Fix it, then import again.";
        List<String> list = List.of("STONE", "GOLD_BLOCK");

        groups.text = null;
        assertThat(run(list).skipped()).containsExactly("groups.yml does not exist, so the block list is not"
            + " imported.");
        groups.text = "groups: [";
        assertThat(run(list).skipped()).containsExactly(broken);
        groups.text = SHIPPED.replace("farmland, soul_sand", "farmland, not_a_block");
        assertThat(run(list).skipped()).containsExactly(broken);
        groups.failure = new MalformedInputException(1);
        assertThat(run(list).skipped()).containsExactly(broken);
        assertThat(groups.writes).isZero();
    }

    @Test
    void aFileThatChangedMeanwhileIsNotWritten() throws IOException {
        groups.stale = true;

        ImportReport report = run(List.of("STONE", "GOLD_BLOCK"));

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly("groups.yml changed while the import ran, so nothing was written"
            + " to it. Import again.");
        assertThat(groups.text).isEqualTo(SHIPPED);
    }

    @Test
    void aBlockGroupThatIncludesBlastBlocksIsNamed() throws Exception {
        groups.text = GroupsEditTest.beforeEntityGroups(SHIPPED,
            "  quarry:\n    include: [blast_blocks]\n    materials: [dirt]\n");

        ImportReport report = run(List.of("STONE", "GOLD_BLOCK", "DEEPSLATE"));

        assertThat(report.imported()).containsExactly(THREE);
        assertThat(report.warnings())
            .containsExactly("These block groups include blast_blocks and follow the change: quarry.");
        assertThat(loaded(String.valueOf(groups.text)).blocks("quarry"))
            .containsExactlyInAnyOrder("stone", "gold_block", "deepslate", "dirt");
    }

    @Test
    void aGroupInAFormTheImportDoesNotChangeIsSkipped() throws IOException {
        String oneLine = SHIPPED.replace(GROUP, "  blast_blocks: {materials: [dirt]}\n");
        groups.text = oneLine;

        ImportReport report = run(List.of("STONE", "GOLD_BLOCK"));

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly("groups.yml: block-groups.blast_blocks could not be replaced,"
            + " because the file writes the group in a form the import does not change. Set its materials to the"
            + " blocks of Block-List by hand.");
        assertThat(groups.text).isEqualTo(oneLine);
        assertThat(groups.writes).isZero();
    }

    @Test
    void theDefaultTableNamesExactlyThreeNamesThatAreNoMaterialOrAreTheItem() {
        Set<String> materials = new TreeSet<>();
        for (Material material : Material.values()) {
            materials.add(material.name());
        }

        assertThat(standard()).hasSize(111).doesNotHaveDuplicates();
        assertThat(standard()).filteredOn(name -> !materials.contains(name))
            .containsExactly("STONE_BRICK", "BROW_TERRACOTTA");
        assertThat(standard()).contains("NETHER_BRICK", "OBSIDIAN", "TNT");
        assertThat(new TestBlocks().blocks()).doesNotContain("nether_brick").contains("nether_bricks",
            "stone_bricks", "brown_terracotta");
        assertThat(standard()).filteredOn(name -> new TestBlocks().blocks().contains(name.toLowerCase(Locale.ROOT)))
            .hasSize(108);
    }
}
