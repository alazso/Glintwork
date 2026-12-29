package so.alaz.glintwork.gui;

import java.util.List;
import so.alaz.glintwork.editor.DefinitionKey;
import so.alaz.taffy.gui.MenuKind;

/** The id, the slots and the text keys of the editor of one enchantment file. */
public final class DefinitionEditKind {

    /** The id of the menu. Its title is {@code gui.definition-edit.title} with {@code <file>}. */
    public static final String MENU = "definition-edit";
    /** The number of rows of the menu. */
    public static final int ROWS = 6;
    /** The slots of the list of item groups or categories: the three rows over the footer but their two ends. */
    public static final List<Integer> LIST = DefinitionFileKind.LIST;
    /** The slot that says there is nothing to list. */
    public static final int EMPTY_SLOT = 31;
    /** The action of the button that shows the file. */
    public static final String FILE = "file";
    /** The action of the button that sets the max-level. */
    public static final String MAX_LEVEL = "max-level";
    /** The action of the button that lists the item groups. */
    public static final String GROUPS = "groups";
    /** The action of the button that lists the categories. */
    public static final String CATEGORIES = "categories";
    /** The action of the button that saves the changes. */
    public static final String SAVE = "save";
    /** The buttons of the menu, in the order of {@link #SLOTS}. */
    public static final List<String> BUTTONS = List.of(FILE, MAX_LEVEL, GROUPS, CATEGORIES, MenuKind.BACK,
        MenuKind.PREVIOUS_PAGE, SAVE, MenuKind.NEXT_PAGE, MenuKind.CLOSE);
    /** The slot of each of {@link #BUTTONS}, in the same order. */
    public static final List<Integer> SLOTS = List.of(4, 11, 13, 15, 45, 48, 49, 50, 53);
    /** The start of the key of every text of the menu. */
    public static final String TEXT = "gui." + MENU;
    /** The lang key of the title, with {@code <file>}. */
    public static final String TITLE = TEXT + ".title";
    /** The lang key of the lines under a button whose key the file writes in a form the editor does not change. */
    public static final String FIXED = TEXT + ".fixed";
    /** The lang key of the lines that list the ids the file names that are not in effect, with {@code <ids>}. */
    public static final String UNKNOWN = TEXT + ".unknown";
    /** The lang key of the lore of a listed id the draft holds. */
    public static final String CHOSEN = TEXT + ".entry.chosen";
    /** The lang key of the lore of a listed id the draft does not hold. */
    public static final String UNCHOSEN = TEXT + ".entry.unchosen";
    /** The lang key of the lore of a listed id of a key the editor does not change. */
    public static final String SHOWN_ONLY = TEXT + ".entry.shown-only";
    /** The lang key of the line under the save button for one changed key, with {@code <key>} and {@code <value>}. */
    public static final String CHANGE = TEXT + ".save.change";
    /** The lang key of the lore of the save button with no change to save. */
    public static final String NO_CHANGE = TEXT + ".save.no-change";
    /** The lang key of the lore of the save button with no item group chosen. */
    public static final String NO_GROUP = TEXT + ".save.no-group";
    /** The lang key of the lines under the save button when it saves, with {@code <file>}. */
    public static final String SAVES = TEXT + ".save.saves";

    private DefinitionEditKind() {
    }

    /** The kind of the menu: a list, with {@link #BUTTONS} as its actions. */
    public static MenuKind kind() {
        return MenuKind.of(MENU, true, BUTTONS.toArray(String[]::new));
    }

    /** The action of the tab that lists the ids of {@code key}. */
    public static String tab(DefinitionKey key) {
        return switch (key) {
            case GROUPS -> GROUPS;
            case CATEGORIES -> CATEGORIES;
            case MAX_LEVEL -> throw new IllegalArgumentException("max-level has no tab");
        };
    }

    /** The lang keys the editor reads besides those of its kind. */
    public static List<String> texts() {
        return List.of(TITLE, FIXED, UNKNOWN, CHOSEN, UNCHOSEN, SHOWN_ONLY, CHANGE, NO_CHANGE, NO_GROUP, SAVES,
            TEXT + ".empty.name", TEXT + ".empty.lore");
    }
}
