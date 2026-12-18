package so.alaz.glintwork.gui;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.ShopItem;
import so.alaz.taffy.gui.MenuKind;
import so.alaz.taffy.gui.Menus;

class ShopKindTest {

    private final MenuKind kind = ShopKind.kind(List.of("common", "rare"));

    @Test
    void theKindHasOneActionPerCategoryAndEveryFeature() {
        assertThat(kind.id()).isEqualTo("shop");
        assertThat(kind.paged()).isFalse();
        assertThat(kind.actions()).containsExactly("category-common", "category-rare", "lost-books", "dust",
            "scrolls", "crystals", "scrambler", "blacksmith", "tinkerer", "info");
        assertThat(kind.has(ShopKind.action("rare"))).isTrue();
        assertThat(kind.has(ShopKind.action("mythical"))).isFalse();
        assertThat(ShopKind.kind(List.of()).actions()).containsExactlyElementsOf(ShopKind.FEATURES);
    }

    @Test
    void categoryActionsReadTheSharedBase() {
        assertThat(ShopKind.CATEGORY_TEXT).isEqualTo("gui.shop.category");
        assertThat(ShopKind.UNAVAILABLE_TEXT).isEqualTo("gui.shop.unavailable");
        assertThat(ShopKind.CATEGORY_FAIL_SLOT_LORE).isEqualTo("gui.shop.category.lore-fail-slot");
        assertThat(kind.textBases("category-common")).containsExactly("gui.shop.category");
        assertThat(kind.textBases("category-rare")).containsExactly("gui.shop.category");
    }

    @Test
    void featureActionsHaveNoText() {
        assertThat(ShopKind.FEATURES).allSatisfy(feature -> assertThat(kind.textBases(feature)).isEmpty());
        assertThat(Menus.keys(List.of(kind))).containsExactly("gui.error", "gui.shop.title", "gui.shop.category.name");
    }

    @Test
    void everyItemForSaleHasAButtonOfItsGroup() {
        assertThat(ShopItem.values()).allSatisfy(item -> assertThat(ShopKind.FEATURES).contains(item.group()));
        assertThat(List.of(ShopItem.values())).extracting(ShopItem::group)
            .containsAll(ShopKind.PAGES).contains(ShopKind.SCRAMBLER);
    }

    @Test
    void eachButtonOfAnItemHasItsOwnPermission() {
        assertThat(ShopKind.permission(ShopKind.LOST_BOOKS)).isEqualTo("glintwork.player.shop.lost-books");
        assertThat(ShopKind.permission(ShopKind.SCRAMBLER)).isEqualTo("glintwork.player.shop.scrambler");
        assertThat(ShopKind.SCRAMBLER_TEXT).isEqualTo("gui.shop.scrambler");
    }
}
