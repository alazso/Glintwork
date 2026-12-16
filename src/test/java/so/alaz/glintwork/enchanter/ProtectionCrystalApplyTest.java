package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.ProtectionCrystalSettings;
import so.alaz.glintwork.enchanter.ProtectionCrystalApply.Outcome;
import so.alaz.glintwork.enchanter.ProtectionCrystalApply.Plan;
import so.alaz.glintwork.enchanter.ProtectionCrystalApply.Target;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeOutcome;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.MemorySlots;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.glintwork.item.ItemState;

class ProtectionCrystalApplyTest {

    private static final UUID STEVE = new UUID(3, 4);
    private static final int SLOT = 2;
    private static final ItemState SWORD = ItemState.EMPTY.with("viper", 3);
    private static final ProtectionCrystalSettings ALWAYS = ProtectionCrystalSettings.DEFAULTS;
    private static final ExchangeResult DONE = new ExchangeResult(ExchangeOutcome.SUCCESS, null, "", null, Map.of());

    private BiFunction<String, ItemState, @Nullable String> change = (item, state) -> "protected*1";
    private final List<Exchange> exchanges = new ArrayList<>();
    private CompletableFuture<ExchangeResult> ending = CompletableFuture.completedFuture(DONE);
    private final List<ProtectionCrystalNotice> notices = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private final MemorySlots slots = new MemorySlots(36);
    private final ProtectionCrystalApply<String> applying = new ProtectionCrystalApply<>(() -> ALWAYS,
        ShopFixtures.scripted(), (item, state) -> change.apply(item, state), exchange -> {
            exchanges.add(exchange);
            return ending;
        }, guard, (player, notice) -> {
            assertThat(player).isEqualTo(STEVE);
            notices.add(notice);
            return CompletableFuture.completedFuture(true);
        }, (source, error) -> errors.add(source));

    private static Target item(@Nullable ItemState state) {
        return new Target(false, false, 1, true, true, state);
    }

    private static Plan plan(Target target) {
        return ProtectionCrystalApply.plan(target, false, ALWAYS, ShopFixtures.scripted());
    }

    private boolean apply(Plan plan) {
        return applying.apply(new LostBookOpen.Holder<>(STEVE, "Steve", slots), SLOT, "sword*1", "crystal*3", plan);
    }

    @Test
    void aCrystalProtectsAnItemOfAnItemGroupOrWithAGlintworkEnchantment() {
        Plan group = plan(item(ItemState.EMPTY));
        Plan enchanted = plan(new Target(false, false, 1, true, false, SWORD.withWhiteScroll(true)));

        assertThat(group).isEqualTo(new Plan(Outcome.APPLIED, ItemState.EMPTY.withCrystal(true), null));
        assertThat(group.uses()).isTrue();
        assertThat(group.cancels(false)).isTrue();
        assertThat(enchanted.next()).isEqualTo(SWORD.withWhiteScroll(true).withCrystal(true));
    }

    @Test
    void aCrystalOnABookOrAnItemThatCannotHoldEnchantmentsMissesAndLeavesTheClickAlone() {
        Plan book = plan(new Target(true, false, 1, true, false, ItemState.EMPTY));
        Plan dirt = plan(new Target(false, false, 64, true, false, ItemState.EMPTY));
        Plan newer = plan(new Target(false, false, 1, true, false, null));

        assertThat(book).isEqualTo(new Plan(Outcome.MISSED, null, "protection-crystal.refused.book"));
        assertThat(dirt).isEqualTo(new Plan(Outcome.MISSED, null, "protection-crystal.refused.not-enchantable"));
        assertThat(newer.message()).isEqualTo("protection-crystal.refused.not-enchantable");
        assertThat(book.cancels(false)).isFalse();
        assertThat(dirt.cancels(false)).isFalse();
        assertThat(dirt.uses()).isFalse();
    }

    @Test
    void aCrystalOnAnotherTokenPassesAndOnABookItMisses() {
        assertThat(plan(new Target(false, true, 1, true, true, ItemState.EMPTY)).outcome()).isEqualTo(Outcome.PASS);
        assertThat(plan(new Target(false, true, 1, false, true, SWORD)).outcome()).isEqualTo(Outcome.PASS);
        assertThat(plan(new Target(true, true, 1, true, false, ItemState.EMPTY)).outcome())
            .isEqualTo(Outcome.MISSED);
    }

