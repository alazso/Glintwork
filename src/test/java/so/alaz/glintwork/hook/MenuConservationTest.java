package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.io.IOException;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.logging.Logger;
import java.util.stream.Stream;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.block.Action;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import so.alaz.glintwork.config.BlacksmithSettings;
import so.alaz.glintwork.config.BookSettings;
import so.alaz.glintwork.config.ShopItem;
import so.alaz.glintwork.config.ShopItemSettings;
import so.alaz.glintwork.config.ShopSettings;
import so.alaz.glintwork.definition.Price;
import so.alaz.glintwork.editor.DefinitionKey;
import so.alaz.glintwork.editor.DefinitionRefusal;
import so.alaz.glintwork.editor.DefinitionText;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.ScramblerReel;
import so.alaz.glintwork.enchanter.ShopDraw;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.enchanter.ShopNotice;
import so.alaz.glintwork.enchanter.ShopNotices;
import so.alaz.glintwork.enchanter.ShopPurchase;
import so.alaz.glintwork.gui.BlacksmithKind;
import so.alaz.glintwork.gui.DefinitionEditKind;
import so.alaz.glintwork.gui.DefinitionEditView;
import so.alaz.glintwork.gui.DefinitionFileKind;
import so.alaz.glintwork.gui.DefinitionFileView;
import so.alaz.glintwork.gui.DefinitionsKind;
import so.alaz.glintwork.gui.InfoFile;
import so.alaz.glintwork.gui.InfoKind;
import so.alaz.glintwork.gui.InfoLayouts;
import so.alaz.glintwork.gui.KitPreviewKind;
import so.alaz.glintwork.gui.ScramblerKind;
import so.alaz.glintwork.gui.ScramblerMenu;
import so.alaz.glintwork.gui.ShopFile;
import so.alaz.glintwork.gui.ShopItemsKind;
import so.alaz.glintwork.gui.ShopKind;
import so.alaz.glintwork.gui.ShopMenu;
import so.alaz.glintwork.gui.TinkererKind;
import so.alaz.glintwork.item.Book;
import so.alaz.taffy.gui.Icon;
import so.alaz.taffy.gui.ItemLayout;
import so.alaz.taffy.gui.MenuLayout;
import so.alaz.taffy.gui.MenuSession;
import so.alaz.taffy.gui.MenuSettings;
import so.alaz.taffy.gui.MenuTesting;
import so.alaz.taffy.gui.Menus;
import so.alaz.taffy.gui.Route;
import so.alaz.taffy.platform.EntityThread;
import so.alaz.taffy.platform.ErrorReports;
import so.alaz.taffy.platform.Messages;
import so.alaz.taffy.platform.ThreadTag;

/**
 * The menus of Glintwork, run by Taffy's {@link MenuTesting} with the real menu listener, over the board. Each
 * {@link MenuCase} of {@link #menus} gets every press of {@link Press#all} on each of its targets, with and without
 * a stack on the cursor and with the exchange steps held or run inside the click; the same presses by a second
 * viewer of the menu; every token of {@link TokenCase#all} pressed on gear in the inventory below it; and every
 * exchange its buttons start, interrupted between every two steps the plugin can run apart. A press moves what the
 * outcome of its menu states and nothing else, and the menu never takes an item.
 *
 * <p>A later menu adds itself as one more {@link MenuCase}. A display menu, such as the info menu, states its
 * buttons, its filler and a slot below as targets, no buttons to interrupt, and an outcome of nothing for every
 * press. A selection menu over the player's own inventory, such as the blacksmith or the tinkerer, which never
 * holds an item but marks the items pressed in the inventory below and acts on them with a confirm button, states
 * the slots it selects from and its confirm button as targets, the confirm button as a button to interrupt, and an
 * outcome function that answers what a press on a target moves.
 *
 * <p>The shop is under test with a book priced in money, one priced in levels, the scrambler priced in levels and
 * the button that opens the dust; the page of the dust with one dust priced in money and one in levels; the page of
 * the lost books with one priced in money and one of a category without an enabled enchantment, which is no
 * button. The tinkerer is under test with its rewards in a bottle, in dust and in money, the blacksmith with a pair
 * of books priced in levels and two items priced in money, the info menu as a display menu, and the kit menu and the
 * preview of a kit with one kit, whose claim moves no money and whose preview shows copies. Every token that is
 * no book is also pressed in the inventory below the tinkerer and the blacksmith, which refuse it, and their
 * confirm then leaves it where it is. The blacksmith draws its copies through {@link DisplayCopies}; the tinkerer
 * draws its picks with data components, which need a running server, so a drawing after a pick fails, after the
 * pick is made.
 */
@ExtendWith({InlineMocks.class, DisplayCopies.class})
class MenuConservationTest {

    private static final Duration SETTLED = MenuSettings.DEFAULTS.clickDebounce().plusMillis(1);
    private static final int RARE = 11;
    private static final int COMMON = 15;
    private static final int LOST_BOOKS = 19;
    private static final int DUST = 20;
    private static final int SCRAMBLER = 22;
    private static final int FIRST_ITEM = 12;
    private static final int SECOND_ITEM = 14;
    private static final int FILLER = 0;
    private static final int ROWS = 3;
    private static final String MONEY = Board.key(Currencies.MONEY, Board.Area.STEVE);
    private static final String LEVELS = Board.key(Currencies.XP_LEVELS, Board.Area.STEVE);

    @TempDir
    static Path folder;

    /**
     * Where a press lands.
     *
     * @param name the name in the report of a test
     * @param raw the raw slot of the view of the menu
     */
    record Target(String name, int raw) {

        @Override
        public String toString() {
            return name;
        }
    }

    /** What a press on a target of a menu moves. */
    @FunctionalInterface
    interface Moves {

        /** What a press of {@code press} on {@code target} moves, in the menu {@code shop} has open. */
        Ledger.Outcome of(Shop shop, Target target, Press press);
    }

    /**
     * One menu under test. A menu states its size and, for each of its buttons, the part of its exchange in money
     * a stop of the plugin leaves for review.
     *
     * @param name the name in the report of a test
     * @param open opens the menu for Steve, in his own inventory screen, makes the selection of a selection menu,
     *     and lets its debounce pass
     * @param size the number of slots of the menu
     * @param targets where the presses land: its buttons, its filler and {@link #below}
     * @param buttons the targets whose press starts an exchange, each interrupted between its steps
     * @param review what the board holds, against the board before the press of a button, once the step of its
     *     exchange that moves money ran and the one that has to follow it has not: the price paid without the goods,
     *     or the goods moved without the payout. A stop of the plugin there leaves the exchange for review. Empty
     *     for a button whose exchange moves no money
     * @param moves what a press moves
     */
    record MenuCase(String name, Consumer<Shop> open, int size, List<Target> targets, List<Target> buttons,
                    Function<Target, Optional<Ledger.Outcome>> review, Moves moves) {

        /** The target in the inventory below a menu of {@code size} slots: the third slot of its first row. */
        static Target below(int size) {
            return new Target("below", size + 2);
        }

        /** The target in the inventory below this menu. */
        Target below() {
            return below(size);
        }

        /** The slot of the inventory of the viewer that {@link #below()} shows, as {@link Slots} counts it. */
        int belowSlot() {
            return below().raw() - size + 9;
        }

        /** The raw slots of the targets, which a drag goes over. */
        List<Integer> raws() {
            return targets.stream().map(Target::raw).toList();
        }

        @Override
        public String toString() {
            return name;
        }
    }

    private static final Target RARE_BUTTON = new Target("rare-button", RARE);
    private static final Target COMMON_BUTTON = new Target("common-button", COMMON);
    private static final Target FILLER_PANE = new Target("filler", FILLER);
    private static final Target SCRAMBLER_BUTTON = new Target("scrambler-button", SCRAMBLER);
    private static final Target DUST_BUTTON = new Target("dust-button", DUST);
    private static final Target BACK = new Target("back", ShopItemsKind.FOOTER_SLOTS.getFirst());
    /** The dust of the page under test: success dust for 40 money, destroy dust for 20 levels, no mystery dust. */
    private static final ShopSettings DUST_PRICES = prices(Map.of(
        ShopItem.SUCCESS_DUST, new ShopItemSettings(new Price(true, 40, Currencies.MONEY), 10),
        ShopItem.DESTROY_DUST, new ShopItemSettings(new Price(true, 20, Currencies.XP_LEVELS), 10),
        ShopItem.MYSTERY_DUST, new ShopItemSettings(new Price(false, 10, Currencies.XP_LEVELS), 25)));
    private static final int PICKED = 20;
    private static final int SECOND = 21;
    private static final String BOOK = "book_viper_3_40_25*1";
    private static final String TINKERER = "tinkerer";
    /**
     * The handlers that draw the picks of the tinkerer, as copies whose data components need a running server: a
     * click on a stack below the tinkerer picks it or lets it go, and the drawing that follows fails. The board is
     * the same either way.
     */
    private static final Set<String> DRAWS_PICKS = Set.of("TinkererMenu.onClick");
    private static final String BLACKSMITH = "blacksmith";
    private static final String PAIR = "book_viper_2_40_25*2";

