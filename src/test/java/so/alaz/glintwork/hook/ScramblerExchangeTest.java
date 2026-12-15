package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.random.RandomGenerator;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.enchanter.LostBookOpen;
import so.alaz.glintwork.enchanter.PurchaseGuard;
import so.alaz.glintwork.enchanter.ScramblerApply;
import so.alaz.glintwork.enchanter.ScramblerNotice;
import so.alaz.glintwork.enchanter.ScramblerReel;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.item.Book;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.EconomyProvider;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;

/** Scramblers used through the coordinator, with an inventory held in memory and the animation that follows. */
class ScramblerExchangeTest {

    private static final UUID PLAYER = new UUID(7, 9);
    private static final int STORAGE = 36;
    private static final int BOOK = 11;
    private static final Book VIPER = new Book("viper", 3, 90, 10);
    private static final Book REROLLED = new Book("viper", 3, 30, 22);
    private static final Categories CATEGORIES = ShopFixtures.shipped();
    private static final EnchantmentRegistry ENCHANTMENTS = ShopFixtures.registry(
        ShopFixtures.enchantment("viper", true, 3, "common", "rare", "legendary"));

    private final MemorySlots slots = new MemorySlots(STORAGE);
    private final List<String> errors = new ArrayList<>();
    private final List<ScramblerNotice> notices = new ArrayList<>();
    private final List<Exchange> exchanges = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private final ScriptedEconomy economy = new ScriptedEconomy();
    private final MemoryBars bars = new MemoryBars();
    private final ReviewList reviews = new ReviewList(List.of(), line -> { }, line -> { },
        () -> Instant.parse("2026-03-04T05:06:07Z"), () -> "REF001");
    private final Detected<EconomyProvider> detected =
        new Detected<>(new HookStatus("Vault", HookState.ON, "1.7.3", null), economy);
    private final ExchangeCoordinator coordinator = new ExchangeCoordinator(new Currencies(bars, () -> detected),
        new FakeThreads(), reviews, () -> false, (source, error) -> errors.add(source));
    private @Nullable CompletableFuture<?> delivery;
    private @Nullable ScramblerReel session;
    private final List<String> atStart = new ArrayList<>();
    private final ScramblerApply<String> applying = new ScramblerApply<>(() -> CATEGORIES, () -> ENCHANTMENTS,
        ShopFixtures.scripted(), (item, book) -> item(book), exchange -> {
            exchanges.add(exchange);
            return coordinator.run(exchange);
        }, guard, this::tell, (source, error) -> errors.add(source));

    private static String item(Book book) {
        return "book_" + book.enchantment() + "_" + book.level() + "_" + book.success() + "_" + book.destroy() + "*1";
    }

    /**
     * Delivers {@code notice} as the plugin does over the player's own inventory: a notice of a scrambler that was used opens the animation, which
     * here is the reel kept as the menu session would keep it.
     */
    private CompletableFuture<?> tell(UUID player, ScramblerNotice notice) {
        assertThat(player).isEqualTo(PLAYER);
        notices.add(notice);
        ScramblerApply.Plan plan = notice.plan();
        if (notice.done() && plan != null && plan.next() != null && plan.category() != null) {
            atStart.add(slots.get(BOOK));
            atStart.add(slots.get(Slots.CURSOR));
            session = ScramblerReel.of(plan.next(), plan.category(), 30, ShopFixtures.highest());
        }
        return delivery == null ? CompletableFuture.completedFuture(true) : delivery;
    }

    private ScramblerApply.Plan plan(RandomGenerator random) {
        Book held = new Book("viper", 3, 90, 10);
        return ScramblerApply.plan(new ScramblerApply.Target(held, false, 1, true, false), false, CATEGORIES,
            ENCHANTMENTS, random);
    }

    private boolean click(String clicked, String cursor, ScramblerApply.Plan plan) {
        return applying.apply(new LostBookOpen.Holder<>(PLAYER, "Steve", slots), BOOK, clicked, cursor, plan);
    }

