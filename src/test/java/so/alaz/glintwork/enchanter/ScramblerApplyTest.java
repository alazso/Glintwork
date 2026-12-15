package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.enchanter.ScramblerApply.Outcome;
import so.alaz.glintwork.enchanter.ScramblerApply.Plan;
import so.alaz.glintwork.enchanter.ScramblerApply.Target;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeOutcome;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.MemorySlots;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.glintwork.item.Book;

class ScramblerApplyTest {

    private static final UUID STEVE = new UUID(3, 4);
    private static final int SLOT = 2;
    private static final Book VIPER = new Book("viper", 3, 90, 10);
    private static final Categories CATEGORIES = ShopFixtures.shipped();
    private static final Category LEGENDARY = CATEGORIES.find("legendary").orElseThrow();
    private static final EnchantmentRegistry ENCHANTMENTS = ShopFixtures.registry(
        ShopFixtures.enchantment("viper", true, 3, "common", "rare", "legendary"),
        ShopFixtures.enchantment("wither", false, 2, "common"),
        ShopFixtures.enchantment("homeless", true, 1, "gone"),
        ShopFixtures.enchantment("twins", true, 1, "zeta", "alpha", "gone"));
    private static final ExchangeResult DONE = new ExchangeResult(ExchangeOutcome.SUCCESS, null, "", null, Map.of());

    private BiFunction<String, Book, String> rewrite = (item, book) -> "book_" + book.success() + "_"
        + book.destroy() + "*1";
    private final List<Exchange> exchanges = new ArrayList<>();
    private CompletableFuture<ExchangeResult> ending = CompletableFuture.completedFuture(DONE);
    private final List<ScramblerNotice> notices = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private final MemorySlots slots = new MemorySlots(36);
    private final ScramblerApply<String> applying = new ScramblerApply<>(() -> CATEGORIES, () -> ENCHANTMENTS,
        ShopFixtures.scripted(5, 7), (item, book) -> rewrite.apply(item, book), exchange -> {
            exchanges.add(exchange);
            return ending;
        }, guard, (player, notice) -> {
            assertThat(player).isEqualTo(STEVE);
            notices.add(notice);
            return CompletableFuture.completedFuture(true);
        }, (source, error) -> errors.add(source));

    private static Target book(Book book) {
        return new Target(book, false, 1, true, false);
    }

    private static Plan plan(Target target, boolean creativeClick) {
        return ScramblerApply.plan(target, creativeClick, CATEGORIES, ENCHANTMENTS, ShopFixtures.scripted(5, 7));
    }

    private boolean apply(Plan plan) {
        return applying.apply(new LostBookOpen.Holder<>(STEVE, "Steve", slots), SLOT, "book*1", "scrambler*3", plan);
    }

    @Test
    void aBookGetsNewRatesFromTheRangesOfItsRarestCategoryAndKeepsItsEnchantmentAndLevel() {
        Plan plan = plan(book(VIPER), false);

        assertThat(plan).isEqualTo(new Plan(Outcome.APPLIED, VIPER, new Book("viper", 3, 30, 22), LEGENDARY, null));
        assertThat(plan.cancels(false)).isTrue();
        assertThat(plan.cancels(true)).isTrue();
        assertThat(applying.plan(book(VIPER), false).next()).isEqualTo(new Book("viper", 3, 30, 22));
    }

    @Test
    void eachRateIsDrawnFromTheWholeRangeOfTheCategory() {
        Plan lowest = ScramblerApply.plan(book(VIPER), false, CATEGORIES, ENCHANTMENTS, ShopFixtures.scripted(0, 0));
        Plan highest = ScramblerApply.plan(book(VIPER), false, CATEGORIES, ENCHANTMENTS, ShopFixtures.highest());

        assertThat(lowest.next()).isEqualTo(new Book("viper", 3, 25, 15));
        assertThat(highest.next()).isEqualTo(new Book("viper", 3, 50, 35));
    }

