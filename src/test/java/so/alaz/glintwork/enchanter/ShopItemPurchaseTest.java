package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.enchanter.ShopFixtures.categories;
import static so.alaz.glintwork.enchanter.ShopFixtures.enchantment;
import static so.alaz.glintwork.enchanter.ShopFixtures.entry;
import static so.alaz.glintwork.enchanter.ShopFixtures.registry;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.ShopItem;
import so.alaz.glintwork.config.ShopItemSettings;
import so.alaz.glintwork.config.ShopSettings;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Price;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeOutcome;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Slots;

class ShopItemPurchaseTest {

    private static final UUID STEVE = new UUID(3, 4);
    private static final ExchangeResult SUCCESS =
        new ExchangeResult(ExchangeOutcome.SUCCESS, null, "", null, Map.of());

    private Categories categories = categories("categories:\n"
        + entry("rare", 40, "money", "50", "5", "1") + entry("free", 0, "xp_levels", "50", "5", "1"));
    private EnchantmentRegistry enchantments = registry(enchantment("viper", true, 3, "rare", "free"));
    private ShopSettings settings = ShopSettings.DEFAULTS;
    private Function<ShopOffer, String> items = offer -> offer.item().id() + "*1";
    private final List<Exchange> exchanges = new ArrayList<>();
    private CompletableFuture<ExchangeResult> ending = CompletableFuture.completedFuture(SUCCESS);
    private final List<ShopNotice> notices = new ArrayList<>();
    private @Nullable CompletableFuture<Boolean> told = CompletableFuture.completedFuture(true);
    private final List<String> errors = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private final ShopItemPurchase<String> purchase = new ShopItemPurchase<>(this::offers,
        offer -> items.apply(offer), exchange -> {
            exchanges.add(exchange);
            return ending;
        }, guard, (player, notice) -> {
            assertThat(player).isEqualTo(STEVE);
            notices.add(notice);
            return told;
        }, (source, error) -> errors.add(source));
    private final ShopOffers drawn = offers();

    private ShopOffers offers() {
        return ShopOffers.of(categories, enchantments, settings);
    }

    private ShopOffer shown(String group) {
        return drawn.group(group).getFirst().offer();
    }

    private ShopOffer lostBook(String category) {
        return drawn.group("lost-books").stream().map(ShopOffers.Entry::offer)
            .filter(offer -> offer.category().equals(category)).findFirst().orElseThrow();
    }

    private boolean buy(ShopOffer shown) {
        return purchase.buy(new ShopPurchase.Buyer<>(STEVE, "Steve", new TextSlots()), shown);
    }

    private static ShopSettings with(ShopItem item, Price price, int percent) {
        Map<ShopItem, ShopItemSettings> items = new EnumMap<>(ShopSettings.DEFAULTS.items());
        items.put(item, new ShopItemSettings(price, percent));
        return new ShopSettings(false, items);
    }

    /** An inventory with room for everything. The exchanges of these tests are not run. */
    private static final class TextSlots implements Slots<String> {

        @Override
        public boolean connected() {
            return true;
        }

        @Override
        public @Nullable String get(int slot) {
            return null;
        }

        @Override
        public void set(int slot, @Nullable String item) {
        }

        @Override
        public boolean same(@Nullable String held, String expected) {
            return expected.equals(held);
        }

        @Override
        public int amount(String item) {
            return 1;
        }

        @Override
        public @Nullable String less(String item, int amount) {
            return null;
        }

        @Override
        public boolean fits(Map<Integer, Optional<String>> writes, List<String> gives) {
            return true;
        }

        @Override
        public Map<Integer, String> add(List<String> gives) {
            return Map.of();
        }

        @Override
        public Object mark() {
            return this;
        }

        @Override
        public void restore(Object mark) {
        }

        @Override
        public String describe(String item) {
            return item;
        }
    }