    @Test
    void outsideTheOwnInventoryAMarkedItemMissesAndAnyOtherPasses() {
        assertThat(plan(new Target(false, false, 1, false, true, SWORD)))
            .isEqualTo(new Plan(Outcome.MISSED, null, "protection-crystal.refused.other-inventory"));
        assertThat(plan(new Target(false, false, 1, false, true, ItemState.EMPTY.withWhiteScroll(true))).outcome())
            .isEqualTo(Outcome.MISSED);
        assertThat(plan(new Target(false, false, 1, false, true, ItemState.EMPTY.withCrystal(true))).outcome())
            .isEqualTo(Outcome.MISSED);
        assertThat(plan(new Target(false, false, 1, false, true, ItemState.EMPTY)).outcome())
            .isEqualTo(Outcome.PASS);
        assertThat(plan(new Target(false, false, 1, false, true, null)).outcome()).isEqualTo(Outcome.PASS);
        assertThat(ProtectionCrystalApply.plan(new Target(false, false, 1, false, true, SWORD), true, ALWAYS,
            ShopFixtures.scripted())).isEqualTo(new Plan(Outcome.REFUSED, null, "protection-crystal.refused.creative"));
    }

    @Test
    void aProtectedItemAStackAnItemOfANewerSchemaAndTheCreativeInventoryAreRefused() {
        Plan creative = ProtectionCrystalApply.plan(item(SWORD), true, ALWAYS, ShopFixtures.scripted());

        assertThat(plan(item(SWORD.withCrystal(true))))
            .isEqualTo(new Plan(Outcome.REFUSED, null, "protection-crystal.refused.protected"));
        assertThat(plan(new Target(false, false, 2, true, true, SWORD)).message())
            .isEqualTo("protection-crystal.refused.stacked-item");
        assertThat(plan(item(null)).message()).isEqualTo("protection-crystal.refused.newer");
        assertThat(creative.message()).isEqualTo("protection-crystal.refused.creative");
        assertThat(creative.cancels(true)).isFalse();
        assertThat(creative.cancels(false)).isTrue();
    }

    @Test
    void theSuccessChanceIsOneDrawUnderThePercentAndAFailureStillUsesTheCrystal() {
        ProtectionCrystalSettings forty = new ProtectionCrystalSettings(40, true);

        Plan hit = ProtectionCrystalApply.plan(item(SWORD), false, forty, ShopFixtures.scripted(39));
        Plan miss = ProtectionCrystalApply.plan(item(SWORD), false, forty, ShopFixtures.scripted(40));
        Plan never = ProtectionCrystalApply.plan(item(SWORD), false, new ProtectionCrystalSettings(0, true),
            ShopFixtures.scripted(0));

        assertThat(hit).isEqualTo(new Plan(Outcome.APPLIED, SWORD.withCrystal(true), null));
        assertThat(miss).isEqualTo(new Plan(Outcome.FAILED, null, null));
        assertThat(never.outcome()).isEqualTo(Outcome.FAILED);
        assertThat(miss.uses()).isTrue();
        assertThat(miss.cancels(false)).isTrue();
    }

    @Test
    void aRefusalDrawsNothing() {
        ProtectionCrystalSettings forty = new ProtectionCrystalSettings(40, true);

        assertThat(ProtectionCrystalApply.plan(item(SWORD.withCrystal(true)), false, forty, ShopFixtures.scripted())
            .outcome()).isEqualTo(Outcome.REFUSED);
        assertThat(applying.plan(item(SWORD), false).outcome()).isEqualTo(Outcome.APPLIED);
    }

    @Test
    void anAppliedPlanTakesOneCrystalAndReplacesTheItemAsOneExchange() {
        slots.set(SLOT, "sword*1");
        slots.set(-1, "crystal*3");

        assertThat(apply(plan(item(SWORD)))).isTrue();

        assertThat(exchanges).singleElement()
            .satisfies(exchange -> assertThat(exchange.kind()).isEqualTo(ProtectionCrystalApply.KIND));
        assertThat(exchanges.getFirst().goods().describe())
            .isEqualTo("take 1 of crystal*3@-1; replace sword*1@2 with protected*1");
        assertThat(notices).containsExactly(new ProtectionCrystalNotice(true, true, ProtectionCrystalNotice.APPLIED,
            Map.of()));
        assertThat(guard.held(STEVE)).isFalse();
        assertThat(errors).isEmpty();
    }

