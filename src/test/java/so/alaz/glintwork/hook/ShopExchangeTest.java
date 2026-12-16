package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.enchanter.ShopFixtures.categories;
import static so.alaz.glintwork.enchanter.ShopFixtures.enchantment;
import static so.alaz.glintwork.enchanter.ShopFixtures.entry;
import static so.alaz.glintwork.enchanter.ShopFixtures.registry;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.enchanter.PurchaseGuard;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.enchanter.ShopNotice;
import so.alaz.glintwork.enchanter.ShopPurchase;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.EconomyProvider;
import so.alaz.taffy.hooks.EconomyResult;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;

/** Purchases of the shop run through the coordinator, with an economy, an inventory and experience held in memory. */
class ShopExchangeTest {

    private static final UUID PLAYER = new UUID(7, 9);
    private static final Instant NOW = Instant.parse("2026-03-04T05:06:07Z");
    private static final int STORAGE = 36;

    private final Categories categories = categories("categories:\n"
        + entry("rare", 40, "money", "{min: 35, max: 70}", "{min: 10, max: 25}", "{min: 2, max: 3}")
        + entry("common", 20, "xp_levels", "{min: 40, max: 90}", "{min: 0, max: 10}", "{min: 1, max: 2}"));
    private final EnchantmentRegistry enchantments = registry(enchantment("viper", true, 3, "rare", "common"));
    private final ScriptedEconomy economy = new ScriptedEconomy();
    private final MemoryBars bars = new MemoryBars();
    private final MemorySlots slots = new MemorySlots(STORAGE);
    private final List<String> appended = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private final List<UUID> told = new ArrayList<>();
    private final List<ShopNotice> notices = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private boolean standby;
    private int references;
    private final ReviewList reviews = new ReviewList(List.of(), appended::add, line -> { }, () -> NOW,
        () -> "REF00" + ++references);
    private final Detected<EconomyProvider> detected =
        new Detected<>(new HookStatus("Vault", HookState.ON, "1.7.3", null), economy);
    private final ExchangeCoordinator coordinator = new ExchangeCoordinator(new Currencies(bars, () -> detected),
        new FakeThreads(), reviews, () -> standby, (source, error) -> errors.add(source));
    private final ShopPurchase<String> purchase = new ShopPurchase<>(() -> categories, () -> enchantments,
        book -> "book_" + book.enchantment() + "*1", coordinator::run, guard, ShopFixtures.highest(),
        (player, notice) -> {
            told.add(player);
            notices.add(notice);
            return CompletableFuture.completedFuture(true);
        }, (source, error) -> errors.add(source));

    private ShopNotice buy(String category) {
        assertThat(purchase.buy(new ShopPurchase.Buyer<>(PLAYER, "Steve", slots),
            categories.find(category).orElseThrow())).isTrue();
        assertThat(told).containsExactly(PLAYER);
        assertThat(guard.held(PLAYER)).isFalse();
        return notices.getFirst();
    }

    private void fill() {
        for (int slot = 0; slot < STORAGE; slot++) {
            slots.set(slot, "dirt*64");
        }
    }

    @Test
    void aPurchaseWithAFullInventoryIsRefusedBeforeAnyCharge() {
        economy.balances.put(PLAYER, new BigDecimal("100"));
        fill();

        ShopNotice notice = buy("rare");

        assertThat(notice.key()).isEqualTo("exchange.refused.capacity");
        assertThat(notice.bought()).isFalse();
        assertThat(economy.calls).isEmpty();
        assertThat(economy.balances.get(PLAYER)).isEqualByComparingTo("100");
        assertThat(slots.slots).doesNotContain("book_viper*1");
    }

    @Test
    void aPurchaseInLevelsWithAFullInventoryIsRefusedBeforeAnyCharge() {
        bars.bars.put(PLAYER, new XpBars.Bar(30, 0.5f));
        fill();

        ShopNotice notice = buy("common");

        assertThat(notice.key()).isEqualTo("exchange.refused.capacity");
        assertThat(bars.writes).isEmpty();
        assertThat(bars.bars.get(PLAYER)).isEqualTo(new XpBars.Bar(30, 0.5f));
    }