    @Test
    void aPriceChargesItsCurrencyAndAmount() {
        assertThat(buy(shown("crystals"))).isTrue();

        assertThat(exchanges).singleElement().satisfies(exchange -> {
            assertThat(exchange.player()).isEqualTo(STEVE);
            assertThat(exchange.playerName()).isEqualTo("Steve");
            assertThat(exchange.kind()).isEqualTo("shop");
            assertThat(exchange.payment()).isEqualTo(new Exchange.Payment("xp_levels", new BigDecimal(50), false));
            assertThat(exchange.goods().describe()).isEqualTo("give slot-crystal*1");
            assertThat(exchange.policy().get()).isEmpty();
        });
        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.key()).isEqualTo("shop.bought-item.slot-crystal");
            assertThat(notice.bought()).isTrue();
        });
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void aLostBookChargesThePriceOfItsCategory() {
        assertThat(buy(lostBook("rare"))).isTrue();

        assertThat(exchanges).singleElement().satisfies(exchange ->
            assertThat(exchange.payment()).isEqualTo(new Exchange.Payment("money", new BigDecimal(40), false)));
        assertThat(notices).singleElement().satisfies(notice ->
            assertThat(notice.named()).containsEntry("category", "category.rare.name"));
    }

    @Test
    void aFreeItemRunsAnItemsExchange() {
        assertThat(buy(lostBook("free"))).isTrue();

        assertThat(exchanges).singleElement().satisfies(exchange -> {
            assertThat(exchange.payment()).isNull();
            assertThat(exchange.goods().describe()).isEqualTo("give lost-book*1");
        });
        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.bought()).isTrue();
            assertThat(notice.tags()).containsEntry("amount", "0");
        });
    }

    @Test
    void anItemSwitchedOffSinceTheDrawChargesNothing() {
        ShopOffer scrambler = shown("scrambler");
        settings = with(ShopItem.SCRAMBLER, new Price(false, 25, "xp_levels"), 0);

        assertThat(buy(scrambler)).isTrue();

        assertThat(exchanges).isEmpty();
        assertThat(notices).containsExactly(ShopNotices.itemUnavailable());
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void aLostBookOfACategoryRemovedSinceTheDrawChargesNothing() {
        ShopOffer rare = lostBook("rare");
        categories = categories("categories:\n" + entry("free", 0, "xp_levels", "50", "5", "1"));

        assertThat(buy(rare)).isTrue();

        assertThat(exchanges).isEmpty();
        assertThat(notices).containsExactly(ShopNotices.itemUnavailable());
    }

    @Test
    void aLostBookOfACategoryEmptiedSinceTheDrawChargesNothing() {
        ShopOffer rare = lostBook("rare");
        enchantments = registry(enchantment("viper", false, 3, "rare"), enchantment("glow", true, 1, "free"));
        CompletableFuture<Boolean> delivery = new CompletableFuture<>();
        told = delivery;

        assertThat(buy(rare)).isTrue();

        assertThat(exchanges).isEmpty();
        assertThat(notices).containsExactly(ShopNotices.lostBookEmpty());
        assertThat(guard.held(STEVE)).isTrue();
        delivery.complete(true);
        assertThat(guard.held(STEVE)).isFalse();
        assertThat(errors).isEmpty();
    }

    @Test
    void anItemWhosePriceOrPercentChangedSinceTheDrawChargesNothing() {
        ShopOffer dust = shown("dust");
        settings = with(ShopItem.SUCCESS_DUST, new Price(true, 15, "xp_levels"), 11);
        assertThat(buy(dust)).isTrue();
        settings = with(ShopItem.SUCCESS_DUST, new Price(true, 15, "money"), 10);
        assertThat(buy(dust)).isTrue();
        settings = ShopSettings.DEFAULTS;
        assertThat(buy(dust)).isTrue();

        assertThat(exchanges).hasSize(1);
        assertThat(notices).extracting(ShopNotice::key)
            .containsExactly("shop.item-changed", "shop.item-changed", "shop.bought-item.success-dust");
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void aDoubleClickBuysOnce() {
        CompletableFuture<Boolean> delivery = new CompletableFuture<>();
        told = delivery;

        assertThat(buy(shown("dust"))).isTrue();
        assertThat(buy(shown("dust"))).isFalse();
        assertThat(buy(shown("scrambler"))).isFalse();

        assertThat(exchanges).hasSize(1);
        delivery.complete(true);
        told = CompletableFuture.completedFuture(true);
        assertThat(buy(shown("scrambler"))).isTrue();
        assertThat(exchanges).hasSize(2);
    }

    @Test
    void aBookPurchaseAndAnItemShareTheGuard() {
        ending = new CompletableFuture<>();
        ShopPurchase<String> books = new ShopPurchase<>(() -> categories, () -> enchantments,
            book -> book.enchantment() + "*1", exchange -> new CompletableFuture<>(), guard, ShopFixtures.highest(),
            (player, notice) -> CompletableFuture.completedFuture(true), (source, error) -> errors.add(source));

        assertThat(buy(shown("scrolls"))).isTrue();
        assertThat(books.buy(new ShopPurchase.Buyer<>(STEVE, "Steve", new TextSlots()),
            categories.find("rare").orElseThrow())).isFalse();
        ending.complete(SUCCESS);
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void aReloadAfterTheClickDoesNotChangeTheExchange() {
        ending = new CompletableFuture<>();
        buy(shown("dust"));

        settings = with(ShopItem.SUCCESS_DUST, new Price(true, 999, "xp_points"), 50);
        ending.complete(SUCCESS);

        assertThat(exchanges.getFirst().payment())
            .isEqualTo(new Exchange.Payment("xp_levels", new BigDecimal(15), false));
        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.tags()).containsEntry("amount", "15").containsEntry("percent", "10");
            assertThat(notice.named()).containsEntry("currency", "exchange.currency.xp_levels");
        });
    }

    @Test
    void theGuardIsFreeAfterAnExchangeFutureThatFails() {
        ending = CompletableFuture.failedFuture(new IllegalStateException("lost"));

        assertThat(buy(shown("dust"))).isTrue();

        assertThat(notices).containsExactly(ShopNotices.error());
        assertThat(errors).containsExactly("shop-item:exchange");
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void theGuardIsFreeAfterAnExchangeThatEndsWithoutAResult() {
        ending = CompletableFuture.completedFuture(null);

        assertThat(buy(shown("dust"))).isTrue();

        assertThat(notices).containsExactly(ShopNotices.error());
        assertThat(errors).containsExactly("shop-item:notice");
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void theGuardIsFreeWhenBuildingTheItemThrows() {
        items = offer -> {
            throw new IllegalStateException("no item");
        };

        assertThat(buy(shown("dust"))).isTrue();

        assertThat(exchanges).isEmpty();
        assertThat(notices).containsExactly(ShopNotices.error());
        assertThat(errors).containsExactly("shop-item:buy");
        assertThat(guard.held(STEVE)).isFalse();
    }
}
