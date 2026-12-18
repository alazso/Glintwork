package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.DustSettings;
import so.alaz.glintwork.enchanter.DustApply;
import so.alaz.glintwork.enchanter.DustNotice;
import so.alaz.glintwork.enchanter.LostBookOpen;
import so.alaz.glintwork.enchanter.MysteryDustOpen;
import so.alaz.glintwork.enchanter.PurchaseGuard;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.Dust;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.EconomyProvider;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;

/** Dust used and opened through the coordinator, with an inventory held in memory. */
class DustExchangeTest {

    private static final UUID PLAYER = new UUID(7, 9);
    private static final int STORAGE = 36;
    private static final int BOOK = 11;
    private static final int HELD = 4;
    private static final Dust SUCCESS = new Dust(Dust.Kind.SUCCESS, 25);
    private static final Dust DESTROY = new Dust(Dust.Kind.DESTROY, 10);
    private static final Dust MYSTERY = new Dust(Dust.Kind.MYSTERY, 30);

    private final MemorySlots slots = new MemorySlots(STORAGE);
    private final List<String> appended = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private final List<DustNotice> notices = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private final ScriptedEconomy economy = new ScriptedEconomy();
    private final MemoryBars bars = new MemoryBars();
    private boolean standby;
    private RandomGenerator random = ShopFixtures.highest();
    private final ReviewList reviews = new ReviewList(List.of(), appended::add, line -> { },
        () -> Instant.parse("2026-03-04T05:06:07Z"), () -> "REF001");
    private final Detected<EconomyProvider> detected =
        new Detected<>(new HookStatus("Vault", HookState.ON, "1.7.3", null), economy);
    private final ExchangeCoordinator coordinator = new ExchangeCoordinator(new Currencies(bars, () -> detected),
        new FakeThreads(), reviews, () -> standby, (source, error) -> errors.add(source));
    private final DustApply<String> applying = new DustApply<>((item, book) -> book(book, 1), coordinator::run,
        guard, this::tell, (source, error) -> errors.add(source));
    private final MysteryDustOpen<String> opening = new MysteryDustOpen<>(() -> new DustSettings(40, 40, 20, 1),
        dust -> item(dust, 1), coordinator::run, guard, new RandomGenerator() {
            @Override
            public long nextLong() {
                return random.nextLong();
            }

            @Override
            public int nextInt(int bound) {
                return random.nextInt(bound);
            }
        }, this::tell, (source, error) -> errors.add(source));

    private static String book(Book book, int amount) {
        return "book_" + book.enchantment() + "_" + book.level() + "_" + book.success() + "_" + book.destroy() + "*"
            + amount;
    }

    private static String item(Dust dust, int amount) {
        return dust.equals(Dust.FAILED) ? "dust_failed*" + amount
            : "dust_" + dust.kind().id() + "_" + dust.percent() + "*" + amount;
    }

    private CompletableFuture<?> tell(UUID player, DustNotice notice) {
        assertThat(player).isEqualTo(PLAYER);
        notices.add(notice);
        return CompletableFuture.completedFuture(true);
    }

    private LostBookOpen.Holder<String> holder() {
        return new LostBookOpen.Holder<>(PLAYER, "Steve", slots);
    }

    /** Clicks the stack of {@code dust} on the cursor on the stack of {@code book} in the book slot. */
    private DustNotice click(Dust dust, int dusts, Book book, int books) {
        slots.set(Slots.CURSOR, item(dust, dusts));
        slots.set(BOOK, book(book, books));
        DustApply.Plan plan = DustApply.plan(dust, new DustApply.Target(book, books, false, true), false);
        assertThat(applying.apply(holder(), BOOK, slots.get(BOOK), slots.get(Slots.CURSOR), dust, book, plan))
            .isTrue();
        return settled();
    }

    private DustNotice open(int slot) {
        assertThat(opening.open(holder(), slot, slots.get(slot), MYSTERY)).isTrue();
        return settled();
    }

    private DustNotice settled() {
        assertThat(guard.held(PLAYER)).isFalse();
        assertThat(errors).isEmpty();
        assertThat(economy.calls).isEmpty();
        assertThat(bars.writes).isEmpty();
        assertThat(reviews.open()).isEmpty();
        return notices.getLast();
    }

    private void fill() {
        for (int slot = 0; slot < STORAGE; slot++) {
            slots.set(slot, "dirt*64");
        }
    }

    @Test
    void dustAppliesToABookInThePlayerInventory() {
        DustNotice success = click(SUCCESS, 3, new Book("viper", 3, 40, 25), 1);

        assertThat(success.done()).isTrue();
        assertThat(success.key()).isEqualTo("dust.applied.success");
        assertThat(slots.get(BOOK)).isEqualTo("book_viper_3_65_25*1");
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("dust_success_25*2");

        DustNotice destroy = click(DESTROY, 1, new Book("viper", 3, 65, 25), 1);

        assertThat(destroy.done()).isTrue();
        assertThat(destroy.key()).isEqualTo("dust.applied.destroy");
        assertThat(slots.get(BOOK)).isEqualTo("book_viper_3_65_15*1");
        assertThat(slots.get(Slots.CURSOR)).isNull();
    }

    @Test
    void theNewRateStaysWithin0To100AndOneDustIsConsumed() {
        click(SUCCESS, 2, new Book("viper", 1, 90, 5), 1);

        assertThat(slots.get(BOOK)).isEqualTo("book_viper_1_100_5*1");
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("dust_success_25*1");

        click(DESTROY, 2, new Book("viper", 1, 90, 5), 1);

        assertThat(slots.get(BOOK)).isEqualTo("book_viper_1_90_0*1");
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("dust_destroy_10*1");
    }

