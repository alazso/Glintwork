package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;
import org.bukkit.configuration.file.YamlConfiguration;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import so.alaz.glintwork.config.ShopItem;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.Price;
import so.alaz.glintwork.hook.ExchangeOutcome;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.glintwork.item.Book;

class ShopNoticesTest {

    private static final Pattern TAG = Pattern.compile("<([a-z_]+)>");
    private static final Set<String> STYLES = Set.of("red", "green", "gray", "yellow", "white");
    private static final Category COMMON = ShopFixtures.shipped().find("common").orElseThrow();
    private static final Book BOOK = new Book("viper", 4, 55, 7);

    private static YamlConfiguration english() throws Exception {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString(Files.readString(Path.of("src/main/resources/lang/en.yml")));
        return yaml;
    }

    private static Set<String> placeholders(String text) {
        Set<String> found = new TreeSet<>();
        Matcher matcher = TAG.matcher(text);
        while (matcher.find()) {
            if (!STYLES.contains(matcher.group(1))) {
                found.add(matcher.group(1));
            }
        }
        return found;
    }

    /** A result with the tags the coordinator gives one that ended this way for a price of 20 levels. */
    private static ExchangeResult result(ExchangeOutcome outcome, @Nullable Refusal refusal) {
        Map<String, String> tags = new LinkedHashMap<>();
        tags.put("currency", "xp_levels");
        tags.put("amount", "20");
        String reference = outcome.listed() ? "REF001" : null;
        if (reference != null) {
            tags.put("reference", reference);
        }
        return new ExchangeResult(outcome, refusal, "", reference, tags);
    }

    static Stream<ExchangeResult> endings() {
        List<ExchangeResult> results = new ArrayList<>();
        for (ExchangeOutcome outcome : ExchangeOutcome.values()) {
            if (outcome != ExchangeOutcome.REFUSED) {
                results.add(result(outcome, null));
            }
        }
        for (Refusal.Reason reason : Refusal.Reason.values()) {
            if (reason != Refusal.Reason.POLICY) {
                results.add(result(ExchangeOutcome.REFUSED, Refusal.of(reason)));
            }
        }
        return results.stream();
    }

    @ParameterizedTest
    @MethodSource("endings")
    void everyEndingHasAMessageWhoseValuesAreAllGiven(ExchangeResult result) throws Exception {
        YamlConfiguration english = english();

        ShopNotice notice = ShopNotices.of(result, COMMON, BOOK);

        assertThat(english.isString(notice.key())).as(notice.key()).isTrue();
        Set<String> given = new TreeSet<>(notice.tags().keySet());
        given.addAll(notice.named().keySet());
        assertThat(given).containsAll(placeholders(english.getString(notice.key())));
        assertThat(notice.tags()).doesNotContainKey("currency");
        assertThat(notice.named()).containsEntry("currency", "exchange.currency.xp_levels");
        assertThat(notice.named().values()).allSatisfy(key -> assertThat(english.isString(key)).as(key).isTrue());
        assertThat(notice.bought()).isEqualTo(result.success());
        if (result.outcome().listed()) {
            assertThat(notice.tags()).containsEntry("reference", "REF001");
        }
    }

    @Test
    void aSuccessSaysWhatWasBought() throws Exception {
        ShopNotice notice = ShopNotices.of(result(ExchangeOutcome.SUCCESS, null), COMMON, BOOK);

        assertThat(notice).isEqualTo(new ShopNotice(true, "shop.bought",
            Map.of("enchantment", "viper", "category", "common", "level", "IV", "success", "55", "destroy", "7",
                "amount", "20"),
            Map.of("enchantment", "enchant.viper.name", "category", "category.common.name", "currency",
                "exchange.currency.xp_levels")));
        assertThat(placeholders(english().getString("shop.bought")))
            .containsExactlyInAnyOrder("enchantment", "level", "amount", "currency", "success", "destroy");
    }

    @Test
    void aReasonOfTheEconomyIsKeptAndAMissingOneIsEmpty() {
        ExchangeResult declined = new ExchangeResult(ExchangeOutcome.PAYMENT_FAILED, null, "the bank is closed", null,
            Map.of("currency", "money", "amount", "40", "reason", "the bank is closed"));

        assertThat(ShopNotices.of(declined, COMMON, BOOK)).isEqualTo(new ShopNotice(false, "exchange.payment-failed",
            Map.of("amount", "40", "reason", "the bank is closed"), Map.of("currency", "exchange.currency.money")));
        assertThat(ShopNotices.of(result(ExchangeOutcome.REVERTED, null), COMMON, BOOK).tags())
            .containsEntry("reason", "");
    }

