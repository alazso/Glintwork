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
        assertThat(file.buttons()).extracting(ShopFile.Button::action)
            .containsExactly(MenuKind.BACK, MenuKind.PREVIOUS_PAGE, InfoKind.SEARCH, MenuKind.NEXT_PAGE,
                MenuKind.CLOSE);
        assertThat(file.buttons()).extracting(ShopFile.Button::slot).containsExactly(45, 48, 49, 50, 53);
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
    void theKindHasTheSearchAndTheFooter() {
        MenuKind kind = InfoKind.kind();

        assertThat(kind.id()).isEqualTo("info");
        assertThat(kind.paged()).isTrue();
        assertThat(kind.actions()).containsExactlyElementsOf(InfoKind.BUTTONS);
        assertThat(kind.textBases(InfoKind.SEARCH)).containsExactly("gui.info.search");
    }
}
