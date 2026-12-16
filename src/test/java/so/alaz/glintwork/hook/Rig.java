package so.alaz.glintwork.hook;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.random.RandomGenerator;
import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import org.mockito.Answers;
import so.alaz.glintwork.config.BookSettings;
import so.alaz.glintwork.config.DustSettings;
import so.alaz.glintwork.config.ScramblerSettings;
import so.alaz.glintwork.config.ScrollSettings;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.enchanter.DustApply;
import so.alaz.glintwork.enchanter.DustNotice;
import so.alaz.glintwork.enchanter.LostBookNotice;
import so.alaz.glintwork.enchanter.LostBookOpen;
import so.alaz.glintwork.enchanter.MysteryDustOpen;
import so.alaz.glintwork.enchanter.PurchaseGuard;
import so.alaz.glintwork.enchanter.ScramblerApply;
import so.alaz.glintwork.enchanter.ScramblerNotice;
import so.alaz.glintwork.enchanter.ScramblerReel;
import so.alaz.glintwork.enchanter.ScrollApply;
import so.alaz.glintwork.enchanter.ScrollNotice;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.enchanter.ShopNotice;
import so.alaz.glintwork.enchanter.ShopPurchase;
import so.alaz.glintwork.gui.ScramblerShow;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.BookApply;
import so.alaz.glintwork.item.BookItems;
import so.alaz.glintwork.item.BookListener;
import so.alaz.glintwork.item.Dust;
import so.alaz.glintwork.item.DustItems;
import so.alaz.glintwork.item.DustListener;
import so.alaz.glintwork.item.HandOpenListener;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.ScramblerItems;
import so.alaz.glintwork.item.ScramblerListener;
import so.alaz.glintwork.item.ScrollItems;
import so.alaz.glintwork.item.ScrollListener;
import so.alaz.glintwork.item.TokenUseListener;
import so.alaz.glintwork.item.Verdict;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.EconomyProvider;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;
import so.alaz.taffy.platform.Messages;
import so.alaz.taffy.platform.ThreadTag;

/**
 * Glintwork wired over a {@link Board} as the plugin wires it: the exchanges over {@link BukkitSlots} of the
 * stand-in players of {@link BukkitBoard}, the guard of the exchange in flight, the planning code, the real
 * listeners in the order the plugin registers them, and {@link ScramblerShow} after the notice of a scrambler. The
 * readers of the tokens answer from the names of the items, as {@link Stacks} reads them, and the items an exchange
 * makes are {@link HeldStack}s. Every exchange runs on {@link SteppedThreads}: in its stepped mode nothing in an
 * exchange happens until the test steps it, and in an inline mode a step on a thread the caller owns runs at once.
 * A notice is always held, as the plugin hands it to the next tick.
 */
final class Rig {

    /**
     * A notice a player was told.
     *
     * @param player who was told
     * @param key the key of the message
     * @param done whether the notice says the action went through
     */
    record Told(UUID player, String key, boolean done) {
    }

    final Board board = new Board();
    final BukkitBoard bukkit = new BukkitBoard(board);
    final SteppedThreads threads = new SteppedThreads();
    final PurchaseGuard guard = new PurchaseGuard();
    final Events events = new Events();
    final List<Told> told = Collections.synchronizedList(new ArrayList<>());
    final List<String> errors = Collections.synchronizedList(new ArrayList<>());
    final List<Runnable> nextTick = new ArrayList<>();
    volatile boolean standby;
    volatile Categories categories = categories(40);
    volatile EnchantmentRegistry enchantments = ShopFixtures.registry(
        ShopFixtures.enchantment("viper", true, 3, "rare"), ShopFixtures.enchantment("glow", true, 1, "common"));
    volatile ScrollSettings scrollSettings = ScrollSettings.DEFAULTS;
    volatile DustSettings dustSettings = DustSettings.DEFAULTS;
    volatile BookSettings bookSettings = BookSettings.DEFAULTS;
    volatile RandomGenerator random = ShopFixtures.highest();
    volatile double roll;
    volatile ScramblerSettings scramblerSettings = ScramblerSettings.DEFAULTS;
    volatile BiConsumer<Player, ScramblerReel> scramblerMenu = (player, reel) -> { };
    final ReviewList reviews = new ReviewList(List.of(), line -> { }, line -> { },
        () -> Instant.parse("2026-03-04T05:06:07Z"), () -> "REF" + System.nanoTime());
    final ExchangeCoordinator coordinator;