    @Test
    void aNoOpConsumesNothing() {
        DustNotice full = click(SUCCESS, 3, new Book("viper", 3, 100, 25), 1);

        assertThat(full.done()).isFalse();
        assertThat(full.key()).isEqualTo("dust.refused.success-full");
        assertThat(slots.get(BOOK)).isEqualTo("book_viper_3_100_25*1");
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("dust_success_25*3");

        DustNotice empty = click(DESTROY, 3, new Book("viper", 3, 40, 0), 1);

        assertThat(empty.done()).isFalse();
        assertThat(empty.key()).isEqualTo("dust.refused.destroy-empty");
        assertThat(slots.get(BOOK)).isEqualTo("book_viper_3_40_0*1");
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("dust_destroy_10*3");

        DustNotice sure = click(DESTROY, 3, new Book("viper", 3, 100, 25), 1);

        assertThat(sure.done()).isFalse();
        assertThat(sure.key()).isEqualTo("dust.refused.never-fails");
        assertThat(slots.get(BOOK)).isEqualTo("book_viper_3_100_25*1");
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("dust_destroy_10*3");
    }

    @Test
    void aStackOfBooksAndAFailedOrMysteryDustConsumeNothing() {
        Book viper = new Book("viper", 3, 40, 25);

        assertThat(click(SUCCESS, 3, viper, 2).key()).isEqualTo("dust.refused.stacked-book");
        assertThat(slots.get(BOOK)).isEqualTo("book_viper_3_40_25*2");
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("dust_success_25*3");
        assertThat(click(Dust.FAILED, 5, viper, 1).key()).isEqualTo("dust.refused.failed");
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("dust_failed*5");
        assertThat(click(MYSTERY, 1, viper, 1).key()).isEqualTo("dust.refused.mystery");
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("dust_mystery_30*1");
        assertThat(slots.get(BOOK)).isEqualTo("book_viper_3_40_25*1");
    }

    @Test
    void aCursorOrASlotThatNoLongerHoldsTheClickedStackIsRefused() {
        Book viper = new Book("viper", 3, 40, 25);
        slots.set(Slots.CURSOR, item(SUCCESS, 1));
        slots.set(BOOK, book(viper, 1));
        DustApply.Plan plan = DustApply.plan(SUCCESS, new DustApply.Target(viper, 1, false, true), false);

        applying.apply(holder(), BOOK, book(viper, 1), item(SUCCESS, 2), SUCCESS, viper, plan);
        applying.apply(holder(), BOOK, "sword*1", item(SUCCESS, 1), SUCCESS, viper, plan);

        assertThat(notices).extracting(DustNotice::key)
            .containsExactly("exchange.refused.slots", "exchange.refused.slots");
        assertThat(slots.get(BOOK)).isEqualTo("book_viper_3_40_25*1");
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("dust_success_25*1");
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void standbyAppliesAndOpensNothing() {
        standby = true;
        slots.set(HELD, item(MYSTERY, 1));

        assertThat(click(SUCCESS, 1, new Book("viper", 3, 40, 25), 1).key()).isEqualTo("exchange.refused.standby");
        assertThat(open(HELD).key()).isEqualTo("exchange.refused.standby");

        assertThat(slots.get(BOOK)).isEqualTo("book_viper_3_40_25*1");
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("dust_success_25*1");
        assertThat(slots.get(HELD)).isEqualTo("dust_mystery_30*1");
    }

    @Test
    void aSingleMysteryDustOpensInAFullInventory() {
        fill();
        slots.set(HELD, item(MYSTERY, 1));
        random = ShopFixtures.scripted(0, 29);

        DustNotice notice = open(HELD);

        assertThat(notice.done()).isTrue();
        assertThat(notice.key()).isEqualTo("dust.opened.success");
        assertThat(slots.get(HELD)).isEqualTo("dust_success_30*1");
        for (int slot = 0; slot < STORAGE; slot++) {
            if (slot != HELD) {
                assertThat(slots.get(slot)).isEqualTo("dirt*64");
            }
        }
    }

    @Test
    void aStackOfMysteryDustInAFullInventoryIsRefusedAndNothingIsConsumed() {
        fill();
        slots.set(HELD, item(MYSTERY, 2));
        String[] before = slots.slots.clone();

        DustNotice notice = open(HELD);

        assertThat(notice.done()).isFalse();
        assertThat(notice.key()).isEqualTo("dust.no-room");
        assertThat(slots.slots).containsExactly(before);
    }

    @Test
    void twoFailedDustsStack() {
        slots.set(HELD, item(MYSTERY, 3));
        random = ShopFixtures.scripted(80, 99);

        DustNotice first = open(HELD);
        DustNotice second = open(HELD);

        assertThat(first.key()).isEqualTo("dust.opened.failed");
        assertThat(second.key()).isEqualTo("dust.opened.failed");
        assertThat(slots.get(HELD)).isEqualTo("dust_mystery_30*1");
        assertThat(slots.get(0)).isEqualTo("dust_failed*2");
        assertThat(slots.get(1)).isNull();
    }

    @Test
    void theOpenedDustHasAPercentWithinTheRangeOfTheMysteryDust() {
        slots.set(0, item(MYSTERY, 1));
        slots.set(1, item(MYSTERY, 1));

        random = ShopFixtures.scripted(40, 0);
        open(0);
        random = ShopFixtures.scripted(79, 29);
        open(1);

        assertThat(slots.get(0)).isEqualTo("dust_destroy_1*1");
        assertThat(slots.get(1)).isEqualTo("dust_destroy_30*1");
    }
}
