package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.gui.ShopFile;
import so.alaz.taffy.platform.ImportReport;

class CeLayoutImportTest {

    private static final String SHIPPED = CeConfigFixture.shipped("/menus/shop.yml");
    private static final String SOURCE = "config.yml of CrazyEnchantments: ";
    private static final String FROM_ONE = " CrazyEnchantments counts slots from 1, Glintwork from 0.";
    private static final String BLACKSMITH = "  blacksmith:\n    slot: 42\n    material: ANVIL\n";
    private static final String COMMON = "  common:\n    slot: 19\n    material: BOOK\n";

    private final YamlConfiguration source = CeConfigFixture.source();
    private final MemoryFile categories = CeConfigFixture.categories();
    private final MemoryFile config = CeConfigFixture.config();
    private final MemoryFile shop = CeConfigFixture.shop();
    private final MemoryFile lang = CeConfigFixture.lang();

    private ImportReport run(boolean dryRun) {
        return CeConfigFixture.run(source, categories, config, shop, lang, dryRun);
    }

    private ImportReport run() {
        return run(false);
    }

    /** The imported lines of {@code report} that are about the shop file. */
    private static List<String> layout(ImportReport report) {
        return report.imported().stream().filter(line -> line.startsWith("menus/shop.yml: ")).toList();
    }

    private ShopFile read() {
        try {
            return ShopFile.read(CeConfigFixture.parse(shop.text), ShopFile.NAME, Set.of(), Set.of(),
                CeConfigFixture.MATERIAL);
        } catch (Exception failure) {
            throw new AssertionError(shop.text, failure);
        }
    }

    @Test
    void aMovedCategoryButtonIsSetOneSlotLower() {
        source.set("Categories.Common.Slot", 11);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("menus/shop.yml: categories.common.slot 19 to 10");
        assertThat(report.skipped()).isEmpty();
        assertThat(shop.text).isEqualTo(SHIPPED.replace("  common:\n    slot: 19\n", "  common:\n    slot: 10\n"));
        assertThat(shop.writes).isEqualTo(1);
        assertThat(categories.writes + config.writes + lang.writes).isZero();
    }

    @Test
    void anEditedItemIsSetInUpperCase() {
        source.set("Settings.Info.Item", " book ");
        source.set("Categories.Rare.Item", "Emerald");

        ImportReport report = run();

        assertThat(report.imported()).containsExactly(
            "menus/shop.yml: categories.rare.material WRITABLE_BOOK to EMERALD",
            "menus/shop.yml: buttons.info.material COMPASS to BOOK");
        assertThat(report.skipped()).isEmpty();
        assertThat(shop.text).isEqualTo(SHIPPED.replace("material: WRITABLE_BOOK", "material: EMERALD")
            .replace("material: COMPASS", "material: BOOK"));
    }

    @Test
    void aSlotAtItsDefaultIsNotWritten() {
        source.set("Categories.Common.Slot", "31");
        source.set("Settings.BlackSmith.Item", "anvil");
        source.set("Settings.Tinker.InGUI", "TRUE");

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(shop.reads).isZero();
    }

    @Test
    void theRowsAreGuiSizeDividedByNine() {
        shop.text = SHIPPED.replace("slot: 49", "slot: 44");
        String before = shop.text;
        source.set("Settings.GUISize", 45);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("menus/shop.yml: rows 6 to 5");
        assertThat(report.skipped()).isEmpty();
        assertThat(shop.text).isEqualTo(before.replace("rows: 6", "rows: 5"));
        assertThat(read().rows()).isEqualTo(5);
    }

    @Test
    void aGuiSizeThatIsNoMultipleOfNineIsSkipped() {
        for (Object size : List.of(50, 63, 0, "big")) {
            source.set("Settings.GUISize", size);

            ImportReport report = run();

            assertThat(report.imported()).isEmpty();
            assertThat(report.skipped()).containsExactly(SOURCE + "Settings.GUISize " + size + " is not a multiple of"
                + " 9 from 9 to 54, so it is not imported. Set rows in menus/shop.yml by hand.");
        }
        assertThat(shop.text).isEqualTo(SHIPPED);
        assertThat(shop.writes).isZero();
    }

