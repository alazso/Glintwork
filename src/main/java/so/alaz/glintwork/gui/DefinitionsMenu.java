package so.alaz.glintwork.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import so.alaz.glintwork.definition.DefinitionFile;
import so.alaz.glintwork.definition.DefinitionLoader;
import so.alaz.glintwork.info.InfoText;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.gui.Frame;
import so.alaz.taffy.gui.Icon;
import so.alaz.taffy.gui.ItemLayout;
import so.alaz.taffy.gui.Menu;
import so.alaz.taffy.gui.MenuKind;
import so.alaz.taffy.gui.MenuLayout;
import so.alaz.taffy.gui.MenuSession;
import so.alaz.taffy.gui.Menus;
import so.alaz.taffy.gui.Pager;
import so.alaz.taffy.gui.PagerLayout;
import so.alaz.taffy.gui.Route;

/**
 * The browser of the enchantment files, for admins: every file the last start or reload read from
 * {@code enchantments/}, each in the color and with the item of what the load did with it, a count of the files of
 * each state, and a button that shows every file, those with problems or those switched off. A click on a file opens
 * its page. Every render reads the last load again, so a reload shows its outcome at the next render. The menu only
 * reads, and works while Glintwork stands by.
 *
 * <p>Taffy runs {@link #title}, {@link #render} and every click handler on the viewer's entity thread.
 */
public final class DefinitionsMenu implements Menu<DefinitionsView> {

    /** The permission to open the browser and the page of a file. */
    public static final String PERMISSION = "glintwork.admin.definitions";

    private static final Map<DefinitionFile.State, Material> ITEMS = Map.of(
        DefinitionFile.State.ACTIVE, Material.ENCHANTED_BOOK,
        DefinitionFile.State.SWITCHED_OFF, Material.BOOK,
        DefinitionFile.State.KEPT, Material.WRITABLE_BOOK,
        DefinitionFile.State.LEFT_OUT, Material.RED_DYE,
        DefinitionFile.State.REMOVED, Material.GRAY_DYE);

    private final MenuKind kind = DefinitionsKind.kind();
    private final Menus menus;
    private final Supplier<DefinitionLoader.Result> load;
    private final InfoText text;

    /**
     * @param menus the menus this one is registered with
     * @param load the load of the definition files in effect
     * @param text renders the names of the enchantments
     */
    public DefinitionsMenu(Menus menus, Supplier<DefinitionLoader.Result> load, InfoText text) {
        this.menus = Objects.requireNonNull(menus, "menus");
        this.load = Objects.requireNonNull(load, "load");
        this.text = Objects.requireNonNull(text, "text");
    }

    /**
     * The layout of the menu: six rows of gray glass, the list in the four middle rows, the count of the files on top
     * and the footer with the filter in the last row. Needs a running server.
     */
    public static MenuLayout layout() {
        List<Material> materials = List.of(Material.BOOKSHELF, Material.ARROW, Material.ARROW, Material.HOPPER,
            Material.ARROW, Material.BARRIER);
        MenuLayout layout = MenuLayout.of(DefinitionsKind.MENU, DefinitionsKind.ROWS)
            .filler(Material.GRAY_STAINED_GLASS_PANE).pager(PagerLayout.of(DefinitionsKind.LIST)
                .emptySlot(DefinitionsKind.EMPTY_SLOT).emptyMaterial(Material.GRAY_DYE));
        for (int index = 0; index < DefinitionsKind.BUTTONS.size(); index++) {
            String action = DefinitionsKind.BUTTONS.get(index);
            layout = layout.item(ItemLayout.of(action, List.of(DefinitionsKind.SLOTS.get(index)),
                materials.get(index)).action(action));
        }
        return layout;
    }

    /** The item that stands for a file of {@code state}. */
    public static Material material(DefinitionFile.State state) {
        return ITEMS.get(state);
    }

    /** Opens the browser on every file for {@code player} on the next tick, on the thread of the player. */
    public void open(Player player) {
        menus.openLater(player, DefinitionsKind.MENU, null);
    }

    @Override
    public MenuKind kind() {
        return kind;
    }

    @Override
    public Class<? super DefinitionsView> stateType() {
        return DefinitionsView.class;
    }

    @Override
    public DefinitionsView initial(Player viewer) {
        return DefinitionsView.all();
    }

    @Override
    public Component title(Frame<DefinitionsView> frame) {
        return frame.text().title(frame.locale(), frame.layout(), DefinitionsKind.TEXT + ".title");
    }

