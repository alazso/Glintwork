package so.alaz.glintwork.hook;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.event.inventory.ClickType;

/**
 * One thing a player does with the mouse or a key in an inventory screen: a click of a type on a slot, a click
 * outside the screen or a drag. The list {@link #all} holds every click type the dupe tests use, a number key for
 * each hotbar slot and the clicks of a player in creative mode.
 *
 * @param name the name in the report of a test
 * @param kind where the press lands
 * @param click the click type, for a press on a slot or outside
 * @param hotbar the hotbar slot of a number key, from 0 to 8, and 0 for any other press
 * @param creative whether the player is in creative mode
 */
record Press(String name, Kind kind, ClickType click, int hotbar, boolean creative) {

    /** Where a press lands. */
    enum Kind {
        /** A click on one slot. */
        SLOT,
        /** A click outside the screen, which drops the stack on the cursor. */
        OUTSIDE,
        /** A drag over slots that splits the stack on the cursor evenly. */
        DRAG_EVEN,
        /** A drag over slots that puts one item in each. */
        DRAG_ONE
    }

    /** The left click on a slot. */
    static final Press LEFT = slot("left", ClickType.LEFT);
    /** The right click on a slot. */
    static final Press RIGHT = slot("right", ClickType.RIGHT);
    /** The left click on a slot with shift held. */
    static final Press SHIFT_LEFT = slot("shift-left", ClickType.SHIFT_LEFT);
    /** The right click on a slot with shift held. */
    static final Press SHIFT_RIGHT = slot("shift-right", ClickType.SHIFT_RIGHT);

    /** Every press the dupe tests make. */
    static List<Press> all() {
        List<Press> presses = new ArrayList<>(List.of(LEFT, RIGHT, SHIFT_LEFT, SHIFT_RIGHT));
        for (int hotbar = 0; hotbar < 9; hotbar++) {
            presses.add(new Press("number-key-" + (hotbar + 1), Kind.SLOT, ClickType.NUMBER_KEY, hotbar, false));
        }
        presses.addAll(List.of(slot("off-hand-swap", ClickType.SWAP_OFFHAND),
            slot("double-click", ClickType.DOUBLE_CLICK), slot("drop", ClickType.DROP),
            slot("control-drop", ClickType.CONTROL_DROP), slot("middle", ClickType.MIDDLE),
            new Press("creative-clone", Kind.SLOT, ClickType.MIDDLE, 0, true),
            new Press("creative-inventory", Kind.SLOT, ClickType.CREATIVE, 0, true),
            new Press("outside-left", Kind.OUTSIDE, ClickType.LEFT, 0, false),
            new Press("outside-right", Kind.OUTSIDE, ClickType.RIGHT, 0, false),
            new Press("drag-even", Kind.DRAG_EVEN, ClickType.LEFT, 0, false),
            new Press("drag-one-each", Kind.DRAG_ONE, ClickType.RIGHT, 0, false)));
        return presses;
    }

    /** Whether a button of a menu acts on the press: a plain left or right click, with or without shift. */
    boolean plain() {
        return kind == Kind.SLOT && !creative && (click == ClickType.LEFT || click == ClickType.RIGHT
            || click == ClickType.SHIFT_LEFT || click == ClickType.SHIFT_RIGHT);
    }

    /** Whether the press is a plain left or right click on a slot, the click that uses a token on the cursor. */
    boolean swaps() {
        return kind == Kind.SLOT && !creative && (click == ClickType.LEFT || click == ClickType.RIGHT);
    }

    private static Press slot(String name, ClickType click) {
        return new Press(name, Kind.SLOT, click, 0, false);
    }

    @Override
    public String toString() {
        return name;
    }
}