    @Test
    void aSmallerGuiIsRefusedWhileAButtonIsOutsideIt() {
        source.set("Settings.GUISize", 27);

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).singleElement().asString().startsWith("menus/shop.yml: rows 3 is not imported."
            + " The file would not load with it: menus/shop.yml").contains("buttons.info.slot");
        assertThat(shop.text).isEqualTo(SHIPPED);
        assertThat(shop.writes).isZero();
    }

    @Test
    void aSmallerGuiAndItsMovedButtonsAreWrittenTogether() {
        shop.text = SHIPPED.replace("slot: 37", "slot: 0").replace("slot: 38", "slot: 1")
            .replace("slot: 39", "slot: 2").replace("slot: 40", "slot: 3").replace("slot: 41", "slot: 4")
            .replace("slot: 31", "slot: 5");
        source.set("Settings.GUISize", 27);
        source.set("Settings.BlackSmith.Slot", 10);
        source.set("Settings.Tinker.Slot", 11);
        source.set("Settings.Info.Slot", 12);

        ImportReport report = run();

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly("menus/shop.yml: rows 6 to 3",
            "menus/shop.yml: buttons.blacksmith.slot 42 to 9", "menus/shop.yml: buttons.tinkerer.slot 43 to 10",
            "menus/shop.yml: buttons.info.slot 49 to 11");
        assertThat(read().rows()).isEqualTo(3);
        assertThat(read().buttons()).contains(new ShopFile.Button("blacksmith", 9, "ANVIL"),
            new ShopFile.Button("info", 11, "COMPASS"));
    }

    @Test
    void aHiddenButtonLosesItsEntry() {
        source.set("Settings.BlackSmith.InGUI", false);
        source.set("Settings.Tinker.InGUI", "false");
        source.set("Settings.Info.InGUI", false);
        source.set("Categories.Rare.InGUI", false);
        source.set("Categories.Rare.Slot", 5);
        source.set("Settings.Info.Item", "BOOK");

        ImportReport report = run();

        String hidden = " removed. CrazyEnchantments did not show it.";
        assertThat(report.imported()).containsExactly("menus/shop.yml: categories.rare" + hidden,
            "menus/shop.yml: buttons.blacksmith" + hidden, "menus/shop.yml: buttons.tinkerer" + hidden,
            "menus/shop.yml: buttons.info" + hidden);
        assertThat(report.skipped()).isEmpty();
        assertThat(shop.text).isEqualTo(SHIPPED.replace("  rare:\n    slot: 21\n    material: WRITABLE_BOOK\n", "")
            .replace(BLACKSMITH, "").replace("  tinkerer:\n    slot: 43\n    material: GRINDSTONE\n", "")
            .replace("  info:\n    slot: 49\n    material: COMPASS\n", ""));
        assertThat(read().buttons()).extracting(ShopFile.Button::action).doesNotContain("blacksmith", "tinkerer",
            "info");
    }

    @Test
    void aHiddenButtonWithoutAnEntryIsSilent() {
        shop.text = SHIPPED.replace(BLACKSMITH, "");
        source.set("Settings.BlackSmith.InGUI", false);
        source.set("Settings.BlackSmith.Slot", 5);

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(shop.writes).isZero();
    }

    @Test
    void aSlotOnATakenSlotSkipsThatButtonAndWritesTheOthers() {
        source.set("Settings.BlackSmith.Slot", 44);
        source.set("Settings.Tinker.Slot", 6);
        source.set("Settings.Info.Slot", 38);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("menus/shop.yml: buttons.blacksmith.slot 42 to 43",
            "menus/shop.yml: buttons.tinkerer.slot 43 to 5");
        assertThat(report.skipped()).singleElement().asString().startsWith("menus/shop.yml: buttons.info.slot 37 is"
            + " not imported. The file would not load with it: menus/shop.yml").contains("buttons.lost-books");
        assertThat(read().buttons()).contains(new ShopFile.Button("blacksmith", 43, "ANVIL"),
            new ShopFile.Button("tinkerer", 5, "GRINDSTONE"), new ShopFile.Button("info", 49, "COMPASS"));
    }

    @Test
    void twoButtonsThatSwapSlotsAreBothWritten() {
        source.set("Settings.BlackSmith.Slot", 44);
        source.set("Settings.Tinker.Slot", 43);

        ImportReport report = run();

        assertThat(report.skipped()).isEmpty();
        assertThat(report.imported()).containsExactly("menus/shop.yml: buttons.blacksmith.slot 42 to 43",
            "menus/shop.yml: buttons.tinkerer.slot 43 to 42");
        assertThat(shop.text).isEqualTo(SHIPPED.replace("slot: 42", "slot: x").replace("slot: 43", "slot: 42")
            .replace("slot: x", "slot: 43"));
    }

    @Test
    void twoButtonsThatSwapSlotsAreWrittenBesideOneThatCannotMove() {
        source.set("Settings.BlackSmith.Slot", 44);
        source.set("Settings.Tinker.Slot", 43);
        source.set("Settings.Info.Slot", 38);
        source.set("Categories.Common.Slot", 39);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("menus/shop.yml: buttons.blacksmith.slot 42 to 43",
            "menus/shop.yml: buttons.tinkerer.slot 43 to 42");
        assertThat(report.skipped()).hasSize(2).first().asString()
            .startsWith("menus/shop.yml: categories.common.slot 38 is not imported.");
        assertThat(report.skipped()).last().asString()
            .startsWith("menus/shop.yml: buttons.info.slot 37 is not imported.");
        assertThat(read().buttons()).contains(new ShopFile.Button("blacksmith", 43, "ANVIL"),
            new ShopFile.Button("tinkerer", 42, "GRINDSTONE"));
    }

    @Test
    void aSlotOutsideTheGuiOfCrazyEnchantmentsIsSkipped() {
        source.set("Categories.Common.Slot", 0);
        source.set("Categories.Rare.Slot", null);
        source.set("Categories.Legendary.Slot", 55);
        source.set("Categories.Mythical.Slot", "top");
        String rest = " is not a slot from 1 to 54, so it is not imported. Set categories.";

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(
            SOURCE + "Categories.Common.Slot 0" + rest + "common.slot in menus/shop.yml by hand." + FROM_ONE,
            SOURCE + "Categories.Rare.Slot -1" + rest + "rare.slot in menus/shop.yml by hand." + FROM_ONE,
            SOURCE + "Categories.Legendary.Slot 55" + rest + "legendary.slot in menus/shop.yml by hand." + FROM_ONE,
            SOURCE + "Categories.Mythical.Slot top" + rest + "mythical.slot in menus/shop.yml by hand." + FROM_ONE);
        assertThat(shop.writes).isZero();
    }

    @Test
    void aSlotIsMeasuredAgainstTheGuiSizeOfCrazyEnchantments() {
        shop.text = SHIPPED.replace("slot: 49", "slot: 44");
        source.set("Settings.GUISize", 45);
        source.set("Settings.Tinker.Slot", 46);
        source.set("Settings.Info.Slot", 45);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("menus/shop.yml: rows 6 to 5");
        assertThat(report.skipped()).containsExactly(SOURCE + "Settings.Tinker.Slot 46 is not a slot from 1 to 45, so"
            + " it is not imported. Set buttons.tinkerer.slot in menus/shop.yml by hand." + FROM_ONE);
    }

    @Test
    void anItemWithDataAndAnUnknownItemAreSkipped() {
        source.set("Settings.BlackSmith.Item", "DIAMOND:2");
        source.set("Settings.Tinker.Item", "LEATHER_HELMET#FF0000");
        source.set("Settings.Info.Item", "NOT_AN_ITEM");
        source.set("Categories.Common.Item", 5);
        String alone = " is not imported. A shop button of Glintwork takes the name of an item alone. Set ";

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(
            SOURCE + "Categories.Common.Item 5" + alone + "categories.common.material in menus/shop.yml by hand.",
            SOURCE + "Settings.BlackSmith.Item DIAMOND:2" + alone + "buttons.blacksmith.material in menus/shop.yml by"
                + " hand.",
            SOURCE + "Settings.Tinker.Item LEATHER_HELMET#FF0000" + alone + "buttons.tinkerer.material in"
                + " menus/shop.yml by hand.",
            SOURCE + "Settings.Info.Item NOT_AN_ITEM is not an item of this server, so it is not imported. Set"
                + " buttons.info.material in menus/shop.yml by hand.");
        assertThat(shop.text).isEqualTo(SHIPPED);
    }

    @Test
    void aMissingEntryIsAddedOnlyWithSlotAndItem() {
        shop.text = SHIPPED.replace(BLACKSMITH, "").replace("  common:\n    slot: 19\n    material: BOOK\n", "");
        source.set("Settings.BlackSmith.Slot", 5);
        source.set("Categories.Common.Item", "EMERALD");

        ImportReport report = run();

        String by = " there with slot and material by hand.";
        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(
            "menus/shop.yml has no categories.common, so Categories.Common.Item EMERALD is not imported. Add"
                + " categories.common" + by,
            "menus/shop.yml has no buttons.blacksmith, so Settings.BlackSmith.Slot 5 is not imported. Add"
                + " buttons.blacksmith" + by);
        assertThat(shop.writes).isZero();

        source.set("Settings.BlackSmith.Item", "smithing_table");
        source.set("Categories.Common.Slot", 11);
        ImportReport both = run();

        assertThat(both.skipped()).isEmpty();
        assertThat(both.imported()).containsExactly(
            "menus/shop.yml: categories.common added with slot 10 and material EMERALD",
            "menus/shop.yml: buttons.blacksmith added with slot 4 and material SMITHING_TABLE");
        assertThat(shop.text).contains("    material: WRITTEN_BOOK\n  common:\n    slot: 10\n    material: EMERALD\n")
            .endsWith("  info:\n    slot: 49\n    material: COMPASS\n  blacksmith:\n    slot: 4\n"
                + "    material: SMITHING_TABLE\n");
        assertThat(read().buttons()).contains(new ShopFile.Button("blacksmith", 4, "SMITHING_TABLE"));
    }

    @Test
    void aCategoryTheFileLacksOnAHeldSlotGetsTheNextFreeSlot() {
        shop.text = SHIPPED.replace(COMMON, "");
        source.set("Categories.Common.Slot", 40);
        source.set("Categories.Common.Item", "EMERALD");

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("menus/shop.yml: categories.common added with slot 44 and"
            + " material EMERALD. Slot 39 (40 in CrazyEnchantments, which counts from 1) holds buttons.scrolls.");
        assertThat(report.skipped()).isEmpty();
        assertThat(CeConfigFixture.parse(shop.text).getInt("categories.common.slot")).isEqualTo(44);
        assertThat(CeConfigFixture.parse(shop.text).getString("categories.common.material")).isEqualTo("EMERALD");
        assertThat(read().rows()).isEqualTo(6);
    }

    @Test
    void theSearchForAFreeSlotGoesOnFromTheTop() {
        shop.text = SHIPPED.replace(COMMON, "").replace("slot: 49", "slot: 53");
        source.set("Categories.Common.Slot", 54);
        source.set("Categories.Common.Item", "EMERALD");

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("menus/shop.yml: categories.common added with slot 0 and"
            + " material EMERALD. Slot 53 (54 in CrazyEnchantments, which counts from 1) holds buttons.info.");
        assertThat(report.skipped()).isEmpty();
        assertThat(CeConfigFixture.parse(shop.text).getInt("categories.common.slot")).isZero();
    }

    @Test
    void aCategoryWithNoFreeSlotIsNotAddedAndSaysWhy() {
        StringBuilder full = new StringBuilder("config-version: 1\nrows: 1\nfiller: GRAY_STAINED_GLASS_PANE\n"
            + "unavailable: BARRIER\ncategories:\n  rare:\n    slot: 8\n    material: WRITABLE_BOOK\nbuttons:\n");
        List<String> names = List.of("lost-books", "dust", "scrolls", "crystals", "scrambler", "blacksmith", "tinkerer",
            "info");
        for (int slot = 0; slot < names.size(); slot++) {
            full.append("  ").append(names.get(slot)).append(":\n    slot: ").append(slot)
                .append("\n    material: STONE\n");
        }
        shop.text = full.toString();
        source.set("Categories.Common.Slot", 1);
        source.set("Categories.Common.Item", "EMERALD");

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly("menus/shop.yml: categories.common is not added, as slot 0 holds"
            + " buttons.lost-books and every other slot of the shop holds a button. The shop does not sell the category"
            + " common until categories.common has a slot and material in menus/shop.yml: add them by hand.");
        assertThat(CeLineKind.of(true, report.skipped().getFirst())).isEqualTo(CeLineKind.BY_HAND);
        assertThat(shop.writes).isZero();
    }

    @Test
    void aCategoryTheFileHasKeepsItsSlotWhenTheNewOneIsHeld() {
        source.set("Categories.Common.Slot", 40);

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).singleElement().asString().startsWith("menus/shop.yml: categories.common.slot 39"
            + " is not imported. The file would not load with it:");
        assertThat(CeConfigFixture.parse(shop.text).getInt("categories.common.slot")).isEqualTo(19);
        assertThat(shop.writes).isZero();
    }

    @Test
    void theScramblerButtonMovesOnlyWhileItIsSold() {
        source.set("Settings.Scrambler.Slot", 5);

        ImportReport hidden = run();

        assertThat(hidden.imported()).isEmpty();
        assertThat(hidden.skipped()).isEmpty();
        assertThat(shop.reads).isZero();

        source.set("Settings.Scrambler.InGUI", true);
        ImportReport sold = run();

        assertThat(layout(sold)).containsExactly("menus/shop.yml: buttons.scrambler.slot 41 to 4");
        assertThat(sold.skipped()).isEmpty();
        assertThat(read().buttons()).contains(new ShopFile.Button("scrambler", 4, "SUNFLOWER"));
    }

    @Test
    void anEditedScramblerItemWarnsThatTheItemStays() {
        String stays = "The scrambler itself stays a SUNFLOWER in Glintwork. Only its shop button takes the item of"
            + " Settings.Scrambler.Item.";
        source.set("Settings.Scrambler.Item", "CLOCK");

        ImportReport hidden = run();

        assertThat(hidden.imported()).isEmpty();
        assertThat(hidden.skipped()).containsExactly(SOURCE + "Settings.Scrambler.Item CLOCK is not imported. The"
            + " scrambler of Glintwork is always a SUNFLOWER, and CrazyEnchantments did not show its shop button.");
        assertThat(hidden.warnings()).doesNotContain(stays);
        assertThat(shop.writes).isZero();

        source.set("Settings.Scrambler.InGUI", true);
        ImportReport sold = run();

        assertThat(layout(sold)).containsExactly("menus/shop.yml: buttons.scrambler.material SUNFLOWER to CLOCK");
        assertThat(sold.skipped()).isEmpty();
        assertThat(sold.warnings()).containsOnlyOnce(stays);
    }

    @Test
    void aSwitchThatIsNoSwitchIsSkipped() {
        source.set("Settings.BlackSmith.InGUI", "maybe");
        source.set("Settings.BlackSmith.Slot", 5);
        source.set("Categories.Common.InGUI", 3);

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(
            SOURCE + "Categories.Common.InGUI 3 is not true or false, so it is not imported. Set categories.common in"
                + " menus/shop.yml by hand.",
            SOURCE + "Settings.BlackSmith.InGUI maybe is not true or false, so it is not imported. Set"
                + " buttons.blacksmith in menus/shop.yml by hand.");
        assertThat(shop.text).isEqualTo(SHIPPED);
    }

    private void edited() {
        source.set("Categories.Common.Slot", 11);
        source.set("Categories.Rare.InGUI", false);
        source.set("Settings.Info.Item", "BOOK");
        source.set("Settings.Tinker.Slot", 38);
        source.set("Settings.BlackSmith.Item", "DIAMOND:2");
    }

    @Test
    void aSecondRunImportsNothing() {
        edited();

        ImportReport first = run();
        String after = shop.text;
        ImportReport second = run();

        assertThat(first.imported()).hasSize(3);
        assertThat(first.skipped()).hasSize(2);
        assertThat(second.imported()).isEmpty();
        assertThat(second.skipped()).isEqualTo(first.skipped());
        assertThat(shop.text).isEqualTo(after);
        assertThat(shop.writes).isEqualTo(1);
    }

    @Test
    void aPreviewReportsWhatARealRunDoesAndWritesNothing() {
        edited();

        ImportReport preview = run(true);

        assertThat(shop.text).isEqualTo(SHIPPED);
        assertThat(shop.writes).isZero();
        ImportReport applied = run(false);
        assertThat(preview).isEqualTo(applied);
        assertThat(applied.imported()).containsExactly(
            "menus/shop.yml: categories.rare removed. CrazyEnchantments did not show it.",
            "menus/shop.yml: categories.common.slot 19 to 10", "menus/shop.yml: buttons.info.material COMPASS to BOOK");
        assertThat(shop.writes).isEqualTo(1);
    }

    @Test
    void theDefaultFileDoesNotReadTheShopFile() {
        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).isEmpty();
        assertThat(shop.reads).isZero();
        assertThat(lang.reads).isZero();
    }

    @Test
    void aMissingOrBrokenShopFileGetsOneLine() {
        source.set("Categories.Common.Slot", 11);
        source.set("Settings.Info.Item", "BOOK");
        shop.text = null;

        assertThat(run().skipped()).containsExactly("menus/shop.yml does not exist, so no shop button is imported.");

        String broken = "menus/shop.yml has errors or is not UTF-8, so no shop button is imported. Fix it, then import"
            + " again.";
        shop.text = SHIPPED.replace("rows: 6", "rows: 9");
        assertThat(run().skipped()).containsExactly(broken);
        shop.text = "rows: [";
        assertThat(run().skipped()).containsExactly(broken);
        assertThat(shop.writes).isZero();
    }

    @Test
    void aShopFileThatChangedWhileTheImportRanKeepsItsLinesBack() {
        source.set("Categories.Common.Slot", 11);
        source.set("Settings.Scrambler.InGUI", true);
        source.set("Settings.Scrambler.Item", "CLOCK");
        shop.stale = true;

        ImportReport report = run();

        assertThat(layout(report)).isEmpty();
        assertThat(report.skipped()).containsExactly("menus/shop.yml changed while the import ran, so nothing was"
            + " written to it. Import again.");
        assertThat(report.warnings()).noneMatch(line -> line.startsWith("The scrambler itself"));
        assertThat(shop.text).isEqualTo(SHIPPED);
    }

    @Test
    void aShopFileWithItsButtonsOnOneLineGetsALineForEachChange() {
        shop.text = """
            config-version: 1
            rows: 6
            filler: GRAY_STAINED_GLASS_PANE
            unavailable: BARRIER
            categories: {common: {slot: 19, material: BOOK}}
            buttons: {blacksmith: {slot: 42, material: ANVIL}}
            """;
        String before = shop.text;
        source.set("Categories.Common.Slot", 11);
        source.set("Settings.BlackSmith.InGUI", false);

        ImportReport report = run();

        assertThat(report.imported()).isEmpty();
        assertThat(report.skipped()).containsExactly(
            "menus/shop.yml: buttons.blacksmith could not be removed. The file writes it in a form the import does"
                + " not change. Remove it by hand.",
            "menus/shop.yml: categories.common.slot could not be set to 10. The file writes it in a form the import"
                + " does not change. Set it by hand.");
        assertThat(shop.text).isEqualTo(before);
    }

    @Test
    void aFileWithoutASettingsSectionStillMovesItsCategoryButtons() {
        source.set("Settings", null);
        source.set("Categories.Common.Slot", 11);

        ImportReport report = run();

        assertThat(report.imported()).containsExactly("menus/shop.yml: categories.common.slot 19 to 10");
        assertThat(report.skipped()).isEmpty();
    }
}
