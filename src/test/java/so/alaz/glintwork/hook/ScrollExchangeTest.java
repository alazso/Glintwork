package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.BookSettings;
import so.alaz.glintwork.config.ScrollSettings;
import so.alaz.glintwork.definition.IntRange;
import so.alaz.glintwork.enchanter.LostBookOpen;
import so.alaz.glintwork.enchanter.PurchaseGuard;
import so.alaz.glintwork.enchanter.ScrollApply;
import so.alaz.glintwork.enchanter.ScrollNotice;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.BookApply;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.Scroll;
import so.alaz.glintwork.item.Verdict;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.EconomyProvider;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;

/** Scrolls used through the coordinator, with an inventory held in memory. */
class ScrollExchangeTest {

    private static final UUID PLAYER = new UUID(7, 9);
    private static final int STORAGE = 36;
    private static final int SWORD = 11;
    private static final ItemState ENCHANTED = ItemState.EMPTY.with("viper", 3).with("adrenaline", 1);
    private static final ScrollSettings SETTINGS = new ScrollSettings(new IntRange(30, 70), new IntRange(5, 20));
    private static final Predicate<String> ACTIVE = id -> true;

    private final MemorySlots slots = new MemorySlots(STORAGE);
    private final List<String> appended = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private final List<ScrollNotice> notices = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private final ScriptedEconomy economy = new ScriptedEconomy();
    private final MemoryBars bars = new MemoryBars();
    private boolean standby;
    private final ReviewList reviews = new ReviewList(List.of(), appended::add, line -> { },
        () -> Instant.parse("2026-03-04T05:06:07Z"), () -> "REF001");
    private final Detected<EconomyProvider> detected =
        new Detected<>(new HookStatus("Vault", HookState.ON, "1.7.3", null), economy);
    private final ExchangeCoordinator coordinator = new ExchangeCoordinator(new Currencies(bars, () -> detected),
        new FakeThreads(), reviews, () -> standby, (source, error) -> errors.add(source));
    private final ScrollApply<String> applying = new ScrollApply<>(() -> SETTINGS, ACTIVE, ShopFixtures.highest(),
        (item, plan) -> plan.scroll() == Scroll.TRANSMOG ? item.replace("*", "-arranged*") : sword(plan.next()),
        book -> "book_" + book.enchantment() + "_" + book.level() + "_" + book.success() + "_" + book.destroy()
            + "*1", coordinator::run, guard, this::tell, (source, error) -> errors.add(source));

    /** A sword that holds {@code state}, as one text: its enchantments in the order of their ids, and its flag. */
    private static String sword(ItemState state) {
        StringBuilder text = new StringBuilder("sword");
        new TreeMap<>(state.enchants()).forEach((id, level) -> text.append('-').append(id).append('.').append(level));
        return text.append(state.whiteScroll() ? "-protected" : "").append("*1").toString();
    }

    /** The state of the sword {@code item}. */
    private static ItemState state(String item) {
        ItemState state = ItemState.EMPTY;
        String[] parts = item.substring(0, item.indexOf('*')).split("-");
        for (int index = 1; index < parts.length; index++) {
            if (parts[index].equals("protected")) {
                state = state.withWhiteScroll(true);
            } else if (!parts[index].equals("arranged")) {
                String[] entry = parts[index].split("\\.");
                state = state.with(entry[0], Integer.parseInt(entry[1]));
            }
        }
        return state;
    }

    private CompletableFuture<?> tell(UUID player, ScrollNotice notice) {
        assertThat(player).isEqualTo(PLAYER);
        notices.add(notice);
        return CompletableFuture.completedFuture(true);
    }

    /** Clicks {@code scrolls} of {@code scroll} on the cursor on the item in the sword slot. */
    private ScrollNotice click(Scroll scroll, int scrolls, boolean arranged, RandomGenerator random) {
        slots.set(Slots.CURSOR, "scroll_" + scroll.id() + "*" + scrolls);
        String held = slots.get(SWORD);
        ScrollApply.Plan plan = ScrollApply.plan(scroll,
            new ScrollApply.Target(false, false, 1, true, true, state(held), arranged, false, false), false, SETTINGS,
            ACTIVE, random);
        assertThat(applying.apply(new LostBookOpen.Holder<>(PLAYER, "Steve", slots), SWORD, held,
            slots.get(Slots.CURSOR), plan)).isTrue();
        assertThat(guard.held(PLAYER)).isFalse();
        assertThat(errors).isEmpty();
        assertThat(economy.calls).isEmpty();
        assertThat(bars.writes).isEmpty();
        assertThat(reviews.open()).isEmpty();
        return notices.getLast();
    }

    private ScrollNotice click(Scroll scroll, int scrolls) {
        return click(scroll, scrolls, false, ShopFixtures.scripted(1, 0, 0));
    }

    private void fill() {
        for (int slot = 0; slot < STORAGE; slot++) {
            if (slot != SWORD) {
                slots.set(slot, "dirt*64");
            }
        }
    }

    /** What a book whose roll destroys does to the item in the sword slot. */
    private BookApply.Plan destroyingBook() {
        return BookApply.plan(new Book("wither", 1, 0, 100), 1, state(slots.get(SWORD)), 1, Verdict.ALLOWED, false,
            BookSettings.DEFAULTS, () -> 50, state -> 0);
    }