    /** Every menu of Glintwork. */
    static List<MenuCase> menus() {
        return List.of(shopMenu(), shopDust(), shopLostBooks(), scramblerMenu(), tinkererBottle(), tinkererDust(),
            tinkererMoney(), blacksmithBooks(), blacksmithItems(), infoMenu(), infoHeld(), kitsMenu(), kitPreview(),
            definitionsMenu(), definitionFile(), definitionEdit(), definitionEditChance());
    }

    /**
     * The shop, whose rare button costs money, whose common button and scrambler button cost levels, and whose dust
     * button opens the page of the dust on a later tick, which moves nothing.
     */
    static MenuCase shopMenu() {
        int size = ROWS * 9;
        List<Target> buttons = List.of(RARE_BUTTON, COMMON_BUTTON, SCRAMBLER_BUTTON);
        return new MenuCase("shop", Shop::openShop, size,
            List.of(RARE_BUTTON, COMMON_BUTTON, SCRAMBLER_BUTTON, DUST_BUTTON, FILLER_PANE, MenuCase.below(size)),
            buttons, button -> button.equals(RARE_BUTTON) ? Optional.of(Shop.price(RARE)) : Optional.empty(),
            (shop, target, press) -> buttons.contains(target) && press.plain() ? shop.bought(target.raw())
                : Ledger.Outcome.none());
    }

    /**
     * The page of the dust, opened from the shop: success dust of 10 percent for 40 money and destroy dust of 10
     * percent for 20 levels, spread to the slots 12 and 14. Its back button opens the shop on a later tick.
     */
    static MenuCase shopDust() {
        Target success = new Target("success-dust", FIRST_ITEM);
        Target destroy = new Target("destroy-dust", SECOND_ITEM);
        Map<Target, Ledger.Outcome> bought = Map.of(
            success, Ledger.Outcome.none().pays(MONEY, "40").gives("dust_success_10*1"),
            destroy, Ledger.Outcome.none().pays(LEVELS, "20").gives("dust_destroy_10*1"));
        return shopItems("shop-items", shop -> {
            shop.rig.shopSettings = DUST_PRICES;
            shop.openShopItems(DUST);
        }, List.of(success, destroy), bought, Map.of(success, Ledger.Outcome.none().pays(MONEY, "40")));
    }

    /**
     * The page of the lost books, opened from the shop, with glow, the one enchantment of the category common,
     * switched off: the lost book of rare for 40 money, the price of its book, and the one of common, which shows
     * that it is not for sale and is no button.
     */
    static MenuCase shopLostBooks() {
        Target rare = new Target("lost-rare", FIRST_ITEM);
        Target common = new Target("lost-common-unavailable", SECOND_ITEM);
        return shopItems("shop-items-lost-books", shop -> {
            shop.rig.enchantments = ShopFixtures.registry(ShopFixtures.enchantment("viper", true, 3, "rare"),
                ShopFixtures.enchantment("glow", false, 1, "common"));
            shop.openShopItems(LOST_BOOKS);
        }, List.of(rare, common), Map.of(rare, Ledger.Outcome.none().pays(MONEY, "40").gives("lost_rare*1")),
            Map.of(rare, Ledger.Outcome.none().pays(MONEY, "40")));
    }

    /**
     * A page of items for sale, opened by {@code open}, whose {@code bought} entries each buy what they map to with
     * a plain press. Its other entries, its back button and its filler move nothing.
     *
     * @param review the part of the exchange of each entry priced in money that moves money
     */
    private static MenuCase shopItems(String name, Consumer<Shop> open, List<Target> entries,
                                      Map<Target, Ledger.Outcome> bought, Map<Target, Ledger.Outcome> review) {
        int size = ShopItemsKind.ROWS * 9;
        List<Target> targets = new ArrayList<>(entries);
        targets.addAll(List.of(BACK, FILLER_PANE, MenuCase.below(size)));
        return new MenuCase(name, open, size, targets, entries.stream().filter(bought::containsKey).toList(),
            button -> Optional.ofNullable(review.get(button)),
            (shop, target, press) -> press.plain() && bought.containsKey(target) ? bought.get(target)
                : Ledger.Outcome.none());
    }

    /** The shipped shop settings with the items of {@code changed} in place of their own. */
    private static ShopSettings prices(Map<ShopItem, ShopItemSettings> changed) {
        Map<ShopItem, ShopItemSettings> items = new EnumMap<>(ShopSettings.DEFAULTS.items());
        items.putAll(changed);
        return new ShopSettings(false, items);
    }

    /** {@code settings} with every price raised by 50, as a reload that raises the prices leaves them. */
    private static ShopSettings raised(ShopSettings settings) {
        Map<ShopItem, ShopItemSettings> items = new EnumMap<>(ShopItem.class);
        settings.items().forEach((item, sold) -> items.put(item, new ShopItemSettings(new Price(
            sold.price().enabled(), sold.price().cost() + 50, sold.price().currency()), sold.percent())));
        return new ShopSettings(settings.enchantingTable(), items);
    }

    /** The animation of a scrambler, which has no button. */
    static MenuCase scramblerMenu() {
        int size = ScramblerKind.ROWS * 9;
        return new MenuCase("scrambler", Shop::openScrambler, size, List.of(new Target("book",
            ScramblerKind.BOOK_SLOT), FILLER_PANE, MenuCase.below(size)), List.of(), button -> Optional.empty(),
            (shop, target, press) -> Ledger.Outcome.none());
    }

    /**
     * The tinkerer of the shipped rates with a book of viper III picked, which pays 25 and 25 for each level, 100
     * points, in one bottle.
     */
    static MenuCase tinkererBottle() {
        return tinkerer("tinkerer-bottle", "xp-bottle", false,
            () -> Ledger.Outcome.none().takes(BOOK).gives("bottle_100*1"));
    }

    /** The tinkerer with the same book picked and books paid in mystery dust of 30 percent: 100 dust. */
    static MenuCase tinkererDust() {
        return tinkerer("tinkerer-dust", "mystery-dust", false,
            () -> Ledger.Outcome.none().takes(BOOK).gives("dust_mystery_30*100"));
    }

    /**
     * The tinkerer with the same book picked and books paid in the currency {@code money}: 100 money, paid after the
     * book is taken.
     */
    static MenuCase tinkererMoney() {
        return tinkerer("tinkerer-money", "currency", true,
            () -> Ledger.Outcome.none().takes(BOOK).earns(MONEY, "100"));
    }

    /**
     * The tinkerer of the shipped rates with books paid in {@code reward}, which sells the picks with its confirm
     * button. A pick shows as its copy in the first slot, and a press there lets it go. Only a press on confirm
     * sells, and it sells the book picked.
     *
     * @param payout whether the sale pays money, after the book is taken
     */
    private static MenuCase tinkerer(String name, String reward, boolean payout, Supplier<Ledger.Outcome> sold) {
        String rates = Rig.resource("/tinkerer.yml").replaceFirst("reward: xp-bottle", "reward: " + reward);
        int size = TinkererKind.ROWS * 9;
        Target confirm = new Target("confirm", TinkererKind.CONFIRM_SLOT);
        return new MenuCase(name, shop -> {
            shop.rig.tinkererFile = Rig.tinkererFile(rates);
            shop.rig.board.steve.set(PICKED, BOOK);
            shop.openTinkerer(PICKED);
        }, size, List.of(confirm, new Target("cancel", TinkererKind.CANCEL_SLOT),
            new Target("total", TinkererKind.TOTAL_SLOT), new Target("pick", 0), new Target("filler", 46),
            MenuCase.below(size)), List.of(confirm),
            button -> payout ? Optional.of(Ledger.Outcome.none().takes(BOOK)) : Optional.empty(),
            (shop, target, press) -> target.equals(confirm) && press.plain() ? sold.get() : Ledger.Outcome.none());
    }