    @Test
    void anExchangeWithoutAPriceNamesNoCurrency() {
        ExchangeResult full = new ExchangeResult(ExchangeOutcome.REFUSED, Refusal.of(Refusal.Reason.CAPACITY), "",
            null, Map.of());

        assertThat(ShopNotices.of(full, COMMON, BOOK))
            .isEqualTo(new ShopNotice(false, "exchange.refused.capacity", Map.of("reason", ""), Map.of()));
    }

    @Test
    void theNoticesWithoutAnExchangeHaveNoValues() throws Exception {
        assertThat(ShopNotices.empty()).isEqualTo(new ShopNotice(false, "shop.category-empty", Map.of(), Map.of()));
        assertThat(ShopNotices.error())
            .isEqualTo(new ShopNotice(false, "exchange.refused.error", Map.of(), Map.of()));
        assertThat(ShopNotices.changed())
            .isEqualTo(new ShopNotice(false, "shop.category-changed", Map.of(), Map.of()));
        assertThat(placeholders(english().getString("shop.category-empty"))).isEmpty();
        assertThat(placeholders(english().getString("shop.category-changed"))).isEmpty();
        assertThat(placeholders(english().getString("exchange.refused.error"))).isEmpty();
    }

    /** One offer of each item: a lost book of common and the others at a price in xp_points. */
    static Stream<ShopOffer> offers() {
        return Stream.of(ShopItem.values()).map(item -> item == ShopItem.LOST_BOOK
            ? new ShopOffer(item, "common", 0, new Price(true, 20, "xp_levels"))
            : new ShopOffer(item, "", item.percent(), new Price(true, 7, "xp_points")));
    }

    @ParameterizedTest
    @MethodSource("offers")
    void everyItemBoughtHasAMessageWhoseValuesAreAllGiven(ShopOffer offer) throws Exception {
        YamlConfiguration english = english();

        ShopNotice notice = ShopNotices.item(result(ExchangeOutcome.SUCCESS, null), offer);

        assertThat(notice.key()).isEqualTo("shop.bought-item." + offer.item().id());
        assertThat(notice.bought()).isTrue();
        assertThat(english.isString(notice.key())).as(notice.key()).isTrue();
        Set<String> given = new TreeSet<>(notice.tags().keySet());
        given.addAll(notice.named().keySet());
        assertThat(given).containsAll(placeholders(english.getString(notice.key())));
        assertThat(notice.tags()).containsEntry("amount", offer.price().cost() + "")
            .containsEntry("percent", offer.percent() + "");
        assertThat(notice.named()).containsEntry("currency", "exchange.currency." + offer.price().currency());
        assertThat(notice.named().values()).allSatisfy(key -> assertThat(english.isString(key)).as(key).isTrue());
    }

    @Test
    void aLostBookNamesItsCategoryAndAnotherItemNone() {
        ShopNotice lost = ShopNotices.item(result(ExchangeOutcome.SUCCESS, null),
            new ShopOffer(ShopItem.LOST_BOOK, "rare", 0, new Price(true, 40, "money")));
        ShopNotice dust = ShopNotices.item(result(ExchangeOutcome.SUCCESS, null),
            new ShopOffer(ShopItem.SUCCESS_DUST, "", 10, new Price(true, 15, "xp_levels")));

        assertThat(lost).isEqualTo(new ShopNotice(true, "shop.bought-item.lost-book",
            Map.of("amount", "40", "percent", "0", "category", "rare"),
            Map.of("currency", "exchange.currency.money", "category", "category.rare.name")));
        assertThat(dust.named()).containsOnly(Map.entry("currency", "exchange.currency.xp_levels"));
        assertThat(dust.tags()).containsEntry("percent", "10").containsEntry("amount", "15");
    }

    @ParameterizedTest
    @MethodSource("endings")
    void anItemThatWasNotBoughtEndsAsABookDoes(ExchangeResult result) {
        ShopOffer offer = new ShopOffer(ShopItem.SCRAMBLER, "", 0, new Price(true, 20, "xp_levels"));

        if (!result.success()) {
            assertThat(ShopNotices.item(result, offer)).isEqualTo(ShopNotices.of(result, COMMON, BOOK));
        }
    }

    @Test
    void theNoticesOfAnItemWithoutAnExchangeHaveNoValues() throws Exception {
        assertThat(ShopNotices.itemChanged())
            .isEqualTo(new ShopNotice(false, "shop.item-changed", Map.of(), Map.of()));
        assertThat(ShopNotices.itemUnavailable())
            .isEqualTo(new ShopNotice(false, "shop.item-unavailable", Map.of(), Map.of()));
        assertThat(ShopNotices.lostBookEmpty())
            .isEqualTo(new ShopNotice(false, "shop.lost-book-empty", Map.of(), Map.of()));
        for (String key : List.of("shop.item-changed", "shop.item-unavailable", "shop.lost-book-empty")) {
            assertThat(english().isString(key)).as(key).isTrue();
            assertThat(placeholders(english().getString(key))).as(key).isEmpty();
        }
    }
}