    final BookItems books = mock(BookItems.class);
    final DustItems dusts = mock(DustItems.class);
    final ScrollItems scrolls = mock(ScrollItems.class);
    final ScramblerItems scramblers = mock(ScramblerItems.class);
    final Messages messages = mock(Messages.class, call -> call.getMethod().getReturnType() == Component.class
        ? Component.text(String.valueOf(call.getArguments().length > 1 ? call.getArgument(1) : ""))
        : Answers.RETURNS_DEFAULTS.answer(call));

    final DustApply<ItemStack> dustApply;
    final MysteryDustOpen<ItemStack> dustOpen;
    final LostBookOpen<ItemStack> lostBookOpen;
    final ScrollApply<ItemStack> scrollApply;
    final ScramblerApply<ItemStack> scramblerApply;
    final ShopPurchase<ItemStack> purchase;
    final ScramblerShow scramblerShow;

    Rig() {
        board.economy.balances.put(Board.STEVE, new BigDecimal("100"));
        Detected<EconomyProvider> detected =
            new Detected<>(new HookStatus("Vault", HookState.ON, "1.7.3", null), board.economy);
        coordinator = new ExchangeCoordinator(new Currencies(board.bars, () -> detected), threads, reviews,
            () -> standby, (source, error) -> errors.add(source));
        bukkit.post = events::post;
        readers();
        RandomGenerator draws = new RandomGenerator() {
            @Override
            public long nextLong() {
                return random.nextLong();
            }

            @Override
            public int nextInt(int bound) {
                return random.nextInt(bound);
            }
        };
        dustApply = new DustApply<>((item, book) -> Stacks.held(Stacks.book(book) + "*" + item.getAmount()),
            coordinator::run, guard, tell(DustNotice::key, DustNotice::done), this::error);
        dustOpen = new MysteryDustOpen<>(() -> dustSettings, dust -> Stacks.held(Stacks.dust(dust) + "*1"),
            coordinator::run, guard, draws, tell(DustNotice::key, DustNotice::done), this::error);
        lostBookOpen = new LostBookOpen<>(() -> categories, () -> enchantments, Rig::book, coordinator::run, guard,
            draws, tell(LostBookNotice::key, LostBookNotice::opened), this::error);
        BiFunction<UUID, ScrollNotice, CompletableFuture<?>> tellScroll = tell(ScrollNotice::key, ScrollNotice::done);
        scrollApply = new ScrollApply<>(() -> scrollSettings,
            id -> enchantments.find(id).filter(definition -> definition.enabled()).isPresent(), draws,
            Rig::changed, Rig::book, coordinator::run, guard, tellScroll, this::error);
        scramblerShow = new ScramblerShow(() -> scramblerSettings, draws, online -> { },
            online -> bukkit.screen(area(online.getUniqueId())).top() == Board.Top.OWN,
            (online, reel) -> scramblerMenu.accept(online, reel));
        BiFunction<UUID, ScramblerNotice, CompletableFuture<?>> tellScrambler = (player, notice) ->
            threads.later(ThreadTag.entity(player), () -> {
                told.add(new Told(player, notice.key(), notice.done()));
                scramblerShow.show(bukkit.player(area(player)), notice);
                return true;
            });
        scramblerApply = new ScramblerApply<>(() -> categories, () -> enchantments, draws,
            (item, book) -> Stacks.held(Stacks.book(book) + "*" + item.getAmount()), coordinator::run, guard,
            tellScrambler, this::error);
        purchase = new ShopPurchase<>(() -> categories, () -> enchantments, Rig::book, coordinator::run, guard, draws,
            tell(ShopNotice::key, ShopNotice::bought), this::error);
        events.add(new HandOpenListener<>(Stacks::lostBook, () -> standby,
            (player, slot, held, category) -> lostBookOpen.open(holder(player), slot, held, category)));
        events.add(new DustListener(dusts, books, () -> standby,
            (player, slot, clicked, cursor, dust, book, plan) ->
                dustApply.apply(holder(player), slot, clicked, cursor, dust, book, plan)));
        events.add(new HandOpenListener<>(item -> Stacks.dust(item).filter(dust -> dust.kind() == Dust.Kind.MYSTERY),
            () -> standby, (player, slot, held, dust) -> dustOpen.open(holder(player), slot, held, dust)));
        events.add(new ScrollListener(scrolls, books, dusts, Stacks::token, item -> !Stacks.token(item)
            && !Stacks.material(item).equals("dirt"), () -> standby, scrollApply::plan,
            (player, slot, clicked, cursor, plan) -> scrollApply.apply(holder(player), slot, clicked, cursor, plan),
            player -> tellScroll.apply(player.getUniqueId(), ScrollNotice.busy())));
        events.add(new ScramblerListener(scramblers, books, dusts, scrolls, Stacks::token, () -> standby,
            scramblerApply::plan, (player, slot, clicked, cursor, plan) -> scramblerApply.apply(holder(player), slot,
                clicked, cursor, plan),
            player -> tellScrambler.apply(player.getUniqueId(), ScramblerNotice.busy())));
        events.add(new BookListener(books, messages, () -> standby, Stacks::token));
        events.add(new TokenUseListener(Stacks::token, () -> standby, (location, task) -> nextTick.add(task)));
    }

