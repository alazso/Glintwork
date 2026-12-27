package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.MalformedInputException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Consumer;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.taffy.platform.ImportReport;

class CeGroupImportTest {

    private static final String SHIPPED = GroupsEditTest.shipped();

    private final CeDefaults defaults = CeDefaults.load();
    private final CeGroupImport importer = new CeGroupImport(defaults, new TestMaterials());
    private final MemoryFile file = new MemoryFile("groups.yml", SHIPPED);

    /**
     * The {@code Enchantable-Items} of each type of the default file as it writes them, in upper case, after
     * {@code edit} changed them.
     */
    static YamlConfiguration types(CeDefaults defaults, Consumer<Map<String, List<String>>> edit) {
        Map<String, List<String>> lists = new LinkedHashMap<>();
        for (String type : defaults.typeNames()) {
            lists.put(type, new ArrayList<>(defaults.typeItems(type).orElseThrow().stream()
                .map(id -> id.toUpperCase(Locale.ROOT)).toList()));
        }
        edit.accept(lists);
        YamlConfiguration yaml = new YamlConfiguration();
        lists.forEach((type, items) -> {
            yaml.set("Types." + type + ".Display-Item.Item", "STONE");
            yaml.set("Types." + type + ".Enchantable-Items", items);
        });
        return yaml;
    }

    private ImportReport run(boolean dryRun, Consumer<Map<String, List<String>>> edit) throws IOException {
        ImportReport.Builder report = ImportReport.builder();
        importer.run(types(defaults, edit).getConfigurationSection("Types"), file, dryRun, report);
        return report.build();
    }

    private ItemGroups groups() {
        return GroupsEditTest.groups(String.valueOf(file.text));
    }

    @Test
    void theDefaultListsImportNothing() throws IOException {
        ImportReport report = run(false, lists -> { });

        assertThat(report.read()).isEqualTo(10);
        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(file.text).isEqualTo(SHIPPED);
        assertThat(file.writes).isZero();
    }

    @Test
    void anItemAddedToHelmetOnlyStaysOutOfTheGroupsThatIncludeHelmet() throws IOException {
        ImportReport report = run(false, lists -> lists.get("Helmet").add("CARVED_PUMPKIN"));

        assertThat(report.imported()).containsExactly("groups.yml: helmet materials + carved_pumpkin",
            "groups.yml: armor exclude + carved_pumpkin, which Armor does not list");
        assertThat(report.skipped()).isEmpty();
        assertThat(report.warnings()).isEmpty();
        assertThat(groups().materials("helmet")).contains("carved_pumpkin", "copper_helmet", "leather_helmet");
        assertThat(groups().materials("armor")).doesNotContain("carved_pumpkin").contains("copper_helmet");
        assertThat(groups().materials("damaged_items")).doesNotContain("carved_pumpkin").contains("elytra", "mace");
        assertThat(file.text).isEqualTo(SHIPPED
            .replace("netherite_helmet, turtle_helmet]", "netherite_helmet, turtle_helmet, carved_pumpkin]")
            .replace("  armor:\n", "  armor:\n    exclude: [carved_pumpkin]\n"));
        assertThat(file.writes).isOne();

        ImportReport again = run(false, lists -> lists.get("Helmet").add("CARVED_PUMPKIN"));
        assertThat(again.imported()).isEmpty();
        assertThat(again.skipped()).isEmpty();
        assertThat(file.writes).isOne();
    }

    @Test
    void anItemAddedToHelmetAndArmorStaysOutOfDamagedItemsOnly() throws IOException {
        ImportReport report = run(false, lists -> {
            lists.get("Helmet").add("CARVED_PUMPKIN");
            lists.get("Armor").add("carved pumpkin");
        });

        assertThat(report.imported()).containsExactly("groups.yml: helmet materials + carved_pumpkin",
            "groups.yml: damaged_items exclude + carved_pumpkin, which Damaged-Items does not list");
        assertThat(groups().materials("armor")).contains("carved_pumpkin");
        assertThat(groups().materials("damaged_items")).doesNotContain("carved_pumpkin");
    }