    @Test
    void aFailedPlanTakesOneCrystalAndPutsTheSameItemBack() {
        assertThat(apply(new Plan(Outcome.FAILED, null, null))).isTrue();

        assertThat(exchanges.getFirst().goods().describe())
            .isEqualTo("take 1 of crystal*3@-1; replace sword*1@2 with sword*1");
        assertThat(notices).containsExactly(new ProtectionCrystalNotice(true, false, ProtectionCrystalNotice.FAILED,
            Map.of()));
    }

    @Test
    void aRefusalOrAMissTellsWhyAndExchangesNothingAndAPassDoesNothing() {
        assertThat(apply(plan(item(SWORD.withCrystal(true))))).isTrue();
        assertThat(apply(plan(new Target(true, false, 1, true, false, ItemState.EMPTY)))).isTrue();
        assertThat(apply(plan(new Target(false, true, 1, true, true, ItemState.EMPTY)))).isFalse();

        assertThat(exchanges).isEmpty();
        assertThat(notices).extracting(ProtectionCrystalNotice::key)
            .containsExactly("protection-crystal.refused.protected", "protection-crystal.refused.book");
        assertThat(notices).noneMatch(ProtectionCrystalNotice::done);
    }

    @Test
    void anItemThatCannotBeChangedTakesNothing() {
        change = (item, state) -> null;

        assertThat(apply(plan(item(SWORD)))).isTrue();

        assertThat(exchanges).isEmpty();
        assertThat(notices).containsExactly(ProtectionCrystalNotice.unchanged());
    }

    @Test
    void aClickWhileAnExchangeIsInFlightDoesNothingAndTheBusyPlayerIsToldToTryAgain() {
        ending = new CompletableFuture<>();
        Plan plan = plan(item(SWORD));

        assertThat(apply(plan)).isTrue();
        assertThat(apply(plan)).isFalse();

        assertThat(exchanges).hasSize(1);
        assertThat(ProtectionCrystalApply.busy(plan, false, false)).isTrue();
        assertThat(ProtectionCrystalApply.busy(plan, false, true)).isFalse();
        assertThat(ProtectionCrystalApply.busy(plan(new Target(false, true, 1, true, true, null)), false, false))
            .isFalse();
        ending.complete(DONE);
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void anExchangeThatDoesNotGoThroughSaysWhyAndAFailureIsReported() {
        ending = CompletableFuture.completedFuture(new ExchangeResult(ExchangeOutcome.REFUSED,
            Refusal.of(Refusal.Reason.SLOTS), "", null, Map.of()));
        apply(plan(item(SWORD)));
        ending = CompletableFuture.failedFuture(new IllegalStateException("boom"));
        apply(plan(item(SWORD)));

        assertThat(notices).extracting(ProtectionCrystalNotice::key)
            .containsExactly(Refusal.of(Refusal.Reason.SLOTS).messageKey(), Refusal.Reason.ERROR.key());
        assertThat(notices.getFirst().tags()).containsEntry("reason", "");
        assertThat(notices).noneMatch(ProtectionCrystalNotice::done);
        assertThat(errors).containsExactly(ProtectionCrystalApply.KIND + ":exchange");
    }

    @Test
    void aCrystalThatIsAlsoAnotherTokenIsUsedAsThatAndTheNoticesAreFixed() {
        assertThat(ProtectionCrystalApply.uses(true, false)).isTrue();
        assertThat(ProtectionCrystalApply.uses(true, true)).isFalse();
        assertThat(ProtectionCrystalApply.uses(false, false)).isFalse();
        assertThat(ProtectionCrystalNotice.busy())
            .isEqualTo(new ProtectionCrystalNotice(false, false, ProtectionCrystalNotice.BUSY, Map.of()));
        assertThat(ProtectionCrystalNotice.error().key()).isEqualTo(Refusal.Reason.ERROR.key());
    }
}
