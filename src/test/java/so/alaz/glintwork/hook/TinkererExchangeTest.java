package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.TinkererFile;
import so.alaz.glintwork.enchanter.LostBookOpen;
import so.alaz.glintwork.enchanter.PurchaseGuard;
import so.alaz.glintwork.enchanter.TinkererNotice;
import so.alaz.glintwork.enchanter.TinkererPayout;
import so.alaz.glintwork.enchanter.TinkererSale;
import so.alaz.glintwork.enchanter.TinkererSelection;
import so.alaz.glintwork.enchanter.XpBottleRedeem;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.EconomyProvider;
import so.alaz.taffy.hooks.EconomyResult;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;
import so.alaz.taffy.platform.ThreadTag;

/**
 * Sales to the tinkerer and bottles of experience run through the coordinator, with an inventory, an economy and
 * experience held in memory. A stack is a text such as {@code book_viper_3*2}; the reader of the test knows what
 * each name holds.
 */
class TinkererExchangeTest {

    private static final UUID PLAYER = new UUID(7, 9);
    private static final int STORAGE = 36;
    private static final String HEAD = """
        config-version: 1
        currency: money
        mystery-dust-percent: 30
        """;
    private static final String BOOKS_IN_BOTTLES_ITEMS_IN_MONEY = HEAD + """
        books:
          reward: xp-bottle
          base: 10
          per-level: 5
          enchantments:
            viper: 20
        items:
          reward: currency
          base: 1
          per-level: 3
          enchantments:
            minecraft:sharpness: 7
        """;
    private static final String BOOKS_IN_DUST_ITEMS_IN_BOTTLES = HEAD + """
        books:
          reward: mystery-dust
          base: 1
          per-level: 1
        items:
          reward: xp-bottle
          base: 0
          per-level: 2
        """;
    private static final Map<String, TinkererPayout.Item> NAMES = Map.of(
        "book_viper_3", item(TinkererPayout.Kind.BOOK, Map.of("viper", 3)),
        "book_lifesteal_2", item(TinkererPayout.Kind.BOOK, Map.of("lifesteal", 2)),
        "sword", item(TinkererPayout.Kind.ITEM, Map.of("minecraft:sharpness", 5, "viper", 2)),
        "axe", item(TinkererPayout.Kind.ITEM, Map.of("minecraft:efficiency", 4)),
        "dirt", item(TinkererPayout.Kind.ITEM, Map.of()),
        "scroll", item(TinkererPayout.Kind.TOKEN, Map.of()));

    private final MemorySlots slots = new MemorySlots(STORAGE);
    private final ScriptedEconomy economy = new ScriptedEconomy();
    private final MemoryBars bars = new MemoryBars();
    private final FakeThreads threads = new FakeThreads();
    private final List<String> errors = new ArrayList<>();
    private final List<TinkererNotice> notices = new ArrayList<>();
    private final List<Exchange> exchanges = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private int references;
    private final ReviewList reviews = new ReviewList(List.of(), line -> { }, line -> { },
        () -> Instant.parse("2026-03-04T05:06:07Z"), () -> "REF00" + ++references);
    private final Detected<EconomyProvider> detected =
        new Detected<>(new HookStatus("Vault", HookState.ON, "1.7.3", null), economy);
    private final ExchangeCoordinator coordinator = new ExchangeCoordinator(new Currencies(bars, () -> detected),
        threads, reviews, () -> false, (source, error) -> errors.add(source));
    private TinkererFile rates = rates(BOOKS_IN_BOTTLES_ITEMS_IN_MONEY);
    private final TinkererSale<String> sale = new TinkererSale<>(() -> rates, points -> "bottle" + points + "*1",
        (dust, count) -> "mystery" + dust.percent() + "*" + count, exchange -> {
            exchanges.add(exchange);
            return coordinator.run(exchange);
        }, guard, this::tell, (source, error) -> errors.add(source));
    private final XpBottleRedeem<String> redeem = new XpBottleRedeem<>(coordinator::run, guard, this::tell,
        (source, error) -> errors.add(source));

