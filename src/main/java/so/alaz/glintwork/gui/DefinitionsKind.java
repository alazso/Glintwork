package so.alaz.glintwork.gui;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import so.alaz.glintwork.definition.DefinitionFile;
import so.alaz.taffy.gui.MenuKind;

/** The id, the slots and the text keys of the browser of the enchantment files. */
public final class DefinitionsKind {

    /** The id of the menu. Its title is {@code gui.definitions.title} of the language file. */
    public static final String MENU = "definitions";
    /** The number of rows of the menu. */
    public static final int ROWS = 6;
    /** The slots of the list: the four middle rows but their two ends. */
    public static final List<Integer> LIST = List.of(10, 11, 12, 13, 14, 15, 16, 19, 20, 21, 22, 23, 24, 25, 28,
        29, 30, 31, 32, 33, 34, 37, 38, 39, 40, 41, 42, 43);
    /** The slot that says no file is shown, when none is. */
    public static final int EMPTY_SLOT = 22;
    /** The action of the button that counts the files of each state. Its text is {@code gui.definitions.summary}. */
    public static final String SUMMARY = "summary";
    /** The action of the button that picks which files the list shows. Its text is {@code gui.definitions.filter}. */
    public static final String FILTER = "filter";
    /** The buttons of the menu, in the order of {@link #SLOTS}. */
    public static final List<String> BUTTONS =
        List.of(SUMMARY, MenuKind.BACK, MenuKind.PREVIOUS_PAGE, FILTER, MenuKind.NEXT_PAGE, MenuKind.CLOSE);
    /** The slot of each of {@link #BUTTONS}, in the same order. */
    public static final List<Integer> SLOTS = List.of(4, 45, 48, 49, 50, 53);
    /** The start of the key of every text of the menu. */
    public static final String TEXT = "gui." + MENU;
    /** The lang key base of the name of a file in the color of its state, followed by the state. */
    public static final String FILE = TEXT + ".file.";
    /** The lang key base of the line that names the state of a file, followed by the state. */
    public static final String STATE = TEXT + ".state.";
    /** The lang key of the line that names the enchantment of a file, with {@code <name>}. */
    public static final String ENCHANTMENT = TEXT + ".enchantment";
    /** The lang key of the line that counts the errors of a file, with {@code <count>}. */
    public static final String ERRORS = TEXT + ".errors";
    /** The lang key of the line that counts the warnings of a file, with {@code <count>}. */
    public static final String WARNINGS = TEXT + ".warnings";
    /** The lang key of the line that says a click shows the page of the file. */
    public static final String OPEN = TEXT + ".open";
    /** The lang key base of the name of each filter, followed by its id. */
    public static final String SHOWN = TEXT + ".filter.";

    private DefinitionsKind() {
    }

    /** The kind of the menu: a list, with {@link #BUTTONS} as its actions. */
    public static MenuKind kind() {
        return MenuKind.of(MENU, true, BUTTONS.toArray(String[]::new));
    }

    /** The id of {@code state} in the keys of the language file, such as {@code left-out}. */
    public static String id(DefinitionFile.State state) {
        return state.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    /** The lang keys the browser and the page of a file build from a state or a filter, and the empty list. */
    public static List<String> texts() {
        List<String> texts = new ArrayList<>(List.of(ENCHANTMENT, ERRORS, WARNINGS, OPEN, TEXT + ".empty.name",
            TEXT + ".empty.lore", TEXT + "." + SUMMARY + ".lore", TEXT + "." + FILTER + ".lore"));
        for (DefinitionFile.State state : DefinitionFile.State.values()) {
            texts.add(FILE + id(state));
            texts.add(STATE + id(state));
        }
        Arrays.stream(DefinitionsView.Filter.values()).forEach(filter -> texts.add(SHOWN + filter.id()));
        return List.copyOf(texts);
    }
}