    @Test
    void anItemTakenOutOfHelmetOnlyStaysInTheGroupsThatIncludeHelmet() throws IOException {
        ImportReport report = run(false, lists -> lists.get("Helmet").remove("LEATHER_HELMET"));

        assertThat(report.imported()).containsExactly("groups.yml: helmet exclude + leather_helmet",
            "groups.yml: armor materials + leather_helmet, which Armor still lists");
        assertThat(groups().materials("helmet")).doesNotContain("leather_helmet").contains("copper_helmet");
        assertThat(groups().materials("armor")).contains("leather_helmet");
        assertThat(groups().materials("damaged_items")).contains("leather_helmet");
        assertThat(file.text).contains("  armor:\n    materials: [leather_helmet]\n    include: [helmet,");
    }

    @Test
    void anItemTakenOutOfEveryTypeThatHoldsItNeedsOneLine() throws IOException {
        ImportReport report = run(false, lists -> {
            lists.get("Helmet").remove("LEATHER_HELMET");
            lists.get("Armor").remove("LEATHER_HELMET");
            lists.get("Damaged-Items").remove("LEATHER_HELMET");
        });

        assertThat(report.imported()).containsExactly("groups.yml: helmet exclude + leather_helmet");
        assertThat(groups().materials("armor")).doesNotContain("leather_helmet");
        assertThat(groups().materials("damaged_items")).doesNotContain("leather_helmet");
    }

    @Test
    void aTypeLeftWithoutItemsDoesNotEmptyItsGroup() throws IOException {
        ImportReport report = run(false, lists -> lists.get("Bow").clear());

        assertThat(report.skipped()).containsExactly(
            "Types.Bow: its list would leave the group bow without items, so the group is not changed.");
        assertThat(report.imported()).isEmpty();
        assertThat(file.text).isEqualTo(SHIPPED);
    }

    @Test
    void anEntryThatIsNoItemIsSkippedAndNeverReadAsStone() throws IOException {
        ImportReport report = run(false, lists -> {
            lists.get("Sword").add("DIAMOND_SWRD");
            lists.get("Sword").add("minecraft:diamond_sword");
            lists.get("Sword").add("TRIDENT:5");
            lists.get("Sword").add(" mace#12 ");
        });

        assertThat(report.skipped()).containsExactly(
            "Types.Sword: DIAMOND_SWRD is not an item of this server. CrazyEnchantments reads it as stone.",
            "Types.Sword: minecraft:diamond_sword is not an item of this server. CrazyEnchantments reads it as"
                + " stone.");
        assertThat(report.imported()).containsExactly("groups.yml: sword materials + mace, trident");
        assertThat(groups().materials("sword")).contains("trident", "mace", "diamond_sword").doesNotContain("stone");
        assertThat(groups().ids()).allSatisfy(group ->
            assertThat(groups().materials(group)).as(group).doesNotContain("stone"));
    }

    @Test
    void aLiteralStoneIsAnItemLikeAnyOther() throws IOException {
        ImportReport report = run(false, lists -> lists.get("Pickaxe").add("STONE"));

        assertThat(report.imported()).containsExactly("groups.yml: pickaxe materials + stone",
            "groups.yml: tool exclude + stone, which Tool does not list");
        assertThat(groups().materials("pickaxe")).contains("stone");
    }

    @Test
    void aTypeOfTheServerWithoutAGroupGetsALineToPaste() throws IOException {
        ImportReport report = run(false, lists -> lists.put("Magic Wands", List.of("STICK", "BLAZE_ROD", "NOPE")));

        assertThat(report.read()).isEqualTo(11);
        assertThat(report.skipped()).containsExactly(
            "Types.Magic Wands: NOPE is not an item of this server. CrazyEnchantments reads it as stone.",
            "Types.Magic Wands: this type is not a CrazyEnchantments default and groups.yml has no item group"
                + " magic_wands, so it is not imported. To use it, add to groups.yml:  magic_wands: {materials:"
                + " [stick, blaze_rod]}  then import again.");
        assertThat(file.text).isEqualTo(SHIPPED);
    }

