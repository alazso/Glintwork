package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.inventory.Inventory;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.command.GlintworkCommand;
import so.alaz.glintwork.config.BookSettings;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.config.InfoSettings;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.gui.InfoFile;
import so.alaz.glintwork.gui.InfoMenu;
import so.alaz.glintwork.gui.ShopKind;
import so.alaz.glintwork.info.HeldPart;
import so.alaz.glintwork.info.InfoView;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.gui.Icon;
import so.alaz.taffy.gui.MenuSession;
import so.alaz.taffy.gui.MenuSettings;
import so.alaz.taffy.gui.Route;

/**
 * The enchantment info on the item in the main hand, as a player reaches it: from the command and from the shop,
 * with a sword, an empty hand, a book and dirt, on a touch screen with the part buttons, in creative mode and
 * without the permissions it reads. Steve is the player; the rig holds viper, up to level 3, and glow, of level 1,
 * both for swords, and gives every item 8 places with at most 10.
 */
@ExtendWith({InlineMocks.class, DisplayCopies.class})
class InfoHeldMenuTest {

    private static final Duration SETTLED = MenuSettings.DEFAULTS.clickDebounce().plusMillis(1);
    private static final int ON_ITEM = 2;
    private static final int FITS = 3;
    private static final int HELD = 4;
    private static final int CONFLICTS = 5;
    private static final int NO_FIT = 6;
    private static final int FIRST = 10;
    private static final int SECOND = 11;
    private static final int BACK = 45;
    private static final int NEXT = 50;
    private static final String SWORD = "sword+viper:1*1";

    @TempDir
    Path folder;

    private MenuConservationTest.Shop shop;
    private Rig rig;

    @BeforeEach
    void start() {
        shop = new MenuConservationTest.Shop(folder);
        rig = shop.rig;
    }

    private void hold(String item) {
        rig.board.steve.set(rig.board.held, item);
    }

    /** Runs the tasks handed to the next tick, which open and redraw menus, and lets the debounce pass. */
    private void tick() {
        shop.tick();
        shop.testing.advance(SETTLED);
    }

    /** Has Steve press {@code slot} with a left click and lets the debounce pass. */
    private void press(int slot) {
        rig.act(Board.Area.STEVE, Press.LEFT, slot);
        rig.threads.drain();
        shop.testing.advance(SETTLED);
    }

    private MenuSession<?> session() {
        return shop.menus.session(Board.STEVE).orElseThrow();
    }

