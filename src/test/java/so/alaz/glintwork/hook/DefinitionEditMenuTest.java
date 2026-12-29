package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.editor.DefinitionKey;
import so.alaz.glintwork.gui.DefinitionEditKind;
import so.alaz.glintwork.gui.DefinitionEditMenu;
import so.alaz.glintwork.gui.DefinitionEditView;
import so.alaz.glintwork.gui.DefinitionFileKind;
import so.alaz.taffy.gui.Icon;
import so.alaz.taffy.gui.MenuSession;
import so.alaz.taffy.gui.MenuSettings;

/**
 * The editor of an enchantment file, as an admin reaches it from the page of the file: over files of a folder of
 * the test, the item group {@code sword} and the categories {@code rare} and {@code common} of the rig. Steve is
 * the admin.
 */
@ExtendWith({InlineMocks.class, DisplayCopies.class})
class DefinitionEditMenuTest {

    private static final Duration SETTLED = MenuSettings.DEFAULTS.clickDebounce().plusMillis(1);
    private static final int EDIT = 49;
    private static final int MAX_LEVEL = 11;
    private static final int GROUPS = 13;
    private static final int CATEGORIES = 15;
    private static final int FIRST = 19;
    private static final int SAVE = 49;
    private static final int BACK = 45;
    private static final String GLOW = """
        config-version: 1
        # Glows.
        max-level: 1
        groups: [sword]
        categories: [common] # cheap
        triggers:
          - trigger: melee_hit
            effects:
              - {type: heal, amount: 1}
        """;

    @TempDir
    Path data;

    private MenuConservationTest.Shop shop;
    private Rig rig;
    private Path folder;
    private Path backups;

    @BeforeEach
    void start() throws IOException {
        shop = new MenuConservationTest.Shop(data.resolve("lang"));
        rig = shop.rig;
        folder = Files.createDirectories(data.resolve("enchantments"));
        backups = data.resolve("backups");
        rig.definitionEdits = rig.definitionEdits(folder, backups);
        rig.categoriesOnDisk = Set.of("rare", "common");
        Files.writeString(folder.resolve("glow.yml"), GLOW);
    }

    private void tick() {
        shop.tick();
        shop.testing.advance(SETTLED);
    }

    private void press(Press press, int slot) {
        rig.act(Board.Area.STEVE, press, slot);
        rig.threads.drain();
        shop.testing.advance(SETTLED);
        tick();
    }

    private void press(int slot) {
        press(Press.LEFT, slot);
    }

    private MenuSession<?> session() {
        return shop.menus.session(Board.STEVE).orElseThrow();
    }

    private Inventory inventory() {
        return session().getInventory();
    }

    private Icon icon(int slot) {
        return shop.testing.icon(inventory(), slot);
    }

    private String name(int slot) {
        return PlainTextComponentSerializer.plainText().serialize(((Icon.Button) icon(slot)).name());
    }

    private Material material(int slot) {
        return ((Icon.Button) icon(slot)).material();
    }

    private boolean glint(int slot) {
        return ((Icon.Button) icon(slot)).glint();
    }

    private String title() {
        return PlainTextComponentSerializer.plainText().serialize(shop.testing.title(inventory()));
    }

    private List<String> said() {
        return rig.bukkit.said.get(Board.Area.STEVE);
    }

    private String glow() throws IOException {
        return Files.readString(folder.resolve("glow.yml"));
    }

    private void openEditor() {
        shop.openDefinitionFile("glow.yml");
        press(EDIT);
    }

    @Test
    void thePageOfAFileOffersTheEditorWhichShowsWhatTheFileHolds() {
        shop.openDefinitionFile("glow.yml");
        assertThat(name(EDIT)).isEqualTo("Edit");
        assertThat(material(EDIT)).isEqualTo(Material.WRITABLE_BOOK);

        press(EDIT);

        assertThat(session().id()).isEqualTo(DefinitionEditKind.MENU);
        assertThat(title()).isEqualTo("Edit glow.yml");
        assertThat(name(MAX_LEVEL)).isEqualTo("Max level: 1");
        assertThat(shop.lines(MAX_LEVEL)).first().isEqualTo("In the file: 1");
        assertThat(name(GROUPS)).isEqualTo("Item groups: 1");
        assertThat(glint(GROUPS)).isTrue();
        assertThat(name(CATEGORIES)).isEqualTo("Categories: 1");
        assertThat(glint(CATEGORIES)).isFalse();
        assertThat(name(FIRST)).isEqualTo("Swords");
        assertThat(material(FIRST)).isEqualTo(Material.LIME_DYE);
        assertThat(icon(FIRST + 1)).isInstanceOf(Icon.Filler.class);
        assertThat(material(SAVE)).isEqualTo(Material.GRAY_CONCRETE);
        assertThat(shop.lines(SAVE)).containsExactly("No change to save.");

        press(CATEGORIES);

        assertThat(List.of(material(FIRST), material(FIRST + 1))).containsExactly(Material.GRAY_DYE,
            Material.LIME_DYE);
        assertThat(glint(CATEGORIES)).isTrue();
    }

