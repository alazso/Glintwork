package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.enchanter.ShopFixtures.categories;
import static so.alaz.glintwork.enchanter.ShopFixtures.enchantment;
import static so.alaz.glintwork.enchanter.ShopFixtures.entry;
import static so.alaz.glintwork.enchanter.ShopFixtures.registry;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeOutcome;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Slots;
import so.alaz.glintwork.item.Book;

class ShopPurchaseTest {

    private static final UUID STEVE = new UUID(3, 4);
    private static final String RARE = entry("rare", 40, "money", "{min: 35, max: 70}", "{min: 10, max: 25}",
        "{min: 2, max: 3}");
    private static final String FREE = entry("free", 0, "xp_levels", "50", "5", "1");
    private static final ExchangeResult SUCCESS =
        new ExchangeResult(ExchangeOutcome.SUCCESS, null, "", null, Map.of());

    private Categories categories = categories("categories:\n" + RARE + FREE);
    private final Categories drawn = categories;
    private EnchantmentRegistry enchantments = registry(enchantment("viper", true, 3, "rare", "free"));
    private Function<Book, String> items = book -> book.enchantment() + "*1";
    private final List<Exchange> exchanges = new ArrayList<>();
    private CompletableFuture<ExchangeResult> ending = CompletableFuture.completedFuture(SUCCESS);
    private final List<ShopNotice> notices = new ArrayList<>();
    private @Nullable CompletableFuture<Boolean> told = CompletableFuture.completedFuture(true);
    private @Nullable RuntimeException tellFailure;
    private @Nullable Error tellError;
    private final List<String> errors = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private final ShopPurchase<String> purchase = new ShopPurchase<>(() -> categories, () -> enchantments,
        book -> items.apply(book), exchange -> {
            exchanges.add(exchange);
            return ending;
        }, guard, ShopFixtures.highest(), (player, notice) -> {
            assertThat(player).isEqualTo(STEVE);
            notices.add(notice);
            if (tellFailure != null) {
                throw tellFailure;
            }
            if (tellError != null) {
                throw tellError;
            }
            return told;
        }, (source, error) -> errors.add(source));

