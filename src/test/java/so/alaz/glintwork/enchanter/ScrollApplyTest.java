package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.ScrollSettings;
import so.alaz.glintwork.definition.IntRange;
import so.alaz.glintwork.enchanter.ScrollApply.Outcome;
import so.alaz.glintwork.enchanter.ScrollApply.Plan;
import so.alaz.glintwork.enchanter.ScrollApply.Target;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeOutcome;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.MemorySlots;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.Scroll;

class ScrollApplyTest {

    private static final UUID STEVE = new UUID(3, 4);
    private static final int SLOT = 2;
    private static final ItemState SWORD = ItemState.EMPTY.with("viper", 3).with("adrenaline", 1)
        .with("lifesteal", 2);
    private static final ScrollSettings SETTINGS = new ScrollSettings(new IntRange(30, 70), new IntRange(5, 20));
    private static final Predicate<String> ACTIVE = id -> true;
    private static final ExchangeResult DONE = new ExchangeResult(ExchangeOutcome.SUCCESS, null, "", null, Map.of());

    private BiFunction<String, Plan, String> change = (item, plan) -> "changed*1";
    private final List<Exchange> exchanges = new ArrayList<>();
    private CompletableFuture<ExchangeResult> ending = CompletableFuture.completedFuture(DONE);
    private final List<ScrollNotice> notices = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private final MemorySlots slots = new MemorySlots(36);
    private RandomGenerator random = ShopFixtures.scripted(1, 10, 3);
    private final ScrollApply<String> applying = new ScrollApply<>(() -> SETTINGS, ACTIVE, new RandomGenerator() {
        @Override
        public long nextLong() {
            return random.nextLong();
        }

        @Override
        public int nextInt(int bound) {
            return random.nextInt(bound);
        }
    }, (item, plan) -> change.apply(item, plan), book -> "book_" + book.enchantment() + "*1", exchange -> {
        exchanges.add(exchange);
        return ending;
    }, guard, (player, notice) -> {
        assertThat(player).isEqualTo(STEVE);
        notices.add(notice);
        return CompletableFuture.completedFuture(true);
    }, (source, error) -> errors.add(source));

    private static Target item(ItemState state) {
        return new Target(false, false, 1, true, true, state, false, false, false);
    }

    private static Plan plan(Scroll scroll, Target target) {
        return ScrollApply.plan(scroll, target, false, SETTINGS, ACTIVE, ShopFixtures.scripted(1, 10, 3));
    }

    private boolean apply(Plan plan) {
        return applying.apply(new LostBookOpen.Holder<>(STEVE, "Steve", slots), SLOT, "sword*1", "scroll*3", plan);
    }

    @Test
    void aWhiteScrollProtectsAnItemThatCanHoldEnchantments() {
        Plan plan = plan(Scroll.WHITE, item(ItemState.EMPTY));
        Plan enchanted = plan(Scroll.WHITE, new Target(false, false, 1, true, false, SWORD, false, false, false));

        assertThat(plan).isEqualTo(new Plan(Scroll.WHITE, Outcome.APPLIED, ItemState.EMPTY.withWhiteScroll(true),
            null, null));
        assertThat(plan.cancels(false)).isTrue();
        assertThat(enchanted.next()).isEqualTo(SWORD.withWhiteScroll(true));
    }

    @Test
    void aWhiteScrollOnAProtectedItemIsRefused() {
        assertThat(plan(Scroll.WHITE, item(SWORD.withWhiteScroll(true))))
            .isEqualTo(new Plan(Scroll.WHITE, Outcome.REFUSED, null, null, "scroll.refused.protected"));
    }

    @Test
    void aWhiteScrollOnABookOrAnItemThatCannotHoldEnchantmentsMissesAndLeavesTheClickAlone() {
        Plan book = plan(Scroll.WHITE, new Target(true, false, 1, true, false, ItemState.EMPTY, false, false, false));
        Plan dirt = plan(Scroll.WHITE, new Target(false, false, 64, true, false, ItemState.EMPTY, false, false, false));
        Plan newer = plan(Scroll.WHITE, new Target(false, false, 1, true, false, null, false, false, false));

        assertThat(book).isEqualTo(new Plan(Scroll.WHITE, Outcome.MISSED, null, null, "scroll.refused.book"));
        assertThat(dirt).isEqualTo(new Plan(Scroll.WHITE, Outcome.MISSED, null, null,
            "scroll.refused.not-enchantable"));
        assertThat(newer.message()).isEqualTo("scroll.refused.not-enchantable");
        assertThat(book.cancels(false)).isFalse();
        assertThat(dirt.cancels(false)).isFalse();
    }

