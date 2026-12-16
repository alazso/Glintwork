package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.STEVE;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.state;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.BlacksmithSettings;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.enchanter.BlacksmithFixtures;
import so.alaz.glintwork.enchanter.BlacksmithForge;
import so.alaz.glintwork.enchanter.BlacksmithNotice;
import so.alaz.glintwork.enchanter.BlacksmithPlan;
import so.alaz.glintwork.enchanter.BlacksmithSelection;
import so.alaz.glintwork.enchanter.PurchaseGuard;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.ItemState;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.EconomyProvider;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;

/** The blacksmith combining through the coordinator, with an inventory held in memory and money as the price. */
class BlacksmithExchangeTest {

    private static final UUID PLAYER = new UUID(7, 9);
    private static final int STORAGE = 36;
    private static final int FIRST = 3;
    private static final int SECOND = 7;
    private static final String VIPER_SWORD = "viper_sword*1";
    private static final String MIXED_SWORD = "mixed_sword*1";
    private static final String WITHER_SWORD = "wither_sword*1";
    private static final String BOOK_ONE = "viper_book_a*1";
    private static final String BOOK_TWO = "viper_book_b*1";
    private static final String FORGED = "forged*1";
    private static final String STACK_OF_TWO = "viper_book_a*2";
    private static final String STACK_OF_THREE = "viper_book_a*3";
    private static final String STACK_OF_FOUR = "viper_book_a*4";
    private static final String RAISED_BOOK = "book_viper_2_90_5*1";

    private final Map<String, BlacksmithPlan.Piece> pieces = new HashMap<>();
    private final MemorySlots slots = new MemorySlots(STORAGE);
    private final List<String> errors = new ArrayList<>();
    private final List<BlacksmithNotice> notices = new ArrayList<>();
    private final List<Exchange> exchanges = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private final ScriptedEconomy economy = new ScriptedEconomy();
    private final ReviewList reviews = new ReviewList(List.of(), line -> { }, line -> { },
        () -> Instant.parse("2026-03-04T05:06:07Z"), () -> "REF001");
    private final Detected<EconomyProvider> detected =
        new Detected<>(new HookStatus("Vault", HookState.ON, "1.7.3", null), economy);
    private final ExchangeCoordinator coordinator = new ExchangeCoordinator(
        new Currencies(new MemoryBars(), () -> detected), new FakeThreads(), reviews, () -> false,
        (source, error) -> errors.add(source));
    private BlacksmithSettings prices = BlacksmithFixtures.PRICES;
    private @Nullable RuntimeException makeFailure;
    private @Nullable CompletableFuture<?> delivery;
    private final BlacksmithForge<String> forge = new BlacksmithForge<>(pieces::get, this::make,
        BlacksmithFixtures.eligibility(() -> new EnchantSettings(10, 10, false, false, false)),
        () -> BlacksmithFixtures.ENCHANTMENTS, () -> prices, () -> true, exchange -> {
            exchanges.add(exchange);
            return coordinator.run(exchange);
        }, guard, this::tell, (source, error) -> errors.add(source));

    @BeforeEach
    void setUp() {
        pieces.put(VIPER_SWORD, BlacksmithFixtures.sword(state("viper", 1)));
        pieces.put(MIXED_SWORD, BlacksmithFixtures.sword(state("viper", 1, "rekt", 1)));
        pieces.put(WITHER_SWORD, BlacksmithFixtures.sword(state("wither", 1)));
        pieces.put(BOOK_ONE, BlacksmithFixtures.book(new Book("viper", 1, 90, 5)));
        pieces.put(BOOK_TWO, BlacksmithFixtures.book(new Book("viper", 1, 70, 15)));
        for (int amount = 2; amount <= 4; amount++) {
            pieces.put("viper_book_a*" + amount, BlacksmithFixtures.books(new Book("viper", 1, 90, 5), amount));
        }
        pieces.put("dirt*1", new BlacksmithPlan.Piece(null, false, true, ItemState.EMPTY, "dirt", 0, 1, false));
        economy.balances.put(PLAYER, new BigDecimal("100"));
    }

    private String make(String first, BlacksmithPlan plan) {
        if (makeFailure != null) {
            throw makeFailure;
        }
        Book book = plan.book();
        return book == null ? FORGED : "book_" + book.enchantment() + "_" + book.level() + "_" + book.success() + "_"
            + book.destroy() + "*1";
    }

