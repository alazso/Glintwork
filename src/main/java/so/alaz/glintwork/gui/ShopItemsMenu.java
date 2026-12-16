package so.alaz.glintwork.gui;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.enchanter.ShopButtonView;
import so.alaz.glintwork.enchanter.ShopItemPurchase;
import so.alaz.glintwork.enchanter.ShopOffer;
import so.alaz.glintwork.enchanter.ShopOffers;
import so.alaz.glintwork.enchanter.ShopPurchase;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.glintwork.hook.Slots;
import so.alaz.taffy.gui.Frame;
import so.alaz.taffy.gui.Icon;
import so.alaz.taffy.gui.ItemLayout;
import so.alaz.taffy.gui.Menu;
import so.alaz.taffy.gui.MenuKind;
import so.alaz.taffy.gui.MenuLayout;
import so.alaz.taffy.gui.Menus;
import so.alaz.taffy.gui.PagerLayout;
import so.alaz.taffy.gui.Pager;
import so.alaz.taffy.gui.Route;
import so.alaz.taffy.platform.Messages;

/**
 * The page of the items one shop button sells, such as the dust: each item as a copy of the item a click buys, with
 * its price under it. Every render reads the items for sale in effect. The page shows copies made for display,
 * holds no item of a player, and a bought item goes to the inventory of the buyer, never through the menu.
 */
public final class ShopItemsMenu implements Menu<ShopItemsView> {

    private final MenuKind kind = ShopItemsKind.kind();
    private final Menus menus;
    private final Supplier<ShopOffers> offers;
    private final Supplier<Categories> categories;
    private final Function<ShopOffer, ItemStack> items;
    private final ShopItemPurchase<ItemStack> purchase;
    private final Function<Player, Slots<ItemStack>> slots;
    private final Supplier<ShopFile> file;
    private final Messages messages;
    private final BooleanSupplier standby;

    /**
     * @param menus the menus this one is registered with
     * @param offers the items for sale in effect
     * @param categories the categories in effect, whose colors the names of the categories of lost books take
     * @param items makes one item of an offer, of which the page shows a copy without its data
     * @param purchase buys an item
     * @param slots the inventory of a buyer
     * @param file the layout file of the shop in effect, which names the item of a lost book not for sale
     * @param messages the language files
     * @param standby whether Glintwork stands by, read at each opening
     */
    public ShopItemsMenu(Menus menus, Supplier<ShopOffers> offers, Supplier<Categories> categories,
                         Function<ShopOffer, ItemStack> items, ShopItemPurchase<ItemStack> purchase,
                         Function<Player, Slots<ItemStack>> slots, Supplier<ShopFile> file, Messages messages,
                         BooleanSupplier standby) {
        this.menus = menus;
        this.offers = offers;
        this.categories = categories;
        this.items = items;
        this.purchase = purchase;
        this.slots = slots;
        this.file = file;
        this.messages = messages;
        this.standby = standby;
    }

    /**
     * The layout of the menu: three rows of the filler of {@code file}, the list in the middle row and the footer in
     * the last. Needs a running server.
     */
    public static MenuLayout layout(ShopFile file) {
        List<Material> materials = List.of(Material.ARROW, Material.ARROW, Material.ARROW, Material.BARRIER);
        MenuLayout layout = MenuLayout.of(ShopItemsKind.MENU, ShopItemsKind.ROWS)
            .filler(ShopLayouts.material(file.filler())).pager(PagerLayout.of(ShopItemsKind.LIST));
        for (int index = 0; index < ShopItemsKind.FOOTER.size(); index++) {
            String action = ShopItemsKind.FOOTER.get(index);
            layout = layout.item(ItemLayout.of(action, List.of(ShopItemsKind.FOOTER_SLOTS.get(index)),
                materials.get(index)).action(action));
        }
        return layout;
    }

    /**
     * Opens {@code route}, a route to this menu, for {@code player} on the next tick, on the thread of the player.
     * While Glintwork stands by, the player is told so and nothing opens. Can be called on any thread.
     */
    public void open(Player player, Route route) {
        if (standby.getAsBoolean()) {
            player.sendMessage(messages.render(player.locale(), Refusal.Reason.STANDBY.key()));
            return;
        }
        menus.openLater(player, route);
    }

