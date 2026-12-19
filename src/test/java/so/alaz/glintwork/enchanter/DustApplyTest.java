package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.enchanter.DustApply.Outcome;
import so.alaz.glintwork.enchanter.DustApply.Plan;
import so.alaz.glintwork.enchanter.DustApply.Target;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeOutcome;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.MemorySlots;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.Dust;

class DustApplyTest {

    private static final UUID STEVE = new UUID(3, 4);
    private static final int SLOT = 2;
    private static final Book VIPER = new Book("viper", 3, 40, 25);
    private static final Dust SUCCESS = new Dust(Dust.Kind.SUCCESS, 25);
    private static final Dust DESTROY = new Dust(Dust.Kind.DESTROY, 10);
    private static final Dust MYSTERY = new Dust(Dust.Kind.MYSTERY, 30);
    private static final ExchangeResult DONE = new ExchangeResult(ExchangeOutcome.SUCCESS, null, "", null, Map.of());

    private BiFunction<String, Book, String> rewrite = (item, book) -> "book_" + book.success() + "_"
        + book.destroy() + "*1";
    private final List<Exchange> exchanges = new ArrayList<>();
    private CompletableFuture<ExchangeResult> ending = CompletableFuture.completedFuture(DONE);
    private final List<DustNotice> notices = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private final MemorySlots slots = new MemorySlots(36);
    private final DustApply<String> applying = new DustApply<>((item, book) -> rewrite.apply(item, book),
        exchange -> {
            exchanges.add(exchange);
            return ending;
        }, guard, (player, notice) -> {
            assertThat(player).isEqualTo(STEVE);
            notices.add(notice);
            return CompletableFuture.completedFuture(true);
        }, (source, error) -> errors.add(source));

    private static Target book(Book book) {
        return new Target(book, 1, false, true);
    }

    private boolean apply(Dust dust, Book book, Plan plan) {
        return applying.apply(new LostBookOpen.Holder<>(STEVE, "Steve", slots), SLOT, "book*1", "dust*3", dust, book,
            plan);
    }

    @ParameterizedTest(name = "success {0} plus {1} is {2}")
    @CsvSource({"40, 25, 65", "0, 1, 1", "90, 25, 100", "99, 100, 100", "75, 25, 100"})
    void successDustRaisesTheSuccessRateUpTo100(int held, int percent, int expected) {
        Plan plan = DustApply.plan(new Dust(Dust.Kind.SUCCESS, percent), book(new Book("viper", 3, held, 25)), false);

        assertThat(plan.outcome()).isEqualTo(Outcome.APPLIED);
        assertThat(plan.next()).isEqualTo(new Book("viper", 3, expected, 25));
        assertThat(plan.message()).isNull();
        assertThat(plan.cancels(false)).isTrue();
    }

    @ParameterizedTest(name = "success {0}: destroy {1} minus {2} is {3}")
    @CsvSource({"40, 25, 10, 15", "40, 100, 1, 99", "40, 5, 10, 0", "40, 1, 100, 0", "40, 10, 10, 0",
        "99, 50, 10, 40"})
    void destroyDustLowersTheDestroyRateDownTo0(int success, int held, int percent, int expected) {
        Plan plan = DustApply.plan(new Dust(Dust.Kind.DESTROY, percent), book(new Book("viper", 3, success, held)),
            false);

        assertThat(plan.outcome()).isEqualTo(Outcome.APPLIED);
        assertThat(plan.next()).isEqualTo(new Book("viper", 3, success, expected));
    }

    @ParameterizedTest(name = "destroy {1} on success {0}")
    @CsvSource({"100, 0", "100, 25", "100, 100"})
    void destroyDustOnABookThatNeverFailsIsRefused(int success, int destroy) {
        Plan plan = DustApply.plan(DESTROY, book(new Book("viper", 3, success, destroy)), false);

        assertThat(plan).isEqualTo(new Plan(Outcome.REFUSED, null, "dust.refused.never-fails", Map.of()));
        assertThat(plan.cancels(false)).isTrue();
        assertThat(plan.cancels(true)).isFalse();
    }

