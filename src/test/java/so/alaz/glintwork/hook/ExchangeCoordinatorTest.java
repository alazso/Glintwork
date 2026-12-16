package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import so.alaz.glintwork.hook.Refusal.Reason;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.EconomyProvider;
import so.alaz.taffy.hooks.EconomyResult;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;
import so.alaz.taffy.platform.ThreadTag;

class ExchangeCoordinatorTest {

    private static final UUID PLAYER = new UUID(7, 9);
    private static final ThreadTag ENTITY = ThreadTag.entity(PLAYER);
    private static final Instant NOW = Instant.parse("2026-03-04T05:06:07Z");

    private final List<String> calls = new ArrayList<>();
    private final ScriptedEconomy economy = new ScriptedEconomy(calls);
    private final ScriptedGoods goods = new ScriptedGoods(calls);
    private final FakeThreads threads = new FakeThreads();
    private final MemoryBars bars = new MemoryBars();
    private final List<String> appended = new ArrayList<>();
    private final List<String> warnings = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private Detected<EconomyProvider> detected =
        new Detected<>(new HookStatus("Vault", HookState.ON, "1.7.3", null), economy);
    private boolean standby;
    private Supplier<Optional<Refusal>> policy = Optional::empty;
    private int references;
    private final ReviewList reviews = new ReviewList(List.of(), appended::add, warnings::add, () -> NOW,
        () -> "REF00" + ++references);
    private final ExchangeCoordinator coordinator = new ExchangeCoordinator(new Currencies(bars, () -> detected),
        threads, reviews, () -> standby, (source, error) -> errors.add(source));

    private Exchange charge(String currency, String amount, Goods given) {
        return Exchange.charge(PLAYER, "Steve", "shop", currency, new BigDecimal(amount), () -> policy.get(), given);
    }

    private ExchangeResult run(Exchange exchange) {
        CompletableFuture<ExchangeResult> future = coordinator.run(exchange);
        assertThat(future).isCompleted();
        return future.join();
    }

    private ExchangeResult buy(String amount) {
        return run(charge(Currencies.MONEY, amount, goods));
    }

    private void balance(String amount) {
        economy.balances.put(PLAYER, new BigDecimal(amount));
    }

