package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.random.RandomGenerator;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.ProtectionCrystalSettings;
import so.alaz.glintwork.enchanter.LostBookOpen;
import so.alaz.glintwork.enchanter.ProtectionCrystalApply;
import so.alaz.glintwork.enchanter.ProtectionCrystalNotice;
import so.alaz.glintwork.enchanter.PurchaseGuard;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.item.ItemState;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.EconomyProvider;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;

/** Protection crystals used through the coordinator, with an inventory held in memory. */
class ProtectionCrystalExchangeTest {

    private static final UUID PLAYER = new UUID(7, 9);
    private static final int STORAGE = 36;
    private static final int SWORD = 11;
    private static final ItemState ENCHANTED = ItemState.EMPTY.with("viper", 3);
    private static final ProtectionCrystalSettings HALF = new ProtectionCrystalSettings(50, true);

    private final MemorySlots slots = new MemorySlots(STORAGE);
    private final List<String> errors = new ArrayList<>();
    private final List<ProtectionCrystalNotice> notices = new ArrayList<>();
    private final List<Exchange> exchanges = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private final ScriptedEconomy economy = new ScriptedEconomy();
    private final MemoryBars bars = new MemoryBars();
    private final ReviewList reviews = new ReviewList(List.of(), line -> { }, line -> { },
        () -> Instant.parse("2026-03-04T05:06:07Z"), () -> "REF001");
    private final Detected<EconomyProvider> detected =
        new Detected<>(new HookStatus("Vault", HookState.ON, "1.7.3", null), economy);
    private final ExchangeCoordinator coordinator = new ExchangeCoordinator(new Currencies(bars, () -> detected),
        new FakeThreads(), reviews, () -> false, (source, error) -> errors.add(source));
    private @Nullable CompletableFuture<?> delivery;
    private final ProtectionCrystalApply<String> applying = new ProtectionCrystalApply<>(() -> HALF,
        ShopFixtures.scripted(), (item, state) -> sword(state), exchange -> {
            exchanges.add(exchange);
            return coordinator.run(exchange);
        }, guard, this::tell, (source, error) -> errors.add(source));

    /** A sword that holds {@code state}, as one text: its flag of a crystal protection, and the amount. */
    private static String sword(ItemState state) {
        return "sword" + (state.crystal() ? "-kept" : "") + "*1";
    }

    private CompletableFuture<?> tell(UUID player, ProtectionCrystalNotice notice) {
        assertThat(player).isEqualTo(PLAYER);
        notices.add(notice);
        return delivery == null ? CompletableFuture.completedFuture(true) : delivery;
    }

    private ProtectionCrystalApply.Plan plan(RandomGenerator random) {
        return ProtectionCrystalApply.plan(new ProtectionCrystalApply.Target(false, false, 1, true, true, ENCHANTED),
            false, HALF, random);
    }

    private boolean click(String clicked, String cursor, ProtectionCrystalApply.Plan plan) {
        return applying.apply(new LostBookOpen.Holder<>(PLAYER, "Steve", slots), SWORD, clicked, cursor, plan);
    }