    @Test
    void aBookAtTheLimitOfItsRateIsRefused() {
        Plan full = DustApply.plan(SUCCESS, book(new Book("viper", 3, 100, 25)), false);
        Plan empty = DustApply.plan(DESTROY, book(new Book("viper", 3, 40, 0)), false);

        assertThat(full).isEqualTo(new Plan(Outcome.REFUSED, null, "dust.refused.success-full", Map.of()));
        assertThat(empty).isEqualTo(new Plan(Outcome.REFUSED, null, "dust.refused.destroy-empty", Map.of()));
        assertThat(DustApply.plan(DESTROY, book(new Book("viper", 3, 100, 25)), false))
            .isEqualTo(new Plan(Outcome.REFUSED, null, "dust.refused.never-fails", Map.of()));
        assertThat(DustApply.plan(SUCCESS, book(new Book("viper", 3, 40, 0)), false).outcome())
            .isEqualTo(Outcome.APPLIED);
    }

    @Test
    void aStackOfBooksABookElsewhereAndTheCreativeInventoryAreRefused() {
        assertThat(DustApply.plan(SUCCESS, new Target(VIPER, 2, false, true), false).message())
            .isEqualTo("dust.refused.stacked-book");
        assertThat(DustApply.plan(DESTROY, new Target(VIPER, 1, false, false), false).message())
            .isEqualTo("dust.refused.other-inventory");
        assertThat(DustApply.plan(SUCCESS, book(VIPER), true).message()).isEqualTo("dust.refused.creative");
        assertThat(DustApply.plan(SUCCESS, new Target(VIPER, 2, false, false), true).outcome())
            .isEqualTo(Outcome.REFUSED);
    }

    @Test
    void failedAndMysteryDustOnABookAreRefused() {
        assertThat(DustApply.plan(Dust.FAILED, book(VIPER), false))
            .isEqualTo(new Plan(Outcome.REFUSED, null, "dust.refused.failed", Map.of()));
        assertThat(DustApply.plan(MYSTERY, book(VIPER), false))
            .isEqualTo(new Plan(Outcome.REFUSED, null, "dust.refused.mystery", Map.of()));
    }

    @Test
    void successAndDestroyDustOnAnItemThatIsNoBookMissAndLeaveTheClickAlone() {
        Target sword = new Target(null, 1, false, true);

        assertThat(DustApply.plan(SUCCESS, sword, false))
            .isEqualTo(new Plan(Outcome.MISSED, null, "dust.refused.not-a-book", Map.of()));
        assertThat(DustApply.plan(DESTROY, sword, false).outcome()).isEqualTo(Outcome.MISSED);
        assertThat(DustApply.plan(DESTROY, sword, false).cancels(false)).isFalse();
    }

