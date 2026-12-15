package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static so.alaz.glintwork.enchanter.ShopFixtures.category;
import static so.alaz.glintwork.enchanter.ShopFixtures.enchantment;
import static so.alaz.glintwork.enchanter.ShopFixtures.entry;
import static so.alaz.glintwork.enchanter.ShopFixtures.registry;
import static so.alaz.glintwork.enchanter.ShopFixtures.scripted;

import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.item.Book;

class ShopDrawTest {

    private static final String RARE = entry("rare", 40, "xp_levels", "{min: 35, max: 70}", "{min: 10, max: 25}",
        "{min: 2, max: 3}");
    private static final String COMMON = entry("common", 20, "xp_levels", "{min: 40, max: 90}", "{min: 0, max: 10}",
        "{min: 1, max: 2}");

    @Test
    void thePoolHoldsOnlyEnabledEnchantmentsOfTheCategory() {
        List<EnchantmentDefinition> pool = ShopDraw.pool(registry(enchantment("viper", true, 3, "rare"),
            enchantment("asleep", false, 3, "rare"), enchantment("blessed", true, 3, "common"),
            enchantment("both", true, 3, "common", "rare")), "rare");

        assertThat(pool).extracting(EnchantmentDefinition::id).containsExactly("both", "viper");
        assertThat(ShopDraw.pool(registry(), "rare")).isEmpty();
    }

    @Test
    void everyEnchantmentOfThePoolCanBeDrawn() {
        Category rare = category("rare", RARE);
        List<EnchantmentDefinition> pool = List.of(enchantment("a", true, 3, "rare"),
            enchantment("b", true, 3, "rare"), enchantment("c", true, 3, "rare"));
        Set<String> drawn = new TreeSet<>();

        for (int index = 0; index < pool.size(); index++) {
            drawn.add(ShopDraw.draw(rare, pool, scripted(index, 0, 0, 0)).enchantment());
        }

        assertThat(drawn).containsExactly("a", "b", "c");
        assertThatThrownBy(() -> ShopDraw.draw(rare, pool, scripted(3, 0, 0, 0)))
            .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void anEmptyPoolCannotBeDrawnFrom() {
        assertThatThrownBy(() -> ShopDraw.draw(category("rare", RARE), List.of(), scripted()))
            .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("rare");
    }

    @ParameterizedTest
    @CsvSource({
        "2, 5, 10, 0, 2",
        "2, 5, 10, 3, 5",
        "2, 5, 3, 0, 2",
        "2, 5, 3, 1, 3",
        "2, 5, 2, 0, 2",
        "3, 5, 1, -1, 1",
        "3, 5, 2, -1, 2",
        "1, 1, 9, 0, 1",
    })
    void theLevelStaysInTheCategoryRangeAndUnderTheMaximumOfTheEnchantment(int min, int max, int maxLevel, int draw,
                                                                         int expected) {
        Category category = category("rare", entry("rare", 1, "money", "50", "5",
            "{min: " + min + ", max: " + max + "}"));
        RandomGenerator random = draw < 0 ? scripted() : scripted(draw);

        assertThat(ShopDraw.level(category, maxLevel, random)).isEqualTo(expected);
    }

    @Test
    void aLevelAboveTheRangeIsNeverDrawn() {
        Category rare = category("rare", RARE);

        assertThatThrownBy(() -> ShopDraw.level(rare, 10, scripted(2))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> ShopDraw.level(rare, 2, scripted(1))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void ratesComeFromTheCategoryBoughtAndReachBothBounds() {
        List<EnchantmentDefinition> pool = List.of(enchantment("both", true, 3, "common", "rare"));
        Category common = category("common", COMMON, RARE);
        Category rare = category("rare", COMMON, RARE);

        assertThat(ShopDraw.draw(common, pool, scripted(0, 0, 0, 0))).isEqualTo(new Book("both", 1, 40, 0));
        assertThat(ShopDraw.draw(common, pool, scripted(0, 1, 50, 10))).isEqualTo(new Book("both", 2, 90, 10));
        assertThat(ShopDraw.draw(rare, pool, scripted(0, 0, 0, 0))).isEqualTo(new Book("both", 2, 35, 10));
        assertThat(ShopDraw.draw(rare, pool, scripted(0, 1, 35, 15))).isEqualTo(new Book("both", 3, 70, 25));
        assertThat(ShopDraw.draw(rare, pool, ShopFixtures.highest())).isEqualTo(new Book("both", 3, 70, 25));
        assertThatThrownBy(() -> ShopDraw.draw(rare, pool, scripted(0, 0, 36, 0)))
            .isInstanceOf(IllegalStateException.class);
    }
}