    @Test
    void aTypeOfTheServerWithAGroupOnlyAddsItems() throws IOException {
        ImportReport report = run(false, lists -> lists.put("Fishing-Rod", List.of("STICK", "FISHING_ROD")));

        assertThat(report.imported()).containsExactly("groups.yml: fishing_rod materials + stick",
            "groups.yml: damaged_items exclude + stick, which Damaged-Items does not list");
        assertThat(report.warnings()).containsExactly("Types.Fishing-Rod is not a CrazyEnchantments default. Its"
            + " items are added to the group fishing_rod and none is taken out.");
        assertThat(groups().materials("fishing_rod")).containsExactlyInAnyOrder("fishing_rod", "stick");
    }

    @Test
    void aDefaultTypeTheFileLacksKeepsItsGroup() throws IOException {
        ImportReport report = run(false, lists -> lists.remove("Hoe"));

        assertThat(report.warnings()).containsExactly("Types has no Hoe. CrazyEnchantments then puts its"
            + " enchantments on no item. Glintwork keeps the group hoe.");
        assertThat(report.imported()).isEmpty();
        assertThat(file.text).isEqualTo(SHIPPED);
    }

    @Test
    void twoTypesForOneGroupAndAListThatIsNoneAreSkipped() throws IOException {
        YamlConfiguration yaml = types(defaults, lists -> lists.put("helmet", List.of("STICK")));
        yaml.set("Types.Boots.Enchantable-Items", "LEATHER_BOOTS");
        ImportReport.Builder report = ImportReport.builder();

        importer.run(yaml.getConfigurationSection("Types"), file, false, report);

        assertThat(report.build().skipped()).containsExactly("Types.Boots: Enchantable-Items is not a list.",
            "Types.helmet: Helmet already stands for the group helmet.");
        assertThat(file.text).isEqualTo(SHIPPED);
    }

    @Test
    void aFileWithoutCopperStaysWithoutCopper() throws IOException {
        file.text = SHIPPED.replace(" copper_helmet,", "").replace(" copper_sword,", "");

        ImportReport report = run(false, lists -> lists.get("Helmet").add("CARVED_PUMPKIN"));

        assertThat(report.imported()).hasSize(2);
        assertThat(groups().materials("helmet")).contains("carved_pumpkin").doesNotContain("copper_helmet");
        assertThat(groups().materials("sword")).doesNotContain("copper_sword");
        assertThat(groups().materials("armor")).contains("copper_boots");
    }

    @Test
    void aFileWithBlockListsKeepsEveryComment() throws IOException {
        String block = SHIPPED.replace("""
              helmet:
                materials: [leather_helmet, chainmail_helmet, copper_helmet, golden_helmet, iron_helmet, diamond_helmet,
                            netherite_helmet, turtle_helmet]
            """, """
              # Head pieces.
              helmet:
                materials:
                  - leather_helmet # cheap
                  - chainmail_helmet
                  - copper_helmet
                  - golden_helmet
                  - iron_helmet
                  - diamond_helmet
                  - netherite_helmet
                  - turtle_helmet # from scutes
                exclude:
                  - stick
            """).replace("  armor:\n", "  armor: # all four\n    exclude: [stick] # none\n");
        file.text = block;

        ImportReport report = run(false, lists -> {
            lists.get("Helmet").add("CARVED_PUMPKIN");
            lists.get("Helmet").remove("TURTLE_HELMET");
        });

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly("groups.yml: helmet materials + carved_pumpkin",
            "groups.yml: helmet exclude + turtle_helmet", "groups.yml: armor materials + turtle_helmet, which Armor"
                + " still lists", "groups.yml: armor exclude + carved_pumpkin, which Armor does not list");
        assertThat(file.text).isEqualTo(block
            .replace("      - turtle_helmet # from scutes\n", "      - turtle_helmet # from scutes\n"
                + "      - carved_pumpkin\n")
            .replace("      - stick\n", "      - stick\n      - turtle_helmet\n")
            .replace("    exclude: [stick] # none\n", "    materials: [turtle_helmet]\n"
                + "    exclude: [stick, carved_pumpkin] # none\n"));
    }

