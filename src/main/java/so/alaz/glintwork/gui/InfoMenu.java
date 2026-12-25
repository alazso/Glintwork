package so.alaz.glintwork.gui;

import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.function.UnaryOperator;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.BookSettings;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.enchanter.BlacksmithPlan;
import so.alaz.glintwork.info.Cooldown;
import so.alaz.glintwork.info.HeldEntry;
import so.alaz.glintwork.info.HeldMark;
import so.alaz.glintwork.info.HeldPart;
import so.alaz.glintwork.info.HeldPlan;
import so.alaz.glintwork.info.HeldText;
import so.alaz.glintwork.info.InfoDetail;
import so.alaz.glintwork.info.InfoIndex;
import so.alaz.glintwork.info.InfoSearch;
import so.alaz.glintwork.info.InfoText;
import so.alaz.glintwork.info.InfoView;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.Eligibility;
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
 * The enchantment info menu: what goes on the item in the main hand, the item groups, then the enabled enchantments
 * of one group or of a search, each as an item that shows its details. Every render reads the definitions in effect
 * and the item in the hand again, so a reload shows its numbers at the next render. The menu shows items made for
 * display only, holds no item of a player and changes none.
 *
 * <p>Taffy runs {@link #title}, {@link #render} and every click handler on the viewer's entity thread, the only
 * thread that reads the hand, the permissions and the game mode of the viewer.
 */
public final class InfoMenu implements Menu<InfoView> {

    /** The permission to open the menu and to search in it. */
    public static final String PERMISSION = "glintwork.player.info";
    /** The permission that shows the base, item and maximum places of the held item, as {@code /glintwork limit}. */
    public static final String LIMIT = "glintwork.player.limit";

    /**
     * What the menu needs for the held item.
     *
     * @param pieces reads an item as the blacksmith does; called on the thread of the player
     * @param display a copy of an item that holds no data, to show
     * @param eligibility the rules books follow
     * @param books the book settings in effect
     * @param openOnHeld whether the menu opens on the held item when it has a list
     * @param standby whether Glintwork stands by, which keeps the held item out of the menu
     * @param tasks runs a task on the thread of a player on a later tick
     * @param chat the gate of the details a click puts in chat
     * @param held renders the texts of the held item
     */
    public record Parts(Function<ItemStack, BlacksmithPlan.Piece> pieces, UnaryOperator<ItemStack> display,
                        Eligibility eligibility, Supplier<BookSettings> books, BooleanSupplier openOnHeld,
                        BooleanSupplier standby, BiConsumer<Player, Runnable> tasks, Cooldown chat,
                        HeldText held) {
    }

    private final MenuKind kind = InfoKind.kind();
    private final Menus menus;
    private final Prompts prompts;
    private final Supplier<EnchantmentRegistry> enchantments;
    private final Supplier<ItemGroups> groups;
    private final Supplier<Categories> categories;
    private final Supplier<InfoFile> file;
    private final InfoText text;
    private final Parts parts;

    /**
     * @param menus the menus this one is registered with
     * @param prompts asks for the text of a search
     * @param enchantments the enchantments in effect
     * @param groups the item groups in effect
     * @param categories the categories in effect
     * @param file the layout file in effect
     * @param text renders the details of an enchantment
     * @param parts what the menu needs for the held item
     */
    public InfoMenu(Menus menus, Prompts prompts, Supplier<EnchantmentRegistry> enchantments,
                    Supplier<ItemGroups> groups, Supplier<Categories> categories, Supplier<InfoFile> file,
                    InfoText text, Parts parts) {
        this.menus = menus;
        this.prompts = prompts;
        this.enchantments = enchantments;
        this.groups = groups;
        this.categories = categories;
        this.file = file;
        this.text = text;
        this.parts = parts;
    }

    /**
     * Opens the menu for {@code player} on the next tick, on the thread of the player: on the item in the main hand
     * when it has a list, with the item groups as its back route, else on the item groups. Opens on the item groups
     * without reading the hand while the menu does not open on the held item or Glintwork stands by. Can be called
     * on any thread.
     *
     * @param back the route the back button of the item groups opens, or {@code null} for none
     */
    public void open(Player player, @Nullable Route back) {
        Route groupList = new Route(InfoKind.MENU, InfoView.groups(), back);
        if (!parts.openOnHeld().getAsBoolean() || parts.standby().getAsBoolean()) {
            menus.openLater(player, groupList);
            return;
        }
        parts.tasks().accept(player, () -> menus.open(player, status(player) == HeldPlan.Status.READY
            ? new Route(InfoKind.MENU, InfoView.held(), groupList) : groupList));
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

    /**
     * The title of the list of groups, the title that names the group or the search on show, or the title with the
     * places of the held item. The plan of the held item is kept in the session for the first render.
     */
    @Override
    public Component title(Frame<InfoView> frame) {
        InfoView view = frame.state();
        Locale locale = frame.locale();
        if (view.onHand()) {
            EnchantmentRegistry registry = enchantments.get();
            HeldPlan plan = plan(frame.viewer(), enabled(registry), registry);
            frame.session().data(plan);
            return parts.held().title(locale, plan);
        }
        if (view.group() != null) {
            return frame.text().label(locale, InfoKind.GROUP_TITLE,
                Placeholder.component("group", text.group(locale, view.group())));
        }
        if (view.query() != null) {
            return frame.text().label(locale, InfoKind.SEARCH_TITLE, Placeholder.unparsed("query", view.query()));
        }
        return frame.text().title(locale, frame.layout(), "gui." + InfoKind.MENU + ".title");
    }

    /**
     * Draws the page on show, the part buttons on the held item while it has a list, the held button where the
     * layout places one and Glintwork does not stand by, the search button and the footer.
     */
    @Override
    public void render(Frame<InfoView> frame) {
        InfoView view = frame.state();
        Locale locale = frame.locale();
        MenuSession<InfoView> session = frame.session();
        Object kept = session.data();
        session.data(null);
        EnchantmentRegistry registry = enchantments.get();
        ItemGroups loaded = groups.get();
        Categories tiers = categories.get();
        InfoFile layout = file.get();
        boolean heldShown = !parts.standby().getAsBoolean() && !frame.layout().items(InfoKind.HELD).isEmpty();
        HeldPlan plan = null;
        Pager.Page page;
        if (view.onHand()) {
            plan = kept instanceof HeldPlan first ? first : plan(frame.viewer(), enabled(registry), registry);
            page = held(frame, view, plan, registry, loaded, tiers, layout);
            if (plan.browsable()) {
                for (HeldPart part : HeldPart.values()) {
                    part(frame, view, session, plan, part);
                }
            }
        } else {
            InfoIndex index = InfoIndex.of(loaded, registry);
            page = view.listsGroups() ? groupList(frame, session, index, loaded, layout)
                : found(frame, view, index, registry, loaded, tiers, layout);
            if (heldShown) {
                plan = plan(frame.viewer(), index.enabled(), registry);
            }
        }
        if (heldShown && plan != null) {
            heldButton(frame, view, session, plan);
        }
        frame.action(InfoKind.SEARCH, Frame.Spec.click(click -> search(click.player(), locale, session)));
        frame.footer(page, view::atPage, null);
    }

    /** The page of the item groups, each opening its enchantments with this page as its back route. */
    private Pager.Page groupList(Frame<InfoView> frame, MenuSession<InfoView> session, InfoIndex index,
                                 ItemGroups loaded, InfoFile layout) {
        Locale locale = frame.locale();
        List<String> ids = index.groups();
        Pager.Page page = frame.list(ids.size(), frame.state().page(), position -> {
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
        return page;
    }

    /** The page of the enchantments of a group or a search, each showing its details. */
    private Pager.Page found(Frame<InfoView> frame, InfoView view, InfoIndex index, EnchantmentRegistry registry,
                             ItemGroups loaded, Categories tiers, InfoFile layout) {
        Locale locale = frame.locale();
        List<EnchantmentDefinition> shown = InfoSearch.shown(view, index, text, locale);
        Material material = ShopLayouts.material(layout.enchantment());
        Pager.Page page = frame.list(shown.size(), view.page(), position -> {
            InfoDetail detail = InfoDetail.of(shown.get(position), registry, loaded, tiers);
            return Frame.Entry.display(new Icon.Button(material, 1, text.title(locale, detail),
                text.lines(locale, detail, InfoText.WIDTH), true)).key(detail.id());
        });
        if (shown.isEmpty()) {
            frame.empty();
        }
        return page;
    }

    /** The page of the enchantments of the held item in the part on show, each putting its details in chat. */
    private Pager.Page held(Frame<InfoView> frame, InfoView view, HeldPlan plan, EnchantmentRegistry registry,
                            ItemGroups loaded, Categories tiers, InfoFile layout) {
        Locale locale = frame.locale();
        List<HeldEntry> shown = plan.shown(view.only(), id -> text.plainName(locale, id));
        Pager.Page page = frame.list(shown.size(), view.page(), position -> {
            HeldEntry entry = shown.get(position);
            EnchantmentDefinition definition = entry.definition();
            InfoDetail detail = definition == null ? null : InfoDetail.of(definition, registry, loaded, tiers);
            HeldMark mark = entry.mark();
            Icon icon = new Icon.Button(ShopLayouts.material(layout.entries().material(mark)), 1,
                parts.held().name(locale, entry, detail), parts.held().lore(locale, entry, detail),
                mark.part() == HeldPart.ON_ITEM && !mark.inactive());
            return Frame.Entry.click(icon, click -> chat(click.player(), locale, entry, detail)).key(entry.id());
        });
        if (shown.isEmpty()) {
            frame.empty();
        }
        return page;
    }

    /**
     * The button of {@code part}: its count and, while it holds an entry or shows alone, a click that shows it
     * alone, or every part when it shows alone already.
     */
    private void part(Frame<InfoView> frame, InfoView view, MenuSession<InfoView> session, HeldPlan plan,
                      HeldPart part) {
        Frame.Spec spec = plan.count(part) > 0 || part == view.only() ? Frame.Spec.click(click -> {
            if (click.player().hasPermission(PERMISSION)) {
                session.state(session.state().toggled(part));
                menus.rerenderLater(session);
            }
        }) : Frame.Spec.display();
        frame.action(part.id(), spec.with(count("count", plan.count(part)),
                count("raise", plan.count(HeldMark.RAISE)), count("ready", plan.count(HeldMark.READY)))
            .lore(parts.held().part(frame.locale(), plan, part, view.only())));
    }

    /**
     * The held button: a copy of the item in the main hand with its places, or the material of the button while the
     * hand is empty. While the item has a list, a click opens it, read anew: on the held item with the same back
     * route, elsewhere with this page as its back route.
     */
    private void heldButton(Frame<InfoView> frame, InfoView view, MenuSession<InfoView> session, HeldPlan plan) {
        Player viewer = frame.viewer();
        boolean creative = viewer.getGameMode() == GameMode.CREATIVE && !parts.books().get().creative();
        List<Component> lines = parts.held().held(frame.locale(), plan, creative, viewer.hasPermission(LIMIT),
            view.onHand());
        Frame.Spec spec = Frame.Spec.display();
        if (plan.browsable()) {
            Route back = view.onHand() ? session.back() : session.route();
            spec = Frame.Spec.click(click -> {
                if (click.player().hasPermission(PERMISSION)) {
                    menus.openLater(click.player(), new Route(InfoKind.MENU, InfoView.held(), back));
                }
            });
        }
        if (plan.status() == HeldPlan.Status.EMPTY) {
            spec = spec.lore(lines);
        } else {
            ItemStack hand = viewer.getInventory().getItemInMainHand();
            spec = spec.icon(new Icon.Real(parts.display().apply(hand), hand.getAmount(), lines));
        }
        frame.action(InfoKind.HELD, spec);
    }

    /** Puts the details of {@code entry} in the chat of {@code player}, at most once a second. */
    private void chat(Player player, Locale locale, HeldEntry entry, @Nullable InfoDetail detail) {
        if (!player.hasPermission(PERMISSION) || !parts.chat().pass(player.getUniqueId())) {
            return;
        }
        parts.held().chat(locale, entry, detail).forEach(player::sendMessage);
    }

    /** The status of the item in the main hand of {@code player}: the gates, then whether it has a list. */
    private HeldPlan.Status status(Player player) {
        return HeldPlan.status(piece(player), enabled(enchantments.get()), parts.eligibility(), Applicant.of(player));
    }

    /** The plan of the item in the main hand of {@code viewer}, or that of an empty hand while Glintwork stands by. */
    private HeldPlan plan(Player viewer, Collection<EnchantmentDefinition> enabled, EnchantmentRegistry registry) {
        BlacksmithPlan.Piece piece = parts.standby().getAsBoolean() ? null : piece(viewer);
        return HeldPlan.of(piece, enabled, registry, parts.eligibility(), Applicant.of(viewer),
            parts.books().get().upgrade());
    }

    /** The item in the main hand of {@code player} as the blacksmith reads it, or {@code null} for an empty hand. */
    private BlacksmithPlan.@Nullable Piece piece(Player player) {
        ItemStack hand = player.getInventory().getItemInMainHand();
        return hand.isEmpty() ? null : parts.pieces().apply(hand);
    }

    private static List<EnchantmentDefinition> enabled(EnchantmentRegistry registry) {
        return registry.all().stream().filter(EnchantmentDefinition::enabled).toList();
    }

    private static TagResolver count(String name, int value) {
        return Placeholder.unparsed(name, Integer.toString(value));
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