    @Test
    void aCompletedChargeGivesTheGoods() {
        balance("100");

        ExchangeResult result = buy("40");

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.SUCCESS);
        assertThat(result.success()).isTrue();
        assertThat(calls).containsExactly("check", "balance", "withdraw 40", "check", "commit");
        assertThat(economy.balances.get(PLAYER)).isEqualByComparingTo("60");
        assertThat(reviews.open()).isEmpty();
        assertThat(appended).isEmpty();
        assertThat(errors).isEmpty();
    }

    @Test
    void aShortBalanceIsRefusedBeforeAnyWithdrawal() {
        balance("10");

        ExchangeResult result = buy("40");

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.REFUSED);
        assertThat(result.refusal().reason()).isEqualTo(Reason.BALANCE);
        assertThat(result.messageKey()).isEqualTo("exchange.refused.balance");
        assertThat(result.tags()).containsEntry("currency", "money").containsEntry("amount", "40");
        assertThat(calls).containsExactly("check", "balance");
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void aDeclinedWithdrawalTakesNothing() {
        balance("100");
        economy.withdraws.add(EconomyResult.of(EconomyResult.Status.INSUFFICIENT));
        economy.withdraws.add(EconomyResult.failed("the bank is closed"));

        ExchangeResult shortOfFunds = buy("40");
        ExchangeResult declined = buy("40");

        assertThat(shortOfFunds.outcome()).isEqualTo(ExchangeOutcome.PAYMENT_FAILED);
        assertThat(shortOfFunds.detail()).isEqualTo("insufficient");
        assertThat(declined.outcome()).isEqualTo(ExchangeOutcome.PAYMENT_FAILED);
        assertThat(declined.detail()).isEqualTo("the bank is closed");
        assertThat(declined.tags()).containsEntry("reason", "the bank is closed");
        assertThat(declined.messageKey()).isEqualTo("exchange.payment-failed");
        assertThat(calls).doesNotContain("commit", "deposit 40").filteredOn("withdraw 40"::equals).hasSize(2);
        assertThat(economy.balances.get(PLAYER)).isEqualByComparingTo("100");
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void aGiveThatThrowsAfterAWithdrawalIsRefunded() {
        balance("100");
        goods.commitFailure = new IllegalStateException("no such slot");

        ExchangeResult result = buy("40");

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.REVERTED);
        assertThat(result.refusal()).isNull();
        assertThat(result.messageKey()).isEqualTo("exchange.reverted");
        assertThat(calls).containsExactly("check", "balance", "withdraw 40", "check", "commit", "rollback",
            "deposit 40");
        assertThat(economy.balances.get(PLAYER)).isEqualByComparingTo("100");
        assertThat(reviews.open()).isEmpty();
        assertThat(errors).containsExactly("exchange:give");
    }

    @Test
    void aRefundThatAlsoFailsIsListed() {
        balance("100");
        goods.commitFailure = new IllegalStateException("no such slot");
        economy.deposits.add(EconomyResult.failed("the bank is closed"));
        economy.deposits.add(new IllegalStateException("the bank burned down"));

        ExchangeResult declined = buy("40");
        ExchangeResult thrown = buy("40");

        assertThat(declined.outcome()).isEqualTo(ExchangeOutcome.NEEDS_REVIEW);
        assertThat(thrown.outcome()).isEqualTo(ExchangeOutcome.NEEDS_REVIEW);
        assertThat(declined.messageKey()).isEqualTo("exchange.needs-review");
        assertThat(reviews.open()).extracting(ReviewEntry::reference)
            .containsExactly(declined.reference(), thrown.reference());
        assertThat(declined.tags()).containsEntry("reference", declined.reference());
        assertThat(appended).hasSize(2);
        assertThat(appended.getFirst().split("\t")).containsExactly("OPEN", declined.reference(), NOW.toString(),
            "NEEDS_REVIEW", PLAYER.toString(), "Steve", "shop", "money", "40", "give 1x book",
            "give: java.lang.IllegalStateException: no such slot; undo: DECLINED: the bank is closed;"
                + " refund: not moved");
        assertThat(appended.get(1)).contains("no such slot").contains("the bank burned down")
            .endsWith("refund: unknown");
        assertThat(warnings).hasSize(2);
        assertThat(warnings.getFirst()).contains(declined.reference()).contains("Steve").contains("40 money");
        assertThat(calls).filteredOn("deposit 40"::equals).hasSize(2);
        assertThat(errors).containsExactly("exchange:give", "exchange:undo", "exchange:give", "exchange:undo");
    }

    @Test
    void aProviderThatThrowsDuringTheWithdrawalIsListedAndGivesNothing() {
        balance("100");
        economy.withdraws.add(new IllegalStateException("connection lost"));
        economy.withdraws.add(new IllegalArgumentException("not an amount"));

        ExchangeResult lost = buy("40");
        ExchangeResult bad = buy("40");

        assertThat(lost.outcome()).isEqualTo(ExchangeOutcome.PAYMENT_UNKNOWN);
        assertThat(bad.outcome()).isEqualTo(ExchangeOutcome.PAYMENT_UNKNOWN);
        assertThat(lost.messageKey()).isEqualTo("exchange.payment-unknown");
        assertThat(calls).containsExactly("check", "balance", "withdraw 40", "check", "balance", "withdraw 40");
        assertThat(reviews.open()).extracting(ReviewEntry::reference)
            .containsExactly(lost.reference(), bad.reference());
        assertThat(reviews.open().getFirst().error()).isEqualTo("java.lang.IllegalStateException: connection lost");
        assertThat(reviews.open().getFirst().outcome()).isEqualTo(ExchangeOutcome.PAYMENT_UNKNOWN);
        assertThat(errors).containsExactly("exchange:take", "exchange:take");
    }

    @Test
    void anInventoryFilledDuringTheWithdrawalIsRefunded() {
        balance("100");
        MemorySlots slots = new MemorySlots(2);
        slots.set(0, "dirt*64");
        Goods book = SlotGoods.of(slots).give("book*1").build();
        economy.duringWithdraw = () -> slots.set(1, "stone*64");

        ExchangeResult result = run(charge(Currencies.MONEY, "40", book));

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.REVERTED);
        assertThat(result.refusal().reason()).isEqualTo(Reason.CAPACITY);
        assertThat(calls).containsExactly("balance", "withdraw 40", "deposit 40");
        assertThat(economy.balances.get(PLAYER)).isEqualByComparingTo("100");
        assertThat(slots.slots[0]).isEqualTo("dirt*64");
        assertThat(slots.slots[1]).isEqualTo("stone*64");
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void aProviderAbsentAtEnableIsRefusedWithoutAThrow() {
        Detected<EconomyProvider> found = detected;
        detected = new Detected<>(new HookStatus("Vault", HookState.NOT_INSTALLED, null, null), null);
        balance("100");

        ExchangeResult absent = buy("40");

        assertThat(absent.outcome()).isEqualTo(ExchangeOutcome.REFUSED);
        assertThat(absent.refusal().reason()).isEqualTo(Reason.CURRENCY_UNAVAILABLE);
        assertThat(absent.detail()).isEqualTo(detected.status().describe());
        assertThat(calls).containsExactly("check");
        assertThat(errors).isEmpty();

        detected = found;

        assertThat(buy("40").outcome()).isEqualTo(ExchangeOutcome.SUCCESS);
    }

    @Test
    void aRefusedPolicyTouchesNothing() {
        balance("100");
        policy = () -> Optional.of(Refusal.policy("policy.permission", Map.of("enchantment", "viper")));

        ExchangeResult result = buy("40");

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.REFUSED);
        assertThat(result.messageKey()).isEqualTo("policy.permission");
        assertThat(result.tags()).containsEntry("enchantment", "viper");
        assertThat(calls).isEmpty();
    }

    @Test
    void standbyRefusesEveryExchange() {
        balance("100");
        standby = true;

        assertThat(buy("40").refusal().reason()).isEqualTo(Reason.STANDBY);
        assertThat(run(Exchange.items(PLAYER, "Steve", "dust", Optional::empty, goods)).refusal().reason())
            .isEqualTo(Reason.STANDBY);
        assertThat(calls).isEmpty();
    }

    @Test
    void aChangedSlotAtValidationTouchesNothing() {
        balance("100");
        goods.checks.add(Refusal.of(Reason.SLOTS));

        ExchangeResult result = buy("40");

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.REFUSED);
        assertThat(result.refusal().reason()).isEqualTo(Reason.SLOTS);
        assertThat(calls).containsExactly("check");
    }

    @ParameterizedTest
    @ValueSource(strings = {"-1", "0", "0.001"})
    void anInvalidAmountIsRefused(String amount) {
        balance("100");

        ExchangeResult result = buy(amount);

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.REFUSED);
        assertThat(result.refusal().reason()).isEqualTo(Reason.AMOUNT);
        assertThat(result.detail()).isNotEmpty();
        assertThat(calls).containsExactly("check");
    }

    @Test
    void anUnknownCurrencyIdIsRefused() {
        ExchangeResult result = run(charge("gems", "40", goods));

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.REFUSED);
        assertThat(result.refusal().reason()).isEqualTo(Reason.CURRENCY_UNAVAILABLE);
        assertThat(result.tags()).containsEntry("currency", "gems");
        assertThat(calls).containsExactly("check");
    }

    @Test
    void aThrowingBalanceReadIsRefusedAndNotListed() {
        economy.balanceFailure = new IllegalStateException("no such account");

        ExchangeResult result = buy("40");

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.REFUSED);
        assertThat(result.refusal().reason()).isEqualTo(Reason.ERROR);
        assertThat(calls).containsExactly("check", "balance");
        assertThat(reviews.open()).isEmpty();
        assertThat(errors).containsExactly("exchange:validate");
    }

    @Test
    void anOverdrawnWithdrawalCountsAsPaid() {
        balance("100");
        economy.withdraws.add(EconomyResult.of(EconomyResult.Status.OVERDRAWN));

        assertThat(buy("40").outcome()).isEqualTo(ExchangeOutcome.SUCCESS);
        assertThat(calls).endsWith("check", "commit");
    }

    @Test
    void aRefusedFirstHopToThePlayerIsRefusedAsOffline() {
        balance("100");
        threads.refuse(ENTITY, 1);

        ExchangeResult result = buy("40");

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.REFUSED);
        assertThat(result.refusal().reason()).isEqualTo(Reason.OFFLINE);
        assertThat(calls).isEmpty();
    }

    @Test
    void aRefusedHopNeverCountsAsAThrownProvider() {
        balance("100");
        threads.refuse(ThreadTag.GLOBAL, 1);

        ExchangeResult result = buy("40");

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.REFUSED);
        assertThat(result.refusal().reason()).isEqualTo(Reason.UNAVAILABLE);
        assertThat(calls).containsExactly("check");
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void aPlayerWhoLeavesAfterTheWithdrawalIsRefunded() {
        balance("100");
        threads.refuse(ENTITY, 2);

        ExchangeResult result = buy("40");

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.REVERTED);
        assertThat(result.refusal().reason()).isEqualTo(Reason.OFFLINE);
        assertThat(calls).containsExactly("check", "balance", "withdraw 40", "deposit 40");
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void aPlayerAboveTheHighestLevelPaysInLevelsAndNotInPoints() {
        bars.bars.put(PLAYER, new XpBars.Bar(XpMath.MAX_LEVEL + 1, 0f));

        ExchangeResult points = run(charge(Currencies.XP_POINTS, "5", goods));
        ExchangeResult levels = run(charge(Currencies.XP_LEVELS, "5", goods));

        assertThat(points.outcome()).isEqualTo(ExchangeOutcome.PAYMENT_FAILED);
        assertThat(points.detail()).isEqualTo("the player is above level " + XpMath.MAX_LEVEL);
        assertThat(levels.outcome()).isEqualTo(ExchangeOutcome.SUCCESS);
        assertThat(bars.writes).containsExactly(new XpBars.Bar(XpMath.MAX_LEVEL - 4, 0f));
        assertThat(calls).containsExactly("check", "check", "check", "commit");
        assertThat(reviews.open()).isEmpty();
        assertThat(errors).isEmpty();
    }

    @Test
    void aRefundThatNeverRunsIsListed() {
        balance("100");
        threads.refuse(ENTITY, 2);
        threads.refuse(ThreadTag.GLOBAL, 2);

        ExchangeResult result = buy("40");

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.NEEDS_REVIEW);
        assertThat(calls).containsExactly("check", "balance", "withdraw 40");
        assertThat(reviews.open()).singleElement().extracting(ReviewEntry::error)
            .isEqualTo("give: offline; undo: not run; refund: not moved");
        assertThat(errors).containsExactly("exchange:undo");
    }

    @Test
    void eachStepRunsOnTheThreadTheCurrencyNames() {
        balance("1000");
        economy.tag = ThreadTag.ASYNC;
        buy("40");
        assertThat(threads.tags).containsExactly(ENTITY, ThreadTag.ASYNC, ENTITY);

        threads.tags.clear();
        goods.commitFailure = new IllegalStateException("no such slot");
        buy("40");
        assertThat(threads.tags).containsExactly(ENTITY, ThreadTag.ASYNC, ENTITY, ThreadTag.ASYNC);

        threads.tags.clear();
        economy.tag = ThreadTag.GLOBAL;
        buy("40");
        assertThat(threads.tags).containsExactly(ENTITY, ThreadTag.GLOBAL, ENTITY, ThreadTag.GLOBAL);

        threads.tags.clear();
        goods.commitFailure = null;
        bars.bars.put(PLAYER, new XpBars.Bar(30, 0.5f));
        assertThat(run(charge(Currencies.XP_LEVELS, "20", goods)).outcome()).isEqualTo(ExchangeOutcome.SUCCESS);
        assertThat(threads.tags).containsOnly(ENTITY).hasSize(3);
        assertThat(bars.bars.get(PLAYER)).isEqualTo(new XpBars.Bar(10, 0.5f));
    }

    @Test
    void aFailedRollbackIsListedAndTheRefundIsStillTried() {
        balance("100");
        goods.commitFailure = new IllegalStateException("no such slot");
        goods.rollbackAnswer = false;

        ExchangeResult result = buy("40");

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.NEEDS_REVIEW);
        assertThat(calls).filteredOn("deposit 40"::equals).hasSize(1);
        assertThat(economy.balances.get(PLAYER)).isEqualByComparingTo("100");
        assertThat(reviews.open()).singleElement().extracting(ReviewEntry::error).asString()
            .contains("undo: items not put back").endsWith("refund: moved");
    }

    @Test
    void aRollbackThatThrowsCountsAsFailed() {
        balance("100");
        goods.commitFailure = new IllegalStateException("no such slot");
        goods.rollbackFailure = new IllegalStateException("worse");

        assertThat(buy("40").outcome()).isEqualTo(ExchangeOutcome.NEEDS_REVIEW);
        assertThat(errors).containsExactly("exchange:give", "exchange:give");
    }

    @Test
    void aCheckThatThrowsAfterTheWithdrawalIsRefunded() {
        balance("100");
        goods.checks.add(ScriptedGoods.ALLOW);
        goods.checks.add(new IllegalStateException("no inventory"));

        ExchangeResult result = buy("40");

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.REVERTED);
        assertThat(result.refusal().reason()).isEqualTo(Reason.ERROR);
        assertThat(calls).containsExactly("check", "balance", "withdraw 40", "check", "deposit 40");
        assertThat(errors).containsExactly("exchange:give");
    }

    @Test
    void anItemOnlyExchangeNeedsNoCurrency() {
        Exchange exchange = Exchange.items(PLAYER, "Steve", "dust", Optional::empty, goods);

        assertThat(run(exchange).outcome()).isEqualTo(ExchangeOutcome.SUCCESS);

        goods.checks.add(Refusal.of(Reason.CAPACITY));
        assertThat(run(exchange).outcome()).isEqualTo(ExchangeOutcome.REFUSED);

        goods.checks.add(ScriptedGoods.ALLOW);
        goods.checks.add(Refusal.of(Reason.SLOTS));
        ExchangeResult changed = run(exchange);
        assertThat(changed.outcome()).isEqualTo(ExchangeOutcome.REFUSED);
        assertThat(changed.refusal().reason()).isEqualTo(Reason.SLOTS);

        goods.commitFailure = new IllegalStateException("no such slot");
        ExchangeResult reverted = run(exchange);
        assertThat(reverted.outcome()).isEqualTo(ExchangeOutcome.REVERTED);
        assertThat(reverted.tags()).isEmpty();
        assertThat(reviews.open()).isEmpty();

        goods.rollbackAnswer = false;
        ExchangeResult review = run(exchange);
        assertThat(review.outcome()).isEqualTo(ExchangeOutcome.NEEDS_REVIEW);
        ReviewEntry entry = reviews.open().getFirst();
        assertThat(entry.reference()).isEqualTo(review.reference());
        assertThat(entry.currency()).isEqualTo("-");
        assertThat(entry.amount()).isEqualTo("-");
        assertThat(entry.error()).endsWith("undo: items not put back; refund: none");

        threads.refuse(ENTITY, threads.tags.size() + 2);
        assertThat(run(exchange).refusal().reason()).isEqualTo(Reason.OFFLINE);
        assertThat(calls).doesNotContain("balance").noneMatch(call -> call.startsWith("withdraw"))
            .noneMatch(call -> call.startsWith("deposit"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"none", "policy", "standby", "check", "balance", "withdraw", "second check", "commit",
        "rollback", "deposit", "describe", "dispatcher", "log", "thread"})
    void theFutureNeverCompletesExceptionally(String thrower) {
        balance("100");
        RuntimeException thrown = new IllegalStateException(thrower);
        boolean failedGive = List.of("rollback", "deposit", "describe", "log").contains(thrower);
        if (failedGive) {
            goods.commitFailure = new IllegalStateException("no such slot");
            economy.deposits.add(EconomyResult.failed("closed"));
        }
        ExchangeCoordinator subject = coordinator;
        switch (thrower) {
            case "policy" -> policy = () -> {
                throw thrown;
            };
            case "standby" -> subject = new ExchangeCoordinator(new Currencies(bars, () -> detected), threads,
                reviews, () -> {
                    throw thrown;
                }, (source, error) -> errors.add(source));
            case "check" -> goods.checks.add(thrown);
            case "balance" -> economy.balanceFailure = thrown;
            case "withdraw" -> economy.withdraws.add(thrown);
            case "second check" -> {
                goods.checks.add(ScriptedGoods.ALLOW);
                goods.checks.add(thrown);
            }
            case "commit" -> goods.commitFailure = thrown;
            case "rollback" -> goods.rollbackFailure = thrown;
            case "deposit" -> {
                economy.deposits.clear();
                economy.deposits.add(thrown);
            }
            case "describe" -> goods.describeFailure = thrown;
            case "dispatcher" -> threads.failure = thrown;
            case "log" -> subject = new ExchangeCoordinator(new Currencies(bars, () -> detected), threads,
                new ReviewList(List.of(), line -> {
                    throw thrown;
                }, warnings::add, () -> NOW, () -> "REF001"), () -> standby, (source, error) -> errors.add(source));
            case "thread" -> economy.threadFailure = thrown;
            default -> { }
        }

        CompletableFuture<ExchangeResult> future = subject.run(charge(Currencies.MONEY, "40", goods));

        assertThat(future).isCompleted();
        assertThat(future.join().outcome()).isNotNull();
        if (thrower.equals("policy") || thrower.equals("standby") || thrower.equals("check")
            || thrower.equals("thread")) {
            assertThat(future.join().refusal().reason()).isEqualTo(Reason.ERROR);
            assertThat(calls).doesNotContain("withdraw 40");
        }
        if (thrower.equals("log")) {
            assertThat(future.join().outcome()).isEqualTo(ExchangeOutcome.NEEDS_REVIEW);
            assertThat(future.join().reference()).isNull();
            assertThat(errors).contains("exchange:log");
        }
    }
    private ExchangeResult pay(String amount) {
        return run(Exchange.pay(PLAYER, "Steve", "tinkerer", Currencies.MONEY, new BigDecimal(amount),
            () -> policy.get(), goods));
    }

    @Test
    void aPayoutGivesTheGoodsAndThenDepositsWithoutReadingTheBalance() {
        ExchangeResult result = pay("40");

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.SUCCESS);
        assertThat(calls).containsExactly("check", "check", "commit", "deposit 40");
        assertThat(economy.balances.get(PLAYER)).isEqualByComparingTo("40");
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void aDeclinedPayoutTakesTheGoodsBack() {
        economy.deposits.add(EconomyResult.failed("closed"));

        ExchangeResult result = pay("40");

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.PAYMENT_FAILED);
        assertThat(result.messageKey()).isEqualTo("exchange.payment-failed");
        assertThat(calls).containsExactly("check", "check", "commit", "deposit 40", "undo");
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void aPayoutWhoseGoodsCannotBeTakenBackIsListed() {
        economy.deposits.add(EconomyResult.failed("closed"));
        goods.undoFailure = new IllegalStateException("gone");

        ExchangeResult result = pay("40");

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.NEEDS_REVIEW);
        assertThat(errors).containsExactly("exchange:undo");
        assertThat(reviews.open()).singleElement().satisfies(entry -> {
            assertThat(entry.amount()).isEqualTo(ReviewList.PAYOUT + "40");
            assertThat(entry.error()).startsWith("pay: ").endsWith(": closed; undo: goods not taken back");
        });
    }

    @Test
    void aPayoutWhoseGoodsAreRefusedAtTheGiveStepPaysNothing() {
        goods.checks.add(ScriptedGoods.ALLOW);
        goods.checks.add(Refusal.of(Reason.SLOTS));

        ExchangeResult result = pay("40");

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.REFUSED);
        assertThat(result.refusal().reason()).isEqualTo(Reason.SLOTS);
        assertThat(calls).containsExactly("check", "check");
    }

    @Test
    void aPayoutWhoseTakeBackNeverRunsIsListed() {
        threads.refuse(ThreadTag.GLOBAL, 1);
        threads.refuse(ENTITY, 3);

        ExchangeResult result = pay("40");

        assertThat(result.outcome()).isEqualTo(ExchangeOutcome.NEEDS_REVIEW);
        assertThat(errors).containsExactly("exchange:undo");
        assertThat(reviews.open()).singleElement().satisfies(entry ->
            assertThat(entry.error()).isEqualTo("pay: not run; undo: goods not taken back"));
    }
}