    private static TinkererPayout.Item item(TinkererPayout.Kind kind, Map<String, Integer> enchantments) {
        return new TinkererPayout.Item(kind, enchantments, 1);
    }

    private static TinkererPayout.Item read(String stack) {
        TinkererPayout.Item known = NAMES.get(stack.substring(0, stack.indexOf('*')));
        return new TinkererPayout.Item(known.kind(), known.enchantments(),
            Integer.parseInt(stack.substring(stack.indexOf('*') + 1)));
    }

    private static TinkererFile rates(String text) {
        try {
            return TinkererFile.read(StrictYaml.parse(text, TinkererFile.NAME), TinkererFile.NAME);
        } catch (ConfigLoadException failure) {
            throw new AssertionError(failure);
        }
    }

    private CompletableFuture<?> tell(UUID player, TinkererNotice notice) {
        assertThat(player).isEqualTo(PLAYER);
        notices.add(notice);
        return CompletableFuture.completedFuture(true);
    }

    private LostBookOpen.Holder<String> holder() {
        return new LostBookOpen.Holder<>(PLAYER, "Steve", slots);
    }

    /** Picks each slot in order, as clicks in the inventory would, and checks that each was picked. */
    private TinkererSelection<String> pick(int... picked) {
        TinkererSelection<String> selection = TinkererSelection.empty(rates);
        for (int slot : picked) {
            TinkererSelection.Toggle<String> toggle =
                selection.toggle(slot, slots.get(slot), rates, TinkererExchangeTest::read);
            assertThat(toggle.refusal()).as("slot " + slot).isNull();
            selection = toggle.selection();
        }
        return selection;
    }

    private TinkererNotice sell(TinkererSelection<String> selection) {
        assertThat(sale.sell(holder(), selection)).isTrue();
        assertThat(guard.held(PLAYER)).isFalse();
        return notices.getLast();
    }

    private void fill() {
        for (int slot = 0; slot < STORAGE; slot++) {
            slots.set(slot, "dirt*64");
        }
    }

    private List<String> stacks() {
        return Arrays.stream(slots.slots).filter(stack -> stack != null).toList();
    }

    @Test
    void theTotalIsTheSumOverEveryPickInEachRewardAndIsWhatThePlayerGets() {
        slots.set(4, "book_viper_3*2");
        slots.set(7, "book_lifesteal_2*1");
        slots.set(12, "sword*1");
        slots.set(20, "axe*3");
        TinkererSelection<String> selection = pick(4, 7, 12, 20);

        assertThat(selection.totals()).isEqualTo(new TinkererPayout.Totals(2 * (10 + 20 * 3) + (10 + 5 * 2), 0,
            (1 + 7 * 5 + 3 * 2) + 3 * (1 + 3 * 4)));
        TinkererNotice notice = sell(selection);

        assertThat(notice.done()).isTrue();
        assertThat(notice.key()).isEqualTo(TinkererNotice.SOLD);
        assertThat(notice.tags()).containsEntry("count", "4");
        assertThat(notice.lines()).extracting(TinkererPayout.Line::key)
            .containsExactly("tinkerer.paid.xp-bottle", "tinkerer.paid.currency");
        assertThat(notice.lines().getFirst().tags()).containsEntry("points", "160");
        assertThat(notice.lines().getLast().tags()).containsEntry("amount", "81");
        assertThat(economy.calls).containsExactly("deposit 81");
        assertThat(economy.balances.get(PLAYER)).isEqualByComparingTo("81");
        assertThat(stacks()).containsExactly("bottle160*1");
        assertThat(exchanges).singleElement().satisfies(exchange -> {
            assertThat(exchange.kind()).isEqualTo(TinkererSale.KIND);
            assertThat(exchange.payment()).isEqualTo(new Exchange.Payment("money", new BigDecimal(81), true));
        });
        assertThat(reviews.open()).isEmpty();
        assertThat(errors).isEmpty();
    }

