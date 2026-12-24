package so.alaz.glintwork.gui;

import java.util.List;
import so.alaz.taffy.gui.MenuKind;

/** The id, the actions and the text keys of the list of kits. */
public final class KitsKind {

    /** The id of the menu. Its title is {@code gui.kits.title} of the language file. */
    public static final String MENU = "kits";
    /**
     * The action of the button that switches what a left click on a kit does: claim it, or show its preview. Its
     * text is {@code gui.kits.preview} while a left click claims, and {@link #CLAIM_MODE} while it previews.
     */
    public static final String PREVIEW = "preview";
    /** The buttons {@code menus/kits.yml} may place on the list: the toggle and the footer actions. */
    public static final List<String> BUTTONS =
        List.of(MenuKind.BACK, MenuKind.PREVIOUS_PAGE, PREVIEW, MenuKind.NEXT_PAGE, MenuKind.CLOSE);
    /** The lang key base of the button of a kit: {@code .name} with {@code <kit>}, and {@code .description}. */
    public static final String KIT_TEXT = "gui." + MENU + ".kit";
    /** The lang key base of the toggle while a left click shows the preview. */
    public static final String CLAIM_MODE = "gui." + MENU + ".claim-mode";
    /** The lang keys the list reads besides those of its kind and the lines of {@link KitButton}. */
    public static final List<String> TEXTS = List.of(KIT_TEXT + ".name", KIT_TEXT + ".description",
        "gui." + MENU + "." + PREVIEW + ".lore", CLAIM_MODE + ".name", CLAIM_MODE + ".lore",
        "gui." + MENU + ".empty.name");

    private KitsKind() {
    }

    /** The kind of the menu: a list, with {@link #BUTTONS} as its actions. */
    public static MenuKind kind() {
        return MenuKind.of(MENU, true, BUTTONS.toArray(String[]::new));
    }
}