    @Test
    void aListWithACommentInsideIsLeftForTheOwnerAndTheRestIsImported() throws IOException {
        file.text = SHIPPED.replace("diamond_helmet,\n", "diamond_helmet, # best\n");

        ImportReport report = run(false, lists -> {
            lists.get("Helmet").add("CARVED_PUMPKIN");
            lists.get("Sword").add("STICK");
        });

        assertThat(report.skipped()).containsExactly("groups.yml: helmet materials + carved_pumpkin could not be set,"
            + " because the file writes the list in a form the import does not change. Set it by hand.");
        assertThat(report.imported()).containsExactly("groups.yml: sword materials + stick",
            "groups.yml: damaged_items exclude + stick, which Damaged-Items does not list");
        assertThat(groups().materials("helmet")).doesNotContain("carved_pumpkin");
        assertThat(groups().materials("sword")).contains("stick");
    }

    @Test
    void anItemTheGroupExcludesIsNotAdded() throws IOException {
        file.text = SHIPPED.replace("  bow:\n", "  bow:\n    exclude: [minecraft:STICK]\n");

        ImportReport report = run(false, lists -> {
            lists.get("Bow").add("STICK");
            lists.get("Bow").add("ARROW");
        });

        assertThat(report.skipped()).containsExactly(
            "groups.yml: stick are in the exclude list of bow. Take them out by hand to add them.");
        assertThat(report.imported()).containsExactly("groups.yml: bow materials + arrow",
            "groups.yml: damaged_items exclude + arrow, which Damaged-Items does not list");
        assertThat(groups().materials("bow")).containsExactlyInAnyOrder("bow", "arrow");
    }

    @Test
    void aGroupWithoutATypeThatIncludesAChangedGroupFollowsIt() throws IOException {
        file.text = SHIPPED.replace("  bow:\n", "  ranged:\n    include: [bow, crossbow]\n  bow:\n");

        ImportReport report = run(false, lists -> lists.get("Bow").add("ARROW"));

        assertThat(report.warnings()).containsExactly(
            "These groups include a changed group and follow the change: ranged.");
        assertThat(groups().materials("ranged")).containsExactlyInAnyOrder("bow", "crossbow", "arrow");
    }

    @Test
    void aFileThatIsAbsentBrokenOrNotUtf8IsOneLine() throws IOException {
        file.text = null;
        assertThat(run(false, lists -> { }).skipped())
            .containsExactly("groups.yml does not exist, so no item type is imported.");
        String broken = "groups.yml has errors, so no item type is imported. Fix it, then import again.";
        file.text = "groups: [";
        assertThat(run(false, lists -> { }).skipped()).containsExactly(broken);
        file.text = SHIPPED.replace("materials: [bow]", "materials: [bw]");
        assertThat(run(false, lists -> { }).skipped()).containsExactly(broken);
        file.failure = new MalformedInputException(1);
        assertThat(run(false, lists -> { }).skipped()).containsExactly(broken);
        assertThat(file.writes).isZero();
    }

    @Test
    void aDefaultTypeWithoutItsGroupIsSkipped() throws IOException {
        file.text = SHIPPED.replace("  hoe:\n    materials: [wooden_hoe, stone_hoe, copper_hoe, golden_hoe, iron_hoe,"
            + " diamond_hoe, netherite_hoe]\n", "").replace("include: [pickaxe, axe, shovel, hoe]",
            "include: [pickaxe, axe, shovel]");

        ImportReport report = run(false, lists -> lists.get("Hoe").add("STICK"));

        assertThat(report.skipped()).contains("Types.Hoe: groups.yml has no item group hoe.");
        assertThat(report.imported()).isEmpty();
    }

    @Test
    void aFileThatChangedWhileTheImportRanIsOneLine() throws IOException {
        file.stale = true;

        ImportReport report = run(false, lists -> lists.get("Helmet").add("CARVED_PUMPKIN"));

        assertThat(report.skipped()).containsExactly(
            "groups.yml changed while the import ran, so no item type was written. Import again.");
        assertThat(report.imported()).isEmpty();
        assertThat(file.text).isEqualTo(SHIPPED);
    }

