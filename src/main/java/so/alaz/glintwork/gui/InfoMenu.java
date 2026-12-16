package so.alaz.glintwork.gui;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.info.InfoDetail;
import so.alaz.glintwork.info.InfoIndex;
import so.alaz.glintwork.info.InfoSearch;
import so.alaz.glintwork.info.InfoText;
import so.alaz.glintwork.info.InfoView;
import so.alaz.taffy.gui.Answer;
import so.alaz.taffy.gui.Frame;
import so.alaz.taffy.gui.Icon;
import so.alaz.taffy.gui.Menu;
import so.alaz.taffy.gui.MenuKind;
import so.alaz.taffy.gui.MenuSession;
import so.alaz.taffy.gui.Menus;
import so.alaz.taffy.gui.Pager;
import so.alaz.taffy.gui.PromptRequest;
import so.alaz.taffy.gui.Prompts;
import so.alaz.taffy.gui.Route;

/**
 * The enchantment info menu: the item groups, then the enabled enchantments of one group or of a search, each as
 * an item that shows its details. Every render reads the definitions in effect, so a reload shows its numbers at
 * the next render. The menu shows items made for display only and holds no item of a player.
 */
public final class InfoMenu implements Menu<InfoView> {

    /** The permission to open the menu and to search in it. */
    public static final String PERMISSION = "glintwork.player.info";

    private final MenuKind kind = InfoKind.kind();
    private final Menus menus;
    private final Prompts prompts;
    private final Supplier<EnchantmentRegistry> enchantments;
    private final Supplier<ItemGroups> groups;
    private final Supplier<Categories> categories;
    private final Supplier<InfoFile> file;
    private final InfoText text;

    /**
     * @param menus the menus this one is registered with
     * @param prompts asks for the text of a search
     * @param enchantments the enchantments in effect
     * @param groups the item groups in effect
     * @param categories the categories in effect
     * @param file the layout file in effect
     * @param text renders the details of an enchantment
     */
    public InfoMenu(Menus menus, Prompts prompts, Supplier<EnchantmentRegistry> enchantments,
                    Supplier<ItemGroups> groups, Supplier<Categories> categories, Supplier<InfoFile> file,
                    InfoText text) {
        this.menus = menus;
        this.prompts = prompts;
        this.enchantments = enchantments;
        this.groups = groups;
        this.categories = categories;
        this.file = file;
        this.text = text;
    }

    /**
     * Opens the list of the item groups for {@code player} on the next tick, on the thread of the player. Can be
     * called on any thread.
     *
     * @param back the route the back button opens, or {@code null} for none
     */
    public void open(Player player, @Nullable Route back) {
        menus.openLater(player, new Route(InfoKind.MENU, InfoView.groups(), back));
    }

    @Override
    public MenuKind kind() {
        return kind;
    }

    @Override
    public Class<? super InfoView> stateType() {
        return InfoView.class;
    }

    @Override
    public InfoView initial(Player viewer) {
        return InfoView.groups();
    }

    /** The title of the list of groups, or the title that names the group or the search on show. */
    @Override
    public Component title(Frame<InfoView> frame) {
        InfoView view = frame.state();
        Locale locale = frame.locale();
        if (view.group() != null) {
            return frame.text().label(locale, InfoKind.GROUP_TITLE,
                Placeholder.component("group", text.group(locale, view.group())));
        }
        if (view.query() != null) {
            return frame.text().label(locale, InfoKind.SEARCH_TITLE, Placeholder.unparsed("query", view.query()));
        }
        return frame.text().title(locale, frame.layout(), "gui." + InfoKind.MENU + ".title");
    }

    /** Draws the page of groups or enchantments on show, the search button and the footer. */
    @Override
    public void render(Frame<InfoView> frame) {
        InfoView view = frame.state();
        Locale locale = frame.locale();
        MenuSession<InfoView> session = frame.session();
        EnchantmentRegistry registry = enchantments.get();
        ItemGroups loaded = groups.get();
        Categories tiers = categories.get();
        InfoFile layout = file.get();
        InfoIndex index = InfoIndex.of(loaded, registry);
        Pager.Page page;
        if (view.listsGroups()) {
            List<String> ids = index.groups();
            page = frame.list(ids.size(), view.page(), position -> {
                String id = ids.get(position);
                TagResolver[] tags = {Placeholder.component("group", text.group(locale, id)),
                    Placeholder.unparsed("count", Integer.toString(index.under(id).size()))};
                Icon icon = new Icon.Button(
                    ShopLayouts.material(layout.groupMaterial(id, loaded.materials(id), ShopLayouts.ITEM)), 1,
                    frame.text().label(locale, InfoKind.GROUP_TEXT + ".name", tags),
                    frame.text().lines(locale, InfoKind.GROUP_TEXT + ".lore", tags), false);
                return Frame.Entry.click(icon, click -> menus.openLater(click.player(),
                    new Route(InfoKind.MENU, InfoView.group(id), session.route()))).key(id);
            });
            if (ids.isEmpty()) {
                frame.empty();
            }
        } else {
            List<EnchantmentDefinition> shown = InfoSearch.shown(view, index, text, locale);
            Material material = ShopLayouts.material(layout.enchantment());
            page = frame.list(shown.size(), view.page(), position -> {
                InfoDetail detail = InfoDetail.of(shown.get(position), registry, loaded, tiers);
                return Frame.Entry.display(new Icon.Button(material, 1, text.title(locale, detail),
                    text.lines(locale, detail, InfoText.WIDTH), true)).key(detail.id());
            });
            if (shown.isEmpty()) {
                frame.empty();
            }
        }
        frame.action(InfoKind.SEARCH, Frame.Spec.click(click -> search(click.player(), locale, session)));
        frame.footer(page, view::atPage, null);
    }

    /** Asks {@code player} for the text to search for, and opens what it finds with this page as its back route. */
    private void search(Player player, Locale locale, MenuSession<InfoView> session) {
        if (!player.hasPermission(PERMISSION)) {
            return;
        }
        Route origin = session.route();
        String query = session.state().query();
        prompts.askLater(player, new PromptRequest(menus.text().label(locale, InfoKind.QUESTION),
            query == null ? "" : query, origin, answer -> answer.isBlank()
                ? new Answer.Retry(menus.text().label(locale, InfoKind.BLANK))
                : new Answer.Accept(new Route(InfoKind.MENU, InfoView.search(answer), origin))));
    }
}
