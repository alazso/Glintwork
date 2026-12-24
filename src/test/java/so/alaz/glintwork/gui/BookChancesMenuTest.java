package so.alaz.glintwork.gui;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.book;
import static so.alaz.glintwork.enchanter.BlacksmithFixtures.rules;

import org.junit.jupiter.api.Test;
import so.alaz.glintwork.enchanter.BlacksmithPlan;
import so.alaz.glintwork.item.Book;

/** The lines of the menus that name a percent, while {@code books.chances} is off. */
class BookChancesMenuTest {

    @Test
    void theBlacksmithLeavesOutTheRatesOfANewBook() {
        BlacksmithPlan plan =
            BlacksmithPlan.of(book(new Book("viper", 1, 80, 10)), book(new Book("viper", 1, 60, 20)), rules(10));

        assertThat(BlacksmithLines.of(plan, false)).extracting(BlacksmithLines.Line::key)
            .containsExactly(BlacksmithKind.RAISE_LINE, BlacksmithKind.TOTAL_LINE);
        assertThat(BlacksmithLines.of(plan, false)).allSatisfy(line ->
            assertThat(line.tags()).doesNotContainKeys("success", "destroy"));
        assertThat(BlacksmithLines.of(plan, true)).isEqualTo(BlacksmithLines.of(plan));
    }

    @Test
    void aCategoryButtonShowsTheLoreWithoutRangesWhateverAFailTakes() {
        assertThat(ShopKind.categoryLore(false, true)).isEqualTo(ShopKind.CATEGORY_NO_CHANCES_LORE);
        assertThat(ShopKind.categoryLore(false, false)).isEqualTo(ShopKind.CATEGORY_NO_CHANCES_LORE);
        assertThat(ShopKind.categoryLore(true, true)).isEqualTo(ShopKind.CATEGORY_FAIL_SLOT_LORE);
        assertThat(ShopKind.categoryLore(true, false)).isEqualTo(ShopKind.CATEGORY_TEXT + ".lore");
        assertThat(ShopKind.CATEGORY_NO_CHANCES_LORE).isEqualTo("gui.shop.category.lore-no-chances");
    }
}