    private InfoView view() {
        return (InfoView) session().state();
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

    /** The first lines of the lore on {@code slot}, up to the first blank one, joined by spaces. */
    private String first(int slot) {
        List<String> lines = shop.lines(slot);
        int blank = lines.indexOf("");
        return String.join(" ", blank < 0 ? lines : lines.subList(0, blank));
    }

    /** The lore on {@code slot} as one text, its lines joined by spaces. */
    private String joined(int slot) {
        return String.join(" ", shop.lines(slot));
    }

    private List<String> said() {
        return rig.bukkit.said.get(Board.Area.STEVE);
    }

    private static EnchantmentDefinition sword(String id, boolean enabled, int max, Set<String> conflicts) {
        return new EnchantmentDefinition(id, enabled, max, Set.of("sword"), Set.of(), Set.of("common"), conflicts,
            List.of(), List.of(), null);
    }

    @Test
    void aSwordWithViperOpensOnTheSwordWithItsPlacesInTheTitle() {
        hold(SWORD);

        shop.openInfo();

        assertThat(view()).isEqualTo(InfoView.held());
        assertThat(title()).isEqualTo("Your item: 1/8 places");
        assertThat(material(FIRST)).isEqualTo(Material.ENCHANTED_BOOK);
        assertThat(name(FIRST)).isEqualTo("Viper I");
        assertThat(first(FIRST)).isEqualTo("Level 1 of 3. A higher book or the blacksmith raises it.");
        assertThat(shop.lines(FIRST)).contains("Levels: 1 to 3").endsWith("Click for this in chat.");
        assertThat(material(SECOND)).isEqualTo(Material.BOOK);
        assertThat(name(SECOND)).isEqualTo("Glow");
        assertThat(first(SECOND)).isEqualTo("Can go on this item.");
        assertThat(name(ON_ITEM)).isEqualTo("On this item: 1");
        assertThat(shop.lines(ON_ITEM)).containsExactly("The enchantments it holds.", "Can rise: 1",
            "Click to show only these.");
        assertThat(name(FITS)).isEqualTo("Fits: 1");
        assertThat(joined(FITS)).contains("Can go on now: 1").endsWith("Click to show only these.");
        assertThat(name(CONFLICTS)).isEqualTo("Conflicts: 0");
        assertThat(name(NO_FIT)).isEqualTo("Does not fit: 0");
        assertThat(icon(HELD)).isInstanceOfSatisfying(Icon.Real.class,
            held -> assertThat(Stacks.text(held.base())).isEqualTo(SWORD));
        assertThat(shop.lines(HELD)).containsExactly("Places: 1 of 8 used, 7 free", "Base 8, item 0, at most 10",
            "Can go on now: 1", "Can rise: 1", "Click to read your item again.");
        assertThat(rig.board.steve.get(rig.board.held)).isEqualTo(SWORD);
    }

    @Test
    void backListsTheItemGroupsAndTheHeldButtonComesBack() {
        hold(SWORD);
        shop.openInfo();

        press(BACK);
        tick();

        assertThat(view()).isEqualTo(InfoView.groups());
        assertThat(session().back()).isNull();
        assertThat(icon(HELD)).isInstanceOf(Icon.Real.class);
        assertThat(shop.lines(HELD)).first().isEqualTo("Places: 1 of 8 used, 7 free");
        assertThat(shop.lines(HELD)).last().isEqualTo("Click to see what goes on it.");

        press(HELD);
        tick();

        assertThat(view()).isEqualTo(InfoView.held());
        assertThat(session().back()).isEqualTo(new Route("info", InfoView.groups(), null));
        assertThat(name(FIRST)).isEqualTo("Viper I");
    }

    @Test
    void fromTheShopBackGoesToTheGroupsThenToTheShop() {
        hold(SWORD);
        shop.openShop();
        Route shopRoute = session().route();

        shop.parts.info().accept(rig.bukkit.player(Board.Area.STEVE), shopRoute);
        tick();
        assertThat(view()).isEqualTo(InfoView.held());

        press(BACK);
        tick();
        assertThat(view()).isEqualTo(InfoView.groups());
        assertThat(session().back()).isEqualTo(shopRoute);

        press(BACK);
        tick();
        assertThat(session().id()).isEqualTo(ShopKind.MENU);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource(delimiter = '|', nullValues = "none", value = {
        "none|Hold an item in your main hand to see what goes on it.",
        "book_viper_3_40_25*1|This is not an item to enchant. Hold the item you want to enchant.",
        "dust_success_10*1|This is not an item to enchant. Hold the item you want to enchant.",
        "dirt*1|No enchantment goes on this item.",
        "sword*2|This is a stack. Hold one item to see what goes on it."})
    void anEmptyHandABookAndDirtOpenTheGroupsAndTheHeldButtonSaysWhy(String item, String why) {
        hold(item);

        shop.openInfo();

        assertThat(view()).isEqualTo(InfoView.groups());
        assertThat(title()).isEqualTo("Enchantment info");
        assertThat(joined(HELD)).isEqualTo(why);
        if (item == null) {
            assertThat(material(HELD)).isEqualTo(Material.ITEM_FRAME);
            assertThat(name(HELD)).isEqualTo("Your item");
        } else {
            assertThat(icon(HELD)).isInstanceOfSatisfying(Icon.Real.class,
                held -> assertThat(Stacks.text(held.base())).isEqualTo(item));
        }

        rig.act(Board.Area.STEVE, Press.LEFT, HELD);

        assertThat(rig.nextTick).isEmpty();
        assertThat(rig.board.steve.get(rig.board.held)).isEqualTo(item);
    }

    @Test
    void aTouchPlayerTapsAPartThenTapsItAgain() {
        hold(SWORD);
        shop.openInfo();

        press(FITS);
        tick();

        assertThat(view()).isEqualTo(InfoView.held().toggled(HeldPart.FITS));
        assertThat(name(FIRST)).isEqualTo("Glow");
        assertThat(icon(SECOND)).isInstanceOf(Icon.Filler.class);
        assertThat(joined(FITS)).endsWith("Can go on now: 1 Shown alone. Click to show every part.");
        assertThat(shop.lines(ON_ITEM)).last().isEqualTo("Click to show only these.");
        assertThat(title()).isEqualTo("Your item: 1/8 places");

        press(FITS);
        tick();

        assertThat(view()).isEqualTo(InfoView.held());
        assertThat(name(FIRST)).isEqualTo("Viper I");
        assertThat(name(SECOND)).isEqualTo("Glow");
        assertThat(shop.lines(FITS)).last().isEqualTo("Click to show only these.");
    }

    @Test
    void aPartWithNoEntryIgnoresAPress() {
        hold(SWORD);
        shop.openInfo();

        rig.act(Board.Area.STEVE, Press.LEFT, CONFLICTS);

        assertThat(rig.nextTick).isEmpty();
        assertThat(view()).isEqualTo(InfoView.held());
        assertThat(shop.lines(CONFLICTS)).containsExactly("They fit this item, but one on", "it is in the way.");
    }

    @Test
    void aFullSwordSaysSoOnItsEntriesAndOnItsPartButton() {
        rig.enchantSettings = new EnchantSettings(1, 10, false, false, false);
        hold(SWORD);

        shop.openInfo();

        assertThat(title()).isEqualTo("Your item: 1/1 places");
        assertThat(first(FIRST)).isEqualTo("Level 1 of 3. A higher book or the blacksmith raises it.");
        assertThat(name(SECOND)).isEqualTo("Glow");
        assertThat(first(SECOND)).isEqualTo("Fits, but the item has no free place.");
        assertThat(shop.lines(FITS)).endsWith("Can go on now: 0", "The item has no free place.",
            "Click to show only these.");
        assertThat(shop.lines(HELD)).contains("Places: 1 of 1 used, 0 free", "Can go on now: 0");
    }

    @Test
    void withUpgradeOffTheSwordSaysLevelsAreNotRaised() {
        rig.bookSettings = new BookSettings(false, true, true, false, true);
        hold(SWORD);

        shop.openInfo();

        assertThat(first(FIRST)).isEqualTo("Level 1 of 3. Levels are not raised on this server.");
        assertThat(shop.lines(ON_ITEM)).contains("Can rise: 0");
        assertThat(shop.lines(HELD)).contains("Can rise: 0");
    }

    @Test
    void aConflictNamesViper() {
        rig.enchantments = ShopFixtures.registry(ShopFixtures.enchantment("viper", true, 3, "rare"),
            sword("glow", true, 1, Set.of("viper")));
        hold(SWORD);

        shop.openInfo();

        assertThat(material(SECOND)).isEqualTo(Material.RED_DYE);
        assertThat(name(SECOND)).isEqualTo("Glow");
        assertThat(first(SECOND)).isEqualTo("Cannot share this item with Viper.");
        assertThat(name(CONFLICTS)).isEqualTo("Conflicts: 1");
        assertThat(name(FITS)).isEqualTo("Fits: 0");
        assertThat(shop.lines(FITS)).doesNotContain("Click to show only these.");
    }

    @Test
    void aSwitchedOffEnchantmentOnTheSwordIsAWritableBook() {
        rig.enchantments = ShopFixtures.registry(ShopFixtures.enchantment("viper", false, 3, "rare"),
            ShopFixtures.enchantment("glow", true, 1, "common"));
        hold(SWORD);

        shop.openInfo();

        assertThat(material(FIRST)).isEqualTo(Material.WRITABLE_BOOK);
        assertThat(name(FIRST)).isEqualTo("Viper I");
        assertThat(first(FIRST)).isEqualTo("Level 1, switched off. It does nothing and takes a place.");
        assertThat(title()).isEqualTo("Your item: 1/8 places");
        assertThat(shop.lines(HELD)).first().isEqualTo("Places: 1 of 8 used, 7 free");
    }

    @Test
    void anUnknownOneShowsItsIdAsAName() {
        hold("sword+old_magic:2*1");

        shop.openInfo();

        assertThat(material(FIRST)).isEqualTo(Material.WRITABLE_BOOK);
        assertThat(name(FIRST)).isEqualTo("Old Magic II");
        assertThat(first(FIRST)).isEqualTo("Level 2. No file has it, so it does nothing, and it takes a place.");
        assertThat(shop.lines(FIRST)).containsSubsequence("", "Click for this in chat.")
            .doesNotContain("Levels: 1 to 3");
        assertThat(title()).isEqualTo("Your item: 1/8 places");
    }

    @Test
    void aCreativePlayerIsToldBooksDoNotApply() {
        rig.bukkit.mode(Board.Area.STEVE, GameMode.CREATIVE);
        hold(SWORD);

        shop.openInfo();

        assertThat(joined(HELD)).contains("Can rise: 1 Books cannot be applied in creative mode. Click to read");
    }

    @Test
    void withoutTheLimitPermissionTheNumbersLineIsLeftOut() {
        rig.bukkit.denied.add(InfoMenu.LIMIT);
        hold(SWORD);

        shop.openInfo();

        assertThat(shop.lines(HELD)).containsExactly("Places: 1 of 8 used, 7 free", "Can go on now: 1",
            "Can rise: 1", "Click to read your item again.");
    }

    @Test
    void theLimitNodeIsThatOfTheCommand() {
        assertThat(InfoMenu.LIMIT).isEqualTo(GlintworkCommand.LIMIT);
    }

    @Test
    void aClickOnAnEntryTellsItsDetailsOnceASecond() {
        hold(SWORD);
        shop.openInfo();

        press(FIRST);

        assertThat(said()).first().isEqualTo("Viper (viper)");
        assertThat(said()).contains("Level 1 of 3. A higher book or the blacksmith raises it.", "Levels: 1 to 3");
        int told = said().size();

        press(FIRST);
        press(SECOND);
        assertThat(said()).hasSize(told);

        rig.infoClock = rig.infoClock.plusSeconds(1);
        press(SECOND);

        assertThat(said()).hasSizeGreaterThan(told).contains("Glow (glow)", "Can go on this item.");
        assertThat(view()).isEqualTo(InfoView.held());
        assertThat(rig.nextTick).isEmpty();
    }

    @Test
    void anEntryOfAGroupStaysDisplayOnly() {
        hold(null);
        shop.openInfo();
        press(FIRST);
        tick();
        assertThat(view()).isEqualTo(InfoView.group("sword"));

        press(FIRST);

        assertThat(said()).isEmpty();
        assertThat(rig.nextTick).isEmpty();
    }

    @Test
    void aClickOnTheHeldButtonReadsTheHandAgain() {
        hold(SWORD);
        shop.openInfo();
        shop.testing.advance(SETTLED);
        hold("sword+glow:1+viper:2*1");

        press(HELD);
        tick();

        assertThat(view()).isEqualTo(InfoView.held());
        assertThat(title()).isEqualTo("Your item: 2/8 places");
        assertThat(name(FIRST)).isEqualTo("Viper II");
        assertThat(name(SECOND)).isEqualTo("Glow I");
        assertThat(first(SECOND)).isEqualTo("Level 1. It goes no higher.");
        assertThat(session().back()).isEqualTo(new Route("info", InfoView.groups(), null));
    }

    @Test
    void withOpenOnHeldOffTheInfoOpensOnTheGroups() {
        rig.infoSettings = new InfoSettings(true, false);
        hold(SWORD);

        shop.openInfo();

        assertThat(view()).isEqualTo(InfoView.groups());
        assertThat(shop.lines(HELD)).last().isEqualTo("Click to see what goes on it.");

        press(HELD);
        tick();

        assertThat(view()).isEqualTo(InfoView.held());
        assertThat(name(FIRST)).isEqualTo("Viper I");
    }

    @Test
    void onStandbyTheInfoOpensOnTheGroupsWithoutTheHeldButton() {
        rig.standby = true;
        hold(SWORD);

        shop.openInfo();

        assertThat(view()).isEqualTo(InfoView.groups());
        assertThat(icon(HELD)).isInstanceOf(Icon.Filler.class);
    }

    @Test
    void aHeldListOpenWhenGlintworkStandsByIsEmptyAtTheNextDraw() {
        hold(SWORD);
        shop.openInfo();

        rig.standby = true;
        shop.menus.rerenderLater(session());
        tick();

        assertThat(view()).isEqualTo(InfoView.held());
        assertThat(name(22)).isEqualTo("Nothing to show");
        assertThat(icon(FIRST)).isInstanceOf(Icon.Filler.class);
        for (int slot : List.of(ON_ITEM, FITS, HELD, CONFLICTS, NO_FIT)) {
            assertThat(icon(slot)).as("slot " + slot).isInstanceOf(Icon.Filler.class);
        }
        assertThat(rig.board.steve.get(rig.board.held)).isEqualTo(SWORD);
    }

    @Test
    void withoutThePermissionAPartPressDoesNothing() {
        hold(SWORD);
        shop.openInfo();
        rig.bukkit.denied.add(InfoMenu.PERMISSION);

        press(FITS);
        press(HELD);
        press(FIRST);

        assertThat(rig.nextTick).isEmpty();
        assertThat(view()).isEqualTo(InfoView.held());
        assertThat(said()).isEmpty();
    }

    @Test
    void aReloadThatSwitchesGlowOffTakesItOutAtTheNextDraw() {
        hold(SWORD);
        shop.openInfo();

        rig.enchantments = ShopFixtures.registry(ShopFixtures.enchantment("viper", true, 3, "rare"),
            ShopFixtures.enchantment("glow", false, 1, "common"));
        shop.menus.rerenderLater(session());
        tick();

        assertThat(name(FIRST)).isEqualTo("Viper I");
        assertThat(icon(SECOND)).isInstanceOf(Icon.Filler.class);
        assertThat(name(FITS)).isEqualTo("Fits: 0");
        assertThat(shop.lines(HELD)).contains("Can go on now: 0");
    }

    @Test
    void theHeldListTurnsItsPagesAndKeepsItsPart() {
        List<EnchantmentDefinition> many = new ArrayList<>();
        for (int index = 10; index < 40; index++) {
            many.add(sword("charm_" + index, true, 1, Set.of()));
        }
        rig.enchantments = ShopFixtures.registry(many.toArray(EnchantmentDefinition[]::new));
        hold("sword*1");
        shop.openInfo();
        assertThat(name(FIRST)).isEqualTo("Charm 10");

        press(NEXT);
        tick();

        assertThat(view()).isEqualTo(InfoView.held().atPage(1));
        assertThat(name(FIRST)).isEqualTo("Charm 38");
        assertThat(title()).isEqualTo("Your item: 0/8 places");

        press(FITS);
        tick();

        assertThat(view()).isEqualTo(InfoView.held().toggled(HeldPart.FITS));
        assertThat(name(FIRST)).isEqualTo("Charm 10");

        press(NEXT);
        tick();

        assertThat(view()).isEqualTo(InfoView.held().toggled(HeldPart.FITS).atPage(1));
        assertThat(name(FIRST)).isEqualTo("Charm 38");
        assertThat(joined(FITS)).endsWith("Shown alone. Click to show every part.");
    }

    @Test
    void anOldFileWithoutTheNewButtonsStillOpensOnTheSword() throws Exception {
        shop.infoFile(oldFile());
        hold(SWORD);

        shop.openInfo();

        assertThat(view()).isEqualTo(InfoView.held());
        assertThat(title()).isEqualTo("Your item: 1/8 places");
        assertThat(material(FIRST)).isEqualTo(Material.ENCHANTED_BOOK);
        assertThat(name(FIRST)).isEqualTo("Viper I");
        for (int slot : List.of(ON_ITEM, FITS, HELD, CONFLICTS, NO_FIT)) {
            assertThat(icon(slot)).as("slot " + slot).isInstanceOf(Icon.Filler.class);
        }

        press(BACK);
        tick();

        assertThat(view()).isEqualTo(InfoView.groups());
    }

    @Test
    void withNoHeldButtonInTheLayoutTheItemInTheHandIsNotCopied() throws Exception {
        shop.infoFile(oldFile());
        hold(SWORD);
        shop.openInfo();
        shop.menus.rerenderLater(session());
        tick();

        assertThat(view()).isEqualTo(InfoView.held());
        assertThat(name(FIRST)).isEqualTo("Viper I");
        assertThat(icon(HELD)).isInstanceOf(Icon.Filler.class);
        assertThat(rig.infoCopies).isEmpty();

        shop.infoFile(file(Rig.resource("/" + InfoFile.NAME)));
        shop.openInfo();

        assertThat(icon(HELD)).isInstanceOf(Icon.Real.class);
        assertThat(rig.infoCopies).containsOnly(SWORD);
    }

    /** The {@code menus/info.yml} of 0.4.0, which places no held button and no part button. */
    private static InfoFile oldFile() throws Exception {
        return file(Files.readString(Path.of("src/test/resources/menus/info-0.4.0.yml")));
    }

    private static InfoFile file(String text) throws Exception {
        return InfoFile.read(StrictYaml.parse(text, InfoFile.NAME), InfoFile.NAME, Rig.GROUPS.ids(),
            name -> Material.matchMaterial(name) != null);
    }
}
