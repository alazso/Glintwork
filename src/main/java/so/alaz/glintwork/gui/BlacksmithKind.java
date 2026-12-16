package so.alaz.glintwork.gui;

import java.util.List;
import so.alaz.taffy.gui.MenuKind;

/**
 * The id, the actions, the slots and the text keys of the blacksmith menu. No action reads text of its own: the
 * menu writes every name and lore from the keys here.
 */
public final class BlacksmithKind {

    /** The id of the menu. Its title is {@code gui.blacksmith.title} of the language file. */
    public static final String MENU = "blacksmith";
    /** The slot that shows the first selected item, the one that changes. */
    public static final String FIRST = "first";
    /** The slot that shows the second selected item, the one that is used up. */
    public static final String SECOND = "second";
    /** The slot that shows what the first item becomes. */
    public static final String RESULT = "result";
    /** The slot that lists the changes, their prices and what is left out. */
    public static final String SUMMARY = "summary";
    /** The button that combines the two items. */
    public static final String CONFIRM = "confirm";
    /** The button that closes the menu. */
    public static final String CANCEL = "cancel";
    /** The number of rows of the menu. */
    public static final int ROWS = 3;
    /** The actions of the menu, in the order of {@link #SLOTS}. */
    public static final List<String> ACTIONS = List.of(FIRST, SECOND, RESULT, SUMMARY, CONFIRM, CANCEL);
    /** The slot of each of {@link #ACTIONS}, in the same order. */
    public static final List<Integer> SLOTS = List.of(10, 12, 14, 16, 21, 23);

    private static final String TEXT = "gui." + MENU + ".";

    /** The name and lore of the first slot while nothing is selected. */
    public static final String FIRST_TEXT = TEXT + FIRST;
    /** The name and lore of the second slot while one item or none is selected. */
    public static final String SECOND_TEXT = TEXT + SECOND;
    /** The name and lore of the result slot while fewer than two items are selected. */
    public static final String RESULT_TEXT = TEXT + RESULT;
    /** The name of the result slot when the two items do not combine. */
    public static final String REFUSED_TEXT = TEXT + "refused";
    /** The name of the summary, and its lore while fewer than two items are selected. */
    public static final String SUMMARY_TEXT = TEXT + SUMMARY;
    /** The name and lore of the confirm button. */
    public static final String CONFIRM_TEXT = TEXT + CONFIRM;
    /** The name and lore of the cancel button. */
    public static final String CANCEL_TEXT = TEXT + CANCEL;
    /** The line of an enchantment the first item gains. */
    public static final String ADD_LINE = TEXT + "line.add";
    /** The line of an enchantment that rises. */
    public static final String RAISE_LINE = TEXT + "line.raise";
    /** The line of the rates of the book two books make. */
    public static final String RATES_LINE = TEXT + "line.rates";
    /** The line of an enchantment of the second item that does not go on the first. */
    public static final String REFUSED_LINE = TEXT + "line.refused";
    /** The line of the total price. */
    public static final String TOTAL_LINE = TEXT + "line.total";
    /** The line of a combination that costs nothing. */
    public static final String FREE_LINE = TEXT + "line.free";
    /** The line that names what the second item takes with it besides the enchantments that move. */
    public static final String LOST_LINE = TEXT + "line.lost";
    /** The part of {@link #LOST_LINE} for the vanilla enchantments of the second item. */
    public static final String LOST_VANILLA = TEXT + "lost.vanilla";
    /** The part of {@link #LOST_LINE} for the white scroll of the second item. */
    public static final String LOST_WHITE_SCROLL = TEXT + "lost.white-scroll";
    /** The part of {@link #LOST_LINE} for the protection crystal of the second item. */
    public static final String LOST_PROTECTION = TEXT + "lost.protection";
    /** The part of {@link #LOST_LINE} for the slot adjustment of the second item. */
    public static final String LOST_SLOTS = TEXT + "lost.slots";
    /** The part of {@link #LOST_LINE} for the custom name of the second item. */
    public static final String LOST_NAME = TEXT + "lost.name";

    /** Every key the menu reads, besides the title and the messages of the reasons. */
    public static final List<String> TEXTS = List.of(FIRST_TEXT + ".name", FIRST_TEXT + ".lore",
        SECOND_TEXT + ".name", SECOND_TEXT + ".lore", RESULT_TEXT + ".name", RESULT_TEXT + ".lore",
        REFUSED_TEXT + ".name", SUMMARY_TEXT + ".name", SUMMARY_TEXT + ".lore", CONFIRM_TEXT + ".name",
        CONFIRM_TEXT + ".lore", CANCEL_TEXT + ".name", CANCEL_TEXT + ".lore", ADD_LINE, RAISE_LINE, RATES_LINE,
        REFUSED_LINE, TOTAL_LINE, FREE_LINE, LOST_LINE, LOST_VANILLA, LOST_WHITE_SCROLL, LOST_PROTECTION, LOST_SLOTS,
        LOST_NAME);

    private BlacksmithKind() {
    }

    /** The kind of the menu: the six actions, none of which reads text. */
    public static MenuKind kind() {
        MenuKind kind = MenuKind.of(MENU, false, ACTIONS.toArray(String[]::new));
        for (String action : ACTIONS) {
            kind = kind.text(action, null);
        }
        return kind;
    }
}