    /**
     * The blacksmith with a stack of two books of viper II selected as a pair: confirm makes one book of viper III
     * in its slot for 2 levels, the price of one level.
     */
    static MenuCase blacksmithBooks() {
        return blacksmith("blacksmith-books", BlacksmithSettings.DEFAULTS, null, shop -> {
            shop.rig.board.steve.set(PICKED, PAIR);
            shop.openBlacksmith(PICKED);
        }, () -> Ledger.Outcome.none().changes(PAIR, "book_viper_3_40_25*1").pays(LEVELS, "2"));
    }

    /**
     * The blacksmith with a sword of glow I and a sword of viper III selected, priced in money: confirm gives the
     * first viper III for 9 money, 5 for the enchantment and 2 for each level above I, and uses up the second.
     */
    static MenuCase blacksmithItems() {
        return blacksmith("blacksmith-items", new BlacksmithSettings(Currencies.MONEY, 2, 5), "9", shop -> {
            shop.rig.board.steve.set(PICKED, "sword+glow:1*1");
            shop.rig.board.steve.set(SECOND, "sword+viper:3*1");
            shop.openBlacksmith(PICKED, SECOND);
        }, () -> Ledger.Outcome.none().changes("sword+glow:1*1", "sword+glow:1+viper:3*1").takes("sword+viper:3*1")
            .pays(MONEY, "9"));
    }

    /**
     * The blacksmith of {@code settings}, opened and its items selected by {@code select}, which combines them with
     * its confirm button. The slots of the items and of the result show copies, which a press does nothing with.
     *
     * @param money the price in money, paid before the items change, or {@code null} for a price in another currency
     */
    private static MenuCase blacksmith(String name, BlacksmithSettings settings, @Nullable String money,
                                       Consumer<Shop> select, Supplier<Ledger.Outcome> combined) {
        int size = BlacksmithKind.ROWS * 9;
        List<Target> actions = new ArrayList<>();
        for (int index = 0; index < BlacksmithKind.ACTIONS.size(); index++) {
            actions.add(new Target(BlacksmithKind.ACTIONS.get(index), BlacksmithKind.SLOTS.get(index)));
        }
        Target confirm = actions.get(BlacksmithKind.ACTIONS.indexOf(BlacksmithKind.CONFIRM));
        actions.addAll(List.of(FILLER_PANE, MenuCase.below(size)));
        return new MenuCase(name, shop -> {
            shop.rig.blacksmithSettings = settings;
            select.accept(shop);
        }, size, actions, List.of(confirm),
            button -> money == null ? Optional.empty() : Optional.of(Ledger.Outcome.none().pays(MONEY, money)),
            (shop, target, press) -> target.equals(confirm) && press.plain() ? combined.get()
                : Ledger.Outcome.none());
    }

    /**
     * The enchantment info with an empty main hand, which opens on the item groups and moves no item and no
     * currency: a press on a group, the search button or the close button opens or closes a menu on a later tick,
     * the held button only shows that the hand is empty, and nothing changes on the board.
     */
    static MenuCase infoMenu() {
        int size = 6 * 9;
        return new MenuCase("info", shop -> {
            shop.rig.board.steve.set(shop.rig.board.held, null);
            shop.openInfo();
        }, size, List.of(new Target("group", 10), new Target("held", 4), new Target("search", 49),
            new Target("close", 53), FILLER_PANE, MenuCase.below(size)), List.of(), button -> Optional.empty(),
            (shop, target, press) -> Ledger.Outcome.none());
    }

    /**
     * The enchantment info with a sword of viper I in the main hand, which opens on the sword and moves no item and
     * no currency: a press on a part button shows one part, the held button reads the sword again on a later tick,
     * an entry puts its details in chat, and the sword stays where it is.
     */
    static MenuCase infoHeld() {
        int size = 6 * 9;
        return new MenuCase("info-held", shop -> {
            shop.rig.board.steve.set(shop.rig.board.held, "sword+viper:1*1");
            shop.openInfo();
        }, size, List.of(new Target("on-item", 2), new Target("fits", 3), new Target("held", 4),
            new Target("conflicts", 5), new Target("no-fit", 6), new Target("entry", 10), new Target("search", 49),
            new Target("close", 53), FILLER_PANE, MenuCase.below(size)), List.of(), button -> Optional.empty(),
            (shop, target, press) -> Ledger.Outcome.none());
    }

    /** The kit both kit menus are under test with: eight bread and an iron sword, a wait of an hour. */
    static final Kit SCOUT = KitRig.kit("scout", KitRig.HOUR, false, List.of(), KitRig.item("bread", 8),
        KitRig.item("iron_sword", 1));
    /** The slot of the first kit of the list, and of the first item of the preview. */
    static final int KIT = 10;
    /** What a claim of {@link #SCOUT} gives. */
    private static final Ledger.Outcome SCOUT_ITEMS = Ledger.Outcome.none().gives("bread*8").gives("iron_sword*1");

    /**
     * The list of kits with {@link #SCOUT}: a left click on the kit, with or without shift, claims it, which moves
     * no money; a right click opens its preview on a later tick, and the toggle and the close button change nothing
     * on the board.
     */
    static MenuCase kitsMenu() {
        int size = Rig.KITS_FILE.list().rows() * 9;
        Target kit = new Target("kit", KIT);
        return new MenuCase("kits", Shop::openKits, size, List.of(kit, new Target("preview-toggle", 30),
            new Target("close", 32), FILLER_PANE, MenuCase.below(size)), List.of(kit), button -> Optional.empty(),
            (shop, target, press) -> target.equals(kit) && press.plain()
                && (press.click() == ClickType.LEFT || press.click() == ClickType.SHIFT_LEFT) ? SCOUT_ITEMS
                : Ledger.Outcome.none());
    }

    /**
     * The preview of {@link #SCOUT}, opened by a right click in the list: its two items are copies that no press
     * takes, and any plain click on the claim button claims the kit.
     */
    static MenuCase kitPreview() {
        int size = Rig.KITS_FILE.preview().rows() * 9;
        Target claim = new Target("claim", 49);
        return new MenuCase("kit-preview", Shop::openKitPreview, size, List.of(new Target("item", KIT),
            new Target("second-item", KIT + 1), claim, new Target("back", 45), new Target("close", 53), FILLER_PANE,
            MenuCase.below(size)), List.of(claim), button -> Optional.empty(),
            (shop, target, press) -> target.equals(claim) && press.plain() ? SCOUT_ITEMS : Ledger.Outcome.none());
    }

    /**
     * The browser of the enchantment files over the load of {@link Rig#definitionLoad()}, which only reads: a file
     * opens its page on a later tick, the filter shows other files, and nothing moves.
     */
    static MenuCase definitionsMenu() {
        int size = DefinitionsKind.ROWS * 9;
        return new MenuCase("definitions", Shop::openDefinitions, size, List.of(new Target("file", 10),
            new Target("summary", 4), new Target("filter", 49), new Target("close", 53), FILLER_PANE,
            MenuCase.below(size)), List.of(), button -> Optional.empty(),
            (shop, target, press) -> Ledger.Outcome.none());
    }

    /** The page of {@code viper.yml}, whose file, definition and error only show. */
    static MenuCase definitionFile() {
        int size = DefinitionFileKind.ROWS * 9;
        return new MenuCase("definition-file", shop -> shop.openDefinitionFile("viper.yml"), size,
            List.of(new Target("file", 4), new Target("definition", 13), new Target("problem", 19),
                new Target("back", 45), new Target("close", 53), FILLER_PANE, MenuCase.below(size)), List.of(),
            button -> Optional.empty(), (shop, target, press) -> Ledger.Outcome.none());
    }

    /** The editor of {@code glow.yml}, whose buttons change its draft and whose save writes only the file. */
    static MenuCase definitionEdit() {
        int size = DefinitionEditKind.ROWS * 9;
        return new MenuCase("definition-edit", Shop::openDefinitionEdit, size, List.of(new Target("file", 4),
            new Target("max-level", 10), new Target("groups", 12), new Target("categories", 14),
            new Target("chance", 16), new Target("entry", 19), new Target("save", 49), new Target("back", 45),
            new Target("close", 53), FILLER_PANE, MenuCase.below(size)), List.of(), button -> Optional.empty(),
            (shop, target, press) -> Ledger.Outcome.none());
    }