    @Test
    void theEditorIsOfferedOnlyToAViewerWhoMayEditAndForAFileInTheFolder() {
        rig.bukkit.denied.add(DefinitionEditMenu.PERMISSION);
        shop.openDefinitionFile("glow.yml");

        assertThat(icon(EDIT)).isInstanceOf(Icon.Filler.class);

        rig.bukkit.denied.clear();
        shop.openDefinitionFile("gone.yml");

        assertThat(icon(EDIT)).isInstanceOf(Icon.Filler.class);
    }

    @Test
    void theCounterMovesTheMaxLevelByOneOrTenAndStaysFromOneTo255() {
        openEditor();

        press(Press.LEFT, MAX_LEVEL);
        assertThat(name(MAX_LEVEL)).isEqualTo("Max level: 2");
        press(Press.SHIFT_LEFT, MAX_LEVEL);
        assertThat(name(MAX_LEVEL)).isEqualTo("Max level: 12");
        press(Press.RIGHT, MAX_LEVEL);
        assertThat(name(MAX_LEVEL)).isEqualTo("Max level: 11");
        press(Press.SHIFT_RIGHT, MAX_LEVEL);
        press(Press.SHIFT_RIGHT, MAX_LEVEL);
        assertThat(name(MAX_LEVEL)).isEqualTo("Max level: 1");
        assertThat(shop.lines(SAVE)).containsExactly("No change to save.");

        for (int press = 0; press < 26; press++) {
            press(Press.SHIFT_LEFT, MAX_LEVEL);
        }

        assertThat(name(MAX_LEVEL)).isEqualTo("Max level: 255");
        assertThat(((DefinitionEditView) session().state()).level()).isEqualTo(255);
    }

    @Test
    void aSaveSetsOnlyTheLinesOfTheChangedKeysRunsTheReloadAndOpensThePageOfTheFile() throws IOException {
        openEditor();
        press(Press.LEFT, MAX_LEVEL);
        press(CATEGORIES);
        press(FIRST);
        assertThat(material(SAVE)).isEqualTo(Material.LIME_CONCRETE);
        assertThat(shop.lines(SAVE)).containsExactly("max-level: 2", "categories: common, rare", "",
            "Click to save glow.yml.");

        press(SAVE);

        assertThat(glow()).isEqualTo(GLOW.replace("max-level: 1", "max-level: 2")
            .replace("categories: [common] # cheap", "categories: [common, rare] # cheap"));
        assertThat(said()).containsExactly("Saved glow.yml.");
        assertThat(rig.definitionReloads).containsExactly("Steve");
        assertThat(rig.definitionLog).containsExactly("Steve saved enchantments/glow.yml in the editor.");
        assertThat(session().id()).isEqualTo(DefinitionFileKind.MENU);
        assertThat(backupTexts()).containsExactly(GLOW);

        press(BACK);

        assertThat(session().id()).isEqualTo("definitions");
    }

    @Test
    void withoutTheReloadPermissionASaveSaysHowToPutItInEffect() throws IOException {
        rig.bukkit.denied.add(DefinitionEditMenu.RELOAD);
        openEditor();
        press(Press.LEFT, MAX_LEVEL);

        press(SAVE);

        assertThat(glow()).contains("max-level: 2");
        assertThat(said()).containsExactly("Saved glow.yml.", "/glintwork reload puts the change in effect.");
        assertThat(rig.definitionReloads).isEmpty();
    }

    @Test
    void aSaveThatLeavesNoItemGroupIsNotOffered() throws IOException {
        openEditor();

        press(FIRST);

        assertThat(material(FIRST)).isEqualTo(Material.GRAY_DYE);
        assertThat(name(GROUPS)).isEqualTo("Item groups: 0");
        assertThat(shop.lines(SAVE)).containsExactly("Choose at least one item group.");

        press(SAVE);

        assertThat(glow()).isEqualTo(GLOW);
        assertThat(session().id()).isEqualTo(DefinitionEditKind.MENU);
    }

    @Test
    void aFileChangedSinceTheEditorReadItIsNotSavedOverAndThePageOfTheFileOpens() throws IOException {
        openEditor();
        press(Press.LEFT, MAX_LEVEL);
        String meanwhile = GLOW.replace("max-level: 1", "max-level: 5");
        Files.writeString(folder.resolve("glow.yml"), meanwhile);

        press(SAVE);

        assertThat(glow()).isEqualTo(meanwhile);
        assertThat(said()).containsExactly(
            "glow.yml changed since the editor read it, so nothing was saved. Open the editor again.");
        assertThat(rig.definitionReloads).isEmpty();
        assertThat(session().id()).isEqualTo(DefinitionFileKind.MENU);
    }

