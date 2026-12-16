package so.alaz.glintwork.gui;

import java.util.List;
import so.alaz.taffy.gui.MenuKind;

/** The id, the actions and the text keys of the enchantment info menu. */
public final class InfoKind {

    /** The id of the menu. Its title is {@code gui.info.title} of the language file. */
    public static final String MENU = "info";
    /** The action of the button that asks for a part of a name to search for. Its text is {@code gui.info.search}. */
    public static final String SEARCH = "search";
    /** The buttons {@code menus/info.yml} may place: the search and the footer actions. */
    public static final List<String> BUTTONS =
        List.of(MenuKind.BACK, MenuKind.PREVIOUS_PAGE, SEARCH, MenuKind.NEXT_PAGE, MenuKind.CLOSE);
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
