package so.alaz.glintwork.gui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.info.HeldMark;
import so.alaz.glintwork.info.HeldPart;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.gui.MenuKind;

class InfoFileTest {

    private static final Set<String> NAMES = Arrays.stream(Material.values()).map(Material::name)
        .filter(name -> !name.startsWith("LEGACY_")).collect(Collectors.toUnmodifiableSet());
    private static final Predicate<String> MATERIAL = NAMES::contains;
    private static final String HEAD = """
        config-version: 1
        rows: 3
        filler: GRAY_STAINED_GLASS_PANE
        enchantment: ENCHANTED_BOOK
        group: BOOK
        """;
    /** The {@code menus/info.yml} that Glintwork 0.4.0 wrote. */
    private static final String OLD_FILE = "src/test/resources/menus/info-0.4.0.yml";
    private static final String LIST = """
        list:
          slots: [0, 1, 2, 3]
        """;

    private static InfoFile read(String text) throws ConfigLoadException {
        return InfoFile.read(StrictYaml.parse(text, InfoFile.NAME), InfoFile.NAME, Set.of("sword", "axe"), MATERIAL);
    }

    private static List<String> paths(String text) {
        return catchThrowableOfType(ConfigLoadException.class, () -> read(text)).problems().stream()
            .map(ConfigProblem::path).toList();
    }

