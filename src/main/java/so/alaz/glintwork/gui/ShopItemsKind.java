package so.alaz.glintwork.gui;

import java.util.List;
import so.alaz.taffy.gui.MenuKind;

/** The id, the slots and the text keys of the page of items for sale. */
public final class ShopItemsKind {

    /** The id of the menu. */
    public static final String MENU = "shop-items";
    /** The number of rows of the menu. */
    public static final int ROWS = 3;
    /** The slots of the list, the middle row but its two ends. */
    public static final List<Integer> LIST = List.of(10, 11, 12, 13, 14, 15, 16);
    /** The footer actions of the menu, in the order of {@link #FOOTER_SLOTS}. */
    public static final List<String> FOOTER =
        List.of(MenuKind.BACK, MenuKind.PREVIOUS_PAGE, MenuKind.NEXT_PAGE, MenuKind.CLOSE);
    /** The slot of each of {@link #FOOTER}, in the same order. */
    public static final List<Integer> FOOTER_SLOTS = List.of(18, 21, 23, 26);
    /** The start of the key of every text of the menu. */
    public static final String TEXT = "gui." + MENU;
    /** The lang key of the lines under each item for sale. */
    public static final String PRICE = TEXT + ".price";
    /** The lang key base of the icon of a lost book that is not for sale. */
    public static final String UNAVAILABLE = TEXT + ".lost-book-unavailable";

    private ShopItemsKind() {
    }

    /** The lang key of the title of the page of the shop button {@code group}. */
    public static String title(String group) {
        return TEXT + "." + group + ".title";
    }

    /** The kind of the menu: a list, with the actions of {@link #FOOTER}. */
    public static MenuKind kind() {
        return MenuKind.of(MENU, true, FOOTER.toArray(String[]::new));
    }
}