    /** {@code definition-edit} on its chance tab, whose rows move the base and the per-level of a chance. */
    static MenuCase definitionEditChance() {
        int size = DefinitionEditKind.ROWS * 9;
        return new MenuCase("definition-edit chance", shop -> shop.openDefinitionEdit(DefinitionKey.CHANCE), size,
            List.of(new Target("chance", 16), new Target("base", 19), new Target("per-level", 20),
                new Target("save", 49), FILLER_PANE, MenuCase.below(size)), List.of(), button -> Optional.empty(),
            (shop, target, press) -> Ledger.Outcome.none());
    }

    /** {@code kits} with the wait of each an hour longer, as a reload that edits every kit file gives them. */
    static Map<String, Kit> slower(Map<String, Kit> kits) {
        Map<String, Kit> edited = new HashMap<>();
        kits.values().forEach(kit -> edited.put(kit.id(), new Kit(kit.id(), kit.enabled(), kit.order(),
            kit.cooldown().plusHours(1), kit.autoEquip(), kit.icon(), kit.items(), kit.previewItems(), kit.commands(),
            kit.setAside())));
        return Map.copyOf(edited);
    }

    /** The menus of Glintwork over a rig, none open. */
    static final class Shop {

        final Rig rig = new Rig();
        final MenuTesting testing;
        final Menus menus;
        final ScramblerMenu scrambler;
        final Rig.MenuParts parts;
        private final Map<String, MenuLayout> layouts = new HashMap<>();
        private final Path lang;

        Shop() {
            this(folder);
        }

        /** @param lang the folder the language files are copied to, which also holds the files of the editor */
        Shop(Path lang) {
            this.lang = lang;
            Plugin plugin = mock(Plugin.class);
            when(plugin.getName()).thenReturn("Glintwork");
            when(plugin.namespace()).thenReturn("glintwork");
            when(plugin.getServer()).thenReturn(mock(Server.class));
            when(plugin.getLogger()).thenReturn(Logger.getAnonymousLogger());
            EntityThread entity = new EntityThread() {
                @Override
                public <T> CompletableFuture<T> call(UUID player, Function<Player, T> task) {
                    return CompletableFuture.completedFuture(task.apply(rig.bukkit.player(Rig.area(player))));
                }
            };
            Messages messages = messages(lang);
            MenuLayout layout = MenuLayout.of(ShopKind.MENU, ROWS).filler(Material.GRAY_STAINED_GLASS_PANE)
                .items(List.of(button("rare", RARE), button("common", COMMON),
                    feature(ShopKind.LOST_BOOKS, LOST_BOOKS, Material.BOOKSHELF),
                    feature(ShopKind.DUST, DUST, Material.GLOWSTONE_DUST),
                    feature(ShopKind.SCRAMBLER, SCRAMBLER, Material.SUNFLOWER)));
            layouts.putAll(rig.layouts());
            layouts.put(ShopKind.MENU, layout);
            layouts.put(ScramblerKind.MENU, ScramblerMenu.layout());
            testing = new MenuTesting(Menus.Parts.of(plugin, messages, (player, task) -> rig.nextTick.add(task),
                entity, new ErrorReports()).layouts(layouts));
            menus = testing.menus();
            parts = rig.menus(menus, messages);
            ShopPurchase<ItemStack> purchase = new ShopPurchase<>(() -> rig.categories, () -> rig.enchantments,
                book -> Stacks.held(Stacks.book(book) + "*1"), rig.coordinator::run, rig.guard, rig.random,
                rig.tell(ShopNotice::key, ShopNotice::bought), (source, error) -> rig.errors.add(source));
            menus.register(new ShopMenu(ShopKind.kind(List.of("rare", "common")), () -> rig.categories,
                () -> rig.enchantments, () -> new ShopFile(ROWS, "gray_stained_glass_pane", "barrier", List.of(),
                    List.of()), messages, purchase, parts.features(), parts.info(), parts.items(),
                () -> rig.bookSettings.failTakesSlot()));
            rig.bukkit.post = event -> {
                if (event instanceof InventoryCloseEvent close) {
                    testing.deliver(close);
                }
            };
            scrambler = new ScramblerMenu(menus, book -> Stacks.stack(Stacks.book(book) + "*1"), () -> rig.standby);
            menus.register(scrambler);
            rig.scramblerMenu = scrambler::open;
            rig.events.first = this::deliver;
            for (Board.Area area : List.of(Board.Area.STEVE, Board.Area.ALEX)) {
                rig.board.economy.balances.put(Board.id(area), new BigDecimal("100"));
                rig.board.bars.bars.put(Board.id(area), new XpBars.Bar(30, 0.5F));
            }
        }

        /** Opens the shop for Steve. */
        void openShop() {
            menus.open(rig.bukkit.player(Board.Area.STEVE), ShopKind.MENU, null);
            testing.advance(SETTLED);
        }

        /**
         * Opens the shop for Steve and has him press the button on {@code slot}, which opens a page of items for
         * sale on the next tick.
         */
        void openShopItems(int slot) {
            openShop();
            rig.act(Board.Area.STEVE, Press.LEFT, slot);
            opened();
            assertThat(menus.session(Board.STEVE).map(MenuSession::id)).contains(ShopItemsKind.MENU);
        }

        /** Opens the animation of a scrambler for Steve, as the notice of a scrambler does. */
        void openScrambler() {
            scrambler.open(rig.bukkit.player(Board.Area.STEVE), new ScramblerReel(List.of(
                new Book("viper", 3, 10, 5), new Book("glow", 1, 20, 5), new Book("viper", 3, 70, 25)), 0));
            tick();
            testing.advance(SETTLED);
            assertThat(rig.bukkit.screen(Board.Area.STEVE).top()).isEqualTo(Board.Top.MENU);
        }

        /** Opens the tinkerer for Steve, as its command does, and picks the stacks of {@code slots} in order. */
        void openTinkerer(int... slots) {
            parts.tinkerer().open(rig.bukkit.player(Board.Area.STEVE));
            opened(slots);
        }

        /** Opens the blacksmith for Steve, as its command does, and selects the items of {@code slots} in order. */
        void openBlacksmith(int... slots) {
            parts.blacksmith().open(rig.bukkit.player(Board.Area.STEVE));
            opened(slots);
        }

        /** Opens the enchantment info for Steve, as its command does. */
        void openInfo() {
            parts.info().accept(rig.bukkit.player(Board.Area.STEVE), null);
            opened();
        }

        /** Puts {@code file} in effect as {@code menus/info.yml}, as a reload that applies it does. */
        void infoFile(InfoFile file) {
            rig.infoFile = file;
            layouts.put(InfoKind.MENU, InfoLayouts.layout(file));
            menus.reload(layouts);
        }

        /** Puts {@link #SCOUT} in effect, unless kits are in effect already, and opens the kit menu for Steve. */
        void openKits() {
            if (rig.kits.isEmpty()) {
                rig.kits = Map.of(SCOUT.id(), SCOUT);
            }
            parts.kits().open(rig.bukkit.player(Board.Area.STEVE));
            opened();
        }

        /** Opens the browser of the enchantment files for Steve, as its command does. */
        void openDefinitions() {
            menus.openLater(rig.bukkit.player(Board.Area.STEVE), DefinitionsKind.MENU, null);
            opened();
        }

        /**
         * Writes {@code glow.yml} into the folder of the editor and opens its page and the editor on it for Steve,
         * as a click on the edit button does.
         */
        void openDefinitionEdit() {
            openDefinitionEdit(DefinitionKey.GROUPS);
        }

        /** {@link #openDefinitionEdit()} with the list on {@code tab}. */
        void openDefinitionEdit(DefinitionKey tab) {
            try {
                Path enchantments = Files.createDirectories(lang.resolve("enchantments"));
                Files.writeString(enchantments.resolve("glow.yml"), "config-version: 1\nmax-level: 1\n"
                    + "groups: [sword]\ntriggers:\n  - trigger: melee_hit\n    effects:\n"
                    + "      - {type: heal, amount: 1}\n");
                rig.definitionEdits = rig.definitionEdits(enchantments, lang.resolve("backups"));
                DefinitionText text = rig.definitionEdits.read("glow.yml");
                openDefinitionFile("glow.yml");
                menus.openLater(rig.bukkit.player(Board.Area.STEVE), new Route(DefinitionEditKind.MENU,
                    DefinitionEditView.of(text, rig.definitionEdits.values(text), 1).showing(tab),
                    menus.session(Board.STEVE).orElseThrow().route()));
            } catch (IOException | DefinitionRefusal failure) {
                throw new AssertionError(failure);
            }
            opened();
        }

