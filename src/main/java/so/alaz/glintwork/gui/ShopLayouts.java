package so.alaz.glintwork.gui;

import java.util.List;
import java.util.Objects;
import java.util.function.Predicate;
import org.bukkit.Material;
import so.alaz.taffy.gui.ItemLayout;
import so.alaz.taffy.gui.MenuLayout;

/** Turns a read {@code menus/shop.yml} into the layout of the menu. Needs a running server. */
public final class ShopLayouts {

    /** Whether a name is that of a material a menu can show: an item that is not air. */
    public static final Predicate<String> ITEM = name -> {
        Material material = Material.matchMaterial(name);
        return material != null && material.isItem() && !material.isAir();
    };

    private ShopLayouts() {
    }

    /** The layout of {@code file}. No item of it has a name or lore of its own, and the layout has no title. */
    public static MenuLayout layout(ShopFile file) {
        return MenuLayout.of(ShopKind.MENU, file.rows()).filler(material(file.filler()))
            .items(file.buttons().stream().map(button -> ItemLayout
                .of(button.action(), List.of(button.slot()), material(button.material())).action(button.action()))
                .toList());
    }

    /**
     * The material with the name {@code name}.
     *
     * @throws NullPointerException when there is none
     */
    public static Material material(String name) {
        return Objects.requireNonNull(Material.matchMaterial(name), name);
    }
}
