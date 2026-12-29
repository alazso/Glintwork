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
    /** The slots of the list of item groups, categories or chances: the three rows over the footer but their ends. */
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
    /** The action of the button that lists the chance of each trigger entry. */
    public static final String CHANCE = "chance";
    /** The action of the button that saves the changes. */
    public static final String SAVE = "save";
    /** The buttons of the menu, in the order of {@link #SLOTS}. */
    public static final List<String> BUTTONS = List.of(FILE, MAX_LEVEL, GROUPS, CATEGORIES, CHANCE, MenuKind.BACK,
        MenuKind.PREVIOUS_PAGE, SAVE, MenuKind.NEXT_PAGE, MenuKind.CLOSE);
    /** The slot of each of {@link #BUTTONS}, in the same order. */
    public static final List<Integer> SLOTS = List.of(4, 10, 12, 14, 16, 45, 48, 49, 50, 53);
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
    /** The lang key of the save line of one changed chance, with {@code <trigger>} and {@code <value>}. */
    public static final String SAVE_CHANCE = TEXT + ".save.chance";
    /** The lang key of the lines under the save button when it changes a chance. */
    public static final String SAVE_COMMENTS = TEXT + ".save.comments";
    /** The lang key of the name of a trigger entry in a file of several, with {@code <number>}, {@code <trigger>}. */
    public static final String TRIGGER = TEXT + ".trigger";
    /** The lang key of the name of a trigger entry that names no trigger, with {@code <number>}. */
    public static final String NO_TRIGGER = TEXT + ".no-trigger";
    /**
     * The start of the lang keys of the row of the base of a chance, with {@code <trigger>}, {@code <base>},
     * {@code <file>} and {@code <levels>}.
     */
    public static final String CHANCE_BASE = TEXT + ".chance-base";
    /**
     * The start of the lang keys of the row of the per-level of a chance, with {@code <trigger>},
     * {@code <per-level>}, {@code <file>} and {@code <levels>}.
     */
    public static final String CHANCE_PER_LEVEL = TEXT + ".chance-per-level";
    /** The start of the lang keys of the row of a chance the editor does not change, with {@code <trigger>}. */
    public static final String CHANCE_FIXED = TEXT + ".chance-fixed";
    /** The start of the lang keys of the row of a trigger entry that takes no chance, with {@code <trigger>}. */
    public static final String CHANCE_NONE = TEXT + ".chance-none";
    /** The start of the lang keys of the row that says the file has no trigger entry. */
    public static final String CHANCE_EMPTY = TEXT + ".chance-empty";
    /** The lang key of the line of the max a file sets on a chance, with {@code <max>}. */
    public static final String CHANCE_MAX = TEXT + ".chance-max";
    /** The lang key of the line of the effects of a trigger entry, with {@code <effects>}. */
    public static final String CHANCE_EFFECTS = TEXT + ".chance-effects";
    /** The lang key of the lines that say how a click moves a chance. */
    public static final String CHANCE_CLICKS = TEXT + ".chance-clicks";
    /** The lang key of the percent at the last level shown, with {@code <level>} and {@code <percent>}. */
    public static final String CHANCE_LAST = TEXT + ".chance-last";
    /** The start of the lang keys of a chance as the editor words it. */
    public static final String CHANCE_VALUE = TEXT + ".chance-value";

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
            case CHANCE -> CHANCE;
            case MAX_LEVEL -> throw new IllegalArgumentException("max-level has no tab");
        };
    }

    /** The lang keys the editor reads besides those of its kind. */
    public static List<String> texts() {
        return List.of(TITLE, FIXED, UNKNOWN, CHOSEN, UNCHOSEN, SHOWN_ONLY, CHANGE, NO_CHANGE, NO_GROUP, SAVES,
            TEXT + ".empty.name", TEXT + ".empty.lore", SAVE_CHANCE, SAVE_COMMENTS, TRIGGER, NO_TRIGGER,
            CHANCE_BASE + ".name", CHANCE_BASE + ".lore", CHANCE_PER_LEVEL + ".name", CHANCE_PER_LEVEL + ".lore",
            CHANCE_FIXED + ".name", CHANCE_FIXED + ".lore", CHANCE_NONE + ".name", CHANCE_NONE + ".lore",
            CHANCE_EMPTY + ".name", CHANCE_EMPTY + ".lore", CHANCE_MAX, CHANCE_EFFECTS, CHANCE_CLICKS, CHANCE_LAST,
            CHANCE_VALUE + ".none", CHANCE_VALUE + ".flat", CHANCE_VALUE + ".more", CHANCE_VALUE + ".less",
            CHANCE_VALUE + ".max");
    }
}