    @Test
    void theCategoryIsTheRarestThatOffersTheEnchantmentAndTheSmallestIdAmongEquals() {
        Categories even = ShopFixtures.categories("categories:\n"
            + ShopFixtures.entry("zeta", 1, "xp_levels", "{min: 1, max: 1}", "{min: 2, max: 2}", "{min: 1, max: 1}")
            + ShopFixtures.entry("alpha", 1, "xp_levels", "{min: 3, max: 3}", "{min: 4, max: 4}",
            "{min: 1, max: 1}"));

        assertThat(ScramblerApply.category("viper", CATEGORIES, ENCHANTMENTS)).contains(LEGENDARY);
        assertThat(ScramblerApply.category("twins", even, ENCHANTMENTS)).map(Category::id).contains("alpha");
        assertThat(ScramblerApply.category("wither", CATEGORIES, ENCHANTMENTS)).isEmpty();
        assertThat(ScramblerApply.category("homeless", CATEGORIES, ENCHANTMENTS)).isEmpty();
        assertThat(ScramblerApply.category("missing", CATEGORIES, ENCHANTMENTS)).isEmpty();
        assertThat(CATEGORIES.rarest(List.of("common", "mythical", "gone"))).map(Category::id).contains("mythical");
        assertThat(CATEGORIES.rarest(List.of())).isEmpty();
    }

    @Test
    void aBookWithoutRatesToDrawIsRefused() {
        assertThat(plan(book(new Book("wither", 1, 50, 50)), false))
            .isEqualTo(new Plan(Outcome.REFUSED, null, null, null, "scrambler.refused.unknown-enchantment"));
        assertThat(plan(book(new Book("missing", 1, 50, 50)), false).message())
            .isEqualTo("scrambler.refused.unknown-enchantment");
        assertThat(plan(book(new Book("homeless", 1, 50, 50)), false))
            .isEqualTo(new Plan(Outcome.REFUSED, null, null, null, "scrambler.refused.no-category"));
    }

    @Test
    void aStackOfBooksAndTheCreativeInventoryAreRefusedAndACreativeRefusalLeavesTheClickAlone() {
        Plan stacked = plan(new Target(VIPER, false, 2, true, false), false);
        Plan creative = plan(book(VIPER), true);

        assertThat(stacked).isEqualTo(new Plan(Outcome.REFUSED, null, null, null, "scrambler.refused.stacked-book"));
        assertThat(stacked.cancels(false)).isTrue();
        assertThat(creative.message()).isEqualTo("scrambler.refused.creative");
        assertThat(creative.cancels(true)).isFalse();
        assertThat(plan(new Target(VIPER, false, 2, false, false), true).message())
            .isEqualTo("scrambler.refused.creative");
    }

    @Test
    void outsideTheOwnInventoryABookOrAMarkedItemMissesAndAnyOtherItemPasses() {
        Plan book = plan(new Target(VIPER, false, 1, false, false), false);

        assertThat(book).isEqualTo(new Plan(Outcome.MISSED, null, null, null, "scrambler.refused.other-inventory"));
        assertThat(book.cancels(false)).isFalse();
        assertThat(plan(new Target(null, false, 1, false, true), false))
            .isEqualTo(new Plan(Outcome.MISSED, null, null, null, "scrambler.refused.not-a-book"));
        assertThat(plan(new Target(null, false, 1, false, false), false).outcome()).isEqualTo(Outcome.PASS);
    }

    @Test
    void anItemThatIsNoBookMissesAndATokenPasses() {
        Plan sword = plan(new Target(null, false, 1, true, true), false);

        assertThat(sword).isEqualTo(new Plan(Outcome.MISSED, null, null, null, "scrambler.refused.not-a-book"));
        assertThat(sword.cancels(false)).isFalse();
        assertThat(plan(new Target(null, true, 5, true, false), false))
            .isEqualTo(new Plan(Outcome.PASS, null, null, null, null));
        assertThat(plan(new Target(null, true, 1, false, true), true).outcome()).isEqualTo(Outcome.PASS);
    }

    @Test
    void aScramblerThatIsAlsoABookADustOrAScrollIsUsedAsThat() {
        assertThat(ScramblerApply.uses(true, false)).isTrue();
        assertThat(ScramblerApply.uses(true, true)).isFalse();
        assertThat(ScramblerApply.uses(false, false)).isFalse();
    }

