package so.alaz.glintwork.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.DefinitionFile;
import so.alaz.glintwork.definition.DefinitionLoader;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.editor.DefinitionEdits;
import so.alaz.glintwork.info.InfoDetail;
import so.alaz.glintwork.info.InfoText;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.gui.Frame;
import so.alaz.taffy.gui.Icon;
import so.alaz.taffy.gui.ItemLayout;
import so.alaz.taffy.gui.Menu;
import so.alaz.taffy.gui.MenuKind;
import so.alaz.taffy.gui.MenuLayout;
import so.alaz.taffy.gui.MenuSession;
import so.alaz.taffy.gui.Pager;
import so.alaz.taffy.gui.PagerLayout;

/**
 * The page of one enchantment file, for admins: the file with its state and what that state means, its definition
 * as the info menu shows an enchantment, and each of its errors and warnings with the text
 * {@code /glintwork validate} gives, or a line that a file read without a problem has none. Every render reads the
 * last load again; a file the last load did not read shows that instead. A viewer who may edit the files gets a
 * button that opens {@link DefinitionEditMenu} on a file that is in the folder. The page works while Glintwork
 * stands by.
 *
 * <p>Taffy runs {@link #title} and {@link #render} on the viewer's entity thread.
 */
public final class DefinitionFileMenu implements Menu<DefinitionFileView> {

    private final MenuKind kind = DefinitionFileKind.kind();
    private final Supplier<DefinitionLoader.Result> load;
    private final Supplier<ItemGroups> groups;
    private final Supplier<Categories> categories;
    private final InfoText text;
    private final DefinitionEditMenu editor;

    /**
     * @param load the load of the definition files in effect
     * @param groups the item groups in effect, in whose order the definition names its groups
     * @param categories the categories in effect, in whose order and colors the definition names its categories
     * @param text renders the definition
     * @param editor opens the editor of a file
     */
    public DefinitionFileMenu(Supplier<DefinitionLoader.Result> load, Supplier<ItemGroups> groups,
                              Supplier<Categories> categories, InfoText text, DefinitionEditMenu editor) {
        this.load = Objects.requireNonNull(load, "load");
        this.groups = Objects.requireNonNull(groups, "groups");
        this.categories = Objects.requireNonNull(categories, "categories");
        this.text = Objects.requireNonNull(text, "text");
        this.editor = Objects.requireNonNull(editor, "editor");
    }

    /**
     * The layout of the menu: six rows of gray glass, the file on top, its definition under it, its problems in the
     * three rows over the footer and the footer in the last row. Needs a running server.
     */
    public static MenuLayout layout() {
        List<Material> materials = List.of(Material.PAPER, Material.ENCHANTED_BOOK, Material.ARROW, Material.ARROW,
            Material.WRITABLE_BOOK, Material.ARROW, Material.BARRIER);
        MenuLayout layout = MenuLayout.of(DefinitionFileKind.MENU, DefinitionFileKind.ROWS)
            .filler(Material.GRAY_STAINED_GLASS_PANE).pager(PagerLayout.of(DefinitionFileKind.LIST)
                .emptySlot(DefinitionFileKind.EMPTY_SLOT).emptyMaterial(Material.LIME_DYE));
        for (int index = 0; index < DefinitionFileKind.BUTTONS.size(); index++) {
            String action = DefinitionFileKind.BUTTONS.get(index);
            layout = layout.item(ItemLayout.of(action, List.of(DefinitionFileKind.SLOTS.get(index)),
                materials.get(index)).action(action).permission(action.equals(DefinitionFileKind.EDIT)
                ? DefinitionEditMenu.PERMISSION : null));
        }
        return layout;
    }

    @Override
    public MenuKind kind() {
        return kind;
    }

    @Override
    public Class<? super DefinitionFileView> stateType() {
        return DefinitionFileView.class;
    }

    /** No file: the page is opened from the browser with the file to show. */
    @Override
    public DefinitionFileView initial(Player viewer) {
        return new DefinitionFileView("", 0);
    }

    /** {@code gui.definition-file.title} with the name of the file. */
    @Override
    public Component title(Frame<DefinitionFileView> frame) {
        return frame.text().label(frame.locale(), DefinitionFileKind.TITLE,
            Placeholder.unparsed("file", frame.state().file()));
    }

    /** Draws the file, its definition, the page of its problems and the footer. */
    @Override
    public void render(Frame<DefinitionFileView> frame) {
        DefinitionFileView view = frame.state();
        Locale locale = frame.locale();
        DefinitionLoader.Result result = load.get();
        DefinitionFile file = result.files().stream().filter(each -> each.file().equals(view.file())).findFirst()
            .orElse(null);
        if (file == null) {
            frame.action(DefinitionFileKind.FILE, Frame.Spec.display().icon(new Icon.Button(Material.BARRIER, 1,
                frame.text().label(locale, DefinitionFileKind.GONE + ".name"),
                frame.text().lines(locale, DefinitionFileKind.GONE + ".lore"), false)));
            frame.footer(frame.list(List.of(), view.page()), view::atPage, null);
            return;
        }
        List<Component> lore = new ArrayList<>();
        lore.add(DefinitionsMenu.state(frame, file));
        lore.addAll(frame.text().lines(locale, DefinitionFileKind.EXPLAIN + DefinitionsKind.id(file.state())));
        frame.action(DefinitionFileKind.FILE, Frame.Spec.display().icon(DefinitionsMenu.icon(frame, file, lore)));
        if (file.state() != DefinitionFile.State.REMOVED && DefinitionEdits.editable(file.file())
            && DefinitionEditMenu.allowed(frame.session().viewer())) {
            MenuSession<DefinitionFileView> session = frame.session();
            int fallback = file.definition() == null ? 1 : file.definition().maxLevel();
            frame.action(DefinitionFileKind.EDIT, Frame.Spec.click(click ->
                editor.open(session, click.player(), file.file(), fallback)).exclusively());
        }
        if (file.definition() != null) {
            InfoDetail detail = InfoDetail.of(file.definition(), result.registry(), groups.get(), categories.get());
            frame.action(DefinitionFileKind.DEFINITION, Frame.Spec.display().icon(new Icon.Button(
                Material.ENCHANTED_BOOK, 1, frame.text().label(locale, DefinitionFileKind.TEXT + "."
                    + DefinitionFileKind.DEFINITION + ".name", Placeholder.component("name",
                    text.title(locale, detail))), text.lines(locale, detail, InfoText.WIDTH), false)));
        }
        List<Frame.Entry> entries = new ArrayList<>();
        for (int index = 0; index < file.problems().size(); index++) {
            DefinitionFile.Problem problem = file.problems().get(index);
            List<Component> lines = InfoText.wrap(problem.text(), InfoText.WIDTH).stream()
                .map(line -> frame.text().line(locale, DefinitionFileKind.LINE, Placeholder.unparsed("line", line)))
                .toList();
            entries.add(Frame.Entry.display(new Icon.Button(Material.PAPER, 1, frame.text().label(locale,
                problem.severity() == ConfigProblem.Severity.ERROR ? DefinitionFileKind.ERROR
                    : DefinitionFileKind.WARNING), lines, false)).key(index + ":" + problem.text()));
        }
        Pager.Page page = frame.list(entries, view.page());
        if (entries.isEmpty() && file.state() != DefinitionFile.State.REMOVED) {
            frame.empty();
        }
        frame.footer(page, view::atPage, null);
    }
}
