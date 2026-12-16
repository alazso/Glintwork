package so.alaz.glintwork.gui;

import java.util.List;
import so.alaz.taffy.gui.ItemLayout;
import so.alaz.taffy.gui.MenuLayout;
import so.alaz.taffy.gui.PagerLayout;

/** Turns a read {@code menus/info.yml} into the layout of the menu. Needs a running server. */
public final class InfoLayouts {

    private InfoLayouts() {
    }

    /** The layout of {@code file}. No item of it has a name or lore of its own, and the layout has no title. */
    public static MenuLayout layout(InfoFile file) {
        PagerLayout list = PagerLayout.of(file.list()).emptySlot(file.emptySlot())
            .emptyMaterial(ShopLayouts.material(file.emptyItem()));
        return MenuLayout.of(InfoKind.MENU, file.rows()).filler(ShopLayouts.material(file.filler())).pager(list)
            .items(file.buttons().stream().map(button -> ItemLayout
                .of(button.action(), List.of(button.slot()), ShopLayouts.material(button.material()))
                .action(button.action()))
                .toList());
    }
}
