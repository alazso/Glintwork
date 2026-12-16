package so.alaz.glintwork.gui;

import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import so.alaz.taffy.gui.MenuKind;

/** The id, the actions and the text keys of the shop menu. */
public final class ShopKind {

    /** The id of the menu. */
    public static final String MENU = "shop";
    /** The lang key base every category button reads its name and lore from. */
    public static final String CATEGORY_TEXT = "gui." + MENU + ".category";
    /** The lang key base of the icon of a category that sells nothing. */
    public static final String UNAVAILABLE_TEXT = "gui." + MENU + ".unavailable";
    /** The action of the button that opens the tinkerer. */
    public static final String TINKERER = "tinkerer";
    /** The lang key base the tinkerer button reads its name and lore from. */
    public static final String TINKERER_TEXT = "gui." + MENU + "." + TINKERER;
    /** The action of the button that opens the enchantment info. */
    public static final String INFO = "info";
    /** The lang key base of the button that opens the enchantment info. */
    public static final String INFO_TEXT = "gui." + MENU + ".info";
    /** The buttons of features other than the categories. Each is an action with no text. */
    public static final List<String> FEATURES =
        List.of("lost-books", "dust", "scrolls", "crystals", "scrambler", "blacksmith", TINKERER, INFO);

    private static final String CATEGORY = "category-";

    private ShopKind() {
    }

    /** The action of the button that sells the category {@code categoryId}. */
    public static String action(String categoryId) {
        return CATEGORY + categoryId;
    }

    /**
     * The kind of the shop menu: one action for each of {@code categoryIds}, all reading {@link #CATEGORY_TEXT},
     * then {@link #FEATURES}.
     */
    public static MenuKind kind(Collection<String> categoryIds) {
        List<String> actions = new ArrayList<>(categoryIds.stream().map(ShopKind::action).toList());
        actions.addAll(FEATURES);
        MenuKind kind = MenuKind.of(MENU, false, actions.toArray(String[]::new));
        for (String id : categoryIds) {
            kind = kind.text(action(id), CATEGORY_TEXT);
        }
        for (String feature : FEATURES) {
            kind = kind.text(feature, null);
        }
        return kind;
    }
}
