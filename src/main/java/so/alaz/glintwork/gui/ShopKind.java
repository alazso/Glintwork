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
    /** The lang key of the lore a category button that buys shows while a failed book takes a place. */
    public static final String CATEGORY_FAIL_SLOT_LORE = CATEGORY_TEXT + ".lore-fail-slot";
    /** The lang key of the lore a category button that buys shows while books have no percents. */
    public static final String CATEGORY_NO_CHANCES_LORE = CATEGORY_TEXT + ".lore-no-chances";
    /** The lang key base of the icon of a category that sells nothing. */
    public static final String UNAVAILABLE_TEXT = "gui." + MENU + ".unavailable";
    /** The action of the button that opens the lost books for sale. */
    public static final String LOST_BOOKS = "lost-books";
    /** The action of the button that opens the dust for sale. */
    public static final String DUST = "dust";
    /** The action of the button that opens the scrolls for sale. */
    public static final String SCROLLS = "scrolls";
    /** The action of the button that opens the crystals for sale. */
    public static final String CRYSTALS = "crystals";
    /** The action of the button that buys one scrambler. */
    public static final String SCRAMBLER = "scrambler";
    /** The buttons that open a page of items for sale, in the order of the shop. */
    public static final List<String> PAGES = List.of(LOST_BOOKS, DUST, SCROLLS, CRYSTALS);
    /** The lang key base of the button that buys one scrambler. */
    public static final String SCRAMBLER_TEXT = "gui." + MENU + "." + SCRAMBLER;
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
        List.of(LOST_BOOKS, DUST, SCROLLS, CRYSTALS, SCRAMBLER, "blacksmith", TINKERER, INFO);

    private static final String CATEGORY = "category-";
    private static final String GROUP_PERMISSION = ShopOpener.PERMISSION + ".";

    private ShopKind() {
    }

    /**
     * The lang key of the lore a category button that buys shows: {@link #CATEGORY_NO_CHANCES_LORE} while books
     * have no percents, else {@link #CATEGORY_FAIL_SLOT_LORE} while a failed book takes a place, else the lore
     * of {@link #CATEGORY_TEXT}.
     *
     * @param chances whether books have percents
     * @param failTakesSlot whether a book that fails without destroying takes a place
     */
    public static String categoryLore(boolean chances, boolean failTakesSlot) {
        if (!chances) {
            return CATEGORY_NO_CHANCES_LORE;
        }
        return failTakesSlot ? CATEGORY_FAIL_SLOT_LORE : CATEGORY_TEXT + ".lore";
    }

    /** The action of the button that sells the category {@code categoryId}. */
    public static String action(String categoryId) {
        return CATEGORY + categoryId;
    }

    /**
     * The permission a player needs, besides {@link ShopOpener#PERMISSION}, to see the button {@code group} of
     * {@link #PAGES} or {@link #SCRAMBLER} and to buy what it sells.
     */
    public static String permission(String group) {
        return GROUP_PERMISSION + group;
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