    private static Set<String> groups() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(Files.readString(Path.of("src/main/resources/groups.yml")));
        return yaml.getConfigurationSection("groups").getKeys(false);
    }

    @Test
    void theShippedFileNamesEveryShippedGroupAndEveryButton() throws Exception {
        InfoFile file = InfoFile.read(StrictYaml.parse(Files.readString(Path.of("src/main/resources/menus/info.yml")),
            InfoFile.NAME), InfoFile.NAME, groups(), MATERIAL);

        assertThat(file.warnings()).isEmpty();
        assertThat(file.rows()).isEqualTo(6);
        assertThat(file.groups()).containsOnlyKeys(groups());
        assertThat(file.list()).hasSize(28).doesNotHaveDuplicates()
            .allSatisfy(slot -> assertThat(slot).isBetween(9, 44));
        assertThat(file.emptySlot()).isEqualTo(22);
        assertThat(file.emptyItem()).isEqualTo("PAPER");
        assertThat(file.entries()).isEqualTo(
            new InfoFile.Entries("ENCHANTED_BOOK", "WRITABLE_BOOK", "BOOK", "RED_DYE", "GRAY_DYE"));
        assertThat(file.buttons()).extracting(ShopFile.Button::action)
            .containsExactly(MenuKind.BACK, InfoKind.HELD, InfoKind.ON_ITEM, InfoKind.FITS, InfoKind.CONFLICTS,
                InfoKind.NO_FIT, MenuKind.PREVIOUS_PAGE, InfoKind.SEARCH, MenuKind.NEXT_PAGE, MenuKind.CLOSE);
        assertThat(file.buttons()).extracting(ShopFile.Button::slot)
            .containsExactly(45, 4, 2, 3, 5, 6, 48, 49, 50, 53);
        assertThat(file.buttons()).extracting(ShopFile.Button::material).containsExactly("ARROW", "ITEM_FRAME",
            "ENCHANTED_BOOK", "BOOK", "RED_DYE", "GRAY_DYE", "ARROW", "SPYGLASS", "ARROW", "BARRIER");
        assertThat(file.buttons()).extracting(ShopFile.Button::slot).doesNotContain(0);
    }

    @Test
    void aFileWithoutEntriesReadsWithTheDefaults() throws Exception {
        InfoFile small = read(HEAD.replace("ENCHANTED_BOOK", "KNOWLEDGE_BOOK") + LIST);
        InfoFile old = InfoFile.read(StrictYaml.parse(Files.readString(Path.of(OLD_FILE)), InfoFile.NAME),
            InfoFile.NAME, groups(), MATERIAL);

        assertThat(small.entries()).isEqualTo(
            new InfoFile.Entries("KNOWLEDGE_BOOK", "WRITABLE_BOOK", "BOOK", "RED_DYE", "GRAY_DYE"));
        assertThat(old.entries()).isEqualTo(
            new InfoFile.Entries("ENCHANTED_BOOK", "WRITABLE_BOOK", "BOOK", "RED_DYE", "GRAY_DYE"));
        assertThat(old.buttons()).extracting(ShopFile.Button::action).containsExactly(MenuKind.BACK,
            MenuKind.PREVIOUS_PAGE, InfoKind.SEARCH, MenuKind.NEXT_PAGE, MenuKind.CLOSE);
        assertThat(old.warnings()).isEmpty();
    }

    @Test
    void eachEntryKeyMayBeLeftOutAndEachMarkShowsTheItemOfItsPart() throws Exception {
        InfoFile file = read(HEAD + LIST + "entries: {inactive: BARRIER, no-fit: STICK}\n");
        InfoFile.Entries entries = file.entries();

        assertThat(entries).isEqualTo(new InfoFile.Entries("ENCHANTED_BOOK", "BARRIER", "BOOK", "RED_DYE", "STICK"));
        assertThat(entries.material(HeldMark.RAISE)).isEqualTo("ENCHANTED_BOOK");
        assertThat(entries.material(HeldMark.HIGHEST)).isEqualTo("ENCHANTED_BOOK");
        assertThat(entries.material(HeldMark.DISABLED)).isEqualTo("BARRIER");
        assertThat(entries.material(HeldMark.UNKNOWN)).isEqualTo("BARRIER");
        assertThat(entries.material(HeldMark.READY)).isEqualTo("BOOK");
        assertThat(entries.material(HeldMark.FULL)).isEqualTo("BOOK");
        assertThat(entries.material(HeldMark.DENIED)).isEqualTo("BOOK");
        assertThat(entries.material(HeldMark.CONFLICT)).isEqualTo("RED_DYE");
        assertThat(entries.material(HeldMark.NO_FIT)).isEqualTo("STICK");
    }

    @Test
    void aMistakeUnderEntriesNamesItsKey() {
        assertThat(paths(HEAD + LIST + "entries: {fits: BOOK_OF_NOTHING}\n")).containsExactly("entries.fits");
        assertThat(paths(HEAD + LIST + "entries: 3\n")).containsExactly("entries");
        assertThat(paths(HEAD + LIST + "entries: {colour: RED_DYE}\n")).containsExactly("entries.colour");
        List<ConfigProblem> fit = catchThrowableOfType(ConfigLoadException.class,
            () -> read(HEAD + LIST + "entries: {fit: BOOK}\n")).problems();
        assertThat(fit).singleElement().satisfies(problem -> {
            assertThat(problem.path()).isEqualTo("entries.fit");
            assertThat(problem.fix()).contains("rename it to fits");
        });
        List<ConfigProblem> group = catchThrowableOfType(ConfigLoadException.class,
            () -> read(HEAD + LIST + "entries: 3\n")).problems();
        assertThat(group).singleElement().satisfies(problem -> {
            assertThat(problem.message()).contains("which is not a group of keys");
            assertThat(problem.fix()).contains("on-item, inactive, fits, conflicts and no-fit");
        });
        assertThat(catchThrowableOfType(ConfigLoadException.class,
            () -> read(HEAD + LIST + "entries: {fits: BOOK_OF_NOTHING}\n")).problems())
            .singleElement().satisfies(problem -> assertThat(problem.fix()).contains("such as BOOK"));
    }

    @Test
    void aHoldButtonIsOfferedTheNameHeld() {
        List<ConfigProblem> problems = catchThrowableOfType(ConfigLoadException.class,
            () -> read(HEAD + LIST + "buttons: {hold: {slot: 4, material: ITEM_FRAME}}\n")).problems();

        assertThat(problems).singleElement().satisfies(problem -> {
            assertThat(problem.path()).isEqualTo("buttons.hold");
            assertThat(problem.fix()).isEqualTo("rename it to held, or remove it");
        });
    }

    @Test
    void theHeldAndPartButtonsAreReadLikeTheOthers() throws Exception {
        InfoFile file = read(HEAD + LIST + "buttons: {held: {slot: 9, material: ITEM_FRAME}, "
            + "no-fit: {slot: 10, material: GRAY_DYE}}\n");

        assertThat(file.buttons()).extracting(ShopFile.Button::action).containsExactly(InfoKind.HELD,
            InfoKind.NO_FIT);
        assertThat(paths(HEAD + LIST + "buttons: {held: {slot: 9, material: ITEM_FRAME}, "
            + "fits: {slot: 9, material: BOOK}}\n")).containsExactly("buttons.fits.slot");
    }

    @Test
    void aSmallFileHasItsDefaults() throws Exception {
        InfoFile file = read(HEAD + LIST + "groups: {sword: IRON_SWORD, wand: STICK}\n");

        assertThat(file.list()).containsExactly(0, 1, 2, 3);
        assertThat(file.emptySlot()).isNull();
        assertThat(file.emptyItem()).isEqualTo("PAPER");
        assertThat(file.buttons()).isEmpty();
        assertThat(file.warnings()).containsExactly(
            "groups.wand names an item group that groups.yml does not have, so it is not used.");
    }

    @Test
    void aGroupShowsItsOwnItemOrItsFirstItemOrTheDefault() throws Exception {
        InfoFile file = read(HEAD + LIST + "groups: {sword: IRON_SWORD}\n");

        assertThat(file.groupMaterial("sword", List.of("wooden_sword"), MATERIAL)).isEqualTo("IRON_SWORD");
        assertThat(file.groupMaterial("axe", List.of("no_such_item", "stone_axe"), MATERIAL)).isEqualTo("STONE_AXE");
        assertThat(file.groupMaterial("orb", List.of(), MATERIAL)).isEqualTo("BOOK");
    }

    @Test
    void mistakesNameTheirKeys() {
        assertThat(paths("rows: 9\nfiller: GLASS_PANE_OF_DOOM\n" + LIST)).contains("rows", "filler", "enchantment",
            "group");
        assertThat(paths(HEAD + "list: {slots: [0, 0, 27, x]}\n")).containsOnly("list.slots");
        assertThat(paths(HEAD)).containsExactly("list.slots");
        assertThat(paths(HEAD + "list: {slots: 4}\n")).containsExactly("list.slots");
        assertThat(paths(HEAD + "list: [0, 1]\n")).containsExactly("list");
        assertThat(paths(HEAD + "list: 4\n")).containsExactly("list");
        assertThat(paths(HEAD + "list: {slots: [0, 1], empty-slot: 5, empty-item: AIR_OF_NOTHING}\n"))
            .containsExactly("list.empty-slot", "list.empty-item");
        assertThat(paths(HEAD + LIST + "buttons: {search: {slot: 1, material: SPYGLASS}}\n"))
            .containsExactly("buttons.search.slot");
        assertThat(paths(HEAD + LIST + "buttons: {serch: {slot: 9, material: SPYGLASS}}\n"))
            .containsExactly("buttons.serch");
        assertThat(paths(HEAD + LIST + "buttons: {close: 9}\n")).containsExactly("buttons.close");
        assertThat(paths(HEAD + LIST + "buttons: {close: {slot: 9, material: BARRIER, name: Shut}}\n"))
            .containsExactly("buttons.close.name");
        assertThat(paths(HEAD + LIST + "groups: {sword: SWORD_OF_LEGEND}\n")).containsExactly("groups.sword");
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read(HEAD)).getMessage())
            .startsWith(InfoFile.NAME + ": ");
    }

    @Test
    void theKindHasTheSearchTheHeldItemItsPartsAndTheFooter() {
        MenuKind kind = InfoKind.kind();

        assertThat(kind.id()).isEqualTo("info");
        assertThat(kind.paged()).isTrue();
        assertThat(kind.actions()).containsExactlyElementsOf(InfoKind.BUTTONS);
        assertThat(InfoKind.BUTTONS).containsExactly(MenuKind.BACK, MenuKind.PREVIOUS_PAGE, InfoKind.SEARCH,
            InfoKind.HELD, InfoKind.ON_ITEM, InfoKind.FITS, InfoKind.CONFLICTS, InfoKind.NO_FIT, MenuKind.NEXT_PAGE,
            MenuKind.CLOSE);
        assertThat(kind.textBases(InfoKind.SEARCH)).containsExactly("gui.info.search");
        assertThat(kind.textBases(InfoKind.HELD)).containsExactly("gui.info.held");
        assertThat(List.of(InfoKind.ON_ITEM, InfoKind.FITS, InfoKind.CONFLICTS, InfoKind.NO_FIT))
            .containsExactlyElementsOf(Arrays.stream(HeldPart.values()).map(HeldPart::id).toList());
        assertThat(InfoKind.TEXTS).containsExactly("gui.info.on-item.lore", "gui.info.fits.lore",
            "gui.info.conflicts.lore", "gui.info.no-fit.lore");
    }
}