    @Test
    void booksPayMysteryDustInStacksAndItemsPayOneBottleWithoutAnyMoney() {
        rates = rates(BOOKS_IN_DUST_ITEMS_IN_BOTTLES.replace("base: 1\n", "base: 30\n"));
        slots.set(0, "book_viper_3*2");
        slots.set(1, "sword*1");
        TinkererSelection<String> selection = pick(0, 1);

        assertThat(selection.totals()).isEqualTo(new TinkererPayout.Totals(2 * 5 + 2 * 2, 2 * (30 + 3), 0));
        TinkererNotice notice = sell(selection);

        assertThat(notice.done()).isTrue();
        assertThat(notice.lines()).extracting(TinkererPayout.Line::key)
            .containsExactly("tinkerer.paid.xp-bottle", "tinkerer.paid.mystery-dust");
        assertThat(notice.lines().getLast().tags()).containsEntry("amount", "66").containsEntry("percent", "30");
        assertThat(stacks()).containsExactlyInAnyOrder("bottle14*1", "mystery30*64", "mystery30*2");
        assertThat(exchanges).singleElement().satisfies(exchange -> assertThat(exchange.payment()).isNull());
        assertThat(economy.calls).isEmpty();
    }

    @Test
    void aFullInventoryIsRefusedBeforeAnythingIsTakenOrPaid() {
        rates = rates(BOOKS_IN_BOTTLES_ITEMS_IN_MONEY.replace("reward: xp-bottle", "reward: mystery-dust")
            .replace("base: 10", "base: 200"));
        fill();
        slots.set(4, "book_viper_3*1");
        slots.set(5, "sword*1");
        TinkererSelection<String> selection = pick(4, 5);
        List<String> before = Arrays.asList(slots.slots.clone());

        TinkererNotice notice = sell(selection);

        assertThat(notice.done()).isFalse();
        assertThat(notice.key()).isEqualTo("exchange.refused.capacity");
        assertThat(Arrays.asList(slots.slots)).isEqualTo(before);
        assertThat(economy.calls).isEmpty();
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void aPayoutTheEconomyDeclinesPutsEveryItemBackInItsSlotAndTakesTheBottleBack() {
        slots.set(4, "book_viper_3*2");
        slots.set(12, "sword*1");
        slots.set(30, "dirt*64");
        economy.deposits.add(EconomyResult.failed("the bank is closed"));
        TinkererSelection<String> selection = pick(4, 12);

        TinkererNotice notice = sell(selection);

        assertThat(notice.done()).isFalse();
        assertThat(notice.key()).isEqualTo(TinkererNotice.PAYOUT_FAILED);
        assertThat(notice.tags()).containsEntry("amount", "42").containsEntry("reason", "the bank is closed");
        assertThat(notice.named()).containsEntry("currency", "exchange.currency.money");
        assertThat(slots.get(4)).isEqualTo("book_viper_3*2");
        assertThat(slots.get(12)).isEqualTo("sword*1");
        assertThat(slots.get(30)).isEqualTo("dirt*64");
        assertThat(stacks()).hasSize(3);
        assertThat(economy.calls).containsExactly("deposit 42");
        assertThat(economy.balances.getOrDefault(PLAYER, BigDecimal.ZERO)).isEqualByComparingTo("0");
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void aDeclinedPayoutTakesTheDustFromTheSlotItWentToAndLeavesAFullStackOfTheSameDustAlone() {
        rates = rates(BOOKS_IN_BOTTLES_ITEMS_IN_MONEY.replace("reward: xp-bottle", "reward: mystery-dust")
            .replace("viper: 20", "viper: 10"));
        fill();
        slots.set(3, "book_viper_3*1");
        slots.set(5, "sword*1");
        slots.set(20, "mystery30*64");
        economy.deposits.add(EconomyResult.failed("the bank is closed"));
        TinkererSelection<String> selection = pick(3, 5);
        List<String> before = Arrays.asList(slots.slots.clone());

        assertThat(selection.totals()).isEqualTo(new TinkererPayout.Totals(0, 40, 42));
        TinkererNotice notice = sell(selection);

        assertThat(notice.key()).isEqualTo(TinkererNotice.PAYOUT_FAILED);
        assertThat(Arrays.asList(slots.slots)).isEqualTo(before);
        assertThat(slots.get(3)).isEqualTo("book_viper_3*1");
        assertThat(slots.get(5)).isEqualTo("sword*1");
        assertThat(slots.get(20)).isEqualTo("mystery30*64");
        assertThat(reviews.open()).isEmpty();
        assertThat(errors).isEmpty();
    }

    @Test
    void aSaleInFlightMakesThePlayerBusyUntilItsNoticeIsDelivered() {
        assertThat(sale.busy(PLAYER)).isFalse();
        long token = guard.enter(PLAYER).orElseThrow();

        assertThat(sale.busy(PLAYER)).isTrue();
        guard.leave(PLAYER, token);
        assertThat(sale.busy(PLAYER)).isFalse();
    }

    @Test
    void thePicksOfASaleThatWentThroughLeaveTheSelectionAndThoseOfADeclinedOneStay() {
        slots.set(4, "book_viper_3*2");
        slots.set(12, "sword*1");
        economy.deposits.add(EconomyResult.failed("the bank is closed"));
        TinkererSelection<String> selection = pick(4, 12);

        assertThat(sell(selection).key()).isEqualTo(TinkererNotice.PAYOUT_FAILED);
        TinkererSelection<String> kept = selection.held(slots::get, slots::same);
        assertThat(kept).isSameAs(selection);

        assertThat(sell(kept).key()).isEqualTo(TinkererNotice.SOLD);
        assertThat(kept.held(slots::get, slots::same).picks()).isEmpty();
        assertThat(sell(kept).key()).isEqualTo("exchange.refused.slots");
        assertThat(economy.calls).containsExactly("deposit 42", "deposit 42");
    }

    @Test
    void aPayoutWhoseOutcomeIsUnknownKeepsTheItemsTakenAndIsListedForAnAdmin() {
        slots.set(12, "sword*1");
        economy.deposits.add(new IllegalStateException("timed out"));
        TinkererSelection<String> selection = pick(12);

        TinkererNotice notice = sell(selection);

        assertThat(notice.key()).isEqualTo(TinkererNotice.PAYOUT_UNKNOWN);
        assertThat(notice.tags()).containsEntry("reference", "REF001");
        assertThat(slots.get(12)).isNull();
        assertThat(reviews.open()).singleElement().satisfies(entry -> {
            assertThat(entry.outcome()).isEqualTo(ExchangeOutcome.PAYMENT_UNKNOWN);
            assertThat(entry.kind()).isEqualTo(TinkererSale.KIND);
            assertThat(entry.amount()).isEqualTo("payout 42");
            assertThat(entry.items()).isEqualTo("take 1 of sword*1@12");
        });
        assertThat(errors).containsExactly("exchange:pay");
        assertThat(economy.calls).containsExactly("deposit 42");

        TinkererNotice again = sell(selection);

        assertThat(again.key()).isEqualTo("exchange.refused.slots");
        assertThat(economy.calls).containsExactly("deposit 42");
    }

    @Test
    void aSlotThatChangedAfterItWasPickedRefusesTheWholeSale() {
        slots.set(4, "book_viper_3*2");
        slots.set(12, "sword*1");
        TinkererSelection<String> selection = pick(4, 12);
        slots.set(4, "book_viper_3*1");
        slots.set(5, "book_viper_3*1");

        TinkererNotice notice = sell(selection);

        assertThat(notice.key()).isEqualTo("exchange.refused.slots");
        assertThat(slots.get(4)).isEqualTo("book_viper_3*1");
        assertThat(slots.get(5)).isEqualTo("book_viper_3*1");
        assertThat(slots.get(12)).isEqualTo("sword*1");
        assertThat(economy.calls).isEmpty();
    }

    @Test
    void aSelectionTouchesNoSlotAndAnOfflineSaleIsRefused() {
        slots.set(4, "book_viper_3*2");
        slots.set(12, "sword*1");
        List<String> before = stacks();

        TinkererSelection<String> closed = pick(4, 12);

        assertThat(closed.picks()).hasSize(2);
        assertThat(stacks()).isEqualTo(before);
        assertThat(exchanges).isEmpty();
        assertThat(guard.held(PLAYER)).isFalse();

        slots.connected = false;
        TinkererNotice notice = sell(pick(4, 12));

        assertThat(notice.key()).isEqualTo("exchange.refused.offline");
        assertThat(stacks()).isEqualTo(before);
        assertThat(economy.calls).isEmpty();
    }

    @Test
    void aPayoutThatNeverRunsPutsTheItemsBack() {
        slots.set(12, "sword*1");
        threads.refuse(ThreadTag.GLOBAL, 1);

        TinkererNotice notice = sell(pick(12));

        assertThat(notice.key()).isEqualTo("exchange.reverted");
        assertThat(slots.get(12)).isEqualTo("sword*1");
        assertThat(economy.calls).isEmpty();
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void aBottleThatCannotBeTakenBackAfterADeclinedPayoutIsListedForAnAdmin() {
        slots.set(4, "book_viper_3*1");
        slots.set(12, "sword*1");
        economy.deposits.add(EconomyResult.failed("closed"));
        TinkererSelection<String> selection = pick(4, 12);
        threads.refuse(ThreadTag.entity(PLAYER), 3);

        TinkererNotice notice = sell(selection);

        assertThat(notice.key()).isEqualTo("exchange.needs-review");
        assertThat(reviews.open()).singleElement().satisfies(entry ->
            assertThat(entry.outcome()).isEqualTo(ExchangeOutcome.NEEDS_REVIEW));
        assertThat(errors).containsExactly("exchange:undo");
        assertThat(slots.get(4)).isNull();
        assertThat(slots.get(12)).isNull();
    }

    @Test
    void anEmptySelectionOrOneOfOldRatesStartsNoExchange() {
        slots.set(12, "sword*1");
        TinkererSelection<String> selection = pick(12);

        assertThat(sell(TinkererSelection.empty(rates)).key()).isEqualTo(TinkererNotice.EMPTY);
        rates = rates(BOOKS_IN_DUST_ITEMS_IN_BOTTLES);
        assertThat(sell(selection).key()).isEqualTo(TinkererNotice.CHANGED);
        assertThat(exchanges).isEmpty();
        assertThat(slots.get(12)).isEqualTo("sword*1");
    }

    @Test
    void aSaleWhileAnotherExchangeIsInFlightDoesNothing() {
        slots.set(12, "sword*1");
        TinkererSelection<String> selection = pick(12);
        long token = guard.enter(PLAYER).orElseThrow();

        assertThat(sale.sell(holder(), selection)).isFalse();

        assertThat(exchanges).isEmpty();
        assertThat(notices).isEmpty();
        guard.leave(PLAYER, token);
    }

    @Test
    void aBottleIsDrunkOneAtATimeIntoExperiencePoints() {
        bars.bars.put(PLAYER, new XpBars.Bar(0, 0f));
        slots.set(3, "bottle100*2");

        assertThat(redeem.open(holder(), 3, "bottle100*2", 100)).isTrue();

        assertThat(notices.getLast().key()).isEqualTo(TinkererNotice.REDEEMED);
        assertThat(notices.getLast().tags()).containsEntry("points", "100");
        assertThat(slots.get(3)).isEqualTo("bottle100*1");
        assertThat(bars.bars.get(PLAYER)).isEqualTo(new XpBars.Bar(7, (100 - 91) / 21f));
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void aBottleWhosePointsCannotBeGivenIsPutBack() {
        slots.set(3, "bottle100*1");

        assertThat(redeem.open(holder(), 3, "bottle100*1", 100)).isTrue();

        assertThat(notices.getLast().key()).isEqualTo(TinkererNotice.PAYOUT_FAILED);
        assertThat(notices.getLast().tags()).containsEntry("reason", "the player is offline");
        assertThat(slots.get(3)).isEqualTo("bottle100*1");
        assertThat(reviews.open()).isEmpty();
    }
}