    @Test
    void aRefusalIsSaidAlsoWhenTheEditorClosedDuringTheSave() throws IOException {
        List<Runnable> files = new ArrayList<>();
        openEditor();
        rig.definitionFiles = files::add;
        press(Press.LEFT, MAX_LEVEL);
        press(SAVE);
        Files.writeString(folder.resolve("glow.yml"), GLOW.replace("max-level: 1", "max-level: 5"));
        rig.bukkit.player(Board.Area.STEVE).closeInventory();
        tick();

        List.copyOf(files).forEach(Runnable::run);
        tick();

        assertThat(said()).containsExactly(
            "glow.yml changed since the editor read it, so nothing was saved. Open the editor again.");
        assertThat(shop.menus.session(Board.STEVE)).isEmpty();
    }

    @Test
    void anIdAReloadWouldPutInEffectIsNotDroppedByASave() throws IOException {
        String legendary = GLOW.replace("categories: [common] # cheap", "categories: [common, legendary]");
        Files.writeString(folder.resolve("glow.yml"), legendary);
        rig.categoriesOnDisk = Set.of("rare", "common", "legendary");
        openEditor();
        press(CATEGORIES);
        assertThat(shop.lines(CATEGORIES)).contains("Not in effect: legendary");
        press(FIRST);

        press(SAVE);

        assertThat(glow()).isEqualTo(legendary);
        assertThat(said()).containsExactly("A reload puts legendary in effect, and a save now would take them out of"
            + " glow.yml. Run /glintwork reload first.");

        rig.categoriesOnDisk = Set.of("rare", "common");
        press(SAVE);

        assertThat(glow()).contains("categories: [common, rare]\n");
    }

    @Test
    void aFileThatIsGoneOrNotValidYamlIsSaidAndTheEditorStaysShut() throws IOException {
        Files.delete(folder.resolve("glow.yml"));
        shop.openDefinitionFile("glow.yml");

        press(EDIT);

        assertThat(session().id()).isEqualTo(DefinitionFileKind.MENU);
        assertThat(said()).containsExactly("glow.yml is no longer in the enchantments folder.");

        Files.writeString(folder.resolve("glow.yml"), "max-level: [1\n");
        press(EDIT);

        assertThat(session().id()).isEqualTo(DefinitionFileKind.MENU);
        assertThat(said().getLast()).startsWith("glow.yml is not valid YAML, so edit it in the file: ");
    }

    @Test
    void aKeyWrittenInAnotherFormIsShownAndNotChanged() throws IOException {
        Files.writeString(folder.resolve("glow.yml"), GLOW.replace("groups: [sword]", "groups:\n  - sword # only"));
        openEditor();

        assertThat(shop.lines(GROUPS)).contains("The file writes this over");
        assertThat(shop.lines(FIRST)).containsExactly("Edit this key in the file.");

        press(FIRST);

        assertThat(material(FIRST)).isEqualTo(Material.LIME_DYE);
        assertThat(shop.lines(SAVE)).containsExactly("No change to save.");
    }

    @Test
    void withoutThePermissionTheEditorChangesNothing() throws IOException {
        openEditor();
        press(Press.LEFT, MAX_LEVEL);
        rig.bukkit.denied.add(DefinitionEditMenu.PERMISSION);

        press(Press.LEFT, MAX_LEVEL);
        press(FIRST);
        press(SAVE);

        assertThat(name(MAX_LEVEL)).isEqualTo("Max level: 2");
        assertThat(material(FIRST)).isEqualTo(Material.LIME_DYE);
        assertThat(glow()).isEqualTo(GLOW);
        assertThat(said()).isEmpty();
        assertThat(rig.definitionReloads).isEmpty();
        assertThat(session().id()).isEqualTo(DefinitionEditKind.MENU);
    }

    @Test
    void aClickOnARowDrawnForTheOtherTabDoesNothing() {
        openEditor();

        rig.act(Board.Area.STEVE, Press.LEFT, CATEGORIES);
        shop.testing.advance(SETTLED);
        rig.act(Board.Area.STEVE, Press.LEFT, FIRST);
        shop.testing.advance(SETTLED);
        tick();

        DefinitionEditView view = (DefinitionEditView) session().state();
        assertThat(view.tab()).isEqualTo(DefinitionKey.CATEGORIES);
        assertThat(view.groups()).containsExactly("sword");
        assertThat(view.categories()).containsExactly("common");
    }

    private List<String> backupTexts() throws IOException {
        try (Stream<Path> kept = Files.walk(backups)) {
            List<String> texts = new ArrayList<>();
            for (Path path : kept.filter(Files::isRegularFile).toList()) {
                texts.add(Files.readString(path));
            }
            return texts;
        }
    }
}