    /**
     * What a press did.
     *
     * @param cancelled whether a listener cancelled it, so that the server carried out nothing
     * @param before the board before the press
     * @param glintwork the board once the listeners ran and every exchange they started ended, before the server
     *     carried out the press
     * @param after the board once the server carried out the press, when no listener cancelled it
     */
    record Pressed(boolean cancelled, Ledger.Snapshot before, Ledger.Snapshot glintwork, Ledger.Snapshot after) {
    }

    /**
     * Has the player of {@code who} make {@code press} on the raw slot {@code raw} of the screen they have open: the
     * listeners get the event, every exchange it started runs to its end, and then the server carries out the press
     * unless a listener cancelled it.
     *
     * @param drags the raw slots a drag goes over
     */
    Pressed press(Board.Area who, Press press, int raw, List<Integer> drags) {
        bukkit.mode(who, press.creative() ? GameMode.CREATIVE : GameMode.SURVIVAL);
        Board.View screen = bukkit.screen(who);
        Ledger.Snapshot before = board.snapshot();
        boolean cancelled;
        Runnable server;
        if (press.kind() == Press.Kind.DRAG_EVEN || press.kind() == Press.Kind.DRAG_ONE) {
            boolean oneEach = press.kind() == Press.Kind.DRAG_ONE;
            Board.Drag drag = board.drag(screen, drags, oneEach);
            cancelled = events.post(bukkit.drag(who, oneEach, drag)).isCancelled();
            server = () -> board.perform(screen, drag);
        } else {
            int at = press.kind() == Press.Kind.OUTSIDE ? Board.OUTSIDE : raw;
            cancelled = events.post(bukkit.click(who, press.click(), at, press.hotbar())).isCancelled();
            server = () -> board.perform(screen, press.click(), at, press.hotbar(), press.creative());
        }
        threads.drain();
        Ledger.Snapshot glintwork = board.snapshot();
        if (!cancelled) {
            server.run();
        }
        return new Pressed(cancelled, before, glintwork, board.snapshot());
    }

    /**
     * Has the player of {@code who} make {@code press} on the raw slot {@code raw} and the server carry it out
     * unless a listener cancelled it, with no exchange step run.
     *
     * @return whether a listener cancelled the press
     */
    boolean act(Board.Area who, Press press, int raw) {
        bukkit.mode(who, press.creative() ? GameMode.CREATIVE : GameMode.SURVIVAL);
        Board.View screen = bukkit.screen(who);
        int at = press.kind() == Press.Kind.OUTSIDE ? Board.OUTSIDE : raw;
        boolean cancelled = events.post(bukkit.click(who, press.click(), at, press.hotbar())).isCancelled();
        if (!cancelled) {
            board.perform(screen, press.click(), at, press.hotbar(), press.creative());
        }
        return cancelled;
    }

