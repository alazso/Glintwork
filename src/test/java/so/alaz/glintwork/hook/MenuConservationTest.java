package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.logging.Logger;
import java.util.stream.Stream;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryDragEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import so.alaz.glintwork.enchanter.ScramblerReel;
import so.alaz.glintwork.enchanter.ShopDraw;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.enchanter.ShopNotice;
import so.alaz.glintwork.enchanter.ShopPurchase;
import so.alaz.glintwork.gui.ScramblerKind;
import so.alaz.glintwork.gui.ScramblerMenu;
import so.alaz.glintwork.gui.ShopFile;
import so.alaz.glintwork.gui.ShopKind;
import so.alaz.glintwork.gui.ShopMenu;
import so.alaz.glintwork.item.Book;
import so.alaz.taffy.gui.ItemLayout;
import so.alaz.taffy.gui.MenuLayout;
import so.alaz.taffy.gui.MenuSettings;
import so.alaz.taffy.gui.MenuTesting;
import so.alaz.taffy.gui.Menus;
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
 */
@ExtendWith(InlineMocks.class)
class MenuConservationTest {

    private static final Duration SETTLED = MenuSettings.DEFAULTS.clickDebounce().plusMillis(1);
    private static final int RARE = 11;
    private static final int COMMON = 15;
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
     * One menu under test. A menu states its size and the price of each of its buttons.
     *
     * @param name the name in the report of a test
     * @param open opens the menu for Steve, in his own inventory screen, and lets its debounce pass
     * @param size the number of slots of the menu
     * @param targets where the presses land: its buttons, its filler and {@link #below}
     * @param buttons the targets whose press starts an exchange, each interrupted between its steps
     * @param price what the player pays for a press on a button, and nothing else
     * @param moves what a press moves
     */
    record MenuCase(String name, Consumer<Shop> open, int size, List<Target> targets, List<Target> buttons,
                    Function<Target, Ledger.Outcome> price, Moves moves) {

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

    /** Every menu of Glintwork. */
    static List<MenuCase> menus() {
        return List.of(shopMenu(), scramblerMenu());
    }

    /** The shop, whose rare button costs money and whose common button costs levels. */
    static MenuCase shopMenu() {
        int size = ROWS * 9;
        List<Target> buttons = List.of(RARE_BUTTON, COMMON_BUTTON);
        return new MenuCase("shop", Shop::openShop, size,
            List.of(RARE_BUTTON, COMMON_BUTTON, FILLER_PANE, MenuCase.below(size)), buttons,
            button -> Shop.price(button.raw()),
            (shop, target, press) -> buttons.contains(target) && press.plain() ? shop.bought(target.raw())
                : Ledger.Outcome.none());
    }

    /** The animation of a scrambler, which has no button. */
    static MenuCase scramblerMenu() {
        int size = ScramblerKind.ROWS * 9;
        return new MenuCase("scrambler", Shop::openScrambler, size, List.of(new Target("book",
            ScramblerKind.BOOK_SLOT), FILLER_PANE, MenuCase.below(size)), List.of(), button -> Ledger.Outcome.none(),
            (shop, target, press) -> Ledger.Outcome.none());
    }

    /** The menus of Glintwork over a rig, none open. */
    static final class Shop {

        final Rig rig = new Rig();
        final MenuTesting testing;
        final Menus menus;
        final ScramblerMenu scrambler;

        Shop() {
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
            Messages messages = messages();
            MenuLayout layout = MenuLayout.of(ShopKind.MENU, ROWS).filler(Material.GRAY_STAINED_GLASS_PANE)
                .items(List.of(button("rare", RARE), button("common", COMMON)));
            Map<String, MenuLayout> layouts = new HashMap<>(rig.layouts());
            layouts.put(ShopKind.MENU, layout);
            layouts.put(ScramblerKind.MENU, ScramblerMenu.layout());
            testing = new MenuTesting(Menus.Parts.of(plugin, messages, (player, task) -> rig.nextTick.add(task),
                entity, new ErrorReports()).layouts(layouts));
            menus = testing.menus();
            Rig.MenuParts parts = rig.menus(menus, messages);
            ShopPurchase<ItemStack> purchase = new ShopPurchase<>(() -> rig.categories, () -> rig.enchantments,
                book -> Stacks.held(Stacks.book(book) + "*1"), rig.coordinator::run, rig.guard, rig.random,
                rig.tell(ShopNotice::key, ShopNotice::bought), (source, error) -> rig.errors.add(source));
            menus.register(new ShopMenu(ShopKind.kind(List.of("rare", "common")), () -> rig.categories,
                () -> rig.enchantments, () -> new ShopFile(ROWS, "gray_stained_glass_pane", "barrier", List.of(),
                    List.of()), messages, purchase, parts.features(), parts.info()));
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

        /** Opens the animation of a scrambler for Steve, as the notice of a scrambler does. */
        void openScrambler() {
            scrambler.open(rig.bukkit.player(Board.Area.STEVE), new ScramblerReel(List.of(
                new Book("viper", 3, 10, 5), new Book("glow", 1, 20, 5), new Book("viper", 3, 70, 25)), 0));
            tick();
            testing.advance(SETTLED);
            assertThat(rig.bukkit.screen(Board.Area.STEVE).top()).isEqualTo(Board.Top.MENU);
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
            return raw == RARE ? Ledger.Outcome.none().pays(MONEY, "40") : Ledger.Outcome.none().pays(LEVELS, "20");
        }

        /** What a purchase from the button on {@code raw} pays and gives. */
        Ledger.Outcome bought(int raw) {
            String category = raw == RARE ? "rare" : "common";
            String book = Stacks.book(ShopDraw.draw(rig.categories.find(category).orElseThrow(),
                ShopDraw.pool(rig.enchantments, category), ShopFixtures.highest()));
            return price(raw).gives(book + "*1");
        }

        private static ItemLayout button(String category, int slot) {
            String action = ShopKind.action(category);
            return ItemLayout.of(action, List.of(slot), Material.ENCHANTED_BOOK).action(action);
        }

        private static Messages messages() {
            Logger logger = Logger.getAnonymousLogger();
            logger.setUseParentHandlers(false);
            return Messages.load(folder, () -> MenuConservationTest.class.getResourceAsStream("/lang/en.yml"), logger,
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
            Ledger.assertKept(pressed.before(), pressed.after(), "steve", Set.of());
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
        assertThat(rig.events.needsServer).isEmpty();
        assertThat(rig.guard.held(Board.STEVE)).isFalse();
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
        /** The categories are reloaded with a higher price. */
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

    static Stream<Arguments> interruptions() {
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
     * Every purchase ends with all of it or none of it, except a purchase in money the plugin stops between the
     * withdrawal and the goods: the refund cannot run, so the money is gone and the purchase is listed for review.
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
        Ledger.Outcome price = menu.price().apply(button);

        rig.act(Board.Area.STEVE, Press.LEFT, raw);
        for (int ran = 0; ran < step; ran++) {
            rig.threads.step();
        }
        boolean paidNotGiven = price.charges(MONEY) && matches(before, rig.board.snapshot(), price);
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
            case RELOAD -> rig.categories = Rig.categories(90);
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
        boolean review = interruption == Interruption.STOP && paidNotGiven;
        assertThat(rig.reviews.open()).as("only a stop after the withdrawal of money leaves a purchase to review")
            .hasSize(review ? 1 : 0);
        if (review) {
            Ledger.assertConserved(before, after, Ledger.Outcome.both(elsewhere, price));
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
    void aStopAfterTheWithdrawalOfMoneyIsTheOneInterruptionLeftToReview() {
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
            .filter(button -> menu.price().apply(button).charges(MONEY)).count()).sum();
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
