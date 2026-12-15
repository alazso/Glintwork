package so.alaz.glintwork.gui;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.Test;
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
        assertThat(kind.textBases("category-common")).containsExactly("gui.shop.category");
        assertThat(kind.textBases("category-rare")).containsExactly("gui.shop.category");
    }

    @Test
    void featureActionsHaveNoText() {
        assertThat(ShopKind.FEATURES).allSatisfy(feature -> assertThat(kind.textBases(feature)).isEmpty());
        assertThat(Menus.keys(List.of(kind))).containsExactly("gui.error", "gui.shop.title", "gui.shop.category.name");
    }
}