    /** The categories {@code rare}, which costs {@code cost} money, and {@code common}, which costs 20 levels. */
    static Categories categories(int cost) {
        return ShopFixtures.categories("categories:\n"
            + ShopFixtures.entry("rare", cost, "money", "{min: 35, max: 70}", "{min: 10, max: 25}", "{min: 2, max: 3}")
            + ShopFixtures.entry("common", 20, "xp_levels", "{min: 40, max: 90}", "{min: 0, max: 10}",
                "{min: 1, max: 1}"));
    }

    /** Who acts, over the inventory of the player as the plugin reads it. */
    static LostBookOpen.Holder<ItemStack> holder(Player player) {
        return new LostBookOpen.Holder<>(player.getUniqueId(), player.getName(), new BukkitSlots(player));
    }

    /** The area of the player {@code id}. */
    static Board.Area area(UUID id) {
        return id.equals(Board.STEVE) ? Board.Area.STEVE : Board.Area.ALEX;
    }

    /** The last notice told to Steve. */
    Optional<Told> last() {
        synchronized (told) {
            return told.stream().filter(notice -> notice.player().equals(Board.STEVE)).reduce((one, two) -> two);
        }
    }

    private static ItemStack book(Book book) {
        return Stacks.held(Stacks.book(book) + "*1");
    }

    private void error(String source, Throwable failure) {
        errors.add(source);
    }

    /** Tells a player a notice on the thread of the player on a later tick, and writes it down once told. */
    <N> BiFunction<UUID, N, CompletableFuture<?>> tell(java.util.function.Function<N, String> key,
                                                                java.util.function.Predicate<N> done) {
        return (player, notice) -> threads.later(ThreadTag.entity(player),
            () -> told.add(new Told(player, key.apply(notice), done.test(notice))));
    }

    private static @Nullable ItemStack changed(ItemStack stack, ScrollApply.Plan plan) {
        String material = Stacks.material(stack);
        ItemState next = plan.next();
        if (next == null) {
            return null;
        }
        boolean arranged = plan.scroll() == so.alaz.glintwork.item.Scroll.TRANSMOG || Stacks.arranged(stack);
        return Stacks.held(Stacks.gear(material, next, arranged) + "*" + stack.getAmount());
    }

    private void readers() {
        when(books.read(any())).thenAnswer(call -> Stacks.book(call.<ItemStack>getArgument(0)));
        when(books.name(anyString())).thenAnswer(call -> Component.text(call.<String>getArgument(0)));
        when(books.apply(any(Book.class), anyInt(), any(ItemStack.class), any(), anyBoolean())).thenAnswer(call -> {
            Book book = call.getArgument(0);
            ItemStack target = call.getArgument(2);
            BookApply.Plan plan = BookApply.plan(book, call.getArgument(1), Stacks.state(target), target.getAmount(),
                Verdict.ALLOWED, call.getArgument(4), bookSettings, () -> roll);
            ItemState next = plan.next();
            ItemStack item = next == null ? null
                : Stacks.held(Stacks.gear(Stacks.material(target), next, false) + "*" + target.getAmount());
            return new BookItems.Applied(plan, item);
        });
        when(dusts.read(any())).thenAnswer(call -> Stacks.dust(call.<ItemStack>getArgument(0)));
        when(scrolls.read(any())).thenAnswer(call -> Stacks.scroll(call.<ItemStack>getArgument(0)));
        when(scrolls.state(any())).thenAnswer(call -> Stacks.state(call.getArgument(0)));
        when(scrolls.arranged(any())).thenAnswer(call -> Stacks.arranged(call.getArgument(0)));
        when(scramblers.is(any())).thenAnswer(call -> Stacks.scrambler(call.<ItemStack>getArgument(0)));
        when(scramblers.marked(any())).thenAnswer(call -> {
            ItemState state = Stacks.state(call.getArgument(0));
            return !state.enchants().isEmpty() || state.whiteScroll();
        });
    }
}