    @Test
    void theBookIsRerolledAndTheScramblerTakenOnceBeforeAnyFrameRuns() {
        slots.set(BOOK, item(VIPER));
        slots.set(Slots.CURSOR, "scrambler*2");

        assertThat(click(item(VIPER), "scrambler*2", plan(ShopFixtures.scripted(5, 7)))).isTrue();

        assertThat(atStart).containsExactly(item(REROLLED), "scrambler*1");
        ScramblerReel reel = session;
        assertThat(reel).isNotNull();
        assertThat(reel.shown()).isZero();
        assertThat(reel.result()).isEqualTo(REROLLED);
        while (!reel.last()) {
            reel = reel.next();
        }
        assertThat(reel.current()).isEqualTo(REROLLED);
        assertThat(exchanges).hasSize(1);
        assertThat(notices).singleElement().satisfies(notice -> assertThat(notice.done()).isTrue());
        assertThat(guard.held(PLAYER)).isFalse();
        assertThat(errors).isEmpty();
        assertThat(economy.calls).isEmpty();
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void theLastScramblerIsTakenAndTheBookRerolledBeforeTheNoticeOpensTheMenu() {
        slots.set(BOOK, item(VIPER));
        slots.set(Slots.CURSOR, "scrambler*1");
        click(item(VIPER), "scrambler*1", plan(ShopFixtures.scripted(5, 7)));

        assertThat(atStart).containsExactly(item(REROLLED), null);
        assertThat(slots.get(BOOK)).isEqualTo(item(REROLLED));
        assertThat(slots.get(Slots.CURSOR)).isNull();
        assertThat(exchanges).hasSize(1);
        assertThat(notices).singleElement().satisfies(notice -> assertThat(notice.done()).isTrue());
        assertThat(guard.held(PLAYER)).isFalse();
        assertThat(reviews.open()).isEmpty();
        assertThat(errors).isEmpty();
    }

    @Test
    void twoClicksOnOneSnapshotConsumeOneScrambler() {
        slots.set(BOOK, item(VIPER));
        slots.set(Slots.CURSOR, "scrambler*2");

        assertThat(click(item(VIPER), "scrambler*2", plan(ShopFixtures.scripted(5, 7)))).isTrue();
        assertThat(click(item(VIPER), "scrambler*2", plan(ShopFixtures.scripted(0, 0)))).isTrue();

        assertThat(slots.get(BOOK)).isEqualTo(item(REROLLED));
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("scrambler*1");
        assertThat(notices).extracting(ScramblerNotice::key)
            .containsExactly(ScramblerNotice.APPLIED, "exchange.refused.slots");
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void aSecondClickWhileTheNoticeOfTheFirstIsOnItsWayConsumesNothing() {
        delivery = new CompletableFuture<>();
        slots.set(BOOK, item(VIPER));
        slots.set(Slots.CURSOR, "scrambler*2");

        assertThat(click(item(VIPER), "scrambler*2", plan(ShopFixtures.scripted(5, 7)))).isTrue();
        assertThat(click(item(REROLLED), "scrambler*1", plan(ShopFixtures.scripted(0, 0)))).isFalse();

        assertThat(exchanges).hasSize(1);
        assertThat(slots.get(BOOK)).isEqualTo(item(REROLLED));
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("scrambler*1");
        assertThat(guard.held(PLAYER)).isTrue();
        delivery.complete(null);
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void aFullInventoryIsNoObstacleBecauseTheBookChangesInItsSlot() {
        for (int slot = 0; slot < STORAGE; slot++) {
            slots.set(slot, "dirt*64");
        }
        slots.set(BOOK, item(VIPER));
        slots.set(Slots.CURSOR, "scrambler*1");

        assertThat(click(item(VIPER), "scrambler*1", plan(ShopFixtures.scripted(5, 7)))).isTrue();

        assertThat(slots.get(BOOK)).isEqualTo(item(REROLLED));
        assertThat(slots.get(Slots.CURSOR)).isNull();
    }
}
