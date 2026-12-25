package so.alaz.glintwork.gui;

import java.util.List;
import so.alaz.glintwork.info.HeldPart;
import so.alaz.taffy.gui.MenuKind;

/** The id, the actions and the text keys of the enchantment info menu. */
public final class InfoKind {

    /** The id of the menu. Its title is {@code gui.info.title} of the language file. */
    public static final String MENU = "info";
    /** The action of the button that asks for a part of a name to search for. Its text is {@code gui.info.search}. */
    public static final String SEARCH = "search";
    /** The action of the button that shows the item in the main hand. Its name is {@code gui.info.held.name}. */
    public static final String HELD = "held";
    /** The action of the button that shows only the enchantments on the held item. */
    public static final String ON_ITEM = HeldPart.ON_ITEM.id();
    /** The action of the button that shows only the enchantments that fit the held item. */
    public static final String FITS = HeldPart.FITS.id();
    /** The action of the button that shows only the enchantments a conflict keeps off the held item. */
    public static final String CONFLICTS = HeldPart.CONFLICTS.id();
    /** The action of the button that shows only the enchantments that do not fit the held item. */
    public static final String NO_FIT = HeldPart.NO_FIT.id();
    /** The buttons {@code menus/info.yml} may place: the search, the held item, its parts and the footer actions. */
    public static final List<String> BUTTONS = List.of(MenuKind.BACK, MenuKind.PREVIOUS_PAGE, SEARCH, HELD, ON_ITEM,
        FITS, CONFLICTS, NO_FIT, MenuKind.NEXT_PAGE, MenuKind.CLOSE);
    /**
     * The lore keys of the four part buttons. Taffy reads them with their names, and {@code Menus.keys} lists only
     * the names.
     */
    public static final List<String> TEXTS = List.of("gui." + MENU + "." + ON_ITEM + ".lore",
        "gui." + MENU + "." + FITS + ".lore", "gui." + MENU + "." + CONFLICTS + ".lore",
        "gui." + MENU + "." + NO_FIT + ".lore");
    /** The lang key base of the button of an item group. */
    public static final String GROUP_TEXT = "gui." + MENU + ".group";
    /** The lang key of the title of the enchantments of one item group. */
    public static final String GROUP_TITLE = "gui." + MENU + ".group-title";
    /** The lang key of the title of the enchantments a search found. */
    public static final String SEARCH_TITLE = "gui." + MENU + ".search-title";
    /** The lang key of the question the search asks. */
    public static final String QUESTION = "gui." + MENU + ".search.question";
    /** The lang key of the reason a blank answer to the search is refused. */
    public static final String BLANK = "gui." + MENU + ".search.blank";

    private InfoKind() {
    }

    /** The kind of the menu: a list, with {@link #BUTTONS} as its actions. */
    public static MenuKind kind() {
        return MenuKind.of(MENU, true, BUTTONS.toArray(String[]::new));
    }
}