        /** Opens the browser for Steve and the page of {@code file} from it, as a click on the file does. */
        void openDefinitionFile(String file) {
            openDefinitions();
            Player steve = rig.bukkit.player(Board.Area.STEVE);
            menus.openLater(steve, new Route(DefinitionFileKind.MENU, new DefinitionFileView(file, 0),
                menus.session(Board.STEVE).orElseThrow().route()));
            opened();
        }

        /** Opens the kit menu for Steve and the preview of its first kit, by a right click on it. */
        void openKitPreview() {
            openKits();
            rig.act(Board.Area.STEVE, Press.RIGHT, KIT);
            opened();
            assertThat(menus.session(Board.STEVE).map(MenuSession::id)).contains(KitPreviewKind.MENU);
        }

        /** The lore lines, as plain text, of the item on {@code slot} of the menu Steve has open. */
        List<String> lines(int slot) {
            Inventory view = menus.session(Board.STEVE).orElseThrow().getInventory();
            Icon icon = testing.icon(view, slot);
            List<Component> lines = icon instanceof Icon.Real real ? real.extraLore()
                : ((Icon.Button) icon).lore();
            return lines.stream().map(PlainTextComponentSerializer.plainText()::serialize).toList();
        }

        private void opened(int... slots) {
            tick();
            testing.advance(SETTLED);
            assertThat(rig.bukkit.screen(Board.Area.STEVE).top()).isEqualTo(Board.Top.MENU);
            for (int slot : slots) {
                select(slot);
            }
        }

        /**
         * Has Steve left-click the slot {@code slot} of his inventory below the menu he has open, as a selection
         * menu reads a pick, and lets the debounce pass.
         */
        void select(int slot) {
            rig.act(Board.Area.STEVE, Press.LEFT, rig.board.raw(rig.bukkit.screen(Board.Area.STEVE),
                new Board.Spot(Board.Area.STEVE, slot)));
            testing.advance(SETTLED);
        }

        /** The lore lines, as plain text, of the button on {@code slot} of the menu Steve has open. */
        List<String> lore(int slot) {
            Inventory view = menus.session(Board.STEVE).orElseThrow().getInventory();
            return ((Icon.Button) testing.icon(view, slot)).lore().stream()
                .map(PlainTextComponentSerializer.plainText()::serialize).toList();
        }

        /** Runs the tasks handed to the next tick. */
        void tick() {
            List<Runnable> tasks = List.copyOf(rig.nextTick);
            rig.nextTick.clear();
            tasks.forEach(Runnable::run);
        }

        private void deliver(Event event) {
            if (event instanceof InventoryClickEvent click) {
                testing.deliver(click);
            } else if (event instanceof InventoryDragEvent drag) {
                testing.deliver(drag);
            }
        }

        /** What a purchase from the button on {@code raw} pays. */
        static Ledger.Outcome price(int raw) {
            if (raw == SCRAMBLER) {
                return Ledger.Outcome.none().pays(LEVELS, "25");
            }
            return raw == RARE ? Ledger.Outcome.none().pays(MONEY, "40") : Ledger.Outcome.none().pays(LEVELS, "20");
        }

        /** What a purchase from the button on {@code raw} pays and gives. */
        Ledger.Outcome bought(int raw) {
            if (raw == SCRAMBLER) {
                return price(raw).gives("scrambler*1");
            }
            String category = raw == RARE ? "rare" : "common";
            String book = Stacks.book(ShopDraw.draw(rig.categories.find(category).orElseThrow(),
                ShopDraw.pool(rig.enchantments, category), ShopFixtures.highest()));
            return price(raw).gives(book + "*1");
        }

        private static ItemLayout button(String category, int slot) {
            String action = ShopKind.action(category);
            return ItemLayout.of(action, List.of(slot), Material.ENCHANTED_BOOK).action(action);
        }

        private static ItemLayout feature(String action, int slot, Material material) {
            return ItemLayout.of(action, List.of(slot), material).action(action);
        }

        private static Messages messages(Path lang) {
            Logger logger = Logger.getAnonymousLogger();
            logger.setUseParentHandlers(false);
            return Messages.load(lang, () -> MenuConservationTest.class.getResourceAsStream("/lang/en.yml"), logger,
                "en", true);
        }
    }

    static Stream<Arguments> presses() {
        List<Arguments> all = new ArrayList<>();
        for (MenuCase menu : menus()) {
            for (Target target : menu.targets()) {
                for (Press press : Press.all()) {
                    for (boolean cursor : List.of(false, true)) {
                        for (boolean inline : List.of(false, true)) {
                            all.add(Arguments.of(menu, target, press, cursor, inline));
                        }
                    }
                }
            }
        }
        return all.stream();
    }