    @Test
    void aDustOnADustAndAFailedOrMysteryDustOnAnotherItemPass() {
        Plan pass = new Plan(Outcome.PASS, null, null, Map.of());

        assertThat(DustApply.plan(SUCCESS, new Target(null, 4, true, true), false)).isEqualTo(pass);
        assertThat(DustApply.plan(Dust.FAILED, new Target(null, 1, true, true), false)).isEqualTo(pass);
        assertThat(DustApply.plan(Dust.FAILED, new Target(null, 1, false, true), false)).isEqualTo(pass);
        assertThat(DustApply.plan(MYSTERY, new Target(null, 1, false, false), true)).isEqualTo(pass);
        assertThat(pass.cancels(false)).isFalse();
        assertThat(apply(SUCCESS, null, pass)).isFalse();
        assertThat(notices).isEmpty();
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void aDustInTheClickedSlotIsNeverADustApplication() {
        assertThat(DustApply.plan(SUCCESS, new Target(null, 1, true, true), false).outcome())
            .isEqualTo(Outcome.PASS);
        assertThat(DustApply.plan(SUCCESS, new Target(VIPER, 1, true, true), false).outcome())
            .isEqualTo(Outcome.PASS);
    }

    @Test
    void aBookOnTheCursorIsLeftToTheBookHandlerAlsoWhenItIsADust() {
        assertThat(DustApply.uses(true, false)).isTrue();
        assertThat(DustApply.uses(false, true)).isFalse();
        assertThat(DustApply.uses(true, true)).isFalse();
        assertThat(DustApply.uses(false, false)).isFalse();
    }

    @Test
    void aRefusalInTheCreativeInventoryLeavesTheClickAlone() {
        Plan refused = DustApply.plan(SUCCESS, book(VIPER), true);

        assertThat(refused.cancels(true)).isFalse();
        assertThat(refused.cancels(false)).isTrue();
        assertThat(DustApply.plan(SUCCESS, book(VIPER), false).cancels(true)).isTrue();
    }

    @Test
    void anAppliedDustTakesOneFromTheCursorAndRewritesTheBookInOneExchange() {
        assertThat(apply(SUCCESS, VIPER, DustApply.plan(SUCCESS, book(VIPER), false))).isTrue();

        assertThat(exchanges).singleElement().satisfies(exchange -> {
            assertThat(exchange.player()).isEqualTo(STEVE);
            assertThat(exchange.playerName()).isEqualTo("Steve");
            assertThat(exchange.kind()).isEqualTo("dust");
            assertThat(exchange.payment()).isNull();
            assertThat(exchange.policy().get()).isEmpty();
            assertThat(exchange.goods().describe())
                .isEqualTo("take 1 of dust*3@-1; replace book*1@2 with book_65_25*1");
        });
        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.done()).isTrue();
            assertThat(notice.key()).isEqualTo("dust.applied.success");
            assertThat(notice.tags()).containsEntry("enchantment", "viper").containsEntry("level", "III")
                .containsEntry("percent", "25").containsEntry("from", "40").containsEntry("to", "65");
            assertThat(notice.named()).containsEntry("enchantment", "enchant.viper.name");
        });
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void anAppliedDestroyDustNamesTheDestroyRates() {
        apply(DESTROY, VIPER, DustApply.plan(DESTROY, book(VIPER), false));

        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.key()).isEqualTo("dust.applied.destroy");
            assertThat(notice.tags()).containsEntry("from", "25").containsEntry("to", "15");
        });
    }

    @Test
    void aRefusalAndAMissTellThePlayerAndStartNoExchange() {
        assertThat(apply(Dust.FAILED, VIPER, DustApply.plan(Dust.FAILED, book(VIPER), false))).isTrue();
        assertThat(apply(SUCCESS, null, DustApply.plan(SUCCESS, new Target(null, 1, false, true), false))).isTrue();

        assertThat(exchanges).isEmpty();
        assertThat(notices).extracting(DustNotice::key)
            .containsExactly("dust.refused.failed", "dust.refused.not-a-book");
        assertThat(notices).allSatisfy(notice -> assertThat(notice.done()).isFalse());
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void aSecondClickWhileTheExchangeRunsAppliesNothing() {
        ending = new CompletableFuture<>();
        Plan plan = DustApply.plan(SUCCESS, book(VIPER), false);

        assertThat(apply(SUCCESS, VIPER, plan)).isTrue();
        assertThat(apply(SUCCESS, VIPER, plan)).isFalse();

        assertThat(exchanges).hasSize(1);
        assertThat(notices).isEmpty();
        ending.complete(DONE);
        assertThat(notices).extracting(DustNotice::key).containsExactly("dust.applied.success");
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void anExchangeThatIsRefusedKeepsItsMessage() {
        ending = CompletableFuture.completedFuture(new ExchangeResult(ExchangeOutcome.REFUSED,
            Refusal.of(Refusal.Reason.SLOTS), "", null, Map.of()));
        apply(SUCCESS, VIPER, DustApply.plan(SUCCESS, book(VIPER), false));
        ending = CompletableFuture.completedFuture(new ExchangeResult(ExchangeOutcome.NEEDS_REVIEW, null, "boom",
            "REF001", Map.of("reference", "REF001")));
        apply(SUCCESS, VIPER, DustApply.plan(SUCCESS, book(VIPER), false));

        assertThat(notices).extracting(DustNotice::key)
            .containsExactly("exchange.refused.slots", "exchange.needs-review");
        assertThat(notices).allSatisfy(notice -> assertThat(notice.done()).isFalse());
        assertThat(notices.getLast().tags()).containsEntry("reference", "REF001").containsEntry("reason", "");
    }

    @Test
    void theGuardIsFreeWhenRewritingTheBookThrowsOrThePlanIsNotWhole() {
        rewrite = (item, book) -> {
            throw new AssertionError("no item");
        };
        assertThat(apply(SUCCESS, VIPER, DustApply.plan(SUCCESS, book(VIPER), false))).isTrue();
        assertThat(apply(SUCCESS, VIPER, new Plan(Outcome.APPLIED, null, null, Map.of()))).isTrue();
        assertThat(apply(SUCCESS, null, new Plan(Outcome.APPLIED, VIPER, null, Map.of()))).isTrue();

        assertThat(exchanges).isEmpty();
        assertThat(notices).containsExactly(DustNotice.error(), DustNotice.error(), DustNotice.error());
        assertThat(errors).containsExactly("dust:open", "dust:open", "dust:open");
        assertThat(guard.held(STEVE)).isFalse();
    }
}