    private CompletableFuture<?> tell(UUID player, BlacksmithNotice notice) {
        assertThat(player).isEqualTo(PLAYER);
        notices.add(notice);
        return delivery == null ? CompletableFuture.completedFuture(true) : delivery;
    }

    private BlacksmithSelection<String> select(String first, String second) {
        slots.set(FIRST, first);
        slots.set(SECOND, second);
        return BlacksmithSelection.<String>empty().click(FIRST, slots.get(FIRST)).click(SECOND, slots.get(SECOND));
    }

    private BlacksmithSelection<String> pick(String stack) {
        slots.set(FIRST, stack);
        String held = slots.get(FIRST);
        return BlacksmithSelection.<String>empty().click(FIRST, held, forge.pairs(held));
    }

    private boolean confirm(BlacksmithSelection<String> selection) {
        BlacksmithPlan shown = selection.full() ? forge.plan(selection, STEVE) : null;
        return confirm(selection, shown);
    }

    private boolean confirm(BlacksmithSelection<String> selection, @Nullable BlacksmithPlan shown) {
        return forge.confirm(new BlacksmithForge.Smith<>(PLAYER, "Steve", STEVE, slots), selection, shown);
    }

    private void assertUntouched(String first, String second) {
        assertThat(slots.get(FIRST)).isEqualTo(first);
        assertThat(slots.get(SECOND)).isEqualTo(second);
        assertThat(economy.balances.get(PLAYER)).isEqualByComparingTo("100");
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void twoItemsMergeOnTheFirstSlotTheSecondIsUsedUpAndThePriceIsTakenOnce() {
        BlacksmithSelection<String> selection = select(VIPER_SWORD, MIXED_SWORD);

        assertThat(confirm(selection)).isTrue();

        assertThat(slots.get(FIRST)).isEqualTo(FORGED);
        assertThat(slots.get(SECOND)).isNull();
        assertThat(economy.calls).containsExactly("balance", "withdraw 13");
        assertThat(economy.balances.get(PLAYER)).isEqualByComparingTo("87");
        assertThat(exchanges).singleElement().satisfies(exchange -> {
            assertThat(exchange.kind()).isEqualTo(BlacksmithForge.KIND);
            assertThat(exchange.payment()).isEqualTo(new Exchange.Payment("money", new BigDecimal(13)));
        });
        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.done()).isTrue();
            assertThat(notice.reset()).isTrue();
            assertThat(notice.key()).isEqualTo(BlacksmithNotice.ITEM);
            assertThat(notice.tags()).containsEntry("amount", "13").containsEntry("changes", "2");
        });
        assertThat(guard.held(PLAYER)).isFalse();
        assertThat(errors).isEmpty();
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void twoEqualBooksGiveOneBookOfTheNextLevel() {
        BlacksmithSelection<String> selection = select(BOOK_ONE, BOOK_TWO);

        assertThat(confirm(selection)).isTrue();

        assertThat(slots.get(FIRST)).isEqualTo("book_viper_2_70_15*1");
        assertThat(slots.get(SECOND)).isNull();
        assertThat(economy.calls).containsExactly("balance", "withdraw 3");
        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.key()).isEqualTo(BlacksmithNotice.BOOK);
            assertThat(notice.tags()).containsEntry("level", "II").containsEntry("success", "70")
                .containsEntry("destroy", "15");
        });
    }

    @Test
    void aSelectedItemMovedBeforeTheConfirmCancelsWithAMessageAndNothingMoves() {
        BlacksmithSelection<String> selection = select(VIPER_SWORD, MIXED_SWORD);
        slots.set(SECOND, null);
        slots.set(SECOND + 1, MIXED_SWORD);

        assertThat(confirm(selection)).isTrue();

        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.key()).isEqualTo(BlacksmithNotice.MOVED);
            assertThat(notice.reset()).isTrue();
            assertThat(notice.done()).isFalse();
        });
        assertThat(slots.get(FIRST)).isEqualTo(VIPER_SWORD);
        assertThat(slots.get(SECOND + 1)).isEqualTo(MIXED_SWORD);
        assertThat(exchanges).isEmpty();
        assertThat(economy.calls).isEmpty();
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void anItemThatChangesAfterTheChecksOfTheConfirmIsLeftAsItIs() {
        BlacksmithSelection<String> selection = select(VIPER_SWORD, MIXED_SWORD);
        economy.duringWithdraw = () -> slots.set(SECOND, "dirt*1");

        assertThat(confirm(selection)).isTrue();

        assertThat(slots.get(FIRST)).isEqualTo(VIPER_SWORD);
        assertThat(slots.get(SECOND)).isEqualTo("dirt*1");
        assertThat(economy.calls).containsExactly("balance", "withdraw 13", "deposit 13");
        assertThat(economy.balances.get(PLAYER)).isEqualByComparingTo("100");
        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.key()).isEqualTo("exchange.reverted");
            assertThat(notice.reset()).isTrue();
        });
    }

    @Test
    void aConflictingPairIsRefusedAndNothingIsTaken() {
        BlacksmithSelection<String> selection = select(VIPER_SWORD, WITHER_SWORD);

        assertThat(confirm(selection)).isTrue();

        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.key()).isEqualTo(BlacksmithPlan.NOTHING);
            assertThat(notice.reset()).isFalse();
        });
        assertThat(exchanges).isEmpty();
        assertUntouched(VIPER_SWORD, WITHER_SWORD);
        assertThat(economy.calls).isEmpty();
    }

    @Test
    void insufficientFundsConsumeNothing() {
        economy.balances.put(PLAYER, new BigDecimal("12"));
        BlacksmithSelection<String> selection = select(VIPER_SWORD, MIXED_SWORD);

        assertThat(confirm(selection)).isTrue();

        assertThat(slots.get(FIRST)).isEqualTo(VIPER_SWORD);
        assertThat(slots.get(SECOND)).isEqualTo(MIXED_SWORD);
        assertThat(economy.calls).containsExactly("balance");
        assertThat(economy.balances.get(PLAYER)).isEqualByComparingTo("12");
        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.key()).isEqualTo("exchange.refused.balance");
            assertThat(notice.tags()).containsEntry("amount", "13");
            assertThat(notice.named()).containsEntry("currency", "exchange.currency.money");
            assertThat(notice.reset()).isFalse();
        });
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void drawingAPlanAndDroppingTheSelectionWithoutAConfirmChangesNothing() {
        BlacksmithSelection<String> selection = select(VIPER_SWORD, MIXED_SWORD);
        for (int draw = 0; draw < 3; draw++) {
            BlacksmithPlan plan = forge.plan(selection, STEVE);
            assertThat(plan.combines()).isTrue();
            assertThat(forge.result(selection.first().snapshot(), plan)).isEqualTo(FORGED);
        }
        selection = BlacksmithSelection.empty();

        assertThat(selection.full()).isFalse();
        assertUntouched(VIPER_SWORD, MIXED_SWORD);
        assertThat(exchanges).isEmpty();
        assertThat(economy.calls).isEmpty();
        assertThat(notices).isEmpty();
    }

    @Test
    void aStackOfTwoEqualBooksIsAPairWhoseResultTakesItsSlot() {
        BlacksmithSelection<String> pair = pick(STACK_OF_TWO);

        assertThat(pair.pair()).isTrue();
        assertThat(confirm(pair)).isTrue();

        assertThat(slots.get(FIRST)).isEqualTo(RAISED_BOOK);
        assertThat(economy.calls).containsExactly("balance", "withdraw 3");
        assertThat(exchanges).singleElement().satisfies(exchange ->
            assertThat(exchange.goods().describe()).isEqualTo("replace " + STACK_OF_TWO + "@" + FIRST + " with "
                + RAISED_BOOK));
        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.key()).isEqualTo(BlacksmithNotice.BOOK);
            assertThat(notice.selection()).isEqualTo(pair);
            assertThat(notice.next(pair)).isEqualTo(BlacksmithSelection.empty());
        });
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void aPairIsTakenOnceFromALargerStackAndTheResultGoesToAFreeSlot() {
        BlacksmithSelection<String> pair = pick(STACK_OF_FOUR);

        assertThat(confirm(pair)).isTrue();

        assertThat(slots.get(FIRST)).isEqualTo(STACK_OF_TWO);
        assertThat(slots.get(0)).isEqualTo(RAISED_BOOK);
        assertThat(economy.calls).containsExactly("balance", "withdraw 3");
        assertThat(exchanges).hasSize(1);
        assertThat(notices).extracting(BlacksmithNotice::key).containsExactly(BlacksmithNotice.BOOK);
    }

    @Test
    void twoConfirmsOfAPairInOneTickTakeOnePair() {
        delivery = new CompletableFuture<>();
        BlacksmithSelection<String> pair = pick(STACK_OF_FOUR);

        assertThat(confirm(pair)).isTrue();
        assertThat(confirm(pair)).isFalse();
        delivery.complete(null);
        delivery = null;
        assertThat(confirm(pair)).isTrue();

        assertThat(slots.get(FIRST)).isEqualTo(STACK_OF_TWO);
        assertThat(slots.get(0)).isEqualTo(RAISED_BOOK);
        assertThat(exchanges).hasSize(1);
        assertThat(economy.calls).containsExactly("balance", "withdraw 3");
        assertThat(notices).extracting(BlacksmithNotice::key)
            .containsExactly(BlacksmithNotice.BOOK, BlacksmithNotice.MOVED);
    }

    @Test
    void aPairWhoseStackChangedBeforeTheConfirmTakesNothing() {
        BlacksmithSelection<String> pair = pick(STACK_OF_FOUR);
        slots.set(FIRST, STACK_OF_THREE);

        assertThat(confirm(pair)).isTrue();

        assertThat(slots.get(FIRST)).isEqualTo(STACK_OF_THREE);
        assertThat(slots.get(0)).isNull();
        assertThat(exchanges).isEmpty();
        assertThat(economy.calls).isEmpty();
        assertThat(notices).extracting(BlacksmithNotice::key).containsExactly(BlacksmithNotice.MOVED);
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void aPairWithoutRoomForTheResultIsRefusedBeforeAnythingIsTaken() {
        for (int slot = 0; slot < STORAGE; slot++) {
            slots.set(slot, "dirt*64");
        }
        BlacksmithSelection<String> pair = pick(STACK_OF_FOUR);

        assertThat(confirm(pair)).isTrue();

        assertThat(slots.get(FIRST)).isEqualTo(STACK_OF_FOUR);
        assertThat(economy.calls).isEmpty();
        assertThat(economy.balances.get(PLAYER)).isEqualByComparingTo("100");
        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.key()).isEqualTo(Refusal.Reason.CAPACITY.key());
            assertThat(notice.done()).isFalse();
            assertThat(notice.next(pair)).isEqualTo(pair);
        });
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void anyOtherStackIsNoPair() {
        assertThat(forge.pairs(STACK_OF_FOUR)).isTrue();
        assertThat(forge.pairs(BOOK_ONE)).isFalse();
        assertThat(forge.pairs(VIPER_SWORD)).isFalse();
        BlacksmithSelection<String> selection = select(VIPER_SWORD, STACK_OF_TWO);

        assertThat(confirm(selection)).isTrue();

        assertThat(notices).extracting(BlacksmithNotice::key).containsExactly(BlacksmithPlan.STACKED);
        assertUntouched(VIPER_SWORD, STACK_OF_TWO);
    }

    @Test
    void aPlayerWhoLeftBeforeTheConfirmLosesNothing() {
        BlacksmithSelection<String> selection = select(VIPER_SWORD, MIXED_SWORD);
        slots.connected = false;

        assertThat(confirm(selection)).isTrue();

        assertUntouched(VIPER_SWORD, MIXED_SWORD);
        assertThat(economy.calls).isEmpty();
        assertThat(notices).extracting(BlacksmithNotice::key).containsExactly("exchange.refused.offline");
    }

    @Test
    void twoConfirmsInOneTickChargeOnce() {
        delivery = new CompletableFuture<>();
        BlacksmithSelection<String> selection = select(VIPER_SWORD, MIXED_SWORD);

        assertThat(confirm(selection)).isTrue();
        assertThat(confirm(selection)).isFalse();

        assertThat(exchanges).hasSize(1);
        assertThat(economy.calls).containsExactly("balance", "withdraw 13");
        assertThat(guard.held(PLAYER)).isTrue();
        delivery.complete(null);
        assertThat(guard.held(PLAYER)).isFalse();

        delivery = null;
        assertThat(confirm(selection)).isTrue();

        assertThat(exchanges).hasSize(1);
        assertThat(economy.calls).containsExactly("balance", "withdraw 13");
        assertThat(notices).extracting(BlacksmithNotice::key)
            .containsExactly(BlacksmithNotice.ITEM, BlacksmithNotice.MOVED);
    }

    @Test
    void aReplacementThatFailsIsUndoneAndThePriceRefunded() {
        slots.addFailure = new IllegalStateException("the inventory is locked");
        BlacksmithSelection<String> selection = select(VIPER_SWORD, MIXED_SWORD);

        assertThat(confirm(selection)).isTrue();

        assertUntouched(VIPER_SWORD, MIXED_SWORD);
        assertThat(economy.calls).containsExactly("balance", "withdraw 13", "deposit 13");
        assertThat(notices).extracting(BlacksmithNotice::key).containsExactly("exchange.reverted");
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void aPaymentWithAnUnknownOutcomeIsListedForAnAdminAndNothingIsGiven() {
        economy.withdraws.add(new IllegalStateException("the economy broke"));
        BlacksmithSelection<String> selection = select(VIPER_SWORD, MIXED_SWORD);

        assertThat(confirm(selection)).isTrue();

        assertThat(slots.get(FIRST)).isEqualTo(VIPER_SWORD);
        assertThat(slots.get(SECOND)).isEqualTo(MIXED_SWORD);
        assertThat(reviews.open()).singleElement().satisfies(entry -> {
            assertThat(entry.kind()).isEqualTo(BlacksmithForge.KIND);
            assertThat(entry.outcome()).isEqualTo(ExchangeOutcome.PAYMENT_UNKNOWN);
        });
        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.key()).isEqualTo("exchange.payment-unknown");
            assertThat(notice.tags()).containsEntry("reference", "REF001");
        });
    }

    @Test
    void aFreeCombinationTakesNoPayment() {
        prices = new BlacksmithSettings("money", 0, 0);
        BlacksmithSelection<String> selection = select(VIPER_SWORD, MIXED_SWORD);

        assertThat(confirm(selection)).isTrue();

        assertThat(slots.get(FIRST)).isEqualTo(FORGED);
        assertThat(slots.get(SECOND)).isNull();
        assertThat(economy.calls).isEmpty();
        assertThat(exchanges).singleElement().satisfies(exchange -> assertThat(exchange.payment()).isNull());
        assertThat(notices).extracting(BlacksmithNotice::key).containsExactly(BlacksmithNotice.ITEM
            + BlacksmithNotice.FREE);
    }

    @Test
    void aPlanThatChangedSinceTheMenuShowedItCancels() {
        BlacksmithSelection<String> selection = select(VIPER_SWORD, MIXED_SWORD);
        BlacksmithPlan shown = forge.plan(VIPER_SWORD, MIXED_SWORD, STEVE);
        prices = new BlacksmithSettings("money", 4, 10);

        assertThat(confirm(selection, shown)).isTrue();
        assertThat(confirm(selection, null)).isTrue();

        assertUntouched(VIPER_SWORD, MIXED_SWORD);
        assertThat(exchanges).isEmpty();
        assertThat(notices).extracting(BlacksmithNotice::key)
            .containsExactly(BlacksmithNotice.CHANGED, BlacksmithNotice.CHANGED);
    }

    @Test
    void aConfirmWithFewerThanTwoItemsAsksForThem() {
        slots.set(FIRST, VIPER_SWORD);

        assertThat(confirm(BlacksmithSelection.<String>empty().click(FIRST, VIPER_SWORD))).isTrue();
        assertThat(confirm(BlacksmithSelection.empty())).isTrue();

        assertThat(notices).extracting(BlacksmithNotice::key)
            .containsExactly(BlacksmithNotice.SELECT, BlacksmithNotice.SELECT);
        assertThat(exchanges).isEmpty();
    }

    @Test
    void aResultThatCannotBeMadeEndsWithAnErrorAndReleasesThePlayer() {
        makeFailure = new IllegalStateException("standby");
        BlacksmithSelection<String> selection = select(VIPER_SWORD, MIXED_SWORD);

        assertThat(confirm(selection)).isTrue();

        assertUntouched(VIPER_SWORD, MIXED_SWORD);
        assertThat(errors).containsExactly("blacksmith:confirm");
        assertThat(notices).extracting(BlacksmithNotice::key).containsExactly("exchange.refused.error");
    }
}