    @Test
    void theAppliedScramblerTakesOneFromTheCursorAndRewritesTheBookInOneExchange() {
        Plan plan = plan(book(VIPER), false);

        assertThat(apply(plan)).isTrue();

        assertThat(exchanges).singleElement().satisfies(exchange -> {
            assertThat(exchange.player()).isEqualTo(STEVE);
            assertThat(exchange.kind()).isEqualTo("scrambler");
            assertThat(exchange.payment()).isNull();
            assertThat(exchange.policy().get()).isEmpty();
            assertThat(exchange.goods().describe())
                .isEqualTo("take 1 of scrambler*3@-1; replace book*1@2 with book_30_22*1");
        });
        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.done()).isTrue();
            assertThat(notice.key()).isEqualTo(ScramblerNotice.APPLIED);
            assertThat(notice.tags()).isEqualTo(Map.of("enchantment", "viper", "level", "III", "old_success", "90",
                "old_destroy", "10", "success", "30", "destroy", "22"));
            assertThat(notice.named()).isEqualTo(Map.of("enchantment", "enchant.viper.name"));
            assertThat(notice.plan()).isEqualTo(plan);
        });
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void aPassDoesNothingAndARefusalOrAMissTellsThePlayerAndStartsNoExchange() {
        assertThat(apply(plan(new Target(null, true, 1, true, false), false))).isFalse();
        assertThat(apply(plan(book(new Book("homeless", 1, 50, 50)), false))).isTrue();
        assertThat(apply(plan(new Target(null, false, 1, true, false), false))).isTrue();

        assertThat(exchanges).isEmpty();
        assertThat(notices).extracting(ScramblerNotice::key)
            .containsExactly("scrambler.refused.no-category", "scrambler.refused.not-a-book");
        assertThat(notices).allSatisfy(notice -> {
            assertThat(notice.done()).isFalse();
            assertThat(notice.plan()).isNull();
        });
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void aSecondClickWhileTheExchangeRunsIsBusyAndTheNoticeOfTheFirstFollows() {
        ending = new CompletableFuture<>();
        Plan plan = plan(book(VIPER), false);

        assertThat(apply(plan)).isTrue();
        assertThat(apply(plan)).isFalse();

        assertThat(ScramblerApply.busy(plan, false, false)).isTrue();
        assertThat(ScramblerApply.busy(plan, false, true)).isFalse();
        assertThat(ScramblerApply.busy(plan(book(VIPER), true), true, false)).isFalse();
        assertThat(exchanges).hasSize(1);
        assertThat(notices).isEmpty();
        ending.complete(DONE);
        assertThat(notices).extracting(ScramblerNotice::key).containsExactly(ScramblerNotice.APPLIED);
        assertThat(guard.held(STEVE)).isFalse();
        assertThat(ScramblerNotice.busy()).isEqualTo(new ScramblerNotice(false, "scrambler.busy", Map.of(), Map.of(),
            null));
    }

    @Test
    void anExchangeThatDidNotGoThroughKeepsItsMessageAndHoldsNoPlan() {
        ending = CompletableFuture.completedFuture(new ExchangeResult(ExchangeOutcome.REFUSED,
            Refusal.of(Refusal.Reason.SLOTS), "", null, Map.of()));
        apply(plan(book(VIPER), false));
        ending = CompletableFuture.completedFuture(new ExchangeResult(ExchangeOutcome.NEEDS_REVIEW, null, "boom",
            "REF001", Map.of("reference", "REF001")));
        apply(plan(book(VIPER), false));

        assertThat(notices).extracting(ScramblerNotice::key)
            .containsExactly("exchange.refused.slots", "exchange.needs-review");
        assertThat(notices).allSatisfy(notice -> {
            assertThat(notice.done()).isFalse();
            assertThat(notice.plan()).isNull();
        });
        assertThat(notices.getLast().tags()).containsEntry("reference", "REF001").containsEntry("reason", "");
    }

    @Test
    void theGuardIsFreeWhenRewritingTheBookThrowsOrThePlanIsNotWhole() {
        rewrite = (item, book) -> {
            throw new AssertionError("no item");
        };
        assertThat(apply(plan(book(VIPER), false))).isTrue();
        assertThat(apply(new Plan(Outcome.APPLIED, VIPER, null, LEGENDARY, null))).isTrue();

        assertThat(exchanges).isEmpty();
        assertThat(notices).containsExactly(ScramblerNotice.error(), ScramblerNotice.error());
        assertThat(errors).containsExactly("scrambler:open", "scrambler:open");
        assertThat(guard.held(STEVE)).isFalse();
        assertThatNullPointerException().isThrownBy(() -> ScramblerNotice.applied(DONE,
            new Plan(Outcome.APPLIED, null, VIPER, LEGENDARY, null)));
    }
}
