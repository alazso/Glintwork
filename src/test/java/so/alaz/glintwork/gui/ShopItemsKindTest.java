package so.alaz.glintwork.gui;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.gui.MenuKind;

class ShopItemsKindTest {

    @Test
    void theKindIsAListWithTheFooterActions() {
        MenuKind kind = ShopItemsKind.kind();

        assertThat(kind.id()).isEqualTo("shop-items");
        assertThat(kind.paged()).isTrue();
        assertThat(kind.actions()).containsExactly("back", "previous-page", "next-page", "close");
        assertThat(kind.textBases("back")).containsExactly("gui.shop-items.back", "gui.footer.back");
        assertThat(ShopItemsKind.FOOTER_SLOTS).hasSameSizeAs(ShopItemsKind.FOOTER)
            .allSatisfy(slot -> assertThat(slot).isBetween(18, 26));
        assertThat(ShopItemsKind.LIST).containsExactly(10, 11, 12, 13, 14, 15, 16);
    }

    @Test
    void eachPageReadsItsOwnTitle() {
        assertThat(ShopKind.PAGES).extracting(ShopItemsKind::title).containsExactly(
            "gui.shop-items.lost-books.title", "gui.shop-items.dust.title", "gui.shop-items.scrolls.title",
            "gui.shop-items.crystals.title");
        assertThat(ShopItemsKind.PRICE).isEqualTo("gui.shop-items.price");
        assertThat(ShopItemsKind.UNAVAILABLE).isEqualTo("gui.shop-items.lost-book-unavailable");
    }

    @Test
    void aViewTurnsToAnotherPageOfTheSameGroup() {
        ShopItemsView view = new ShopItemsView(ShopKind.DUST, 0);

        assertThat(view.atPage(2)).isEqualTo(new ShopItemsView("dust", 2));
        assertThat(List.of(view.atPage(0))).containsExactly(view);
    }
}