    @Test
    void aBlackScrollTakesOneEnchantmentDrawnAmongTheIdsInOrderAndGivesItsBook() {
        Plan plan = ScrollApply.plan(Scroll.BLACK, item(SWORD), false, SETTINGS, ACTIVE,
            ShopFixtures.scripted(1, 10, 3));

        assertThat(plan.outcome()).isEqualTo(Outcome.APPLIED);
        assertThat(plan.book()).isEqualTo(new Book("lifesteal", 2, 40, 8));
        assertThat(plan.next()).isEqualTo(SWORD.without("lifesteal"));
        assertThat(ScrollApply.plan(Scroll.BLACK, item(SWORD), false, SETTINGS, ACTIVE, ShopFixtures.scripted(0, 0, 0))
            .book()).isEqualTo(new Book("adrenaline", 1, 30, 5));
        assertThat(ScrollApply.plan(Scroll.BLACK, item(SWORD), false, SETTINGS, ACTIVE,
                ShopFixtures.scripted(2, 40, 15))
            .book()).isEqualTo(new Book("viper", 3, 70, 20));
    }

    @Test
    void aBlackScrollTakesTheLastEnchantmentAndKeepsTheRestOfTheState() {
        ItemState one = ItemState.EMPTY.with("viper", 4).withSlots(2).withWhiteScroll(true);

        Plan plan = ScrollApply.plan(Scroll.BLACK, item(one), false,
            new ScrollSettings(new IntRange(50, 50), new IntRange(0, 0)), ACTIVE, ShopFixtures.scripted(0, 0, 0));

        assertThat(plan.book()).isEqualTo(new Book("viper", 4, 50, 0));
        assertThat(plan.next()).isEqualTo(ItemState.EMPTY.withSlots(2).withWhiteScroll(true));
    }

    @Test
    void aBlackOrTransmogScrollOnAnItemWithoutAGlintworkEnchantmentMisses() {
        Target plain = new Target(false, false, 1, true, true, ItemState.EMPTY.withWhiteScroll(true), false, false,
            false);

        assertThat(plan(Scroll.BLACK, plain))
            .isEqualTo(new Plan(Scroll.BLACK, Outcome.MISSED, null, null, "scroll.refused.no-enchantment"));
        assertThat(plan(Scroll.TRANSMOG, plain).message()).isEqualTo("scroll.refused.no-enchantment");
        assertThat(plan(Scroll.BLACK, new Target(true, false, 1, true, true, SWORD, false, false, false)).message())
            .isEqualTo("scroll.refused.book");
    }

    @Test
    void aTransmogScrollAppliesOnlyWhenItChangesWhatTheItemShows() {
        assertThat(plan(Scroll.TRANSMOG, item(SWORD)))
            .isEqualTo(new Plan(Scroll.TRANSMOG, Outcome.APPLIED, SWORD, null, null));
        assertThat(plan(Scroll.TRANSMOG, new Target(false, false, 1, true, true, SWORD, true, false, false)))
            .isEqualTo(new Plan(Scroll.TRANSMOG, Outcome.REFUSED, null, null, "scroll.refused.arranged"));
    }

    @Test
    void aStackTheCreativeInventoryAndNewerDataAreRefusedAndAnItemElsewhereMisses() {
        for (Scroll scroll : Scroll.values()) {
            assertThat(plan(scroll, new Target(false, false, 2, true, true, SWORD, false, false, false)).message())
                .isEqualTo("scroll.refused.stacked-item");
            assertThat(plan(scroll, new Target(false, false, 1, false, true, SWORD, false, false, false)).message())
                .isEqualTo("scroll.refused.other-inventory");
            assertThat(plan(scroll, new Target(false, false, 1, false, true, SWORD, false, false, false)).outcome())
                .isEqualTo(Outcome.MISSED);
            assertThat(ScrollApply.plan(scroll, item(SWORD), true, SETTINGS, ACTIVE, ShopFixtures.scripted()).message())
                .isEqualTo("scroll.refused.creative");
            assertThat(plan(scroll, new Target(false, false, 1, true, true, null, false, false, false)))
                .isEqualTo(new Plan(scroll, Outcome.REFUSED, null, null, "scroll.refused.newer"));
        }
    }

