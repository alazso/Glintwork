package so.alaz.glintwork.gui;

import java.util.List;
import so.alaz.taffy.gui.ItemLayout;
import so.alaz.taffy.gui.MenuLayout;
import so.alaz.taffy.gui.PagerLayout;

/** Turns a read {@code menus/kits.yml} into the layouts of the list of kits and of the preview. Needs a server. */
public final class KitsLayouts {

    private KitsLayouts() {
    }

    /** The layout of the list of kits. No item of it has a name or lore of its own, and the layout has no title. */
    public static MenuLayout list(KitsFile file) {
        return layout(KitsKind.MENU, file.list());
    }

    /** The layout of the preview of a kit. No item of it has a name or lore of its own, and it has no title. */
    public static MenuLayout preview(KitsFile file) {
        return layout(KitPreviewKind.MENU, file.preview());
    }

    private static MenuLayout layout(String menu, KitsFile.Part part) {
        PagerLayout list = PagerLayout.of(part.slots()).emptySlot(part.emptySlot())
            .emptyMaterial(ShopLayouts.material(part.emptyItem()));
        return MenuLayout.of(menu, part.rows()).filler(ShopLayouts.material(part.filler())).pager(list)
            .items(part.buttons().stream().map(button -> ItemLayout
                .of(button.action(), List.of(button.slot()), ShopLayouts.material(button.material()))
                .action(button.action()))
                .toList());
    }
}