    /** Draws the count of the files, the files the filter shows, the filter and the footer. */
    @Override
    public void render(Frame<DefinitionsView> frame) {
        DefinitionsView view = frame.state();
        Locale locale = frame.locale();
        MenuSession<DefinitionsView> session = frame.session();
        List<DefinitionFile> files = load.get().files();
        summary(frame, files);
        frame.action(DefinitionsKind.FILTER, Frame.Spec.click(click -> {
            if (click.player().hasPermission(PERMISSION)) {
                session.state(session.state().filtered());
                menus.rerenderLater(session);
            }
        }).with(Placeholder.component("shown", shown(frame, view.filter())),
            Placeholder.component("next", shown(frame, view.filter().next()))));
        List<DefinitionFile> shown = files.stream().filter(view.filter()::shows).toList();
        Pager.Page page = frame.list(shown.size(), view.page(), position -> {
            DefinitionFile file = shown.get(position);
            return Frame.Entry.click(icon(frame, file, lore(frame, locale, file)), click -> {
                if (click.player().hasPermission(PERMISSION)) {
                    menus.openLater(click.player(), new Route(DefinitionFileKind.MENU,
                        new DefinitionFileView(file.file(), 0), session.route()));
                }
            }).key(file.file() + ":" + file.state() + ":" + file.problems().size());
        });
        if (shown.isEmpty()) {
            frame.empty();
        }
        frame.footer(page, view::atPage, null);
    }

    /**
     * The button of {@code file}: its name in the color of its state on the item of its state, with {@code lore}.
     * Its enchantment glints while it is in effect.
     */
    static Icon icon(Frame<?> frame, DefinitionFile file, List<Component> lore) {
        return new Icon.Button(material(file.state()), 1, frame.text().label(frame.locale(),
            DefinitionsKind.FILE + DefinitionsKind.id(file.state()), Placeholder.unparsed("file", file.file())),
            lore, file.state() == DefinitionFile.State.ACTIVE);
    }

    /** The line that names the state of {@code file}. */
    static Component state(Frame<?> frame, DefinitionFile file) {
        return frame.text().line(frame.locale(), DefinitionsKind.STATE + DefinitionsKind.id(file.state()));
    }

    /** The lines under a file in the list: its state, its enchantment, its errors and warnings, and the click. */
    private List<Component> lore(Frame<DefinitionsView> frame, Locale locale, DefinitionFile file) {
        List<Component> lore = new ArrayList<>();
        lore.add(state(frame, file));
        if (file.definition() != null) {
            lore.add(frame.text().line(locale, DefinitionsKind.ENCHANTMENT,
                Placeholder.component("name", text.name(locale, file.definition().id()))));
        }
        long errors = file.count(ConfigProblem.Severity.ERROR);
        if (errors > 0) {
            lore.add(frame.text().line(locale, DefinitionsKind.ERRORS, count("count", errors)));
        }
        long warnings = file.count(ConfigProblem.Severity.WARNING);
        if (warnings > 0) {
            lore.add(frame.text().line(locale, DefinitionsKind.WARNINGS, count("count", warnings)));
        }
        lore.add(Component.empty());
        lore.add(frame.text().line(locale, DefinitionsKind.OPEN));
        return lore;
    }

    /** The button that counts the files of each state; the count of all files leaves out the removed ones. */
    private static void summary(Frame<DefinitionsView> frame, List<DefinitionFile> files) {
        long removed = files.stream().filter(file -> file.state() == DefinitionFile.State.REMOVED).count();
        frame.action(DefinitionsKind.SUMMARY, Frame.Spec.display().with(count("count", files.size() - removed),
            count("active", states(files, DefinitionFile.State.ACTIVE)),
            count("off", states(files, DefinitionFile.State.SWITCHED_OFF)),
            count("kept", states(files, DefinitionFile.State.KEPT)),
            count("left", states(files, DefinitionFile.State.LEFT_OUT)), count("removed", removed)));
    }

    private static long states(List<DefinitionFile> files, DefinitionFile.State state) {
        return files.stream().filter(file -> file.state() == state).count();
    }

    private static Component shown(Frame<DefinitionsView> frame, DefinitionsView.Filter filter) {
        return frame.text().label(frame.locale(), DefinitionsKind.SHOWN + filter.id());
    }

    private static TagResolver count(String name, long value) {
        return Placeholder.unparsed(name, Long.toString(value));
    }
}