    @Test
    void aGiveThatFailsAfterTheChargeIsRefundedAndShown() {
        economy.balances.put(PLAYER, new BigDecimal("100"));
        slots.addFailure = new IllegalStateException("the slot is gone");

        ShopNotice notice = buy("rare");

        assertThat(notice.key()).isEqualTo("exchange.reverted");
        assertThat(notice.bought()).isFalse();
        assertThat(notices).hasSize(1);
        assertThat(economy.calls).endsWith("withdraw 40", "deposit 40");
        assertThat(economy.balances.get(PLAYER)).isEqualByComparingTo("100");
        assertThat(slots.slots).containsOnlyNulls();
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void aProviderThatThrowsEndsAsPaymentUnknownWithAReference() {
        economy.balances.put(PLAYER, new BigDecimal("100"));
        economy.withdraws.add(new IllegalStateException("the bank burned down"));

        ShopNotice notice = buy("rare");

        assertThat(notice.key()).isEqualTo("exchange.payment-unknown");
        assertThat(notice.tags()).containsEntry("reference", "REF001");
        assertThat(economy.calls).doesNotContain("deposit 40");
        assertThat(slots.slots).containsOnlyNulls();
        assertThat(reviews.open()).hasSize(1);
        assertThat(appended).hasSize(1);
    }

    @Test
    void aFailedRefundEndsAsNeedsReviewWithAReference() {
        economy.balances.put(PLAYER, new BigDecimal("100"));
        slots.addFailure = new IllegalStateException("the slot is gone");
        economy.deposits.add(EconomyResult.failed("the bank is closed"));

        ShopNotice notice = buy("rare");

        assertThat(notice.key()).isEqualTo("exchange.needs-review");
        assertThat(notice.tags()).containsEntry("reference", "REF001");
        assertThat(economy.balances.get(PLAYER)).isEqualByComparingTo("60");
        assertThat(reviews.open()).hasSize(1);
    }

    @Test
    void standbyBuysNothing() {
        economy.balances.put(PLAYER, new BigDecimal("100"));
        standby = true;

        ShopNotice notice = buy("rare");

        assertThat(notice.key()).isEqualTo("exchange.refused.standby");
        assertThat(economy.calls).isEmpty();
        assertThat(slots.slots).containsOnlyNulls();
    }

    @Test
    void aShortBalanceIsRefused() {
        economy.balances.put(PLAYER, new BigDecimal("39.99"));

        ShopNotice notice = buy("rare");

        assertThat(notice.key()).isEqualTo("exchange.refused.balance");
        assertThat(notice.tags()).containsEntry("amount", "40").doesNotContainKey("currency");
        assertThat(notice.named()).containsEntry("currency", "exchange.currency.money");
        assertThat(economy.calls).containsExactly("balance");
        assertThat(slots.slots).containsOnlyNulls();
    }

    @Test
    void aSuccessGivesTheBookAndSaysSo() {
        economy.balances.put(PLAYER, new BigDecimal("100"));

        ShopNotice notice = buy("rare");

        assertThat(notice.key()).isEqualTo("shop.bought");
        assertThat(notice.bought()).isTrue();
        assertThat(notice.tags()).containsEntry("enchantment", "viper").containsEntry("amount", "40");
        assertThat(economy.balances.get(PLAYER)).isEqualByComparingTo("60");
        assertThat(slots.slots).filteredOn(stack -> stack != null).containsExactly("book_viper*1");
        assertThat(errors).isEmpty();
    }

    @Test
    void aSuccessInLevelsTakesTheLevels() {
        bars.bars.put(PLAYER, new XpBars.Bar(30, 0.5f));

        ShopNotice notice = buy("common");

        assertThat(notice.key()).isEqualTo("shop.bought");
        assertThat(notice.named()).containsEntry("currency", "exchange.currency.xp_levels");
        assertThat(bars.bars.get(PLAYER)).isEqualTo(new XpBars.Bar(10, 0.5f));
        assertThat(slots.slots).filteredOn(stack -> stack != null).containsExactly("book_viper*1");
    }
}
