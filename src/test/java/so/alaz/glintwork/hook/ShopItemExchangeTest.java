package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.enchanter.ShopFixtures.categories;
import static so.alaz.glintwork.enchanter.ShopFixtures.enchantment;
import static so.alaz.glintwork.enchanter.ShopFixtures.entry;
import static so.alaz.glintwork.enchanter.ShopFixtures.registry;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.ShopItem;
import so.alaz.glintwork.config.ShopItemSettings;
import so.alaz.glintwork.config.ShopSettings;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Price;
import so.alaz.glintwork.enchanter.PurchaseGuard;
import so.alaz.glintwork.enchanter.ShopItemPurchase;
import so.alaz.glintwork.enchanter.ShopNotice;
import so.alaz.glintwork.enchanter.ShopOffer;
import so.alaz.glintwork.enchanter.ShopOffers;
import so.alaz.glintwork.enchanter.ShopPurchase;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.EconomyProvider;
import so.alaz.taffy.hooks.EconomyResult;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;

/**
 * Purchases of items other than books run through the coordinator, with an economy, an inventory and experience held
 * in memory. The success dust costs 40 money, the destroy dust 15 levels, the slot crystal 0; the rest are shipped.
 */
class ShopItemExchangeTest {

    private static final UUID PLAYER = new UUID(7, 9);
    private static final Instant NOW = Instant.parse("2026-03-04T05:06:07Z");
    private static final int STORAGE = 36;

    private final Categories categories = categories("categories:\n"
        + entry("rare", 40, "money", "{min: 35, max: 70}", "{min: 10, max: 25}", "{min: 2, max: 3}"));
    private final EnchantmentRegistry enchantments = registry(enchantment("viper", true, 3, "rare"));
    private final ShopSettings settings = settings();
    private final ScriptedEconomy economy = new ScriptedEconomy();
    private final MemoryBars bars = new MemoryBars();
    private final MemorySlots slots = new MemorySlots(STORAGE);
    private final List<String> errors = new ArrayList<>();
    private final List<ShopNotice> notices = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private boolean standby;
    private boolean installed = true;
    private int references;
    private final ReviewList reviews = new ReviewList(List.of(), line -> { }, line -> { }, () -> NOW,
        () -> "REF00" + ++references);
    private final ExchangeCoordinator coordinator = new ExchangeCoordinator(new Currencies(bars, this::economy),
        new FakeThreads(), reviews, () -> standby, (source, error) -> errors.add(source));
    private final List<CompletableFuture<ExchangeResult>> running = new ArrayList<>();
    private boolean hold;
    private final ShopItemPurchase<String> purchase = new ShopItemPurchase<>(
        () -> ShopOffers.of(categories, enchantments, settings), offer -> offer.item().id() + "*1", exchange -> {
            CompletableFuture<ExchangeResult> result = coordinator.run(exchange);
            if (!hold) {
                return result;
            }
            CompletableFuture<ExchangeResult> held = new CompletableFuture<>();
            running.add(held);
            return result.thenCompose(done -> held.thenApply(ignored -> done));
        }, guard, (player, notice) -> {
            notices.add(notice);
            return CompletableFuture.completedFuture(true);
        }, (source, error) -> errors.add(source));

    private static ShopSettings settings() {
        Map<ShopItem, ShopItemSettings> items = new EnumMap<>(ShopSettings.DEFAULTS.items());
        items.put(ShopItem.SUCCESS_DUST, new ShopItemSettings(new Price(true, 40, "money"), 10));
        items.put(ShopItem.SLOT_CRYSTAL, new ShopItemSettings(new Price(true, 0, "xp_levels"), 0));
        return new ShopSettings(false, items);
    }

    private Detected<EconomyProvider> economy() {
        return installed ? new Detected<>(new HookStatus("Vault", HookState.ON, "1.7.3", null), economy)
            : new Detected<>(new HookStatus("Vault", HookState.NOT_INSTALLED, null, null), null);
    }

    private ShopOffer offer(ShopItem item) {
        return ShopOffers.of(categories, enchantments, settings).group(item.group()).stream()
            .map(ShopOffers.Entry::offer).filter(offer -> offer.item() == item).findFirst().orElseThrow();
    }

    private boolean start(ShopItem item) {
        return purchase.buy(new ShopPurchase.Buyer<>(PLAYER, "Steve", slots), offer(item));
    }

    private ShopNotice buy(ShopItem item) {
        assertThat(start(item)).isTrue();
        assertThat(guard.held(PLAYER)).isFalse();
        assertThat(notices).hasSize(1);
        return notices.getFirst();
    }

    private void fill() {
        for (int slot = 0; slot < STORAGE; slot++) {
            slots.set(slot, "dirt*64");
        }
    }

    @Test
    void aFullInventoryIsRefusedBeforeAnyCharge() {
        economy.balances.put(PLAYER, new BigDecimal("100"));
        fill();

        ShopNotice notice = buy(ShopItem.SUCCESS_DUST);

        assertThat(notice.key()).isEqualTo("exchange.refused.capacity");
        assertThat(economy.calls).isEmpty();
        assertThat(economy.balances.get(PLAYER)).isEqualByComparingTo("100");
    }

    @Test
    void aShortBalanceIsRefused() {
        economy.balances.put(PLAYER, new BigDecimal("39.99"));

        ShopNotice notice = buy(ShopItem.SUCCESS_DUST);

        assertThat(notice.key()).isEqualTo("exchange.refused.balance");
        assertThat(notice.tags()).containsEntry("amount", "40");
        assertThat(slots.slots).containsOnlyNulls();
    }