    @Test
    void aRefusalInTheCreativeInventoryLeavesTheClickAlone() {
        Plan refused = ScrollApply.plan(Scroll.WHITE, item(SWORD), true, SETTINGS, ACTIVE, ShopFixtures.scripted());

        assertThat(refused.cancels(true)).isFalse();
        assertThat(refused.cancels(false)).isTrue();
        assertThat(plan(Scroll.WHITE, item(SWORD)).cancels(true)).isTrue();
    }

    @Test
    void aScrollOnATokenThatIsNoBookPasses() {
        Plan pass = new Plan(Scroll.BLACK, Outcome.PASS, null, null, null);

        assertThat(plan(Scroll.BLACK, new Target(false, true, 1, true, false, ItemState.EMPTY, false, false, false)))
            .isEqualTo(pass);
        assertThat(pass.cancels(false)).isFalse();
        assertThat(apply(pass)).isFalse();
        assertThat(notices).isEmpty();
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void aBookOrADustOnTheCursorIsLeftToItsOwnHandler() {
        assertThat(ScrollApply.uses(true, false)).isTrue();
        assertThat(ScrollApply.uses(true, true)).isFalse();
        assertThat(ScrollApply.uses(false, false)).isFalse();
    }

    @Test
    void thePlanOfTheInstanceUsesTheSettingsAndTheRandomSourceItHolds() {
        assertThat(applying.plan(Scroll.BLACK, item(SWORD), false).book()).isEqualTo(new Book("lifesteal", 2, 40, 8));
    }

    @Test
    void anAppliedWhiteScrollTakesOneFromTheCursorAndReplacesTheItemInOneExchange() {
        assertThat(apply(plan(Scroll.WHITE, item(SWORD)))).isTrue();

        assertThat(exchanges).singleElement().satisfies(exchange -> {
            assertThat(exchange.player()).isEqualTo(STEVE);
            assertThat(exchange.kind()).isEqualTo("scroll");
            assertThat(exchange.payment()).isNull();
            assertThat(exchange.goods().describe())
                .isEqualTo("take 1 of scroll*3@-1; replace sword*1@2 with changed*1");
        });
        assertThat(notices).containsExactly(new ScrollNotice(true, "scroll.applied.white", Map.of("count", "3"),
            Map.of()));
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void anAppliedBlackScrollAlsoGivesItsBookAndNamesIt() {
        apply(plan(Scroll.BLACK, item(SWORD)));

        assertThat(exchanges).singleElement().satisfies(exchange -> assertThat(exchange.goods().describe())
            .isEqualTo("take 1 of scroll*3@-1; replace sword*1@2 with changed*1; give book_lifesteal*1"));
        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.done()).isTrue();
            assertThat(notice.key()).isEqualTo("scroll.applied.black");
            assertThat(notice.tags()).containsEntry("enchantment", "lifesteal").containsEntry("level", "II")
                .containsEntry("success", "40").containsEntry("destroy", "8");
            assertThat(notice.named()).containsEntry("enchantment", "enchant.lifesteal.name");
        });
    }

    @Test
    void anAppliedTransmogScrollNamesTheNumberOfEnchantments() {
        apply(plan(Scroll.TRANSMOG, item(SWORD)));

        assertThat(notices).containsExactly(new ScrollNotice(true, "scroll.applied.transmog", Map.of("count", "3"),
            Map.of()));
    }

    @Test
    void aBlackScrollWithoutRoomForItsBookIsToldSoAndOtherRefusalsKeepTheirMessage() {
        ending = CompletableFuture.completedFuture(new ExchangeResult(ExchangeOutcome.REFUSED,
            Refusal.of(Refusal.Reason.CAPACITY), "", null, Map.of()));
        apply(plan(Scroll.BLACK, item(SWORD)));
        apply(plan(Scroll.WHITE, item(SWORD)));
        ending = CompletableFuture.completedFuture(new ExchangeResult(ExchangeOutcome.NEEDS_REVIEW, null, "boom",
            "REF001", Map.of("reference", "REF001")));
        apply(plan(Scroll.WHITE, item(SWORD)));

        assertThat(notices).extracting(ScrollNotice::key)
            .containsExactly(ScrollNotice.NO_ROOM, "exchange.refused.capacity", "exchange.needs-review");
        assertThat(notices).allSatisfy(notice -> assertThat(notice.done()).isFalse());
        assertThat(notices.getLast().tags()).containsEntry("reference", "REF001").containsEntry("reason", "");
    }

    @Test
    void aRefusalAndAMissTellThePlayerAndStartNoExchange() {
        assertThat(apply(plan(Scroll.WHITE, item(SWORD.withWhiteScroll(true))))).isTrue();
        assertThat(apply(plan(Scroll.WHITE, new Target(true, false, 1, true, true, null, false, false, false))))
            .isTrue();

        assertThat(exchanges).isEmpty();
        assertThat(notices).containsExactly(
            new ScrollNotice(false, "scroll.refused.protected", Map.of(), Map.of()),
            new ScrollNotice(false, "scroll.refused.book", Map.of(), Map.of()));
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void anItemThatCannotBeChangedStartsNoExchange() {
        change = (item, plan) -> null;

        assertThat(apply(plan(Scroll.TRANSMOG, item(SWORD)))).isTrue();

        assertThat(exchanges).isEmpty();
        assertThat(notices).containsExactly(ScrollNotice.unchanged());
        assertThat(notices.getFirst().key()).isEqualTo("scroll.refused.unchanged");
    }

    @Test
    void aSecondClickWhileTheExchangeRunsAppliesNothing() {
        ending = new CompletableFuture<>();
        Plan plan = plan(Scroll.WHITE, item(SWORD));

        assertThat(apply(plan)).isTrue();
        assertThat(apply(plan)).isFalse();

        assertThat(exchanges).hasSize(1);
        assertThat(notices).isEmpty();
        ending.complete(DONE);
        assertThat(notices).extracting(ScrollNotice::key).containsExactly("scroll.applied.white");
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void theGuardIsFreeWhenChangingTheItemThrows() {
        change = (item, plan) -> {
            throw new AssertionError("no item");
        };

        assertThat(apply(plan(Scroll.WHITE, item(SWORD)))).isTrue();

        assertThat(exchanges).isEmpty();
        assertThat(notices).containsExactly(ScrollNotice.error());
        assertThat(errors).containsExactly("scroll:open");
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void aTransmogScrollTakesTheCountSuffixOffAnItemWithoutAnEnchantment() {
        ItemState plain = ItemState.EMPTY.withWhiteScroll(true);

        assertThat(plan(Scroll.TRANSMOG, new Target(false, false, 1, true, true, plain, false, true, false)))
            .isEqualTo(new Plan(Scroll.TRANSMOG, Outcome.APPLIED, plain, null, null));
        assertThat(plan(Scroll.TRANSMOG, new Target(false, false, 1, true, true, plain, true, true, false))
            .message()).isEqualTo("scroll.refused.no-enchantment");
        assertThat(plan(Scroll.TRANSMOG, new Target(false, false, 1, true, true, plain, false, false, false))
            .message()).isEqualTo("scroll.refused.no-enchantment");
        assertThat(plan(Scroll.BLACK, new Target(false, false, 1, true, true, plain, false, true, false))
            .message()).isEqualTo("scroll.refused.no-enchantment");
    }

    @Test
    void aTransmogScrollThatTookTheCountSuffixOffSaysTheNumberIsGone() {
        ItemState plain = ItemState.EMPTY.withWhiteScroll(true);

        apply(plan(Scroll.TRANSMOG, new Target(false, false, 1, true, true, plain, false, true, false)));

        assertThat(notices).containsExactly(new ScrollNotice(true, ScrollNotice.TRANSMOG_CLEARED, Map.of(),
            Map.of()));
    }

    @Test
    void aTransmogScrollOnLinesAnotherPluginChangedIsRefusedAndTakesNothing() {
        Plan plan = plan(Scroll.TRANSMOG, new Target(false, false, 1, true, true, SWORD, false, false, true));

        assertThat(plan).isEqualTo(new Plan(Scroll.TRANSMOG, Outcome.REFUSED, null, null, "scroll.refused.edited"));
        assertThat(plan.cancels(false)).isTrue();
        assertThat(apply(plan)).isTrue();
        assertThat(exchanges).isEmpty();
        assertThat(notices).containsExactly(new ScrollNotice(false, "scroll.refused.edited", Map.of(), Map.of()));
    }

    @Test
    void aBlackScrollDrawsOnlyEnchantmentsThatAreKnownAndEnabled() {
        Predicate<String> viper = "viper"::equals;

        Plan plan = ScrollApply.plan(Scroll.BLACK, item(SWORD), false, SETTINGS, viper,
            ShopFixtures.scripted(0, 10, 3));
        Plan none = ScrollApply.plan(Scroll.BLACK, item(SWORD), false, SETTINGS, id -> false, ShopFixtures.scripted());

        assertThat(plan.book()).isEqualTo(new Book("viper", 3, 40, 8));
        assertThat(plan.next()).isEqualTo(SWORD.without("viper"));
        assertThat(none).isEqualTo(new Plan(Scroll.BLACK, Outcome.MISSED, null, null, "scroll.refused.no-enchantment"));
        assertThat(none.cancels(false)).isFalse();
        assertThat(ScrollApply.plan(Scroll.TRANSMOG, item(SWORD), false, SETTINGS, id -> false,
            ShopFixtures.scripted()).outcome()).isEqualTo(Outcome.APPLIED);
    }

    @Test
    void aScrollOnAnItemOutsideTheInventoryOfThePlayerLeavesTheClickAlone() {
        Target enchanted = new Target(false, false, 1, false, true, SWORD, false, false, false);
        Target guarded = new Target(false, false, 1, false, true, ItemState.EMPTY.withWhiteScroll(true), false,
            false, false);
        Target plain = new Target(false, false, 1, false, true, ItemState.EMPTY, false, false, false);
        Target book = new Target(true, false, 1, false, false, ItemState.EMPTY, false, false, false);

        for (Scroll scroll : Scroll.values()) {
            Plan told = plan(scroll, enchanted);
            assertThat(told).isEqualTo(new Plan(scroll, Outcome.MISSED, null, null, "scroll.refused.other-inventory"));
            assertThat(told.cancels(false)).isFalse();
            assertThat(plan(scroll, guarded)).isEqualTo(told);
            assertThat(plan(scroll, plain)).isEqualTo(new Plan(scroll, Outcome.PASS, null, null, null));
            assertThat(plan(scroll, book).outcome()).isEqualTo(Outcome.PASS);
        }
        assertThat(ScrollApply.plan(Scroll.WHITE, enchanted, true, SETTINGS, ACTIVE, ShopFixtures.scripted())
            .message()).isEqualTo("scroll.refused.creative");
    }

    @Test
    void aClickTheGuardTurnsAwayIsOneThePlayerIsToldToTryAgain() {
        Plan applies = plan(Scroll.WHITE, item(SWORD));
        Plan refused = plan(Scroll.WHITE, item(SWORD.withWhiteScroll(true)));
        Plan missed = plan(Scroll.WHITE, new Target(true, false, 1, true, true, SWORD, false, false, false));
        Plan creative = ScrollApply.plan(Scroll.WHITE, item(SWORD), true, SETTINGS, ACTIVE, ShopFixtures.scripted());
        assertThat(guard.enter(STEVE)).isPresent();

        boolean applied = apply(applies);

        assertThat(applied).isFalse();
        assertThat(exchanges).isEmpty();
        assertThat(notices).isEmpty();
        assertThat(ScrollApply.busy(applies, false, applied)).isTrue();
        assertThat(ScrollApply.busy(refused, false, apply(refused))).isTrue();
        assertThat(ScrollApply.busy(missed, false, apply(missed))).isFalse();
        assertThat(ScrollApply.busy(creative, true, apply(creative))).isFalse();
        assertThat(ScrollApply.busy(applies, false, true)).isFalse();
        assertThat(ScrollNotice.busy()).isEqualTo(new ScrollNotice(false, ScrollNotice.BUSY, Map.of(), Map.of()));
    }
}
