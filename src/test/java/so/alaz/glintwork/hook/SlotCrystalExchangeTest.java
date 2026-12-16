package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.enchanter.LostBookOpen;
import so.alaz.glintwork.enchanter.PurchaseGuard;
import so.alaz.glintwork.enchanter.SlotCrystalApply;
import so.alaz.glintwork.enchanter.SlotCrystalNotice;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.SlotLimit;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.EconomyProvider;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;

/** Slot crystals used through the coordinator, with an inventory held in memory. */
class SlotCrystalExchangeTest {

    private static final UUID PLAYER = new UUID(7, 9);
    private static final int STORAGE = 36;
    private static final int SWORD = 11;
    private static final ItemState VIPER = ItemState.EMPTY.with("viper", 3);

    private final MemorySlots slots = new MemorySlots(STORAGE);
    private final List<String> errors = new ArrayList<>();
    private final List<SlotCrystalNotice> notices = new ArrayList<>();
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
    private @Nullable CompletableFuture<?> delivery;
    private final SlotCrystalApply<String> applying = new SlotCrystalApply<>(
        (state, applicant) -> SlotLimit.of(EnchantSettings.DEFAULTS, state.slots(), applicant.granted()),
        (item, next) -> item(next), exchange -> {
            exchanges.add(exchange);
            return coordinator.run(exchange);
        }, guard, (player, notice) -> {
            assertThat(player).isEqualTo(PLAYER);
            notices.add(notice);
            return delivery == null ? CompletableFuture.completedFuture(true) : delivery;
        }, (source, error) -> errors.add(source));

    private static String item(ItemState state) {
        return "sword_" + state.slots() + "*1";
    }

    private static SlotCrystalApply.Plan plan(ItemState state) {
        return SlotCrystalApply.plan(new SlotCrystalApply.Target(false, false, 1, true, true, state), false,
            held -> SlotLimit.of(EnchantSettings.DEFAULTS, held.slots(), List.of()));
    }

    private boolean click(String clicked, String cursor, SlotCrystalApply.Plan plan) {
        return applying.apply(new LostBookOpen.Holder<>(PLAYER, "Steve", slots), SWORD, clicked, cursor, plan);
    }

    @Test
    void oneCrystalIsTakenAndTheItemHasOneMoreSlotInItsSlot() {
        slots.set(SWORD, item(VIPER));
        slots.set(Slots.CURSOR, "crystal*2");

        assertThat(click(item(VIPER), "crystal*2", plan(VIPER))).isTrue();

        assertThat(slots.get(SWORD)).isEqualTo(item(VIPER.withSlots(1)));
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("crystal*1");
        assertThat(exchanges).singleElement().extracting(Exchange::kind).isEqualTo(SlotCrystalApply.KIND);
        assertThat(notices).extracting(SlotCrystalNotice::key).containsExactly(SlotCrystalNotice.ADDED);
        assertThat(guard.held(PLAYER)).isFalse();
        assertThat(errors).isEmpty();
        assertThat(economy.calls).isEmpty();
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void twoCrystalClicksInOneTickUseOneCrystal() {
        slots.set(SWORD, item(VIPER));
        slots.set(Slots.CURSOR, "crystal*2");

        assertThat(click(item(VIPER), "crystal*2", plan(VIPER))).isTrue();
        assertThat(click(item(VIPER), "crystal*2", plan(VIPER))).isTrue();

        assertThat(slots.get(SWORD)).isEqualTo(item(VIPER.withSlots(1)));
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("crystal*1");
        assertThat(notices).extracting(SlotCrystalNotice::key)
            .containsExactly(SlotCrystalNotice.ADDED, "exchange.refused.slots");
        assertThat(guard.held(PLAYER)).isFalse();
        assertThat(errors).isEmpty();
    }

    @Test
    void aSecondClickWhileTheNoticeOfTheFirstIsOnItsWayUsesNothing() {
        delivery = new CompletableFuture<>();
        slots.set(SWORD, item(VIPER));
        slots.set(Slots.CURSOR, "crystal*2");

        assertThat(click(item(VIPER), "crystal*2", plan(VIPER))).isTrue();
        assertThat(click(item(VIPER.withSlots(1)), "crystal*1", plan(VIPER.withSlots(1)))).isFalse();

        assertThat(exchanges).hasSize(1);
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("crystal*1");
        assertThat(guard.held(PLAYER)).isTrue();
        delivery.complete(null);
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void theLastCrystalLeavesTheCursorAndAFullInventoryIsNoObstacle() {
        for (int slot = 0; slot < STORAGE; slot++) {
            slots.set(slot, "dirt*64");
        }
        slots.set(SWORD, item(VIPER.withSlots(-1)));
        slots.set(Slots.CURSOR, "crystal*1");

        assertThat(click(item(VIPER.withSlots(-1)), "crystal*1", plan(VIPER.withSlots(-1)))).isTrue();

        assertThat(slots.get(SWORD)).isEqualTo(item(VIPER));
        assertThat(slots.get(Slots.CURSOR)).isNull();
        assertThat(notices).extracting(SlotCrystalNotice::key).containsExactly(SlotCrystalNotice.RESTORED);
    }

    @Test
    void anItemAtTheMaximumKeepsEveryCrystal() {
        ItemState full = VIPER.withSlots(2);
        slots.set(SWORD, item(full));
        slots.set(Slots.CURSOR, "crystal*3");

        assertThat(click(item(full), "crystal*3", plan(full))).isTrue();

        assertThat(exchanges).isEmpty();
        assertThat(slots.get(SWORD)).isEqualTo(item(full));
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("crystal*3");
        assertThat(notices).extracting(SlotCrystalNotice::key).containsExactly("slot-crystal.refused.maximum");
    }
}
