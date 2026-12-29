package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.definition.DefinitionFile;
import so.alaz.glintwork.definition.DefinitionLoader;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.gui.DefinitionFileKind;
import so.alaz.glintwork.gui.DefinitionFileView;
import so.alaz.glintwork.gui.DefinitionsKind;
import so.alaz.glintwork.gui.DefinitionsMenu;
import so.alaz.glintwork.gui.DefinitionsView;
import so.alaz.taffy.gui.Icon;
import so.alaz.taffy.gui.MenuSession;
import so.alaz.taffy.gui.MenuSettings;

/**
 * The browser of the enchantment files and the page of one file, as an admin reaches them: over the load of
 * {@link Rig#definitionLoad()}, with the filter, after a reload, and without the permission. Steve is the admin.
 */
@ExtendWith({InlineMocks.class, DisplayCopies.class})
class DefinitionsMenuTest {

    private static final Duration SETTLED = MenuSettings.DEFAULTS.clickDebounce().plusMillis(1);
    private static final int SUMMARY = 4;
    private static final int FIRST = 10;
    private static final int FILTER = 49;
    private static final int BACK = 45;
    private static final int FILE = 4;
    private static final int DEFINITION = 13;
    private static final int PROBLEM = 19;
    private static final int NO_PROBLEM = 31;
    private static final String CLICK = "Click for the details.";

    @TempDir
    Path folder;

    private MenuConservationTest.Shop shop;
    private Rig rig;

    @BeforeEach
    void start() {
        shop = new MenuConservationTest.Shop(folder);
        rig = shop.rig;
    }

    private void tick() {
        shop.tick();
        shop.testing.advance(SETTLED);
    }

