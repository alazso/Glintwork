package so.alaz.glintwork.hook;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.io.IOException;
import java.io.InputStream;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.time.InstantSource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.logging.Handler;
import java.util.logging.LogRecord;
import java.util.logging.Logger;
import java.util.random.RandomGenerator;
import net.kyori.adventure.text.Component;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.event.Listener;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import org.mockito.Answers;
import so.alaz.glintwork.ce.CeAliases;
import so.alaz.glintwork.ce.CeItemFormat;
import so.alaz.glintwork.ce.CeLore;
import so.alaz.glintwork.config.BlacksmithSettings;
import so.alaz.glintwork.config.BookSettings;
import so.alaz.glintwork.config.DustSettings;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.config.InfoSettings;
import so.alaz.glintwork.config.ProtectionCrystalSettings;
import so.alaz.glintwork.config.ScramblerSettings;
import so.alaz.glintwork.config.ScrollSettings;
import so.alaz.glintwork.config.ShopSettings;
import so.alaz.glintwork.config.TinkererFile;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.DefinitionFile;
import so.alaz.glintwork.definition.DefinitionLoader;
import so.alaz.glintwork.definition.DefinitionParser;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.MaterialSource;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.editor.DefinitionEdits;
import so.alaz.glintwork.enchanter.BlacksmithForge;
import so.alaz.glintwork.enchanter.BlacksmithNotice;
import so.alaz.glintwork.enchanter.BlacksmithPlan;
import so.alaz.glintwork.enchanter.DustApply;
import so.alaz.glintwork.enchanter.DustNotice;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.KitClaim;
import so.alaz.glintwork.enchanter.LostBookNotice;
import so.alaz.glintwork.enchanter.LostBookOpen;
import so.alaz.glintwork.enchanter.MysteryDustOpen;
import so.alaz.glintwork.enchanter.ProtectionCrystalApply;
import so.alaz.glintwork.enchanter.ProtectionCrystalNotice;
import so.alaz.glintwork.enchanter.PurchaseGuard;
import so.alaz.glintwork.enchanter.ScramblerApply;
import so.alaz.glintwork.enchanter.ScramblerNotice;
import so.alaz.glintwork.enchanter.ScramblerReel;
import so.alaz.glintwork.enchanter.ScrollApply;
import so.alaz.glintwork.enchanter.ScrollNotice;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.enchanter.ShopItemPurchase;
import so.alaz.glintwork.enchanter.ShopNotice;
import so.alaz.glintwork.enchanter.ShopOffer;
import so.alaz.glintwork.enchanter.ShopOffers;
import so.alaz.glintwork.enchanter.ShopPurchase;
import so.alaz.glintwork.enchanter.SlotCrystalApply;
import so.alaz.glintwork.enchanter.SlotCrystalNotice;
import so.alaz.glintwork.enchanter.TinkererNotice;
import so.alaz.glintwork.enchanter.TinkererPayout;
import so.alaz.glintwork.enchanter.TinkererSale;
import so.alaz.glintwork.enchanter.XpBottleRedeem;
import so.alaz.glintwork.engine.ShippedTypes;
import so.alaz.glintwork.gui.BlacksmithKind;
import so.alaz.glintwork.gui.BlacksmithListener;
import so.alaz.glintwork.gui.BlacksmithMenu;
import so.alaz.glintwork.gui.DefinitionEditKind;
import so.alaz.glintwork.gui.DefinitionEditMenu;
import so.alaz.glintwork.gui.DefinitionFileKind;
import so.alaz.glintwork.gui.DefinitionFileMenu;
import so.alaz.glintwork.gui.DefinitionsKind;
import so.alaz.glintwork.gui.DefinitionsMenu;
import so.alaz.glintwork.gui.InfoFile;
import so.alaz.glintwork.gui.InfoKind;
import so.alaz.glintwork.gui.InfoLayouts;
import so.alaz.glintwork.gui.InfoMenu;
import so.alaz.glintwork.gui.KitPreviewKind;
import so.alaz.glintwork.gui.KitPreviewMenu;
import so.alaz.glintwork.gui.KitsFile;
import so.alaz.glintwork.gui.KitsKind;
import so.alaz.glintwork.gui.KitsLayouts;
import so.alaz.glintwork.gui.KitsMenu;
import so.alaz.glintwork.gui.ScramblerShow;
import so.alaz.glintwork.gui.ShopFile;
import so.alaz.glintwork.gui.ShopItemsKind;
import so.alaz.glintwork.gui.ShopItemsMenu;
import so.alaz.glintwork.gui.ShopKind;
import so.alaz.glintwork.gui.ShopMenu;
import so.alaz.glintwork.gui.TinkererKind;
import so.alaz.glintwork.gui.TinkererMenu;
import so.alaz.glintwork.info.Cooldown;
import so.alaz.glintwork.info.HeldText;
import so.alaz.glintwork.info.InfoText;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.BookApply;
import so.alaz.glintwork.item.BookInfoListener;
import so.alaz.glintwork.item.BookItems;
import so.alaz.glintwork.item.BookListener;
import so.alaz.glintwork.item.Dust;
import so.alaz.glintwork.item.DustItems;
import so.alaz.glintwork.item.DustListener;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.glintwork.item.HandOpenListener;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.ProtectionCrystalData;
import so.alaz.glintwork.item.ProtectionCrystalDeathListener;
import so.alaz.glintwork.item.ProtectionCrystalItems;
import so.alaz.glintwork.item.ProtectionCrystalListener;
import so.alaz.glintwork.item.ScramblerItems;
import so.alaz.glintwork.item.ScramblerListener;
import so.alaz.glintwork.item.ScrollItems;
import so.alaz.glintwork.item.ScrollListener;
import so.alaz.glintwork.item.SlotCrystalData;
import so.alaz.glintwork.item.SlotCrystalItems;
import so.alaz.glintwork.item.SlotCrystalListener;
import so.alaz.glintwork.item.TokenUseListener;
import so.alaz.glintwork.item.Verdict;
import so.alaz.glintwork.item.XpBottleData;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.gui.BedrockPlayers;
import so.alaz.taffy.gui.MenuLayout;
import so.alaz.taffy.gui.Menus;
import so.alaz.taffy.gui.PromptMode;
import so.alaz.taffy.gui.Prompts;
import so.alaz.taffy.gui.Route;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.EconomyProvider;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;
import so.alaz.taffy.platform.EntityThread;
import so.alaz.taffy.platform.Messages;
import so.alaz.taffy.platform.ThreadTag;

