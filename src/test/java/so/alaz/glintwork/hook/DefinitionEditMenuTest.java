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
    private static final int MAX_LEVEL = 10;
    private static final int GROUPS = 12;
    private static final int CATEGORIES = 14;
    private static final int CHANCE = 16;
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
    private static final String TWO = """
        config-version: 1
        max-level: 3
        groups: [sword]
        categories: [common]
        triggers:
          - trigger: melee_hit
            chance: {base: 5, per-level: 5}
            effects:
              - {type: heal, amount: 1}
          - trigger: damage_taken
            effects:
              - {type: heal, amount: 2}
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
        assertThat(shop.lines(EDIT)).containsExactly("Set the max-level, the item", "groups, the categories and",
            "the chance of each trigger of", "this file.");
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
        press(CHANCE);
        press(FIRST);
        press(SAVE);

        assertThat(name(MAX_LEVEL)).isEqualTo("Max level: 2");
        assertThat(((DefinitionEditView) session().state()).tab()).isEqualTo(DefinitionKey.GROUPS);
        assertThat(((DefinitionEditView) session().state()).chances()).isEmpty();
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

    @Test
    void theChanceTabSetsTheBaseAndThePerLevelOfEachEntry() throws IOException {
        Files.writeString(folder.resolve("glow.yml"), TWO);
        openEditor();
        assertThat(name(CHANCE)).isEqualTo("Chance");

        press(CHANCE);

        assertThat(glint(CHANCE)).isTrue();
        assertThat(name(FIRST)).isEqualTo("Chance on a hit (1): 5% at level 1");
        assertThat(material(FIRST)).isEqualTo(Material.RABBIT_FOOT);
        assertThat(glint(FIRST)).isFalse();
        assertThat(shop.lines(FIRST)).containsExactly("In the file: 5%, 5% more with each level",
            "At each level: 5%, 10%, 15%", "Effects: heal", "Left click +1, right click -1,", "with shift 10.");
        assertThat(name(FIRST + 1)).isEqualTo("Chance on a hit (1): +5% with each level");
        assertThat(material(FIRST + 1)).isEqualTo(Material.GLOWSTONE_DUST);
        assertThat(name(FIRST + 2)).isEqualTo("Chance on taking damage (2): 100% at level 1");
        assertThat(shop.lines(FIRST + 2)).first().isEqualTo("In the file: no chance, so always");
        assertThat(name(FIRST + 3)).isEqualTo("Chance on taking damage (2): 0% with each level");
        assertThat(icon(FIRST + 4)).isInstanceOf(Icon.Filler.class);

        press(Press.LEFT, FIRST);
        press(Press.SHIFT_RIGHT, FIRST + 1);
        press(Press.SHIFT_RIGHT, FIRST + 2);

        assertThat(name(FIRST)).isEqualTo("Chance on a hit (1): 6% at level 1");
        assertThat(glint(FIRST)).isTrue();
        assertThat(name(FIRST + 1)).isEqualTo("Chance on a hit (1): -5% with each level");
        assertThat(shop.lines(FIRST + 1)).element(1).isEqualTo("At each level: 6%, 1%, 0%");
        assertThat(name(FIRST + 2)).isEqualTo("Chance on taking damage (2): 90% at level 1");
        assertThat(glint(FIRST + 3)).isFalse();
        assertThat(shop.lines(SAVE)).containsExactly("Chance on a hit (1): 6%, 5% less with each level",
            "Chance on taking damage (2): 90%", "Comments in the file and the", "description in the language",
            "files keep their wording.", "", "Click to save glow.yml.");

        press(SAVE);

        assertThat(glow()).isEqualTo(TWO.replace("    chance: {base: 5, per-level: 5}\n",
            "    chance: {base: 6, per-level: -5}\n").replace("  - trigger: damage_taken\n",
            "  - trigger: damage_taken\n    chance: 90\n"));
        assertThat(said()).containsExactly("Saved glow.yml.");
        assertThat(rig.definitionReloads).containsExactly("Steve");
    }

    @Test
    void aMoveBackToWhatTheFileHoldsLeavesNoChange() throws IOException {
        Files.writeString(folder.resolve("glow.yml"), TWO);
        openEditor();
        press(CHANCE);

        press(Press.LEFT, FIRST);
        press(Press.RIGHT, FIRST);
        press(Press.LEFT, FIRST + 2);

        assertThat(glint(FIRST)).isFalse();
        assertThat(name(FIRST + 2)).isEqualTo("Chance on taking damage (2): 100% at level 1");
        assertThat(shop.lines(SAVE)).containsExactly("No change to save.");
    }

    @Test
    void aChanceAboveTenLevelsAndUnderAMaxShowsItsLastLevelAndItsMax() throws IOException {
        Files.writeString(folder.resolve("glow.yml"), GLOW.replace("max-level: 1", "max-level: 12")
            .replace("melee_hit\n", "melee_hit\n    chance: {base: 2.5, per-level: 2.5, max: 20}\n"));
        openEditor();
        press(CHANCE);

        assertThat(name(FIRST)).isEqualTo("Chance on a hit: 2.5% at level 1");
        assertThat(shop.lines(FIRST)).containsExactly("In the file: 2.5%, 2.5% more with each level, at most 20%",
            "At each level: 2.5%, 5%, 7.5%, 10%, 12.5%, 15%, 17.5%, 20%, 20%, 20%, ..., level 12: 20%",
            "At most 20%, as the file sets.", "Effects: heal", "Left click +1, right click -1,", "with shift 10.");

        press(Press.SHIFT_LEFT, FIRST);
        press(Press.SHIFT_LEFT, FIRST);

        assertThat(name(FIRST)).isEqualTo("Chance on a hit: 20% at level 1");
        assertThat(shop.lines(SAVE)).first()
            .isEqualTo("Chance on a hit: 20%, 2.5% more with each level, at most 20%");

        press(SAVE);

        assertThat(glow()).contains("    chance: {base: 20, per-level: 2.5, max: 20}\n");
    }

    @Test
    void aChanceOfElevenLevelsListsThemAll() throws IOException {
        Files.writeString(folder.resolve("glow.yml"), GLOW.replace("max-level: 1", "max-level: 11")
            .replace("melee_hit\n", "melee_hit\n    chance: {base: 1, per-level: 1}\n"));
        openEditor();
        press(CHANCE);

        assertThat(shop.lines(FIRST)).element(1)
            .isEqualTo("At each level: 1%, 2%, 3%, 4%, 5%, 6%, 7%, 8%, 9%, 10%, 11%");

        press(Press.LEFT, MAX_LEVEL);

        assertThat(shop.lines(FIRST)).element(1)
            .isEqualTo("At each level: 1%, 2%, 3%, 4%, 5%, 6%, 7%, 8%, 9%, 10%, ..., level 12: 12%");
    }

    @Test
    void aChanceKeyWrittenWithADotIsShownAndNotChanged() throws IOException {
        Files.writeString(folder.resolve("glow.yml"), GLOW.replace("melee_hit\n", "melee_hit\n    chance.base: 5\n"));
        openEditor();
        press(CHANCE);

        assertThat(material(FIRST)).isEqualTo(Material.PAPER);
        assertThat(icon(FIRST + 1)).isInstanceOf(Icon.Filler.class);
    }

    @Test
    void aChanceInAnotherFormIsShownAndNotChanged() throws IOException {
        Files.writeString(folder.resolve("glow.yml"), GLOW.replace("melee_hit\n",
            "melee_hit\n    chance: {base: 5, increase: 5}\n"));
        openEditor();
        press(CHANCE);

        assertThat(name(FIRST)).isEqualTo("Chance on a hit");
        assertThat(material(FIRST)).isEqualTo(Material.PAPER);
        assertThat(shop.lines(FIRST)).containsExactly("The file writes this chance", "in a form the editor does",
            "not change, so edit it in", "the file.", "Effects: heal");
        assertThat(icon(FIRST + 1)).isInstanceOf(Icon.Filler.class);

        press(FIRST);

        assertThat(shop.lines(SAVE)).containsExactly("No change to save.");
    }

    @Test
    void aFileWithoutTriggersHasNoChanceToSet() throws IOException {
        Files.writeString(folder.resolve("glow.yml"), GLOW.replace(
            "triggers:\n  - trigger: melee_hit\n    effects:\n", "passive:\n"));
        openEditor();

        press(CHANCE);

        assertThat(name(FIRST)).isEqualTo("No trigger");
        assertThat(shop.lines(FIRST)).containsExactly("This enchantment has no", "trigger, so no chance to set.");
        assertThat(icon(FIRST + 1)).isInstanceOf(Icon.Filler.class);
    }

    @Test
    void aClickOnAChanceRowAfterTheTabChangedDoesNothing() throws IOException {
        Files.writeString(folder.resolve("glow.yml"), TWO);
        openEditor();
        press(CHANCE);

        rig.act(Board.Area.STEVE, Press.LEFT, GROUPS);
        shop.testing.advance(SETTLED);
        rig.act(Board.Area.STEVE, Press.LEFT, FIRST);
        shop.testing.advance(SETTLED);
        tick();

        DefinitionEditView view = (DefinitionEditView) session().state();
        assertThat(view.tab()).isEqualTo(DefinitionKey.GROUPS);
        assertThat(view.chances()).isEmpty();
        assertThat(view.groups()).containsExactly("sword");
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
