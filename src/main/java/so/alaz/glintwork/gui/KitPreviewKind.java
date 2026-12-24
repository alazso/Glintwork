package so.alaz.glintwork.gui;

import java.util.List;
import so.alaz.taffy.gui.MenuKind;

/** The id, the actions and the text keys of the preview of one kit. */
public final class KitPreviewKind {

    /** The id of the menu. Its title is {@code gui.kit-preview.title} with {@code <kit>}. */
    public static final String MENU = "kit-preview";
    /** The action of the button that claims the kit shown. Its text is {@code gui.kit-preview.claim}. */
    public static final String CLAIM = "claim";
    /** The buttons {@code menus/kits.yml} may place on the preview: the claim and the footer actions. */
    public static final List<String> BUTTONS =
        List.of(MenuKind.BACK, MenuKind.PREVIOUS_PAGE, CLAIM, MenuKind.NEXT_PAGE, MenuKind.CLOSE);
    /** The lang key of the title, with {@code <kit>}. */
    public static final String TITLE = "gui." + MENU + ".title";
    /** The lang key of the line of an enchantment at one level, with {@code <enchantment>} and {@code <level>}. */
    public static final String ENCHANTMENT = "gui." + MENU + ".enchantment";
    /** The lang key of the line of an enchantment whose level is drawn, with {@code <min>} and {@code <max>}. */
    public static final String ENCHANTMENT_RANGE = ENCHANTMENT + "-range";
    /** The lang key of the line of an enchantment whose level is drawn from 0, with {@code <max>}. */
    public static final String ENCHANTMENT_MAYBE = ENCHANTMENT + "-maybe";
    /** The lang key of the line of an amount above one stack, with {@code <amount>}. */
    public static final String AMOUNT = "gui." + MENU + ".amount";
    /** The lang keys the preview reads besides those of its kind. */
    public static final List<String> TEXTS = List.of(ENCHANTMENT, ENCHANTMENT_RANGE, ENCHANTMENT_MAYBE, AMOUNT,
        "gui." + MENU + ".empty.name");

    private KitPreviewKind() {
    }

    /** The kind of the menu: a list, with {@link #BUTTONS} as its actions. */
    public static MenuKind kind() {
        return MenuKind.of(MENU, true, BUTTONS.toArray(String[]::new));
    }
}
