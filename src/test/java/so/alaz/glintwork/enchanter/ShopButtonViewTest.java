package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.config.ShopItem;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.Price;

class ShopButtonViewTest {

    @Test
    void aCategoryWithNoEnabledEnchantmentIsNotAvailable() {
        Category common = ShopFixtures.shipped().find("common").orElseThrow();

        assertThat(ShopButtonView.of(common, 0).available()).isFalse();
        assertThat(ShopButtonView.of(common, 1).available()).isTrue();
        assertThat(ShopButtonView.of(common, 0).tags()).isEqualTo(ShopButtonView.of(common, 7).tags());
    }

    @ParameterizedTest
    @CsvSource({
        "common, 20, 40, 90, 0, 10, 1, 2",
        "rare, 40, 35, 70, 10, 25, 2, 3",
        "legendary, 60, 25, 50, 15, 35, 3, 5",
        "mythical, 120, 1, 15, 20, 95, 1, 10",
    })
    void theTagsAreTheValuesOfTheCategoryRecord(String id, String cost, String successMin, String successMax,
                                                String destroyMin, String destroyMax, String levelMin,
                                                String levelMax) {
        ShopButtonView view = ShopButtonView.of(ShopFixtures.shipped().find(id).orElseThrow(), 3);

        assertThat(view.tags()).containsOnly(Map.entry("category", id), Map.entry("cost", cost),
            Map.entry("success_min", successMin), Map.entry("success_max", successMax),
            Map.entry("destroy_min", destroyMin), Map.entry("destroy_max", destroyMax),
            Map.entry("level_min", levelMin), Map.entry("level_max", levelMax));
        assertThat(view.named()).containsOnly(Map.entry("category", "category." + id + ".name"),
            Map.entry("currency", "exchange.currency.xp_levels"));
    }

    @Test
    void anItemShowsItsPriceAndPercent() {
        ShopButtonView dust = ShopButtonView.of(new ShopOffer(ShopItem.MYSTERY_DUST, "", 25,
            new Price(true, 10, "money")), true);

        assertThat(dust.available()).isTrue();
        assertThat(dust.tags()).containsOnly(Map.entry("cost", "10"), Map.entry("percent", "25"),
            Map.entry("category", ""));
        assertThat(dust.named()).containsOnly(Map.entry("currency", "exchange.currency.money"));
    }

    @Test
    void aLostBookNamesItsCategory() {
        ShopButtonView lost = ShopButtonView.of(new ShopOffer(ShopItem.LOST_BOOK, "rare", 0,
            new Price(true, 40, "xp_levels")), false);

        assertThat(lost.available()).isFalse();
        assertThat(lost.tags()).containsEntry("category", "rare").containsEntry("cost", "40");
        assertThat(lost.named()).containsOnly(Map.entry("currency", "exchange.currency.xp_levels"),
            Map.entry("category", "category.rare.name"));
    }
}