    @Test
    void aProtectedItemSurvivesOneDestroyAndLosesTheFlag() {
        slots.set(SWORD, sword(ENCHANTED));

        ScrollNotice white = click(Scroll.WHITE, 2);

        assertThat(white.done()).isTrue();
        assertThat(white.key()).isEqualTo("scroll.applied.white");
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("scroll_white*1");
        assertThat(state(slots.get(SWORD))).isEqualTo(ENCHANTED.withWhiteScroll(true));

        BookApply.Plan first = destroyingBook();

        assertThat(first.kind()).isEqualTo(BookApply.Kind.PROTECTED);
        assertThat(first.message()).isEqualTo("book.protected");
        assertThat(first.next()).isEqualTo(ENCHANTED);
        slots.set(SWORD, sword(first.next()));

        BookApply.Plan second = destroyingBook();

        assertThat(second.kind()).isEqualTo(BookApply.Kind.DESTROYED);
        assertThat(second.next()).isNull();
    }

    @Test
    void aSecondWhiteScrollOnAProtectedItemConsumesNothing() {
        slots.set(SWORD, sword(ENCHANTED.withWhiteScroll(true)));

        ScrollNotice notice = click(Scroll.WHITE, 3);

        assertThat(notice.done()).isFalse();
        assertThat(notice.key()).isEqualTo("scroll.refused.protected");
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("scroll_white*3");
        assertThat(slots.get(SWORD)).isEqualTo(sword(ENCHANTED.withWhiteScroll(true)));
    }

    @Test
    void aBlackScrollTakesOneEnchantmentOffAndGivesItsBook() {
        slots.set(SWORD, sword(ENCHANTED));

        ScrollNotice notice = click(Scroll.BLACK, 1);

        assertThat(notice.done()).isTrue();
        assertThat(notice.key()).isEqualTo("scroll.applied.black");
        assertThat(slots.get(SWORD)).isEqualTo(sword(ItemState.EMPTY.with("adrenaline", 1)));
        assertThat(slots.get(0)).isEqualTo("book_viper_3_30_5*1");
        assertThat(slots.get(Slots.CURSOR)).isNull();
    }

    @Test
    void aBlackScrollWithAFullInventoryConsumesNothing() {
        fill();
        slots.set(SWORD, sword(ENCHANTED));
        String[] before = slots.slots.clone();

        ScrollNotice notice = click(Scroll.BLACK, 1);

        assertThat(notice.done()).isFalse();
        assertThat(notice.key()).isEqualTo(ScrollNotice.NO_ROOM);
        assertThat(slots.slots).containsExactly(before);
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("scroll_black*1");
    }

    @Test
    void aBlackScrollFindsRoomInTheOneFreeSlot() {
        fill();
        slots.set(30, null);
        slots.set(SWORD, sword(ENCHANTED));

        assertThat(click(Scroll.BLACK, 2).done()).isTrue();

        assertThat(slots.get(30)).isEqualTo("book_viper_3_30_5*1");
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("scroll_black*1");
    }

    @Test
    void aTransmogScrollIsConsumedOnlyWhenItChangesWhatTheItemShows() {
        slots.set(SWORD, sword(ENCHANTED));

        ScrollNotice changed = click(Scroll.TRANSMOG, 2, false, ShopFixtures.scripted());

        assertThat(changed.done()).isTrue();
        assertThat(changed.tags()).isEqualTo(Map.of("count", "2"));
        assertThat(slots.get(SWORD)).isEqualTo("sword-adrenaline.1-viper.3-arranged*1");
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("scroll_transmog*1");

        ScrollNotice unchanged = click(Scroll.TRANSMOG, 1, true, ShopFixtures.scripted());

        assertThat(unchanged.done()).isFalse();
        assertThat(unchanged.key()).isEqualTo("scroll.refused.arranged");
        assertThat(slots.get(SWORD)).isEqualTo("sword-adrenaline.1-viper.3-arranged*1");
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("scroll_transmog*1");
    }

    @Test
    void aSlotThatNoLongerHoldsTheClickedItemIsRefused() {
        slots.set(SWORD, sword(ENCHANTED));
        slots.set(Slots.CURSOR, "scroll_white*1");
        ScrollApply.Plan plan = ScrollApply.plan(Scroll.WHITE,
            new ScrollApply.Target(false, false, 1, true, true, ENCHANTED, false, false, false), false, SETTINGS,
            ACTIVE, ShopFixtures.scripted());

        applying.apply(new LostBookOpen.Holder<>(PLAYER, "Steve", slots), SWORD, "sword*1", "scroll_white*1", plan);
        applying.apply(new LostBookOpen.Holder<>(PLAYER, "Steve", slots), SWORD, sword(ENCHANTED), "scroll_white*2",
            plan);

        assertThat(notices).extracting(ScrollNotice::key)
            .containsExactly("exchange.refused.slots", "exchange.refused.slots");
        assertThat(slots.get(SWORD)).isEqualTo(sword(ENCHANTED));
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("scroll_white*1");
    }

    @Test
    void standbyChangesNothing() {
        standby = true;
        slots.set(SWORD, sword(ENCHANTED));

        assertThat(click(Scroll.BLACK, 1).key()).isEqualTo("exchange.refused.standby");

        assertThat(slots.get(SWORD)).isEqualTo(sword(ENCHANTED));
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("scroll_black*1");
        assertThat(slots.get(0)).isNull();
    }
}