    @Test
    void tooFewLevelsAreRefused() {
        bars.bars.put(PLAYER, new XpBars.Bar(14, 0.5f));

        ShopNotice notice = buy(ShopItem.DESTROY_DUST);

        assertThat(notice.key()).isEqualTo("exchange.refused.balance");
        assertThat(bars.bars.get(PLAYER)).isEqualTo(new XpBars.Bar(14, 0.5f));
        assertThat(slots.slots).containsOnlyNulls();
    }

    @Test
    void moneyWithoutAnEconomyIsRefused() {
        installed = false;

        ShopNotice notice = buy(ShopItem.SUCCESS_DUST);

        assertThat(notice.key()).isEqualTo("exchange.refused.currency-unavailable");
        assertThat(slots.slots).containsOnlyNulls();
    }

    @Test
    void aDeclinedPaymentGivesNothing() {
        economy.balances.put(PLAYER, new BigDecimal("100"));
        economy.withdraws.add(EconomyResult.failed("the bank is closed"));

        ShopNotice notice = buy(ShopItem.SUCCESS_DUST);

        assertThat(notice.key()).isEqualTo("exchange.payment-failed");
        assertThat(notice.tags()).containsEntry("reason", "the bank is closed");
        assertThat(slots.slots).containsOnlyNulls();
    }

    @Test
    void aGiveThatFailsAfterTheChargeIsRefunded() {
        economy.balances.put(PLAYER, new BigDecimal("100"));
        slots.addFailure = new IllegalStateException("the slot is gone");

        ShopNotice notice = buy(ShopItem.SUCCESS_DUST);

        assertThat(notice.key()).isEqualTo("exchange.reverted");
        assertThat(economy.calls).endsWith("withdraw 40", "deposit 40");
        assertThat(economy.balances.get(PLAYER)).isEqualByComparingTo("100");
        assertThat(slots.slots).containsOnlyNulls();
        assertThat(reviews.open()).isEmpty();
    }

    @Test
    void aProviderThatThrowsEndsAsPaymentUnknownWithAReview() {
        economy.balances.put(PLAYER, new BigDecimal("100"));
        economy.withdraws.add(new IllegalStateException("the bank burned down"));

        ShopNotice notice = buy(ShopItem.SUCCESS_DUST);

        assertThat(notice.key()).isEqualTo("exchange.payment-unknown");
        assertThat(notice.tags()).containsEntry("reference", "REF001");
        assertThat(slots.slots).containsOnlyNulls();
        assertThat(reviews.open()).hasSize(1);
    }

    @Test
    void levelsAreChargedExactly() {
        bars.bars.put(PLAYER, new XpBars.Bar(30, 0.5f));

        ShopNotice notice = buy(ShopItem.DESTROY_DUST);

        assertThat(notice.key()).isEqualTo("shop.bought-item.destroy-dust");
        assertThat(notice.tags()).containsEntry("percent", "10").containsEntry("amount", "15");
        assertThat(bars.bars.get(PLAYER)).isEqualTo(new XpBars.Bar(15, 0.5f));
        assertThat(slots.slots).filteredOn(stack -> stack != null).containsExactly("destroy-dust*1");
        assertThat(errors).isEmpty();
    }

    @Test
    void moneyIsChargedExactly() {
        economy.balances.put(PLAYER, new BigDecimal("100"));

        ShopNotice notice = buy(ShopItem.SUCCESS_DUST);

        assertThat(notice.key()).isEqualTo("shop.bought-item.success-dust");
        assertThat(economy.balances.get(PLAYER)).isEqualByComparingTo("60");
        assertThat(slots.slots).filteredOn(stack -> stack != null).containsExactly("success-dust*1");
    }

    @Test
    void anItemThatCostsNothingIsGivenWithoutACharge() {
        ShopNotice notice = buy(ShopItem.SLOT_CRYSTAL);

        assertThat(notice.key()).isEqualTo("shop.bought-item.slot-crystal");
        assertThat(notice.bought()).isTrue();
        assertThat(economy.calls).isEmpty();
        assertThat(bars.writes).isEmpty();
        assertThat(slots.slots).filteredOn(stack -> stack != null).containsExactly("slot-crystal*1");
    }

    @Test
    void aFreeItemWithAFullInventoryIsRefused() {
        fill();

        ShopNotice notice = buy(ShopItem.SLOT_CRYSTAL);

        assertThat(notice.key()).isEqualTo("exchange.refused.capacity");
    }

    @Test
    void standbyBuysNothing() {
        economy.balances.put(PLAYER, new BigDecimal("100"));
        standby = true;

        ShopNotice notice = buy(ShopItem.SUCCESS_DUST);

        assertThat(notice.key()).isEqualTo("exchange.refused.standby");
        assertThat(economy.calls).isEmpty();
        assertThat(slots.slots).containsOnlyNulls();
    }

    @Test
    void aSecondPurchaseWhileTheFirstRunsDoesNothing() {
        bars.bars.put(PLAYER, new XpBars.Bar(100, 0f));
        hold = true;

        assertThat(start(ShopItem.SCRAMBLER)).isTrue();
        assertThat(start(ShopItem.SCRAMBLER)).isFalse();
        assertThat(start(ShopItem.WHITE_SCROLL)).isFalse();
        running.getFirst().complete(null);

        assertThat(running).hasSize(1);
        assertThat(bars.bars.get(PLAYER)).isEqualTo(new XpBars.Bar(75, 0f));
        assertThat(slots.slots).filteredOn(stack -> stack != null).containsExactly("scrambler*1");
        assertThat(guard.held(PLAYER)).isFalse();
    }
}
