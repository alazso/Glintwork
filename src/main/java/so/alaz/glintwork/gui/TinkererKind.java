package so.alaz.glintwork.gui;

import java.util.ArrayList;
import java.util.List;
import so.alaz.taffy.gui.MenuKind;

/** The id, the actions, the slots and the text keys of the tinkerer menu. */
public final class TinkererKind {

    /** The id of the menu. Its title is {@code gui.tinkerer.title} of the language file. */
    public static final String MENU = "tinkerer";
    /** The number of rows of the menu. */
    public static final int ROWS = 6;
    /** The number of picks the menu shows, one for each storage slot of a player, in the first slots. */
    public static final int PICKS = 36;
    /** The action of the button that closes the menu and sells nothing. */
    public static final String CANCEL = "cancel";
    /** The action of the slot that shows the total payout. */
    public static final String TOTAL = "total";
    /** The action of the button that sells every pick. */
    public static final String CONFIRM = "confirm";
    /** The slot of {@link #CANCEL}. */
    public static final int CANCEL_SLOT = 45;
    /** The slot of {@link #TOTAL}. */
    public static final int TOTAL_SLOT = 49;
    /** The slot of {@link #CONFIRM}. */
    public static final int CONFIRM_SLOT = 53;
    /** The start of the key of every text of the menu. */
    public static final String TEXT = "gui." + MENU + ".";

    private static final String PICK = "pick-";

    private TinkererKind() {
    }

    /** The action of the slot that shows the pick of {@code index}, counted from 0 in the order of picking. */
    public static String pick(int index) {
        return PICK + index;
    }

    /** The actions of the menu: one for each pick, then cancel, total and confirm. */
    public static List<String> actions() {
        List<String> actions = new ArrayList<>();
        for (int index = 0; index < PICKS; index++) {
            actions.add(pick(index));
        }
        actions.addAll(List.of(CANCEL, TOTAL, CONFIRM));
        return actions;
    }

    /** The kind of the menu: {@link #actions}, none of which reads text of its own. */
    public static MenuKind kind() {
        MenuKind kind = MenuKind.of(MENU, false, actions().toArray(String[]::new));
        for (String action : actions()) {
            kind = kind.text(action, null);
        }
        return kind;
    }
}
