package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.enchanter.SlotCrystalApply.Outcome;
import so.alaz.glintwork.enchanter.SlotCrystalApply.Plan;
import so.alaz.glintwork.enchanter.SlotCrystalApply.Target;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeOutcome;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.MemorySlots;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.SlotLimit;

class SlotCrystalApplyTest {

    private static final UUID STEVE = new UUID(3, 4);
    private static final int SLOT = 2;
    private static final EnchantSettings SETTINGS = EnchantSettings.DEFAULTS;
    private static final Function<ItemState, SlotLimit> LIMITS =
        state -> SlotLimit.of(SETTINGS, state.slots(), List.of());
    private static final ItemState SWORD = ItemState.EMPTY.with("viper", 3);
    private static final ExchangeResult DONE = new ExchangeResult(ExchangeOutcome.SUCCESS, null, "", null, Map.of());

    private final List<Exchange> exchanges = new ArrayList<>();
    private final List<SlotCrystalNotice> notices = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private final MemorySlots slots = new MemorySlots(36);
    private String changed = "sword_more*1";
    private final SlotCrystalApply<String> applying = new SlotCrystalApply<>(
        (state, applicant) -> SlotLimit.of(SETTINGS, state.slots(), applicant.granted()),
        (item, next) -> changed, exchange -> {
            exchanges.add(exchange);
            return CompletableFuture.completedFuture(DONE);
        }, guard, (player, notice) -> {
            assertThat(player).isEqualTo(STEVE);
            notices.add(notice);
            return CompletableFuture.completedFuture(true);
        }, (source, error) -> errors.add(source));

    private static Target item(ItemState state) {
        return new Target(false, false, 1, true, true, state);
    }

    private static Plan plan(Target target, boolean creativeClick) {
        return SlotCrystalApply.plan(target, creativeClick, LIMITS);
    }

    private boolean apply(Plan plan) {
        return applying.apply(new LostBookOpen.Holder<>(STEVE, "Steve", slots), SLOT, "sword*1", "crystal*3", plan);
    }