/**
 * Glintwork wired over a {@link Board} as the plugin wires it: the exchanges over {@link BukkitSlots} of the
 * stand-in players of {@link BukkitBoard}, the guard of the exchange in flight, the planning code, the real
 * listeners in the order the plugin registers them over one token predicate, and {@link ScramblerShow} after the
 * notice of a scrambler. The tinkerer, the blacksmith, the info menu and the page of items for sale join once
 * {@link #menus} is given the menus, their listeners at the places the plugin registers them. The readers of the
 * tokens answer from the names of the items, as {@link Stacks} reads them, and the items an exchange makes are
 * {@link HeldStack}s. Every exchange runs on {@link SteppedThreads}: in its stepped mode nothing in an exchange
 * happens until the test steps it, and in an inline mode a step on a thread the caller owns runs at once. A notice
 * is always held, as the plugin hands it to the next tick.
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
    volatile DefinitionLoader.Result definitionLoad = definitionLoad();
    /** The editor of the enchantment files; its folder holds no file until a test gives it one. */
    volatile DefinitionEdits definitionEdits = definitionEdits(
        Path.of(System.getProperty("java.io.tmpdir"), "glintwork-rig-no-enchantments"),
        Path.of(System.getProperty("java.io.tmpdir"), "glintwork-rig-no-backups"));
    /** Runs the reads and the writes of the editor of the enchantment files. */
    volatile Executor definitionFiles = Runnable::run;
    volatile Set<String> groupsOnDisk = GROUPS.ids();
    volatile Set<String> categoriesOnDisk = Set.of();
    /** The names of the players a save of the editor ran the reload for. */
    final List<String> definitionReloads = Collections.synchronizedList(new ArrayList<>());
    /** What the editor of the enchantment files told the console. */
    final List<String> definitionLog = Collections.synchronizedList(new ArrayList<>());
    volatile ScrollSettings scrollSettings = ScrollSettings.DEFAULTS;
    volatile DustSettings dustSettings = DustSettings.DEFAULTS;
    volatile BookSettings bookSettings = BookSettings.DEFAULTS;
    volatile RandomGenerator random = ShopFixtures.highest();
    volatile double roll;
    volatile ScramblerSettings scramblerSettings = ScramblerSettings.DEFAULTS;
    volatile BiConsumer<Player, ScramblerReel> scramblerMenu = (player, reel) -> { };
    volatile EnchantSettings enchantSettings = EnchantSettings.DEFAULTS;
    volatile ProtectionCrystalSettings protectionSettings = ProtectionCrystalSettings.DEFAULTS;
    volatile BlacksmithSettings blacksmithSettings = BlacksmithSettings.DEFAULTS;
    volatile InfoSettings infoSettings = InfoSettings.DEFAULTS;
    /** The time the gate of the details an entry of the info menu puts in chat reads. */
    volatile Instant infoClock = Instant.EPOCH;
    /** The items, as {@link Stacks#text} names them, the info menu copied to show, in the order it copied them. */
    final List<String> infoCopies = Collections.synchronizedList(new ArrayList<>());
    volatile ShopSettings shopSettings = ShopSettings.DEFAULTS;
    volatile TinkererFile tinkererFile = tinkererFile();
    volatile InfoFile infoFile = infoFile(GROUPS.ids());
    /** The kits in effect, by id, which a reload replaces as a whole. */
    volatile Map<String, Kit> kits = Map.of();
    volatile boolean kitsEnabled = true;
    /** Whether {@code menus/kits.yml} read without a mistake, which lets the kit menu open. */
    volatile boolean kitsOpen = true;
    final KitRig.Store kitStore = new KitRig.Store();
    final List<KitClaim.Claimed> kitClaims = Collections.synchronizedList(new ArrayList<>());
    /** The materials of the item entries whose copy the preview of a kit asked for with a glint. */
    final Set<String> kitGlints = ConcurrentHashMap.newKeySet();
    volatile BiConsumer<Player, TinkererNotice> tinkererAfter = (player, notice) -> { };
    volatile BiConsumer<Player, BlacksmithNotice> blacksmithAfter = (player, notice) -> { };
    final ReviewList reviews = new ReviewList(List.of(), line -> { }, line -> { },
        () -> Instant.parse("2026-03-04T05:06:07Z"), () -> "REF" + System.nanoTime());
    final ExchangeCoordinator coordinator;

    final BookItems books = mock(BookItems.class);
    final DustItems dusts = mock(DustItems.class);
    final ScrollItems scrolls = mock(ScrollItems.class);
    final ScramblerItems scramblers = mock(ScramblerItems.class);
    final SlotCrystalItems crystals = mock(SlotCrystalItems.class);
    final ProtectionCrystalItems protectionCrystals = mock(ProtectionCrystalItems.class);
    final Messages messages = mock(Messages.class, call -> call.getMethod().getReturnType() == Component.class
        ? Component.text(String.valueOf(call.getArguments().length > 1 ? call.getArgument(1) : ""))
        : Answers.RETURNS_DEFAULTS.answer(call));

    final DustApply<ItemStack> dustApply;
    final MysteryDustOpen<ItemStack> dustOpen;
    final LostBookOpen<ItemStack> lostBookOpen;
    final ScrollApply<ItemStack> scrollApply;
    final ScramblerApply<ItemStack> scramblerApply;
    final ShopPurchase<ItemStack> purchase;
    final ShopItemPurchase<ItemStack> itemPurchase;
    final ScramblerShow scramblerShow;
    final Eligibility eligibility;
    final XpBottleRedeem<ItemStack> redeem;
    final TinkererSale<ItemStack> sale;
    final SlotCrystalApply<ItemStack> crystalApply;
    final ProtectionCrystalApply<ItemStack> protectionApply;
    final BlacksmithForge<ItemStack> forge;
    private final BiFunction<UUID, TinkererNotice, CompletableFuture<?>> tellTinkerer;
    private final BiFunction<UUID, BlacksmithNotice, CompletableFuture<?>> tellBlacksmith;
    private final Listener scrollListener;
    private final Listener bookListener;

    /**
     * The tinkerer, the blacksmith, the info menu and the page of items for sale as {@link #menus} registers them,
     * and what the shop opens.
     *
     * @param features the menus the shop opens from its buttons
     * @param info opens the info menu
     * @param items what the buttons of the shop for items other than books need
     */
    record MenuParts(TinkererMenu tinkerer, BlacksmithMenu blacksmith, InfoMenu infoMenu, ShopItemsMenu shopItems,
                     Map<String, ShopMenu.Feature> features, BiConsumer<Player, Route> info, ShopMenu.Items items,
                     KitsMenu kits) {
    }

    /** The layout of the kit menu and of the preview of a kit, as the jar ships it. */
    static final KitsFile KITS_FILE = kitsFile();

    /** The layout file of the shop the page of items for sale reads: its filler and the item of a lost book. */
    static final ShopFile SHOP_FILE = new ShopFile(3, "gray_stained_glass_pane", "barrier", List.of(), List.of());

    /** The format of CrazyEnchantments the readers of crystals and bottles read besides the one of Glintwork. */
    private static final CeItemFormat CE = new CeItemFormat(CeAliases.load(), () -> false,
        CeLore.of(CeAliases.load()));
    private static final SlotCrystalData SLOT_CRYSTALS = new SlotCrystalData(CE);
    private static final ProtectionCrystalData PROTECTION_CRYSTALS = new ProtectionCrystalData(CE);
    private static final XpBottleData BOTTLES = new XpBottleData(CE);

    /** The item groups of the rig: {@code sword}, which holds the gear material {@code sword}. */
    static final ItemGroups GROUPS = groups();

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
            coordinator::run, guard, draws, tell(DustNotice::key, DustNotice::done), this::error,
            () -> bookSettings.chances());
        lostBookOpen = new LostBookOpen<>(() -> categories, () -> enchantments, Rig::book, coordinator::run, guard,
            draws, tell(LostBookNotice::key, LostBookNotice::opened), this::error, () -> bookSettings.chances());
        BiFunction<UUID, ScrollNotice, CompletableFuture<?>> tellScroll = tell(ScrollNotice::key, ScrollNotice::done);
        scrollApply = new ScrollApply<>(() -> scrollSettings,
            id -> enchantments.find(id).filter(definition -> definition.enabled()).isPresent(), draws,
            Rig::changed, Rig::book, coordinator::run, guard, tellScroll, this::error,
            () -> bookSettings.chances());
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
            tellScrambler, this::error, () -> bookSettings.chances());
        purchase = new ShopPurchase<>(() -> categories, () -> enchantments, Rig::book, coordinator::run, guard, draws,
            tell(ShopNotice::key, ShopNotice::bought), this::error, () -> bookSettings.chances());
        itemPurchase = new ShopItemPurchase<>(this::offers, Rig::item, coordinator::run, guard,
            tell(ShopNotice::key, ShopNotice::bought), this::error);
        eligibility = new Eligibility(() -> enchantments, () -> GROUPS, () -> enchantSettings, line -> { });
        Predicate<@Nullable ItemStack> token = Stacks::token;
        Predicate<ItemStack> enchantable = item -> !token.test(item) && !Stacks.material(item).equals("dirt");
        Predicate<@Nullable ItemStack> other = item -> Stacks.book(item).isPresent() || Stacks.dust(item).isPresent()
            || Stacks.scroll(item).isPresent() || Stacks.scrambler(item);
        tellTinkerer = (player, notice) -> threads.later(ThreadTag.entity(player), () -> {
            told.add(new Told(player, notice.key(), notice.done()));
            tinkererAfter.accept(bukkit.player(area(player)), notice);
            return true;
        });
        tellBlacksmith = (player, notice) -> threads.later(ThreadTag.entity(player), () -> {
            told.add(new Told(player, notice.key(), notice.done()));
            blacksmithAfter.accept(bukkit.player(area(player)), notice);
            return true;
        });
        redeem = new XpBottleRedeem<>(coordinator::run, guard, tellTinkerer, this::error);
        sale = new TinkererSale<>(this::tinkererRates, points -> Stacks.held(Stacks.bottle(points) + "*1"),
            (dust, count) -> Stacks.held(Stacks.dust(dust) + "*" + count), coordinator::run, guard, tellTinkerer,
            this::error);
        BiFunction<UUID, SlotCrystalNotice, CompletableFuture<?>> tellCrystal =
            tell(SlotCrystalNotice::key, SlotCrystalNotice::done);
        crystalApply = new SlotCrystalApply<>(eligibility::slots, Rig::changed, coordinator::run, guard, tellCrystal,
            this::error);
        BiFunction<UUID, ProtectionCrystalNotice, CompletableFuture<?>> tellProtection =
            tell(ProtectionCrystalNotice::key, ProtectionCrystalNotice::done);
        protectionApply = new ProtectionCrystalApply<>(() -> protectionSettings, draws, Rig::changed,
            coordinator::run, guard, tellProtection, this::error);
        forge = new BlacksmithForge<>(Rig::piece, Rig::result, eligibility, () -> enchantments,
            () -> blacksmithSettings, () -> bookSettings.upgrade(), coordinator::run, guard, tellBlacksmith,
            this::error, () -> bookSettings.chances());
        events.add(new HandOpenListener<>(Stacks::lostBook, () -> standby,
            (player, slot, held, category) -> lostBookOpen.open(holder(player), slot, held, category)));
        events.add(new DustListener(dusts, books, () -> standby,
            (player, slot, clicked, cursor, dust, book, plan) ->
                dustApply.apply(holder(player), slot, clicked, cursor, dust, book, plan)));
        events.add(new HandOpenListener<>(item -> Stacks.dust(item).filter(dust -> dust.kind() == Dust.Kind.MYSTERY),
            () -> standby, (player, slot, held, dust) -> dustOpen.open(holder(player), slot, held, dust)));
        events.add(new HandOpenListener<>(Rig::bottle, () -> standby,
            (player, slot, held, points) -> redeem.open(holder(player), slot, held, points)));
        scrollListener = new ScrollListener(scrolls, books, dusts, token, enchantable, () -> standby,
            scrollApply::plan,
            (player, slot, clicked, cursor, plan) -> scrollApply.apply(holder(player), slot, clicked, cursor, plan),
            player -> tellScroll.apply(player.getUniqueId(), ScrollNotice.busy()));
        events.add(scrollListener);
        events.add(new ScramblerListener(scramblers, books, dusts, scrolls, token, () -> standby,
            scramblerApply::plan, (player, slot, clicked, cursor, plan) -> scramblerApply.apply(holder(player), slot,
                clicked, cursor, plan),
            player -> tellScrambler.apply(player.getUniqueId(), ScramblerNotice.busy())));
        events.add(new SlotCrystalListener(crystals, other, books, token, enchantable, () -> standby,
            crystalApply::plan,
            (player, slot, clicked, cursor, plan) -> crystalApply.apply(holder(player), slot, clicked, cursor, plan),
            player -> tellCrystal.apply(player.getUniqueId(), SlotCrystalNotice.busy())));
        events.add(new ProtectionCrystalListener(protectionCrystals, item -> Stacks.book(item).isPresent(), other,
            token, enchantable, () -> standby, protectionApply::plan, (player, slot, clicked, cursor, plan) ->
                protectionApply.apply(holder(player), slot, clicked, cursor, plan),
            player -> tellProtection.apply(player.getUniqueId(), ProtectionCrystalNotice.busy())));
        events.add(new ProtectionCrystalDeathListener(protectionCrystals, () -> protectionSettings, () -> standby));
        bookListener = new BookListener(books, messages, () -> standby, token);
        events.add(bookListener);
        events.add(new BookInfoListener(Stacks::book, id -> enchantments.find(id),
            () -> infoSettings.bookRightClick(), () -> standby, InfoMenu.PERMISSION, new InfoText(messages),
            new Cooldown(InstantSource.fixed(Instant.EPOCH), Duration.ofSeconds(1))));
        events.add(new TokenUseListener(token, token::test, () -> standby, (location, task) -> nextTick.add(task)));
    }

    /** The items for sale besides books, as the categories, the enchantments and the shop settings now say. */
    ShopOffers offers() {
        return ShopOffers.of(categories, enchantments, shopSettings, bookSettings.chances());
    }

    /**
     * The rates of the tinkerer in effect: those of the file, with mystery dust handed
     * out while books have percents.
     */
    TinkererFile tinkererRates() {
        return tinkererFile.withDust(bookSettings.chances());
    }

    /** The name of the item {@code offer} sells. */
    static String itemName(ShopOffer offer) {
        return switch (offer.item()) {
            case LOST_BOOK -> "lost_" + offer.category();
            case SUCCESS_DUST -> Stacks.dust(new Dust(Dust.Kind.SUCCESS, offer.percent()));
            case DESTROY_DUST -> Stacks.dust(new Dust(Dust.Kind.DESTROY, offer.percent()));
            case MYSTERY_DUST -> Stacks.dust(new Dust(Dust.Kind.MYSTERY, offer.percent()));
            case WHITE_SCROLL -> "scroll_white";
            case BLACK_SCROLL -> "scroll_black";
            case TRANSMOG_SCROLL -> "scroll_transmog";
            case SLOT_CRYSTAL -> "slot_crystal";
            case PROTECTION_CRYSTAL -> "protection_crystal";
            case SCRAMBLER -> "scrambler";
        };
    }

    /** One item {@code offer} sells, as an inventory holds it. */
    static ItemStack item(ShopOffer offer) {
        return Stacks.held(itemName(offer) + "*1");
    }

    /**
     * Registers the tinkerer, the blacksmith, the info menu and the page of items for sale with {@code menus}, adds
     * the listeners of the tinkerer and the blacksmith at the places the plugin registers them, and has the notices
     * of the tinkerer and the blacksmith reach their menus as the plugin does. The blacksmith plays a sound for a
     * combination that went through before it updates its menu, and {@code org.bukkit.Sound} needs a running
     * server: such a notice is written down in {@link Events#needsServer} as {@code BlacksmithMenu.after}, and its
     * menu is not updated.
     *
     * @param messages the messages of the menus
     */
    MenuParts menus(Menus menus, Messages messages) {
        TinkererMenu tinkerer = new TinkererMenu(menus, this::tinkererRates, Rig::payout, sale, Rig::holder, messages,
            tellTinkerer, () -> standby);
        menus.register(tinkerer);
        events.addBefore(scrollListener, tinkerer);
        tinkererAfter = (online, notice) -> {
            tinkerer.told(online, notice);
            menus.session(online.getUniqueId()).ifPresent(menus::rerenderLater);
        };
        BlacksmithMenu blacksmith = new BlacksmithMenu(menus, () -> standby, messages, forge, tellBlacksmith,
            this::error);
        menus.register(blacksmith);
        events.addBefore(bookListener, new BlacksmithListener(menus, blacksmith));
        blacksmithAfter = (online, notice) -> {
            try {
                BlacksmithMenu.after(menus, online, notice);
            } catch (NoClassDefFoundError | ExceptionInInitializerError needsServer) {
                events.needsServer.add("BlacksmithMenu.after");
            }
        };
        InfoMenu info = new InfoMenu(menus, new Prompts(menus, PromptMode.ANVIL, BedrockPlayers.NONE,
            (task, delay) -> nextTick.add(task)), () -> enchantments, () -> GROUPS, () -> categories, () -> infoFile,
            new InfoText(messages), new InfoMenu.Parts(Rig::piece, this::infoCopy, eligibility,
                () -> bookSettings, () -> infoSettings.openOnHeldItem(), () -> standby,
                (player, task) -> nextTick.add(task), new Cooldown(() -> infoClock, Duration.ofSeconds(1)),
                new HeldText(messages, new InfoText(messages))));
        menus.register(info);
        menus.register(new DefinitionsMenu(menus, () -> definitionLoad, new InfoText(messages)));
        EntityThread inline = new EntityThread() {
            @Override
            public <T> CompletableFuture<T> call(UUID player, Function<Player, T> task) {
                return CompletableFuture.completedFuture(task.apply(bukkit.player(area(player))));
            }
        };
        DefinitionEditMenu editor = new DefinitionEditMenu(menus, new DefinitionEditMenu.Parts(
            () -> definitionEdits, task -> definitionFiles.execute(task), inline, () -> GROUPS, () -> categories,
            () -> groupsOnDisk, () -> categoriesOnDisk, new InfoText(messages), messages,
            player -> definitionReloads.add(player.getName()), definitionLogger()));
        menus.register(editor);
        menus.register(new DefinitionFileMenu(() -> definitionLoad, () -> GROUPS, () -> categories,
            new InfoText(messages), editor));
        ShopItemsMenu shopItems = new ShopItemsMenu(menus, this::offers, () -> categories,
            offer -> Stacks.stack(itemName(offer) + "*1"), itemPurchase, BukkitSlots::new, () -> SHOP_FILE, messages,
            () -> standby);
        menus.register(shopItems);
        KitClaim<ItemStack> kitClaim = new KitClaim<>(() -> kits, kitStore, KitRig.CLOCK, () -> enchantments,
            (item, levels) -> KitRig.stacks(item, levels).map(texts -> texts.stream().map(Stacks::held).toList()),
            random, () -> standby, () -> kitsEnabled, coordinator::run, guard, tell(ShopNotice::key,
                ShopNotice::bought), kitClaims::add, this::error);
        Function<Player, KitClaim.Receiver<ItemStack>> receivers = player -> new KitClaim.Receiver<>(
            player.getUniqueId(), player.getName(), new BukkitSlots(player), player::hasPermission, () -> false);
        KitsMenu kitsMenu = new KitsMenu(menus, () -> kits, kitClaim, receivers, new KitsMenu.Parts(() -> standby,
            () -> kitsEnabled, () -> kitsOpen, messages, (icon, glow, name) -> Optional.empty()));
        menus.register(kitsMenu);
        menus.register(new KitPreviewMenu(menus, () -> kits, kitClaim, receivers, () -> enchantments,
            (item, glint) -> {
                if (glint) {
                    kitGlints.add(item.material());
                }
                return Optional.of(Stacks.stack(item.material() + "*1"));
            }, messages));
        return new MenuParts(tinkerer, blacksmith, info, shopItems, Map.of(
            BlacksmithKind.MENU, new ShopMenu.Feature(BlacksmithMenu.PERMISSION, blacksmith::open),
            ShopKind.TINKERER, new ShopMenu.Feature(TinkererMenu.PERMISSION, tinkerer::open)), info::open,
            new ShopMenu.Items(this::offers, itemPurchase, shopItems::open, BukkitSlots::new), kitsMenu);
    }

    /**
     * The layouts of the tinkerer, the blacksmith, the info menu, the page of items for sale, the kit menu, the
     * preview of a kit, the browser of the enchantment files, the page of a file and its editor, by kind.
     */
    Map<String, MenuLayout> layouts() {
        return Map.of(TinkererKind.MENU, TinkererMenu.layout(), InfoKind.MENU, InfoLayouts.layout(infoFile),
            BlacksmithKind.MENU, BlacksmithMenu.layout(), ShopItemsKind.MENU, ShopItemsMenu.layout(SHOP_FILE),
            KitsKind.MENU, KitsLayouts.list(KITS_FILE), KitPreviewKind.MENU, KitsLayouts.preview(KITS_FILE),
            DefinitionsKind.MENU, DefinitionsMenu.layout(), DefinitionFileKind.MENU, DefinitionFileMenu.layout(),
            DefinitionEditKind.MENU, DefinitionEditMenu.layout());
    }

    /** An editor of the enchantment files of {@code folder}, over the item groups and categories of the rig. */
    DefinitionEdits definitionEdits(Path folder, Path backups) {
        DefinitionParser parser = new DefinitionParser(ShippedTypes.of(GROUPS.ids()),
            () -> Vocabulary.of(GROUPS, categories));
        return new DefinitionEdits(folder, backups, parser::parse);
    }

    private Logger definitionLogger() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        logger.addHandler(new Handler() {
            @Override
            public void publish(LogRecord record) {
                definitionLog.add(record.getMessage());
            }

            @Override
            public void flush() {
            }

            @Override
            public void close() {
            }
        });
        return logger;
    }

    /**
     * A load of six enchantment files: glow in effect, a broken viper whose last working version is in effect, a
     * new broken file with two errors, quiet switched off, lonely in effect with a warning, and the file of gone
     * removed.
     */
    static DefinitionLoader.Result definitionLoad() {
        EnchantmentDefinition glow = ShopFixtures.enchantment("glow", true, 1, "common");
        EnchantmentDefinition viper = ShopFixtures.enchantment("viper", true, 3, "rare");
        EnchantmentDefinition quiet = ShopFixtures.enchantment("quiet", false, 2, "common");
        EnchantmentDefinition lonely = ShopFixtures.enchantment("lonely", true, 1, "common");
        DefinitionFile.Problem error = new DefinitionFile.Problem(ConfigProblem.Severity.ERROR,
            "max-level is \"none\", which is not a whole number; use a whole number from 1 to 255.");
        List<DefinitionFile> files = List.of(
            new DefinitionFile("broken.yml", DefinitionFile.State.LEFT_OUT, null, List.of(error,
                new DefinitionFile.Problem(ConfigProblem.Severity.ERROR, "groups is empty; name an item group."))),
            new DefinitionFile("glow.yml", DefinitionFile.State.ACTIVE, glow, List.of()),
            new DefinitionFile("gone.yml", DefinitionFile.State.REMOVED,
                ShopFixtures.enchantment("gone", true, 1, "common"), List.of()),
            new DefinitionFile("lonely.yml", DefinitionFile.State.ACTIVE, lonely, List.of(new DefinitionFile.Problem(
                ConfigProblem.Severity.WARNING, "conflicts lists nowhere, which is not an enchantment that loaded."))),
            new DefinitionFile("quiet.yml", DefinitionFile.State.SWITCHED_OFF, quiet, List.of()),
            new DefinitionFile("viper.yml", DefinitionFile.State.KEPT, viper, List.of(error)));
        return new DefinitionLoader.Result(ShopFixtures.registry(glow, viper, quiet, lonely), List.of(), Set.of(), 2,
            Set.of("viper"), files);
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

    /** {@code stack} with the state {@code next}, as a crystal changes it. */
    private static ItemStack changed(ItemStack stack, ItemState next) {
        return Stacks.held(Stacks.gear(Stacks.material(stack), next, Stacks.arranged(stack)) + "*"
            + stack.getAmount());
    }

    /** A clone of {@code stack}, written down in {@link #infoCopies}. */
    private ItemStack infoCopy(ItemStack stack) {
        infoCopies.add(Stacks.text(stack));
        return stack.clone();
    }

    /** {@code stack} as the blacksmith reads it. */
    private static BlacksmithPlan.Piece piece(ItemStack stack) {
        Optional<Book> book = Stacks.book(stack);
        boolean token = book.isEmpty() && Stacks.token(stack);
        ItemState state = book.isPresent() || token ? ItemState.EMPTY : Stacks.state(stack);
        return new BlacksmithPlan.Piece(book.orElse(null), token, !token, state, Stacks.material(stack), 0,
            stack.getAmount(), false);
    }

    /** A new stack of one item that is {@code first} with the result of {@code plan}. */
    private static ItemStack result(ItemStack first, BlacksmithPlan plan) {
        Book book = plan.book();
        if (book != null) {
            return book(book);
        }
        ItemState state = Objects.requireNonNull(plan.state(), "the plan does not combine");
        return Stacks.held(Stacks.gear(Stacks.material(first), state, Stacks.arranged(first)) + "*1");
    }

    /** The persistent data of {@code stack}, as {@link Stacks#data} gives it for a stack of another type. */
    private static PersistentDataContainerView data(ItemStack stack) {
        return stack instanceof HeldStack held ? held.getPersistentDataContainer()
            : Stacks.data(Ledger.name(Objects.requireNonNull(Stacks.text(stack))));
    }

    /** The points of the bottle of experience {@code stack} is, as the data of Glintwork or CrazyEnchantments say. */
    static Optional<Integer> bottle(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) {
            return Optional.empty();
        }
        OptionalInt points = BOTTLES.read(data(stack));
        return points.isPresent() ? Optional.of(points.getAsInt()) : Optional.empty();
    }

    /** {@code stack} as the tinkerer reads it. */
    static TinkererPayout.Item payout(ItemStack stack) {
        Optional<Book> book = Stacks.book(stack);
        if (book.isPresent()) {
            return new TinkererPayout.Item(TinkererPayout.Kind.BOOK,
                Map.of(book.get().enchantment(), book.get().level()), stack.getAmount());
        }
        if (Stacks.token(stack)) {
            return new TinkererPayout.Item(TinkererPayout.Kind.TOKEN, Map.of(), stack.getAmount());
        }
        return new TinkererPayout.Item(TinkererPayout.Kind.ITEM, Stacks.state(stack).enchants(), stack.getAmount());
    }

    private static ItemGroups groups() {
        try {
            YamlConfiguration yaml = new YamlConfiguration();
            yaml.loadFromString("groups:\n  sword: {materials: [sword]}\n");
            Set<String> items = Set.of("sword", "dirt");
            return ItemGroups.read(yaml, "groups.yml", new MaterialSource() {
                @Override
                public Set<String> items() {
                    return items;
                }

                @Override
                public Optional<Set<String>> tag(String name) {
                    return Optional.empty();
                }

                @Override
                public Set<String> blocks() {
                    return Set.of();
                }

                @Override
                public Optional<Set<String>> blockTag(String name) {
                    return Optional.empty();
                }

                @Override
                public Set<String> entities() {
                    return Set.of();
                }

                @Override
                public Optional<Set<String>> entityTag(String name) {
                    return Optional.empty();
                }
            });
        } catch (Exception failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static TinkererFile tinkererFile() {
        return tinkererFile(resource("/tinkerer.yml"));
    }

    /** The tinkerer file {@code yaml} holds. */
    static TinkererFile tinkererFile(String yaml) {
        try {
            return TinkererFile.read(StrictYaml.parse(yaml, TinkererFile.NAME), TinkererFile.NAME);
        } catch (ConfigLoadException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static KitsFile kitsFile() {
        try {
            return KitsFile.read(StrictYaml.parse(resource("/" + KitsFile.NAME), KitsFile.NAME), KitsFile.NAME,
                name -> Material.matchMaterial(name) != null);
        } catch (ConfigLoadException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private static InfoFile infoFile(Set<String> groups) {
        try {
            return InfoFile.read(StrictYaml.parse(resource("/menus/info.yml"), InfoFile.NAME), InfoFile.NAME, groups,
                name -> Material.matchMaterial(name) != null);
        } catch (ConfigLoadException failure) {
            throw new IllegalStateException(failure);
        }
    }

    static String resource(String name) {
        try (InputStream in = Objects.requireNonNull(Rig.class.getResourceAsStream(name), name)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException failure) {
            throw new IllegalStateException(failure);
        }
    }

    private void readers() {
        when(books.read(any())).thenAnswer(call -> Stacks.book(call.<ItemStack>getArgument(0)));
        when(books.sure()).thenAnswer(call -> !bookSettings.chances());
        when(books.name(anyString())).thenAnswer(call -> Component.text(call.<String>getArgument(0)));
        when(books.apply(any(Book.class), anyInt(), any(ItemStack.class), any(), anyBoolean())).thenAnswer(call -> {
            Book book = call.getArgument(0);
            ItemStack target = call.getArgument(2);
            BookApply.Plan plan = BookApply.plan(book, call.getArgument(1), Stacks.state(target), target.getAmount(),
                Verdict.ALLOWED, call.getArgument(4), bookSettings, () -> roll, state -> 0);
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
            return !state.enchants().isEmpty() || state.whiteScroll() || state.crystal();
        });
        when(crystals.is(any())).thenAnswer(call -> {
            ItemStack stack = call.getArgument(0);
            return stack != null && !stack.isEmpty() && SLOT_CRYSTALS.read(data(stack));
        });
        when(crystals.state(any())).thenAnswer(call -> Stacks.state(call.getArgument(0)));
        when(protectionCrystals.is(any())).thenAnswer(call -> {
            ItemStack stack = call.getArgument(0);
            return stack != null && !stack.isEmpty() && PROTECTION_CRYSTALS.read(data(stack));
        });
        when(protectionCrystals.state(any())).thenAnswer(call -> Stacks.state(call.getArgument(0)));
        when(protectionCrystals.kept(any())).thenAnswer(call -> {
            ItemStack stack = call.getArgument(0);
            return stack != null && !stack.isEmpty() && Stacks.state(stack).crystal();
        });
        when(protectionCrystals.clear(any())).thenAnswer(call -> {
            HeldStack stack = call.getArgument(0);
            stack.rename(Stacks.gear(Stacks.material(stack), Stacks.state(stack).withCrystal(false),
                Stacks.arranged(stack)));
            return stack;
        });
    }
}