    private boolean buy(String category) {
        return purchase.buy(new ShopPurchase.Buyer<>(STEVE, "Steve", new TextSlots()),
            drawn.find(category).orElseThrow());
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
    void anEmptyCategoryChargesNothing() {
        enchantments = registry(enchantment("viper", false, 3, "rare"), enchantment("other", true, 3, "free"));
        CompletableFuture<Boolean> delivery = new CompletableFuture<>();
        told = delivery;

        assertThat(buy("rare")).isTrue();

        assertThat(exchanges).isEmpty();
        assertThat(notices).containsExactly(ShopNotices.empty());
        assertThat(guard.held(STEVE)).isTrue();
        delivery.complete(true);
        assertThat(guard.held(STEVE)).isFalse();
        assertThat(errors).isEmpty();
    }

    @Test
    void aCategoryRemovedSinceTheDrawChargesNothing() {
        categories = categories("categories:\n" + FREE);

        assertThat(buy("rare")).isTrue();

        assertThat(exchanges).isEmpty();
        assertThat(notices).extracting(ShopNotice::key).containsExactly("shop.category-empty");
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void aCategoryChangedSinceTheDrawChargesNothing() {
        categories = categories("categories:\n" + entry("rare", 400, "money", "{min: 35, max: 70}",
            "{min: 10, max: 25}", "{min: 2, max: 3}") + FREE);

        assertThat(buy("rare")).isTrue();
        assertThat(buy("free")).isTrue();

        assertThat(exchanges).singleElement().satisfies(exchange -> assertThat(exchange.payment()).isNull());
        assertThat(notices).extracting(ShopNotice::key).containsExactly("shop.category-changed", "shop.bought");
        assertThat(errors).isEmpty();
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void aCategoryWithAnotherCurrencyThanDrawnChargesNothing() {
        categories = categories("categories:\n" + entry("rare", 40, "xp_levels", "{min: 35, max: 70}",
            "{min: 10, max: 25}", "{min: 2, max: 3}"));

        assertThat(buy("rare")).isTrue();

        assertThat(exchanges).isEmpty();
        assertThat(notices).containsExactly(ShopNotices.changed());
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void aDoubleClickBuysOnce() {
        CompletableFuture<Boolean> delivery = new CompletableFuture<>();
        told = delivery;

        assertThat(buy("rare")).isTrue();
        assertThat(buy("rare")).isFalse();
        assertThat(buy("free")).isFalse();

        assertThat(exchanges).hasSize(1);
        assertThat(notices).hasSize(1);
        delivery.complete(true);
        told = CompletableFuture.completedFuture(true);
        assertThat(buy("rare")).isTrue();
        assertThat(exchanges).hasSize(2);
        assertThat(notices).hasSize(2).allSatisfy(notice -> assertThat(notice.bought()).isTrue());
    }

    @Test
    void twoClicksAcrossAProviderHopBuyOnce() {
        ending = new CompletableFuture<>();

        assertThat(buy("rare")).isTrue();
        assertThat(buy("rare")).isFalse();

        assertThat(exchanges).hasSize(1);
        assertThat(notices).isEmpty();
        ending.complete(SUCCESS);
        assertThat(notices).extracting(ShopNotice::key).containsExactly("shop.bought");
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void theGuardIsFreeAfterAnExchangeFutureThatFails() {
        ending = CompletableFuture.failedFuture(new IllegalStateException("lost"));

        assertThat(buy("rare")).isTrue();

        assertThat(notices).containsExactly(ShopNotices.error());
        assertThat(errors).containsExactly("shop:exchange");
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void theGuardIsFreeAfterAnExchangeThatEndsWithoutAResult() {
        ending = CompletableFuture.completedFuture(null);

        assertThat(buy("rare")).isTrue();

        assertThat(notices).containsExactly(ShopNotices.error());
        assertThat(errors).containsExactly("shop:notice");
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void theGuardIsFreeWhenBuildingTheItemThrows() {
        items = book -> {
            throw new IllegalStateException("no item");
        };

        assertThat(buy("rare")).isTrue();

        assertThat(exchanges).isEmpty();
        assertThat(notices).extracting(ShopNotice::key).containsExactly("exchange.refused.error");
        assertThat(errors).containsExactly("shop:buy");
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void theGuardIsFreeWhenBuildingTheItemThrowsAnError() {
        items = book -> {
            throw new AssertionError("no item");
        };

        assertThat(buy("rare")).isTrue();

        assertThat(exchanges).isEmpty();
        assertThat(notices).containsExactly(ShopNotices.error());
        assertThat(errors).containsExactly("shop:buy");
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void theGuardIsFreeWhenTellThrowsAnError() {
        tellError = new AssertionError("no chat");

        assertThat(buy("rare")).isTrue();
        assertThat(exchanges).hasSize(1);
        assertThat(errors).containsExactly("shop:tell");
        assertThat(guard.held(STEVE)).isFalse();

        ending = new CompletableFuture<>();
        assertThat(buy("rare")).isTrue();
        assertThat(guard.held(STEVE)).isTrue();
        ending.complete(SUCCESS);
        assertThat(errors).containsExactly("shop:tell", "shop:tell");
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void theGuardIsFreeWhenReportingAFailureThrows() {
        ShopPurchase<String> silent = new ShopPurchase<>(() -> categories, () -> enchantments,
            book -> items.apply(book), exchange -> ending, guard, ShopFixtures.highest(), (player, notice) -> {
                throw new AssertionError("no chat");
            }, (source, error) -> {
                throw new IllegalStateException("no log");
            });
        ShopPurchase.Buyer<String> buyer = new ShopPurchase.Buyer<>(STEVE, "Steve", new TextSlots());

        assertThat(silent.buy(buyer, drawn.find("rare").orElseThrow())).isTrue();
        assertThat(guard.held(STEVE)).isFalse();

        ending = CompletableFuture.failedFuture(new IllegalStateException("lost"));
        assertThat(silent.buy(buyer, drawn.find("rare").orElseThrow())).isTrue();
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void theGuardIsFreeWhenTellThrows() {
        tellFailure = new IllegalStateException("no chat");

        assertThat(buy("rare")).isTrue();

        assertThat(exchanges).hasSize(1);
        assertThat(errors).containsExactly("shop:tell");
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void theGuardIsFreeWhenTellGivesNoFutureOrAFailedOne() {
        told = null;
        assertThat(buy("rare")).isTrue();
        assertThat(errors).containsExactly("shop:tell");
        assertThat(guard.held(STEVE)).isFalse();

        told = CompletableFuture.failedFuture(new IllegalStateException("gone"));
        assertThat(buy("rare")).isTrue();
        assertThat(guard.held(STEVE)).isFalse();
    }

    @Test
    void aReloadAfterTheClickDoesNotChangeTheExchange() {
        ending = new CompletableFuture<>();
        buy("rare");

        categories = categories("categories:\n" + entry("rare", 999, "xp_points", "1", "1", "1"));
        enchantments = registry(enchantment("other", true, 1, "rare"));
        ending.complete(SUCCESS);

        Exchange exchange = exchanges.getFirst();
        assertThat(exchange.payment().amount()).isEqualByComparingTo("40");
        assertThat(exchange.payment().currency()).isEqualTo("money");
        assertThat(exchange.goods().describe()).isEqualTo("give viper*1");
        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.tags()).containsEntry("amount", "40").containsEntry("enchantment", "viper")
                .containsEntry("level", "III").containsEntry("success", "70").containsEntry("destroy", "25");
            assertThat(notice.named()).containsEntry("currency", "exchange.currency.money");
        });
    }

    @Test
    void aFreeCategoryRunsAnItemsExchange() {
        assertThat(buy("free")).isTrue();

        assertThat(exchanges).singleElement().satisfies(exchange -> {
            assertThat(exchange.payment()).isNull();
            assertThat(exchange.goods().describe()).isEqualTo("give viper*1");
            assertThat(exchange.policy().get()).isEmpty();
        });
        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.bought()).isTrue();
            assertThat(notice.tags()).containsEntry("amount", "0");
        });
    }

    @Test
    void thePriceAndCurrencyComeFromTheCategory() {
        assertThat(buy("rare")).isTrue();

        assertThat(exchanges).singleElement().satisfies(exchange -> {
            assertThat(exchange.player()).isEqualTo(STEVE);
            assertThat(exchange.playerName()).isEqualTo("Steve");
            assertThat(exchange.kind()).isEqualTo("shop");
            assertThat(exchange.payment()).isEqualTo(new Exchange.Payment("money", new BigDecimal(40)));
            assertThat(exchange.policy().get()).isEmpty();
        });
    }
}