    @ParameterizedTest(name = "{0} {1} {2} cursor {3} inline {4}")
    @MethodSource("presses")
    void aPressMovesWhatItsMenuStatesAndNothingElse(MenuCase menu, Target target, Press press, boolean cursor,
                                                    boolean inline) {
        Shop shop = new Shop();
        Rig rig = shop.rig;
        if (inline) {
            rig.threads.paper();
        }
        menu.open().accept(shop);
        rig.board.steve.set(4, "dirt*64");
        rig.board.steve.set(menu.belowSlot(), "sword*1");
        if (cursor) {
            rig.board.steve.set(Slots.CURSOR, "dirt*5");
        }

        Rig.Pressed pressed = rig.press(Board.Area.STEVE, press, target.raw(), menu.raws());

        assertThat(pressed.cancelled()).as("the menu cancels every press in its view").isTrue();
        Ledger.Outcome outcome = menu.moves().of(shop, target, press);
        Ledger.assertConserved(pressed.before(), pressed.after(), outcome);
        if (outcome.empty()) {
            Ledger.assertUnchanged(pressed.before(), pressed.after());
        } else {
            Ledger.assertOwned(pressed.before(), pressed.after(), Map.of("steve", outcome));
            Ledger.assertKept(pressed.before(), pressed.after(), "steve", outcome.from(pressed.before()));
        }
        assertThat(rig.guard.held(Board.STEVE)).isFalse();
        assertThat(rig.reviews.open()).isEmpty();
        assertThat(rig.errors).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("menus")
    void aSecondViewerOfAMenuChangesNothing(MenuCase menu) {
        Shop shop = new Shop();
        Rig rig = shop.rig;
        menu.open().accept(shop);
        rig.bukkit.peek(Board.Area.ALEX, Board.Area.STEVE);
        rig.board.alex.set(Slots.CURSOR, "dirt*5");
        rig.board.alex.set(menu.belowSlot(), "sword*1");
        Ledger.Snapshot before = rig.board.snapshot();

        for (Target target : menu.targets()) {
            for (Press press : Press.all()) {
                shop.testing.advance(SETTLED);
                Rig.Pressed pressed = rig.press(Board.Area.ALEX, press, target.raw(), menu.raws());
                assertThat(pressed.cancelled()).as(target + " " + press).isTrue();
                Ledger.assertUnchanged(pressed.before(), pressed.after());
            }
        }

        Ledger.assertUnchanged(before, rig.board.snapshot());
        assertThat(rig.told).isEmpty();
    }

    static Stream<Arguments> tokensBelow() {
        List<Arguments> all = new ArrayList<>();
        for (MenuCase menu : menus()) {
            for (TokenCase token : TokenCase.all()) {
                for (Press press : List.of(Press.LEFT, Press.RIGHT)) {
                    all.add(Arguments.of(menu, token, press));
                }
            }
        }
        return all.stream();
    }

    /**
     * The menu listener of Taffy cancels every click in the view of a menu at its lowest priority, the inventory
     * below included, and every listener of a token ignores a cancelled click: no token is used, and the server
     * moves nothing.
     */
    @ParameterizedTest(name = "{0} {1} {2}")
    @MethodSource("tokensBelow")
    void aTokenOnGearBelowAMenuIsNeverUsed(MenuCase menu, TokenCase token, Press press) {
        Shop shop = new Shop();
        Rig rig = shop.rig;
        rig.threads.paper();
        token.setUp().accept(rig);
        menu.open().accept(shop);
        rig.board.steve.set(Slots.CURSOR, token.cursor());
        rig.board.steve.set(menu.belowSlot(), token.target());

        Rig.Pressed pressed = rig.press(Board.Area.STEVE, press, menu.below().raw(), List.of());

        assertThat(pressed.cancelled()).isTrue();
        Ledger.assertUnchanged(pressed.before(), pressed.after());
        assertThat(rig.told).isEmpty();
        assertThat(rig.events.needsServer).isSubsetOf(menu.name().startsWith(TINKERER) ? DRAWS_PICKS : Set.of());
        assertThat(rig.guard.held(Board.STEVE)).isFalse();
    }

    static Stream<Arguments> refusedTokens() {
        List<String> tokens = TokenCase.all().stream().map(TokenCase::cursor)
            .filter(cursor -> Stacks.book(Stacks.held(cursor)).isEmpty()).distinct().toList();
        List<Arguments> all = new ArrayList<>();
        for (String menu : List.of(TINKERER, BLACKSMITH)) {
            for (String token : tokens) {
                all.add(Arguments.of(menu, token));
            }
        }
        return all.stream();
    }

    /**
     * Every token that is no book, pressed in the inventory below the tinkerer and the blacksmith, which refuse it:
     * the tinkerer does not pick it, tells Steve why, and its confirm sells only the book of viper II picked with
     * it, for a bottle of 75 points, which no token is; the blacksmith, with the token as its first item and a
     * sword as its second, shows that they do not combine, and its confirm combines nothing and tells Steve so. The
     * token stays where it was.
     */
    @ParameterizedTest(name = "{0} {1}")
    @MethodSource("refusedTokens")
    void aSelectionMenuNeverTakesATokenItRefuses(String menu, String token) {
        Shop shop = new Shop();
        Rig rig = shop.rig;
        rig.threads.paper();
        boolean tinkerer = menu.equals(TINKERER);
        rig.board.steve.set(PICKED, token);
        rig.board.steve.set(SECOND, tinkerer ? "book_viper_2_40_25*1" : "sword+viper:3*1");
        if (tinkerer) {
            shop.openTinkerer(PICKED, SECOND);
            assertThat(rig.bukkit.said.get(Board.Area.STEVE)).as("Steve is told why the token is not picked")
                .hasSize(1);
        } else {
            shop.openBlacksmith(PICKED, SECOND);
        }
        Ledger.Snapshot before = rig.board.snapshot();

        rig.press(Board.Area.STEVE, Press.LEFT, tinkerer ? TinkererKind.CONFIRM_SLOT
            : BlacksmithKind.SLOTS.get(BlacksmithKind.ACTIONS.indexOf(BlacksmithKind.CONFIRM)), List.of());

        Ledger.Snapshot after = rig.board.snapshot();
        Ledger.Outcome outcome = tinkerer ? Ledger.Outcome.none().takes("book_viper_2_40_25*1").gives("bottle_75*1")
            : Ledger.Outcome.none();
        Ledger.assertConserved(before, after, outcome);
        Ledger.assertKept(before, after, "steve", tinkerer ? Set.of("steve:" + SECOND) : Set.of());
        assertThat(after.places().get("steve:" + PICKED)).isEqualTo(token);
        assertThat(rig.told).hasSize(1);
        assertThat(rig.told.getFirst().done()).as("the notice says whether the confirm went through")
            .isEqualTo(tinkerer);
        assertThat(rig.guard.held(Board.STEVE)).isFalse();
        assertThat(rig.reviews.open()).isEmpty();
        assertThat(rig.errors).isEmpty();
    }

    @Test
    void aSecondClickInsideTheDebounceBuysNothing() {
        Shop shop = new Shop();
        shop.openShop();
        Rig rig = shop.rig;
        Ledger.Snapshot before = rig.board.snapshot();

        rig.press(Board.Area.STEVE, Press.LEFT, RARE, List.of());
        rig.press(Board.Area.STEVE, Press.LEFT, RARE, List.of());
        rig.press(Board.Area.STEVE, new Press("double-click", Press.Kind.SLOT, ClickType.DOUBLE_CLICK, 0, false),
            RARE, List.of());

        Ledger.assertConserved(before, rig.board.snapshot(), shop.bought(RARE));
    }

    @Test
    void twoClicksBeforeTheExchangeEndsBuyOnce() {
        Shop shop = new Shop();
        shop.openShop();
        Rig rig = shop.rig;
        Ledger.Snapshot before = rig.board.snapshot();

        rig.act(Board.Area.STEVE, Press.LEFT, RARE);
        shop.testing.advance(SETTLED);
        rig.act(Board.Area.STEVE, Press.LEFT, COMMON);
        rig.threads.drain();

        Ledger.assertConserved(before, rig.board.snapshot(), shop.bought(RARE));
    }

    static Stream<Arguments> stalePages() {
        Consumer<Rig> switchedOff = rig -> rig.shopSettings = prices(Map.of(ShopItem.SUCCESS_DUST,
            new ShopItemSettings(new Price(false, 15, Currencies.XP_LEVELS), 10)));
        Consumer<Rig> repriced = rig -> rig.shopSettings = raised(rig.shopSettings);
        Consumer<Rig> emptied = rig -> rig.enchantments = ShopFixtures.registry(
            ShopFixtures.enchantment("viper", false, 3, "rare"), ShopFixtures.enchantment("glow", true, 1, "common"));
        Consumer<Rig> moved = rig -> rig.categories = Rig.categories(90);
        return Stream.of(Arguments.of("success dust switched off", DUST, switchedOff, ShopNotices.ITEM_UNAVAILABLE),
            Arguments.of("success dust repriced", DUST, repriced, ShopNotices.ITEM_CHANGED),
            Arguments.of("rare emptied", LOST_BOOKS, emptied, ShopNotices.LOST_BOOK_EMPTY),
            Arguments.of("rare repriced", LOST_BOOKS, moved, ShopNotices.ITEM_CHANGED));
    }

    /**
     * A page drawn before a reload that switched its first item off, changed its price, or left the category of its
     * first lost book without an enabled enchantment: a press on that item takes nothing and tells Steve why. The
     * shipped dust and the two lost books of the rig sit on the slots 11 and 12.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("stalePages")
    void aPageDrawnBeforeAReloadSellsNothing(String name, int button, Consumer<Rig> reload, String key) {
        Shop shop = new Shop();
        Rig rig = shop.rig;
        rig.threads.paper();
        shop.openShopItems(button);
        reload.accept(rig);
        Ledger.Snapshot before = rig.board.snapshot();

        Rig.Pressed pressed = rig.press(Board.Area.STEVE, Press.LEFT, button == DUST ? 11 : FIRST_ITEM, List.of());

        assertThat(pressed.cancelled()).isTrue();
        Ledger.assertUnchanged(before, rig.board.snapshot());
        assertThat(rig.told).singleElement().isEqualTo(new Rig.Told(Board.STEVE, key, false));
        assertThat(rig.guard.held(Board.STEVE)).isFalse();
        assertThat(rig.errors).isEmpty();
    }

    static Stream<Arguments> redrawnPages() {
        Consumer<Rig> unchanged = rig -> { };
        Consumer<Rig> repriced = rig -> rig.shopSettings = raised(rig.shopSettings);
        Consumer<Rig> moved = rig -> rig.categories = Rig.categories(90);
        Consumer<Rig> emptied = rig -> rig.enchantments = ShopFixtures.registry(
            ShopFixtures.enchantment("viper", false, 3, "rare"), ShopFixtures.enchantment("glow", true, 1, "common"));
        Consumer<Rig> filled = rig -> rig.enchantments = ShopFixtures.registry(
            ShopFixtures.enchantment("viper", true, 3, "rare"), ShopFixtures.enchantment("glow", true, 1, "common"));
        return Stream.of(Arguments.of("success dust repriced", DUST, unchanged, repriced),
            Arguments.of("rare repriced", LOST_BOOKS, unchanged, moved),
            Arguments.of("rare for sale again", LOST_BOOKS, emptied, filled));
    }

    /**
     * A page redrawn after a reload that changed the price of its first item, or put its first lost book back on
     * sale: a press on that item that arrives within the click debounce of the redraw is dropped, so it takes nothing
     * and tells Steve nothing.
     */
    @ParameterizedTest(name = "{0}")
    @MethodSource("redrawnPages")
    void aPressRightAfterARedrawAtANewPriceIsDropped(String name, int button, Consumer<Rig> start,
                                                     Consumer<Rig> reload) {
        Shop shop = new Shop();
        Rig rig = shop.rig;
        rig.threads.paper();
        start.accept(rig);
        shop.openShopItems(button);
        reload.accept(rig);
        shop.menus.session(Board.STEVE).ifPresent(shop.menus::rerenderLater);
        shop.tick();
        Ledger.Snapshot before = rig.board.snapshot();

        rig.press(Board.Area.STEVE, Press.LEFT, button == DUST ? 11 : FIRST_ITEM, List.of());
        rig.threads.drain();

        Ledger.assertUnchanged(before, rig.board.snapshot());
        assertThat(rig.told).isEmpty();
        assertThat(rig.guard.held(Board.STEVE)).isFalse();
        assertThat(rig.errors).isEmpty();
    }

    /** A lost book of rare bought from its page opens into a book of rare, the one enchantment of rare. */
    @Test
    void aLostBookBoughtFromThePageOpensIntoABookOfItsCategory() {
        Shop shop = new Shop();
        Rig rig = shop.rig;
        rig.threads.paper();
        rig.board.economy.balances.put(Board.STEVE, new BigDecimal("100"));
        shop.openShopItems(LOST_BOOKS);
        rig.press(Board.Area.STEVE, Press.LEFT, FIRST_ITEM, List.of());
        rig.threads.drain();
        int slot = Arrays.asList(rig.board.steve.slots).indexOf("lost_rare*1");
        assertThat(slot).isNotNegative();
        rig.board.steve.set(slot, null);
        rig.board.steve.set(rig.board.held, "lost_rare*1");

        rig.events.post(new PlayerInteractEvent(rig.bukkit.player(Board.Area.STEVE), Action.RIGHT_CLICK_AIR,
            Stacks.held("lost_rare*1"), null, BlockFace.SELF, EquipmentSlot.HAND));
        rig.threads.drain();

        assertThat(rig.board.steve.slots).doesNotContain("lost_rare*1")
            .anySatisfy(stack -> assertThat(stack).startsWith("book_viper_"));
    }

    @Test
    void theBackButtonOfAPageOpensTheShop() {
        Shop shop = new Shop();
        shop.openShopItems(DUST);

        shop.rig.act(Board.Area.STEVE, Press.LEFT, BACK.raw());
        shop.tick();

        assertThat(shop.menus.session(Board.STEVE).map(MenuSession::id)).contains(ShopKind.MENU);
    }

    /**
     * A button whose permission Steve lacks shows the filler and does nothing, and one whose permission he loses
     * after it was drawn buys and opens nothing.
     */
    @Test
    void aButtonOfAnItemNeedsItsOwnPermission() {
        Shop shop = new Shop();
        Rig rig = shop.rig;
        rig.threads.paper();
        rig.bukkit.denied.add(ShopKind.permission(ShopKind.DUST));
        shop.openShop();
        rig.bukkit.denied.add(ShopKind.permission(ShopKind.SCRAMBLER));
        Ledger.Snapshot before = rig.board.snapshot();

        rig.press(Board.Area.STEVE, Press.LEFT, DUST, List.of());
        shop.testing.advance(SETTLED);
        rig.press(Board.Area.STEVE, Press.LEFT, SCRAMBLER, List.of());

        Ledger.assertUnchanged(before, rig.board.snapshot());
        assertThat(rig.nextTick).isEmpty();
        assertThat(rig.told).isEmpty();
        assertThat(ShopKind.permission(ShopKind.DUST)).isEqualTo("glintwork.player.shop.dust");
    }

    /** A dust button while every dust is switched off shows the filler, and a press on it opens nothing. */
    @Test
    void aButtonWhoseItemsAreAllSwitchedOffOpensNothing() {
        Shop shop = new Shop();
        Rig rig = shop.rig;
        Price off = new Price(false, 10, Currencies.XP_LEVELS);
        rig.shopSettings = prices(Map.of(ShopItem.SUCCESS_DUST, new ShopItemSettings(off, 10),
            ShopItem.DESTROY_DUST, new ShopItemSettings(off, 10),
            ShopItem.MYSTERY_DUST, new ShopItemSettings(off, 25)));
        shop.openShop();

        rig.act(Board.Area.STEVE, Press.LEFT, DUST);

        assertThat(rig.nextTick).isEmpty();
    }

    /**
     * While a failed book takes a place, each category button that buys shows its lore with the lines that say so,
     * and a redraw after the setting is switched off shows its lore without them.
     */
    @Test
    void aCategoryButtonWarnsOfALostPlaceWhileAFailedBookTakesOne() {
        Shop shop = new Shop();
        shop.openShop();
        List<String> warnedRare = shop.lore(RARE);
        List<String> warnedCommon = shop.lore(COMMON);

        shop.rig.bookSettings = new BookSettings(true, true, false, false);
        shop.menus.session(Board.STEVE).ifPresent(shop.menus::rerender);
        List<String> plainRare = shop.lore(RARE);

        List<String> warning = List.of("A book that fails without destroying", "takes one place for an enchantment",
            "from the item, unless it raises a level.");
        assertThat(warnedRare).containsSubsequence(warning).containsSubsequence(plainRare)
            .hasSize(plainRare.size() + 4).endsWith("Click to buy one book.");
        assertThat(warnedCommon).containsSubsequence(warning);
        assertThat(plainRare).contains("Click to buy one book.").doesNotContainAnyElementsOf(warning);
    }

    /** While Glintwork stands by, the button of a page tells Steve so and opens nothing. */
    @Test
    void standbyKeepsThePagesClosed() {
        Shop shop = new Shop();
        Rig rig = shop.rig;
        shop.openShop();
        rig.standby = true;

        rig.act(Board.Area.STEVE, Press.LEFT, DUST);

        assertThat(rig.nextTick).isEmpty();
        assertThat(rig.bukkit.said.get(Board.Area.STEVE)).singleElement().asString().contains("stands by");
    }

    /**
     * A scrambler used from the own inventory screen with scramblers left on the cursor: the notice closes the
     * screen, which puts the stack on the cursor back in the inventory before the menu of the animation opens.
     */
    @Test
    void theStackOnTheCursorIsBackInTheInventoryBeforeTheScramblerMenuOpens() {
        Shop shop = new Shop();
        Rig rig = shop.rig;
        rig.threads.paper();
        rig.board.steve.set(Slots.CURSOR, "scrambler*2");
        rig.board.steve.set(RARE, "book_viper_3_40_25*1");
        Ledger.Outcome used = Ledger.Outcome.none().takes("scrambler*1")
            .changes("book_viper_3_40_25*1", "book_viper_3_70_25*1");
        Ledger.Snapshot before = rig.board.snapshot();

        assertThat(rig.press(Board.Area.STEVE, Press.LEFT, RARE, List.of()).cancelled()).isTrue();

        assertThat(rig.board.steve.get(Slots.CURSOR)).isNull();
        assertThat(rig.board.hidden).isEmpty();
        assertThat(rig.bukkit.screen(Board.Area.STEVE).top()).isEqualTo(Board.Top.OWN);
        assertThat(storage(rig)).contains("scrambler*1");
        Ledger.assertConserved(before, rig.board.snapshot(), used);
        shop.tick();
        assertThat(rig.bukkit.screen(Board.Area.STEVE).top()).isEqualTo(Board.Top.MENU);
        assertThat(rig.board.steve.get(Slots.CURSOR)).isNull();
        assertThat(rig.board.hidden).isEmpty();
        Ledger.assertConserved(before, rig.board.snapshot(), used);
    }

    /**
     * A stack picked up after the notice of a scrambler and before its menu opens, a tick later: the menu opens
     * over the own inventory screen, so the server keeps the stack on that screen, out of sight, and puts it back on
     * the cursor when the menu closes. While the menu is open the board holds it in its hidden place, no press in
     * the menu reaches it, and nothing is lost or made.
     */
    @Test
    void aStackPickedUpBeforeTheScramblerMenuOpensWaitsOutOfSightUntilItCloses() {
        Shop shop = new Shop();
        Rig rig = shop.rig;
        rig.threads.paper();
        rig.board.steve.set(Slots.CURSOR, "scrambler*1");
        rig.board.steve.set(RARE, "book_viper_3_40_25*1");
        rig.board.steve.set(4, "dirt*64");
        Ledger.Snapshot before = rig.board.snapshot();
        rig.press(Board.Area.STEVE, Press.LEFT, RARE, List.of());
        Ledger.Snapshot used = rig.board.snapshot();
        Ledger.assertConserved(before, used, Ledger.Outcome.none().takes("scrambler*1")
            .changes("book_viper_3_40_25*1", "book_viper_3_70_25*1"));

        rig.act(Board.Area.STEVE, Press.LEFT, rig.board.raw(rig.bukkit.screen(Board.Area.STEVE),
            new Board.Spot(Board.Area.STEVE, 4)));
        assertThat(rig.board.steve.get(Slots.CURSOR)).isEqualTo("dirt*64");
        shop.tick();
        shop.testing.advance(SETTLED);

        assertThat(rig.bukkit.screen(Board.Area.STEVE).top()).isEqualTo(Board.Top.MENU);
        assertThat(rig.board.steve.get(Slots.CURSOR)).isNull();
        assertThat(rig.board.hidden).containsEntry(Board.Area.STEVE, "dirt*64");
        Ledger.assertConserved(used, rig.board.snapshot(), Ledger.Outcome.none());
        List<Integer> drags = List.of(ScramblerKind.BOOK_SLOT, scramblerMenu().below().raw());
        for (Press press : Press.all()) {
            shop.testing.advance(SETTLED);
            Rig.Pressed pressed = rig.press(Board.Area.STEVE, press, ScramblerKind.BOOK_SLOT, drags);
            assertThat(pressed.cancelled()).as(press.toString()).isTrue();
            Ledger.assertUnchanged(pressed.before(), pressed.after());
        }
        rig.bukkit.close(Board.Area.STEVE, InventoryCloseEvent.Reason.PLAYER);
        shop.tick();

        assertThat(rig.board.steve.get(Slots.CURSOR)).isEqualTo("dirt*64");
        assertThat(rig.board.hidden).isEmpty();
        Ledger.assertConserved(used, rig.board.snapshot(), Ledger.Outcome.none());
    }

    private static List<String> storage(Rig rig) {
        List<String> items = new ArrayList<>();
        for (int slot = 0; slot < Board.STORAGE; slot++) {
            String item = rig.board.steve.get(slot);
            if (item != null) {
                items.add(item);
            }
        }
        return items;
    }

    /** What happens between two steps of a purchase. */
    enum Interruption {
        /** Steve closes the menu. */
        CLOSE,
        /** Steve quits. */
        QUIT,
        /** The plugin is disabled. */
        STOP,
        /** The categories and the prices of the other items are reloaded higher, and every kit is edited. */
        RELOAD,
        /** The server goes on standby. */
        STANDBY,
        /** Steve spends all but 10 money and 5 levels elsewhere. */
        SPENT,
        /** Steve fills his inventory. */
        FILLED
    }

    /**
     * A shop over the threads of Folia, Steve on the thread of his region: the checks of a purchase and a price in
     * levels run inside the click, and only a price in money and the notice wait for another thread.
     */
    private static Shop folia(MenuCase menu) {
        Shop shop = new Shop();
        shop.rig.threads.folia(ThreadTag.entity(Board.STEVE));
        menu.open().accept(shop);
        return shop;
    }

    static Stream<Arguments> interruptions() throws Exception {
        AutoCloseable copies = DisplayCopies.open();
        try {
            return steps();
        } finally {
            copies.close();
        }
    }

    private static Stream<Arguments> steps() {
        List<Arguments> all = new ArrayList<>();
        for (MenuCase menu : menus()) {
            for (Target button : menu.buttons()) {
                Shop shop = folia(menu);
                shop.rig.act(Board.Area.STEVE, Press.LEFT, button.raw());
                int steps = 0;
                while (shop.rig.threads.step()) {
                    steps++;
                }
                for (Interruption interruption : Interruption.values()) {
                    for (int step = 0; step <= steps; step++) {
                        all.add(Arguments.of(menu, button, interruption, step));
                    }
                }
            }
        }
        return all.stream();
    }

    /**
     * Every exchange of a button ends with all of it or none of it, except an exchange the plugin stops between the
     * money and the goods: after the withdrawal of a price in money and before the goods, the refund cannot run, so
     * the money is gone; after the goods of a payout in money and before the deposit, they cannot be taken back, so
     * they are gone. Either is listed for review as needing it.
     */
    @ParameterizedTest(name = "{0} {1} {2} after step {3}")
    @MethodSource("interruptions")
    void everyInterruptedPurchaseEndsWithAllOrNothing(MenuCase menu, Target button, Interruption interruption,
                                                      int step) {
        Shop shop = folia(menu);
        Rig rig = shop.rig;
        int raw = button.raw();
        if (interruption == Interruption.FILLED) {
            rig.board.steve.set(Slots.CURSOR, "dirt*64");
        }
        Ledger.Snapshot before = rig.board.snapshot();
        Ledger.Outcome bought = menu.moves().of(shop, button, Press.LEFT);
        Optional<Ledger.Outcome> halfway = menu.review().apply(button);

        rig.act(Board.Area.STEVE, Press.LEFT, raw);
        for (int ran = 0; ran < step; ran++) {
            rig.threads.step();
        }
        boolean half = halfway.isPresent() && matches(before, rig.board.snapshot(), halfway.get());
        Ledger.Outcome elsewhere = Ledger.Outcome.none();
        switch (interruption) {
            case CLOSE -> rig.bukkit.close(Board.Area.STEVE, InventoryCloseEvent.Reason.PLAYER);
            case QUIT -> {
                rig.bukkit.close(Board.Area.STEVE, InventoryCloseEvent.Reason.DISCONNECT);
                rig.board.quit(Board.Area.STEVE);
                rig.threads.leave(Board.STEVE);
                rig.guard.forget(Board.STEVE);
            }
            case STOP -> {
                rig.threads.stop();
                shop.menus.shutdown();
            }
            case RELOAD -> {
                rig.categories = Rig.categories(90);
                rig.shopSettings = raised(rig.shopSettings);
                rig.kits = slower(rig.kits);
            }
            case STANDBY -> rig.standby = true;
            case SPENT -> {
                BigDecimal money = rig.board.economy.balances.get(Board.STEVE).subtract(BigDecimal.TEN);
                int levels = rig.board.bars.bars.get(Board.STEVE).level() - 5;
                rig.board.economy.balances.put(Board.STEVE, BigDecimal.TEN);
                rig.board.bars.bars.put(Board.STEVE, new XpBars.Bar(5, 0.5F));
                elsewhere.pays(MONEY, money.toPlainString()).pays(LEVELS, String.valueOf(levels));
            }
            case FILLED -> {
                for (int slot = 0; slot < Board.STORAGE; slot++) {
                    if (rig.board.steve.get(slot) == null) {
                        rig.board.steve.set(slot, "dirt*64");
                        rig.board.steve.set(Slots.CURSOR, null);
                        break;
                    }
                }
                for (int slot = 0; slot < Board.STORAGE; slot++) {
                    if (rig.board.steve.get(slot) == null) {
                        rig.board.steve.set(slot, "stone*64");
                        elsewhere.gives("stone*64");
                    }
                }
            }
        }
        rig.threads.drain();

        Ledger.Snapshot after = rig.board.snapshot();
        boolean done = rig.told.stream().anyMatch(Rig.Told::done);
        boolean review = interruption == Interruption.STOP && half;
        assertThat(rig.reviews.open()).as("only a stop between the money and the goods leaves an exchange to review")
            .hasSize(review ? 1 : 0);
        if (review) {
            assertThat(rig.reviews.open().getFirst().outcome()).isEqualTo(ExchangeOutcome.NEEDS_REVIEW);
            Ledger.assertConserved(before, after, Ledger.Outcome.both(elsewhere, halfway.get()));
        } else if (interruption == Interruption.QUIT || interruption == Interruption.STOP) {
            Ledger.assertAllOrNothing(before, after, bought);
        } else if (done) {
            Ledger.assertConserved(before, after, Ledger.Outcome.both(elsewhere, bought));
        } else {
            Ledger.assertConserved(before, after, elsewhere);
        }
        assertThat(rig.guard.held(Board.STEVE)).isFalse();
    }

    @Test
    void aStopBetweenTheMoneyAndTheGoodsIsTheOneInterruptionLeftToReview() throws Exception {
        long reviewed = interruptions().map(Arguments::get)
            .filter(arguments -> arguments[2] == Interruption.STOP).filter(arguments -> {
                MenuCase menu = (MenuCase) arguments[0];
                Target button = (Target) arguments[1];
                Shop shop = folia(menu);
                shop.rig.act(Board.Area.STEVE, Press.LEFT, button.raw());
                for (int ran = 0; ran < (Integer) arguments[3]; ran++) {
                    shop.rig.threads.step();
                }
                shop.rig.threads.stop();
                shop.rig.threads.drain();
                return !shop.rig.reviews.open().isEmpty();
            }).count();

        long moneyButtons = menus().stream().mapToLong(menu -> menu.buttons().stream()
            .filter(button -> menu.review().apply(button).isPresent()).count()).sum();
        assertThat(reviewed).isEqualTo(moneyButtons);
    }

    private static boolean matches(Ledger.Snapshot before, Ledger.Snapshot after, Ledger.Outcome outcome) {
        try {
            Ledger.assertConserved(before, after, outcome);
            return true;
        } catch (AssertionError differs) {
            return false;
        }
    }
}
