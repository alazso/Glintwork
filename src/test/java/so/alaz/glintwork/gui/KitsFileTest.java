package so.alaz.glintwork.gui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowableOfType;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import org.bukkit.Material;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.taffy.config.ConfigHolder;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.gui.MenuKind;

class KitsFileTest {

    private static final Set<String> NAMES = Arrays.stream(Material.values()).map(Material::name)
        .filter(name -> !name.startsWith("LEGACY_")).collect(Collectors.toUnmodifiableSet());
    private static final Predicate<String> MATERIAL = NAMES::contains;
    private static final String SMALL = """
        config-version: 1
        rows: 2
        filler: GRAY_STAINED_GLASS_PANE
        list:
          slots: [0, 1, 2]
        preview:
          rows: 3
          filler: BLACK_STAINED_GLASS_PANE
          list:
            slots: [0, 1]
        """;

    @TempDir
    Path folder;

    private static KitsFile read(String text) throws ConfigLoadException {
        return KitsFile.read(StrictYaml.parse(text, KitsFile.NAME), KitsFile.NAME, MATERIAL);
    }

    /** Reads the file at {@code path}, as the plugin reads it at the start and at each reload. */
    private static KitsFile file(Path path) throws ConfigLoadException {
        try {
            return read(Files.readString(path));
        } catch (IOException failure) {
            throw new ConfigLoadException(path + " could not be read", failure);
        }
    }

    private static List<String> paths(String text) {
        return catchThrowableOfType(ConfigLoadException.class, () -> read(text)).problems().stream()
            .map(ConfigProblem::path).toList();
    }

    @Test
    void theShippedFileHasTheListThePreviewAndEveryButton() throws Exception {
        KitsFile file = read(Files.readString(Path.of("src/main/resources/menus/kits.yml")));

        assertThat(file.list().rows()).isEqualTo(4);
        assertThat(file.list().slots()).containsExactly(10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25);
        assertThat(file.list().emptySlot()).isEqualTo(13);
        assertThat(file.list().buttons()).extracting(ShopFile.Button::action)
            .containsExactly(MenuKind.PREVIOUS_PAGE, KitsKind.PREVIEW, MenuKind.CLOSE, MenuKind.NEXT_PAGE);
        assertThat(file.list().buttons()).extracting(ShopFile.Button::slot).containsExactly(28, 30, 32, 34);
        assertThat(file.preview().rows()).isEqualTo(6);
        assertThat(file.preview().slots()).hasSize(21).doesNotHaveDuplicates()
            .allSatisfy(slot -> assertThat(slot).isBetween(10, 34));
        assertThat(file.preview().emptySlot()).isEqualTo(22);
        assertThat(file.preview().buttons()).extracting(ShopFile.Button::action).containsExactly(MenuKind.BACK,
            MenuKind.PREVIOUS_PAGE, KitPreviewKind.CLAIM, MenuKind.NEXT_PAGE, MenuKind.CLOSE);
        assertThat(file.preview().buttons()).extracting(ShopFile.Button::slot).containsExactly(45, 48, 49, 50, 53);
        assertThat(file.preview().buttons()).filteredOn(button -> button.action().equals(KitPreviewKind.CLAIM))
            .extracting(ShopFile.Button::material).containsExactly("LIME_DYE");
    }

    @Test
    void aSmallFileHasItsDefaults() throws Exception {
        KitsFile file = read(SMALL);

        assertThat(file.list().slots()).containsExactly(0, 1, 2);
        assertThat(file.list().emptySlot()).isNull();
        assertThat(file.list().emptyItem()).isEqualTo("PAPER");
        assertThat(file.list().buttons()).isEmpty();
        assertThat(file.preview().filler()).isEqualTo("BLACK_STAINED_GLASS_PANE");
        assertThat(file.preview().buttons()).isEmpty();
    }

    @Test
    void mistakesNameTheirKeys() {
        assertThat(paths("config-version: 1\nrows: 9\nfiller: NOT_AN_ITEM\nlist: {slots: [0]}\n"))
            .contains("rows", "filler", "preview");
        assertThat(paths(SMALL.replace("slots: [0, 1, 2]", "slots: [0, 0, 18]"))).containsOnly("list.slots");
        assertThat(paths(SMALL + "buttons: {previw: {slot: 9, material: SPYGLASS}}\n"))
            .containsExactly("buttons.previw");
        assertThat(paths(SMALL + "buttons: {claim: {slot: 9, material: LIME_DYE}}\n"))
            .containsExactly("buttons.claim");
        assertThat(paths(SMALL + "buttons: {preview: {slot: 1, material: SPYGLASS}}\n"))
            .containsExactly("buttons.preview.slot");
        assertThat(paths(SMALL + "  buttons: {preview: {slot: 9, material: SPYGLASS}}\n"))
            .containsExactly("preview.buttons.preview");
        assertThat(paths(SMALL + "  buttons: {claim: {slot: 27, material: LIME_DYE}}\n"))
            .containsExactly("preview.buttons.claim.slot");
        assertThat(paths(SMALL.replace("slots: [0, 1]", "slots: [0, 1]\n    empty-slot: 5")))
            .containsExactly("preview.list.empty-slot");
        assertThat(paths(SMALL + "  title: Kit\n")).containsExactly("preview.title");
        assertThat(paths(SMALL + "preview-rows: 3\n")).containsExactly("preview-rows");
        assertThat(paths(SMALL.replace("preview:\n", "preview: 3\nunused:\n"))).contains("preview");
        assertThat(catchThrowableOfType(ConfigLoadException.class, () -> read("rows: 2\n")).getMessage())
            .startsWith(KitsFile.NAME + ": ");
    }

    @Test
    void aBrokenKitsMenuKeepsThePluginEnabledAndTheMenuClosed() throws Exception {
        Path file = folder.resolve("kits.yml");
        Files.writeString(file, "rows: 9\n");
        List<String> log = new ArrayList<>();

        KitsFile.Loaded loaded = KitsFile.load(() -> file(file),
            () -> file(Path.of("src/main/resources/menus/kits.yml")), log::add);

        assertThat(loaded.open().getAsBoolean()).isFalse();
        assertThat(loaded.holder().get().list().rows()).isEqualTo(4);
        assertThat(log).singleElement().asString().startsWith("menus/kits.yml has a mistake, so the kit menu is off"
            + " until it is fixed and /glintwork reload is run: menus/kits.yml: ");

        Files.writeString(file, SMALL);
        assertThat(loaded.reload()).isTrue();
        assertThat(loaded.open().getAsBoolean()).isTrue();
        assertThat(loaded.holder().get().list().rows()).isEqualTo(2);

        Files.writeString(file, "rows: 9\n");
        assertThat(loaded.reload()).isFalse();
        assertThat(loaded.open().getAsBoolean()).isTrue();
        assertThat(loaded.holder().get().list().rows()).isEqualTo(2);
    }

    @Test
    void aFileThatReadsAtTheStartOpensTheMenuAtOnce() throws Exception {
        List<String> log = new ArrayList<>();

        KitsFile.Loaded loaded = KitsFile.load(() -> read(SMALL), () -> read(SMALL), log::add);

        assertThat(loaded.open().getAsBoolean()).isTrue();
        assertThat(loaded.holder()).isInstanceOf(ConfigHolder.class);
        assertThat(log).isEmpty();
    }
}
