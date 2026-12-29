package so.alaz.glintwork.gui;

import java.util.ArrayList;
import java.util.List;
import so.alaz.glintwork.definition.DefinitionFile;
import so.alaz.taffy.gui.MenuKind;

/** The id, the slots and the text keys of the page of one enchantment file. */
public final class DefinitionFileKind {

    /** The id of the menu. Its title is {@code gui.definition-file.title} with {@code <file>}. */
    public static final String MENU = "definition-file";
    /** The number of rows of the menu. */
    public static final int ROWS = 6;
    /** The slots of the list of problems: the three rows over the footer but their two ends. */
    public static final List<Integer> LIST = List.of(19, 20, 21, 22, 23, 24, 25, 28, 29, 30, 31, 32, 33, 34, 37, 38,
        39, 40, 41, 42, 43);
    /** The slot that says the file has no problem, when it has none. */
    public static final int EMPTY_SLOT = 31;
    /** The action of the button that shows the file and its state. Its name is {@code gui.definition-file.file}. */
    public static final String FILE = "file";
    /** The action of the button that shows the definition of the file, as the info menu shows an enchantment. */
    public static final String DEFINITION = "definition";
    /**
     * The action of the button that opens the editor of the file, drawn for a viewer who may edit the enchantment
     * files and a file that is in the folder.
     */
    public static final String EDIT = "edit";
    /** The buttons of the menu, in the order of {@link #SLOTS}. */
    public static final List<String> BUTTONS = List.of(FILE, DEFINITION, MenuKind.BACK, MenuKind.PREVIOUS_PAGE, EDIT,
        MenuKind.NEXT_PAGE, MenuKind.CLOSE);
    /** The slot of each of {@link #BUTTONS}, in the same order. */
    public static final List<Integer> SLOTS = List.of(4, 13, 45, 48, 49, 50, 53);
    /** The start of the key of every text of the menu. */
    public static final String TEXT = "gui." + MENU;
    /** The lang key of the title, with {@code <file>}. */
    public static final String TITLE = TEXT + ".title";
    /** The lang key base of the lines that tell what a state means, followed by the state. */
    public static final String EXPLAIN = TEXT + ".explain.";
    /** The lang key of the name of an error. */
    public static final String ERROR = TEXT + ".error.name";
    /** The lang key of the name of a warning. */
    public static final String WARNING = TEXT + ".warning.name";
    /** The lang key of one line of the text of a problem, with {@code <line>}. */
    public static final String LINE = TEXT + ".line";
    /** The lang key base of the button that says the last load read no file of the name on show. */
    public static final String GONE = TEXT + ".gone";

    private DefinitionFileKind() {
    }

    /** The kind of the menu: a list, with {@link #BUTTONS} as its actions. */
    public static MenuKind kind() {
        return MenuKind.of(MENU, true, BUTTONS.toArray(String[]::new));
    }

    /** The lang keys the page reads besides those of its kind. */
    public static List<String> texts() {
        List<String> texts = new ArrayList<>(List.of(TITLE, ERROR, WARNING, LINE, GONE + ".name", GONE + ".lore",
            TEXT + ".empty.name", TEXT + ".empty.lore"));
        for (DefinitionFile.State state : DefinitionFile.State.values()) {
            texts.add(EXPLAIN + DefinitionsKind.id(state));
        }
        return List.copyOf(texts);
    }
}
