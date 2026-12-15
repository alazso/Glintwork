package so.alaz.glintwork.gui;

import so.alaz.taffy.gui.MenuKind;

/** The id, the action and the text keys of the menu that shows the animation of a scrambler. */
public final class ScramblerKind {

    /** The id of the menu. Its title is {@code gui.scrambler.title} of the language file. */
    public static final String MENU = "scrambler";
    /** The action of the slot that shows the book. It has no text of its own: it shows the book as it is. */
    public static final String BOOK = "book";
    /** The number of rows of the menu. */
    public static final int ROWS = 3;
    /** The slot of the book, in the middle of the menu. */
    public static final int BOOK_SLOT = 13;

    private ScramblerKind() {
    }

    /** The kind of the menu: the one action {@link #BOOK}, which reads no text. */
    public static MenuKind kind() {
        return MenuKind.of(MENU, false, BOOK).text(BOOK, null);
    }
}