    @Test
    void aSlotCrystalOnADirtBlockIsRefusedWithItsOwnMessageAndTakesNothing() {
        Plan dirt = plan(new Target(false, false, 1, true, false, ItemState.EMPTY), false);

        assertThat(dirt).isEqualTo(new Plan(Outcome.MISSED, null, null, "slot-crystal.refused.not-enchantable"));
        assertThat(dirt.cancels(false)).isFalse();
        assertThat(plan(new Target(false, false, 64, true, false, null), false).message())
            .isEqualTo("slot-crystal.refused.not-enchantable");
        assertThat(plan(new Target(false, false, 1, true, false, SWORD), false).message())
            .isEqualTo("slot-crystal.refused.not-enchantable");

        assertThat(apply(dirt)).isTrue();
        assertThat(exchanges).isEmpty();
        assertThat(notices).containsExactly(
            new SlotCrystalNotice(false, "slot-crystal.refused.not-enchantable", Map.of()));
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void aCrystalAddsOneSlotBeyondTheBaseAndNamesTheNewLimit() {
        Plan plan = plan(item(SWORD), false);

        assertThat(plan.outcome()).isEqualTo(Outcome.APPLIED);
        assertThat(plan.next()).isEqualTo(SWORD.withSlots(1));
        assertThat(plan.before()).isEqualTo(SlotLimit.of(SETTINGS, 0, List.of()));
        assertThat(plan.cancels(false)).isTrue();
        assertThat(apply(plan)).isTrue();
        assertThat(exchanges).hasSize(1);
        assertThat(notices).containsExactly(new SlotCrystalNotice(true, SlotCrystalNotice.ADDED,
            Map.of("limit", "9", "max", "10")));
        assertThat(guard.held(STEVE)).isFalse();
        assertThat(errors).isEmpty();
    }

    @Test
    void aCrystalFirstGivesBackASlotAFailedBookTook() {
        Plan plan = plan(item(SWORD.withSlots(-2)), false);

        assertThat(plan.next()).isEqualTo(SWORD.withSlots(-1));
        apply(plan);
        assertThat(notices).containsExactly(new SlotCrystalNotice(true, SlotCrystalNotice.RESTORED,
            Map.of("limit", "7", "max", "10")));
    }

    @Test
    void aCrystalThatLeavesTheItemWithoutAPlaceIsUsedAndSaysHowManyMoreAreNeeded() {
        Plan plan = plan(item(SWORD.withSlots(-12)), false);

        assertThat(plan.outcome()).isEqualTo(Outcome.APPLIED);
        assertThat(plan.next()).isEqualTo(SWORD.withSlots(-11));
        apply(plan);
        assertThat(exchanges).hasSize(1);
        assertThat(notices).containsExactly(new SlotCrystalNotice(true, SlotCrystalNotice.STILL_NONE,
            Map.of("limit", "0", "max", "10", "needed", "4")));

        notices.clear();
        apply(plan(item(SWORD.withSlots(-9)), false));
        assertThat(notices).containsExactly(new SlotCrystalNotice(true, SlotCrystalNotice.STILL_NONE,
            Map.of("limit", "0", "max", "10", "needed", "1")));
        notices.clear();
        apply(plan(item(SWORD.withSlots(-8)), false));
        assertThat(notices).containsExactly(new SlotCrystalNotice(true, SlotCrystalNotice.RESTORED,
            Map.of("limit", "1", "max", "10")));
    }

    @Test
    void aCrystalStopsAtTheMaximumOfThePlayer() {
        Plan full = plan(item(SWORD.withSlots(2)), false);

        assertThat(full).isEqualTo(new Plan(Outcome.REFUSED, null, SlotLimit.of(SETTINGS, 2, List.of()),
            "slot-crystal.refused.maximum"));
        assertThat(full.cancels(false)).isTrue();
        assertThat(plan(item(SWORD.withSlots(Integer.MAX_VALUE)), false).message())
            .isEqualTo("slot-crystal.refused.maximum");
        assertThat(applying.plan(item(SWORD.withSlots(2)), false, Applicant.of("Kai", permission -> false,
            () -> List.of("glintwork.limit.11"))).next()).isEqualTo(SWORD.withSlots(3));
        assertThat(applying.plan(item(SWORD), false, Applicant.of("Kai", permission -> false,
            () -> List.of("glintwork.limit.8"))).next()).isEqualTo(SWORD.withSlots(1));
        assertThat(applying.plan(item(SWORD), false, Applicant.of("Kai", permission -> false,
            () -> List.of("glintwork.base-limit.10"))).message()).isEqualTo("slot-crystal.refused.maximum");

        apply(full);
        assertThat(exchanges).isEmpty();
        assertThat(notices).containsExactly(new SlotCrystalNotice(false, "slot-crystal.refused.maximum",
            Map.of("limit", "10", "max", "10")));
    }

    @Test
    void aStackTheCreativeInventoryAndNewerDataAreRefused() {
        Plan stacked = plan(new Target(false, false, 2, true, true, SWORD), false);
        Plan creative = plan(item(SWORD), true);

        assertThat(stacked).isEqualTo(new Plan(Outcome.REFUSED, null, null, "slot-crystal.refused.stacked-item"));
        assertThat(creative.message()).isEqualTo("slot-crystal.refused.creative");
        assertThat(creative.cancels(true)).isFalse();
        assertThat(creative.cancels(false)).isTrue();
        assertThat(plan(new Target(false, false, 1, true, true, null), false).message())
            .isEqualTo("slot-crystal.refused.newer");
        assertThat(plan(new Target(false, false, 2, false, true, SWORD), true).message())
            .isEqualTo("slot-crystal.refused.creative");
    }

    @Test
    void tokensPassABookMissesAndOutsideTheOwnInventoryOnlyAMarkedItemIsTold() {
        assertThat(plan(new Target(false, true, 1, true, true, ItemState.EMPTY), false).outcome())
            .isEqualTo(Outcome.PASS);
        assertThat(plan(new Target(false, true, 1, false, true, SWORD), true).outcome()).isEqualTo(Outcome.PASS);
        assertThat(plan(new Target(true, false, 1, true, false, ItemState.EMPTY), false))
            .isEqualTo(new Plan(Outcome.MISSED, null, null, "slot-crystal.refused.book"));
        assertThat(plan(new Target(false, false, 1, false, true, SWORD), false))
            .isEqualTo(new Plan(Outcome.MISSED, null, null, "slot-crystal.refused.other-inventory"));
        assertThat(plan(new Target(false, false, 1, false, true, ItemState.EMPTY.withSlots(-1)), false).message())
            .isEqualTo("slot-crystal.refused.other-inventory");
        assertThat(plan(new Target(false, false, 1, false, true, ItemState.EMPTY.withWhiteScroll(true)), false)
            .message()).isEqualTo("slot-crystal.refused.other-inventory");
        assertThat(plan(new Target(false, false, 1, false, true, ItemState.EMPTY.withCrystal(true)), false)
            .message()).isEqualTo("slot-crystal.refused.other-inventory");
        assertThat(plan(new Target(false, false, 1, false, true, ItemState.EMPTY), false).outcome())
            .isEqualTo(Outcome.PASS);
        assertThat(plan(new Target(false, false, 1, false, true, null), false).outcome()).isEqualTo(Outcome.PASS);
        assertThat(plan(new Target(false, false, 1, false, true, SWORD), true).outcome())
            .isEqualTo(Outcome.REFUSED);

        Plan pass = plan(new Target(false, true, 1, true, true, ItemState.EMPTY), false);
        assertThat(apply(pass)).isFalse();
        assertThat(pass.cancels(false)).isFalse();
        assertThat(notices).isEmpty();
    }

    @Test
    void theCrystalIsUsedOnlyWhenNothingElseTheCursorHoldsClaimsIt() {
        assertThat(SlotCrystalApply.uses(true, false)).isTrue();
        assertThat(SlotCrystalApply.uses(true, true)).isFalse();
        assertThat(SlotCrystalApply.uses(false, false)).isFalse();
    }

    @Test
    void aPlayerWithAnExchangeInFlightIsToldToTryAgainAndNothingIsTaken() {
        Plan plan = plan(item(SWORD), false);
        guard.enter(STEVE);

        assertThat(apply(plan)).isFalse();
        assertThat(SlotCrystalApply.busy(plan, false, false)).isTrue();
        assertThat(SlotCrystalApply.busy(plan, false, true)).isFalse();
        assertThat(SlotCrystalApply.busy(plan(new Target(false, true, 1, true, true, SWORD), false), false, false))
            .isFalse();
        assertThat(exchanges).isEmpty();
        assertThat(SlotCrystalNotice.busy()).isEqualTo(new SlotCrystalNotice(false, SlotCrystalNotice.BUSY, Map.of()));
    }

    @Test
    void anItemThatCannotBeChangedTakesNothing() {
        changed = null;

        assertThat(apply(plan(item(SWORD), false))).isTrue();

        assertThat(exchanges).isEmpty();
        assertThat(notices).containsExactly(SlotCrystalNotice.unchanged());
        assertThat(SlotCrystalNotice.unchanged().key()).isEqualTo(SlotCrystalNotice.UNCHANGED);
    }

    @Test
    void anExchangeThatDidNotGoThroughSaysWhy() {
        ExchangeResult refused = new ExchangeResult(ExchangeOutcome.REFUSED, Refusal.of(Refusal.Reason.SLOTS), "",
            null, Map.of());
        SlotCrystalNotice notice = SlotCrystalNotice.applied(refused, plan(item(SWORD), false));

        assertThat(notice.done()).isFalse();
        assertThat(notice.key()).isEqualTo(refused.messageKey());
        assertThat(notice.tags()).containsEntry("reason", "");
        assertThat(SlotCrystalNotice.error().key()).isEqualTo(Refusal.Reason.ERROR.key());
        assertThatNullPointerException().isThrownBy(() -> SlotCrystalNotice.applied(DONE,
            new Plan(Outcome.APPLIED, SWORD, null, null)));
        assertThatNullPointerException().isThrownBy(() -> SlotCrystalNotice.refused(
            new Plan(Outcome.REFUSED, null, null, null)));
    }

    @Test
    void aTryThatThrowsEndsWithTheErrorNoticeAndFreesThePlayer() {
        SlotCrystalApply<String> failing = new SlotCrystalApply<>((state, applicant) -> LIMITS.apply(state),
            (item, next) -> {
                throw new IllegalStateException("boom");
            }, exchange -> CompletableFuture.completedFuture(DONE), guard, (player, notice) -> {
                notices.add(notice);
                return CompletableFuture.completedFuture(true);
            }, (source, error) -> errors.add(source));

        assertThat(failing.apply(new LostBookOpen.Holder<>(STEVE, "Steve", slots), SLOT, "sword*1", "crystal*1",
            plan(item(SWORD), false))).isTrue();

        assertThat(notices).containsExactly(SlotCrystalNotice.error());
        assertThat(errors).containsExactly(SlotCrystalApply.KIND + ":open");
        assertThat(guard.held(STEVE)).isFalse();
    }
}