    @Override
    public MenuKind kind() {
        return kind;
    }

    @Override
    public Class<? super ShopItemsView> stateType() {
        return ShopItemsView.class;
    }

    /** The lost books, for a menu opened without a view. The shop always gives one. */
    @Override
    public ShopItemsView initial(Player viewer) {
        return new ShopItemsView(ShopKind.LOST_BOOKS, 0);
    }

    /** The title that names the shop button of the page, or the title of the menu where the lang lacks it. */
    @Override
    public Component title(Frame<ShopItemsView> frame) {
        String key = ShopItemsKind.title(frame.state().group());
        return frame.text().has(frame.locale(), key) ? frame.text().label(frame.locale(), key)
            : frame.text().title(frame.locale(), frame.layout(), ShopItemsKind.TEXT + ".title");
    }

    /**
     * Draws the items for sale of the page, spread across the row when they fit in it, and the footer. A viewer
     * without the permissions of the page sees no item.
     */
    @Override
    public void render(Frame<ShopItemsView> frame) {
        ShopItemsView view = frame.state();
        List<ShopOffers.Entry> shown = ShopMenu.allowed(frame.viewer(), view.group())
            ? offers.get().group(view.group()) : List.of();
        Categories colors = categories.get();
        List<Integer> positions = ShopItemSpread.positions(shown.size(), frame.capacity());
        Material filler = frame.layout().filler() == null ? Material.GRAY_STAINED_GLASS_PANE
            : frame.layout().filler();
        Frame.Entry[] row = new Frame.Entry[shown.isEmpty() ? 0 : positions.getLast() + 1];
        Arrays.fill(row, Frame.Entry.display(new Icon.Filler(filler)));
        for (int index = 0; index < shown.size(); index++) {
            row[positions.get(index)] = entry(frame, view.group(), shown.get(index), colors);
        }
        Pager.Page page = frame.list(Arrays.asList(row), view.page());
        frame.footer(page, view::atPage, null);
    }

    /**
     * The entry of {@code entry}. Its key holds the price and the percent, so that a redraw with another price or
     * percent makes it a new entry, whose clicks the menu drops for its click debounce.
     *
     * @param colors the categories whose colors the name of the category of a lost book takes
     */
    private Frame.Entry entry(Frame<ShopItemsView> frame, String group, ShopOffers.Entry entry, Categories colors) {
        ShopOffer offer = entry.offer();
        Locale locale = frame.locale();
        ShopButtonView view = ShopButtonView.of(offer, entry.available());
        Map<String, Component> values = ShopText.values(messages, locale, view.tags(), view.named());
        colors.find(offer.category()).ifPresent(category ->
            values.computeIfPresent("category", (tag, name) -> name.colorIfAbsent(category.color())));
        TagResolver[] resolvers = ShopText.resolvers(values);
        String key = offer.item().id() + ":" + offer.category() + ":" + offer.percent() + ":" + offer.price();
        if (!entry.available()) {
            return Frame.Entry.display(new Icon.Button(ShopLayouts.material(file.get().unavailable()), 1,
                frame.text().label(locale, ShopItemsKind.UNAVAILABLE + ".name", resolvers),
                frame.text().lines(locale, ShopItemsKind.UNAVAILABLE + ".lore", resolvers), false)).key(key);
        }
        Icon icon = new Icon.Real(display(offer), 1, frame.text().lines(locale, ShopItemsKind.PRICE, resolvers));
        return Frame.Entry.click(icon, click -> {
            Player player = click.player();
            if (ShopMenu.allowed(player, group)) {
                purchase.buy(new ShopPurchase.Buyer<>(player.getUniqueId(), player.getName(), slots.apply(player)),
                    offer);
            }
        }).key(key);
    }

    /** A new item that looks like the item of {@code offer} and holds no data, so that it is no token. */
    private ItemStack display(ShopOffer offer) {
        ItemStack item = items.apply(offer);
        item.editPersistentDataContainer(data -> List.copyOf(data.getKeys()).forEach(data::remove));
        return item;
    }
}