    @Test
    void aPreviewListsTheLinesOfARealRunAndWritesNothing() throws IOException {
        Consumer<Map<String, List<String>>> edit = lists -> {
            lists.get("Helmet").add("CARVED_PUMPKIN");
            lists.get("Axe").remove("WOODEN_AXE");
        };

        ImportReport preview = run(true, edit);

        assertThat(file.text).isEqualTo(SHIPPED);
        assertThat(file.writes).isZero();
        assertThat(preview.imported()).hasSize(4);
        assertThat(run(false, edit)).isEqualTo(preview);
        assertThat(file.text).isNotEqualTo(SHIPPED);
    }

    @Test
    void theBlockGroupsStayAsTheyWere() throws IOException {
        ImportReport report = run(false, lists -> lists.get("Helmet").add("CARVED_PUMPKIN"));

        assertThat(report.imported()).isNotEmpty();
        assertThat(file.text).isNotEqualTo(SHIPPED);
        String blocks = SHIPPED.substring(SHIPPED.indexOf("# The blocks the mining"));
        assertThat(blocks).contains("\nentity-groups:\n");
        assertThat(file.text).endsWith(blocks);
    }

    @Test
    void anEditedEntityGroupStaysAsItWas() throws IOException {
        String edited = SHIPPED.replace("types: [enderman, endermite, shulker, ender_dragon]",
            "types: [enderman, endermite, shulker, ender_dragon, phantom]");
        assertThat(edited).isNotEqualTo(SHIPPED);
        file.text = edited;

        ImportReport report = run(false, lists -> lists.get("Helmet").add("CARVED_PUMPKIN"));

        assertThat(report.imported()).isNotEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(file.text).endsWith(edited.substring(edited.indexOf("# The mobs and other entities")));
        assertThat(groups().entities("end_mobs")).contains("phantom");
    }

    @Test
    void anEntityGroupWithAnErrorDoesNotStopTheItemTypes() throws IOException {
        String broken = SHIPPED.replace("types: [enderman, endermite,", "types: [endermn, endermite,");
        assertThat(broken).isNotEqualTo(SHIPPED);
        file.text = broken;

        ImportReport report = run(false, lists -> lists.get("Helmet").add("CARVED_PUMPKIN"));

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).contains("groups.yml: helmet materials + carved_pumpkin");
        assertThat(String.valueOf(file.text)).contains("types: [endermn, endermite,")
            .endsWith(broken.substring(broken.indexOf("# The blocks the mining")));
    }

    @Test
    void everyTypedGroupHoldsWhatItHeldPlusTheAddedMinusTheRemovedItems() throws IOException {
        List<String> extra = List.of("STICK", "ARROW", "BONE", "CARVED_PUMPKIN", "MACE", "SHEARS", "ELYTRA");
        ItemGroups before = GroupsEditTest.groups(SHIPPED);
        for (int count = 0; count < 40; count++) {
            int seed = count;
            Random random = new Random(seed);
            file.text = SHIPPED;
            Map<String, Set<String>> expected = new LinkedHashMap<>();
            ImportReport report = run(false, lists -> lists.forEach((type, items) -> {
                String group = type.toLowerCase(Locale.ROOT).replace('-', '_');
                Set<String> wanted = new TreeSet<>(before.materials(group));
                for (int change = random.nextInt(3); change > 0; change--) {
                    if (random.nextBoolean() && items.size() > 1) {
                        String removed = items.remove(random.nextInt(items.size()));
                        wanted.remove(removed.toLowerCase(Locale.ROOT));
                    } else {
                        String added = extra.get(random.nextInt(extra.size()));
                        if (!items.contains(added) && !defaults.typeItems(type).orElseThrow()
                            .contains(added.toLowerCase(Locale.ROOT))) {
                            items.add(added);
                            wanted.add(added.toLowerCase(Locale.ROOT));
                        }
                    }
                }
                expected.put(group, wanted);
            }));

            ItemGroups after = groups();
            assertThat(report.skipped()).as("seed " + seed).isEmpty();
            expected.forEach((group, wanted) ->
                assertThat(after.materials(group)).as("seed " + seed + " " + group).isEqualTo(wanted));
            for (String group : List.of("chestplate", "leggings", "shovel", "crossbow", "trident", "mace", "spear",
                "shield", "elytra", "fishing_rod")) {
                assertThat(after.materials(group)).as(group).isEqualTo(before.materials(group));
            }
        }
    }
}