    @Test
    void aCrystalThatSucceedsProtectsTheItemInItsSlotAndTakesOneCrystal() {
        slots.set(SWORD, sword(ENCHANTED));
        slots.set(Slots.CURSOR, "crystal*2");

        assertThat(click(sword(ENCHANTED), "crystal*2", plan(ShopFixtures.scripted(49)))).isTrue();

        assertThat(slots.get(SWORD)).isEqualTo("sword-kept*1");
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("crystal*1");
        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.done()).isTrue();
            assertThat(notice.kept()).isTrue();
        });
        assertThat(guard.held(PLAYER)).isFalse();
        assertThat(errors).isEmpty();
        assertThat(economy.calls).isEmpty();
        assertThat(bars.writes).isEmpty();
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void aCrystalThatFailsIsUsedUpAndTheItemStaysAsItWas() {
        slots.set(SWORD, sword(ENCHANTED));
        slots.set(Slots.CURSOR, "crystal*1");

        assertThat(click(sword(ENCHANTED), "crystal*1", plan(ShopFixtures.scripted(50)))).isTrue();

        assertThat(slots.get(SWORD)).isEqualTo(sword(ENCHANTED));
        assertThat(slots.get(Slots.CURSOR)).isNull();
        assertThat(notices).extracting(ProtectionCrystalNotice::key).containsExactly(ProtectionCrystalNotice.FAILED);
        assertThat(notices.getFirst().done()).isTrue();
        assertThat(notices.getFirst().kept()).isFalse();
        assertThat(errors).isEmpty();
    }

    @Test
    void twoCrystalClicksInOneTickUseOneCrystal() {
        slots.set(SWORD, sword(ENCHANTED));
        slots.set(Slots.CURSOR, "crystal*2");

        assertThat(click(sword(ENCHANTED), "crystal*2", plan(ShopFixtures.scripted(0)))).isTrue();
        assertThat(click(sword(ENCHANTED), "crystal*2", plan(ShopFixtures.scripted(0)))).isTrue();

        assertThat(slots.get(SWORD)).isEqualTo("sword-kept*1");
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("crystal*1");
        assertThat(notices).extracting(ProtectionCrystalNotice::key)
            .containsExactly(ProtectionCrystalNotice.APPLIED, "exchange.refused.slots");
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void twoFailingClicksInOneTickUseOneCrystal() {
        slots.set(SWORD, sword(ENCHANTED));
        slots.set(Slots.CURSOR, "crystal*2");

        click(sword(ENCHANTED), "crystal*2", plan(ShopFixtures.scripted(99)));
        click(sword(ENCHANTED), "crystal*2", plan(ShopFixtures.scripted(99)));

        assertThat(slots.get(Slots.CURSOR)).isEqualTo("crystal*1");
        assertThat(notices).extracting(ProtectionCrystalNotice::key)
            .containsExactly(ProtectionCrystalNotice.FAILED, "exchange.refused.slots");
    }

    @Test
    void aSecondClickWhileTheNoticeOfTheFirstIsOnItsWayConsumesNothing() {
        delivery = new CompletableFuture<>();
        slots.set(SWORD, sword(ENCHANTED));
        slots.set(Slots.CURSOR, "crystal*2");

        assertThat(click(sword(ENCHANTED), "crystal*2", plan(ShopFixtures.scripted(0)))).isTrue();
        assertThat(click("sword-kept*1", "crystal*1", plan(ShopFixtures.scripted(0)))).isFalse();

        assertThat(exchanges).hasSize(1);
        assertThat(slots.get(Slots.CURSOR)).isEqualTo("crystal*1");
        assertThat(guard.held(PLAYER)).isTrue();
        delivery.complete(null);
        assertThat(guard.held(PLAYER)).isFalse();
    }

    @Test
    void aFullInventoryIsNoObstacleBecauseTheItemChangesInItsSlot() {
        for (int slot = 0; slot < STORAGE; slot++) {
            slots.set(slot, "dirt*64");
        }
        slots.set(SWORD, sword(ENCHANTED));
        slots.set(Slots.CURSOR, "crystal*1");

        assertThat(click(sword(ENCHANTED), "crystal*1", plan(ShopFixtures.scripted(0)))).isTrue();

        assertThat(slots.get(SWORD)).isEqualTo("sword-kept*1");
        assertThat(slots.get(Slots.CURSOR)).isNull();
    }

    @Test
    void anItemMovedBeforeTheExchangeTakesNoCrystal() {
        slots.set(SWORD, "dirt*1");
        slots.set(Slots.CURSOR, "crystal*1");

        click(sword(ENCHANTED), "crystal*1", plan(ShopFixtures.scripted(99)));

        assertThat(slots.get(Slots.CURSOR)).isEqualTo("crystal*1");
        assertThat(slots.get(SWORD)).isEqualTo("dirt*1");
        assertThat(notices).extracting(ProtectionCrystalNotice::key).containsExactly("exchange.refused.slots");
    }
}