    private void press(int slot) {
        rig.act(Board.Area.STEVE, Press.LEFT, slot);
        rig.threads.drain();
        shop.testing.advance(SETTLED);
        tick();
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

    private String title() {
        return PlainTextComponentSerializer.plainText().serialize(shop.testing.title(inventory()));
    }

    private String name(int slot) {
        return PlainTextComponentSerializer.plainText().serialize(((Icon.Button) icon(slot)).name());
    }

    private Material material(int slot) {
        return ((Icon.Button) icon(slot)).material();
    }

    private List<String> names(int from, int count) {
        return java.util.stream.IntStream.range(from, from + count).mapToObj(this::name).toList();
    }

    @Test
    void theBrowserListsEveryFileInTheColorAndItemOfItsStateWithACountOfEachState() {
        shop.openDefinitions();

        assertThat(title()).isEqualTo("Enchantment files");
        assertThat(name(SUMMARY)).isEqualTo("Enchantment files: 5");
        assertThat(shop.lines(SUMMARY)).startsWith("In effect: 2", "Switched off: 1",
            "Last working version in effect: 1", "Not loaded: 1", "Removed: 1", "");
        assertThat(names(FIRST, 6))
            .containsExactly("broken.yml", "glow.yml", "gone.yml", "lonely.yml", "quiet.yml", "viper.yml");
        assertThat(List.of(material(10), material(11), material(12), material(13), material(14), material(15)))
            .containsExactly(Material.RED_DYE, Material.ENCHANTED_BOOK, Material.GRAY_DYE, Material.ENCHANTED_BOOK,
                Material.BOOK, Material.WRITABLE_BOOK);
        assertThat(shop.lines(10)).containsExactly("Not loaded", "Errors: 2", "", CLICK);
        assertThat(shop.lines(12)).containsExactly("Removed", "Enchantment: Gone", "", CLICK);
        assertThat(shop.lines(13)).containsExactly("In effect", "Enchantment: Lonely", "Warnings: 1", "", CLICK);
        assertThat(shop.lines(15))
            .containsExactly("Last working version in effect", "Enchantment: Viper", "Errors: 1", "", CLICK);
        assertThat(((Icon.Button) icon(11)).glint()).isTrue();
        assertThat(((Icon.Button) icon(15)).glint()).isFalse();
    }

    @Test
    void theFilterShowsTheFilesWithProblemsThenTheSwitchedOffOnesThenEveryFile() {
        shop.openDefinitions();
        assertThat(name(FILTER)).isEqualTo("Showing every file");
        assertThat(shop.lines(FILTER)).containsExactly("Click to show files with problems.");

        press(FILTER);

        assertThat(((DefinitionsView) session().state()).filter()).isEqualTo(DefinitionsView.Filter.PROBLEMS);
        assertThat(names(FIRST, 3)).containsExactly("broken.yml", "lonely.yml", "viper.yml");
        assertThat(icon(FIRST + 3)).isInstanceOf(Icon.Filler.class);
        assertThat(name(FILTER)).isEqualTo("Showing files with problems");

        press(FILTER);

        assertThat(names(FIRST, 1)).containsExactly("quiet.yml");
        assertThat(shop.lines(FILTER)).containsExactly("Click to show every file.");

        press(FILTER);

        assertThat(names(FIRST, 6)).hasSize(6).first().isEqualTo("broken.yml");
    }

    @Test
    void theFilterSaysWhenNoFileMatches() {
        rig.definitionLoad = load(new DefinitionFile("glow.yml", DefinitionFile.State.ACTIVE, glow(true), List.of()));
        shop.openDefinitions();

        press(FILTER);

        assertThat(icon(FIRST)).isInstanceOf(Icon.Filler.class);
        assertThat(name(DefinitionsKind.EMPTY_SLOT)).isEqualTo("No file to show");
    }

    @Test
    void aFileOpensItsPageWithItsStateItsDefinitionAndItsErrorsAndBackReturnsToTheList() {
        shop.openDefinitions();
        press(FILTER);

        press(FIRST + 2);

        assertThat(session().id()).isEqualTo(DefinitionFileKind.MENU);
        assertThat(session().state()).isEqualTo(new DefinitionFileView("viper.yml", 0));
        assertThat(title()).isEqualTo("viper.yml");
        assertThat(name(FILE)).isEqualTo("viper.yml");
        assertThat(material(FILE)).isEqualTo(Material.WRITABLE_BOOK);
        assertThat(shop.lines(FILE)).containsExactly("Last working version in effect", "This file has errors, so the",
            "version read before stays in", "effect. Fix the errors below", "and run /glintwork reload.");
        assertThat(name(DEFINITION)).isEqualTo("Viper");
        assertThat(String.join(" ", shop.lines(DEFINITION))).contains("Levels: 1 to 3");
        assertThat(name(PROBLEM)).isEqualTo("Error");
        assertThat(String.join(" ", shop.lines(PROBLEM))).isEqualTo(
            "max-level is \"none\", which is not a whole number; use a whole number from 1 to 255.");
        assertThat(shop.lines(PROBLEM)).allSatisfy(line -> assertThat(line.length()).isLessThanOrEqualTo(34));
        assertThat(icon(PROBLEM + 1)).isInstanceOf(Icon.Filler.class);

        press(BACK);

        assertThat(session().id()).isEqualTo(DefinitionsKind.MENU);
        assertThat(((DefinitionsView) session().state()).filter()).isEqualTo(DefinitionsView.Filter.PROBLEMS);
    }

    @Test
    void aCleanFileSaysItHasNoProblemAndAFileLeftOutShowsNoDefinition() {
        shop.openDefinitionFile("glow.yml");

        assertThat(shop.lines(FILE)).containsExactly("In effect", "Its enchantment is in effect.");
        assertThat(name(NO_PROBLEM)).isEqualTo("No problems");

        shop.openDefinitionFile("broken.yml");

        assertThat(icon(DEFINITION)).isInstanceOf(Icon.Filler.class);
        assertThat(List.of(name(PROBLEM), name(PROBLEM + 1))).containsExactly("Error", "Error");
        assertThat(shop.lines(PROBLEM + 1)).containsExactly("groups is empty; name an item", "group.");
    }

    @Test
    void aRemovedFileShowsTheDefinitionItGaveAndNoLineAboutProblems() {
        shop.openDefinitionFile("gone.yml");

        assertThat(shop.lines(FILE)).containsExactly("Removed", "This file is gone, so its",
            "enchantment was dropped at the", "last reload.");
        assertThat(material(FILE)).isEqualTo(Material.GRAY_DYE);
        assertThat(name(DEFINITION)).isEqualTo("Gone");
        assertThat(icon(PROBLEM)).isInstanceOf(Icon.Filler.class);
        assertThat(icon(NO_PROBLEM)).isInstanceOf(Icon.Filler.class);
    }

    @Test
    void aReloadShowsItsOutcomeOnTheOpenPageAndAFileItNoLongerReadsSaysSo() {
        shop.openDefinitionFile("viper.yml");

        rig.definitionLoad = load(new DefinitionFile("viper.yml", DefinitionFile.State.ACTIVE,
            ShopFixtures.enchantment("viper", true, 3, "rare"), List.of()));
        shop.menus.rerenderLater(session());
        tick();

        assertThat(shop.lines(FILE)).first().isEqualTo("In effect");
        assertThat(name(NO_PROBLEM)).isEqualTo("No problems");

        rig.definitionLoad = load(new DefinitionFile("glow.yml", DefinitionFile.State.ACTIVE, glow(true), List.of()));
        shop.menus.rerenderLater(session());
        tick();

        assertThat(name(FILE)).isEqualTo("Not in the last load");
        assertThat(material(FILE)).isEqualTo(Material.BARRIER);
        assertThat(icon(DEFINITION)).isInstanceOf(Icon.Filler.class);
        assertThat(icon(NO_PROBLEM)).isInstanceOf(Icon.Filler.class);
    }

    @Test
    void withoutThePermissionAClickOnAFileOrOnTheFilterDoesNothing() {
        shop.openDefinitions();
        rig.bukkit.denied.add(DefinitionsMenu.PERMISSION);

        press(FIRST);
        press(FILTER);

        assertThat(session().id()).isEqualTo(DefinitionsKind.MENU);
        assertThat(session().state()).isEqualTo(DefinitionsView.all());
    }

    private static EnchantmentDefinition glow(boolean enabled) {
        return ShopFixtures.enchantment("glow", enabled, 1, "common");
    }

    private static DefinitionLoader.Result load(DefinitionFile... files) {
        List<EnchantmentDefinition> definitions = java.util.Arrays.stream(files)
            .filter(file -> file.state() != DefinitionFile.State.REMOVED && file.definition() != null)
            .map(DefinitionFile::definition).toList();
        return new DefinitionLoader.Result(ShopFixtures.registry(definitions.toArray(EnchantmentDefinition[]::new)),
            List.of(), Set.of(), 0, Set.of(), List.of(files));
    }
}
