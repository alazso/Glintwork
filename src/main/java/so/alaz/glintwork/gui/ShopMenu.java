package so.alaz.glintwork.gui;

import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import java.util.function.Consumer;
import java.util.function.Function;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.enchanter.ShopButtonView;
import so.alaz.glintwork.enchanter.ShopDraw;
import so.alaz.glintwork.enchanter.ShopItemPurchase;
import so.alaz.glintwork.enchanter.ShopOffer;
import so.alaz.glintwork.enchanter.ShopOffers;
import so.alaz.glintwork.enchanter.ShopPurchase;
import so.alaz.glintwork.hook.Slots;
import so.alaz.taffy.gui.Frame;
import so.alaz.taffy.gui.Icon;
import so.alaz.taffy.gui.ItemLayout;
import so.alaz.taffy.gui.Menu;
import so.alaz.taffy.gui.MenuKind;
import so.alaz.taffy.gui.Route;
import so.alaz.taffy.platform.Messages;

/**
 * The shop menu: one button for each category, which buys one random book of it, the buttons that open a page of
 * other items for sale, the button that buys a scrambler, the buttons of the features that open a menu of their own,
 * and the button that opens the enchantment info. The menu holds no item of a player, and a bought item goes to the
 * inventory of the buyer, never through the menu.
 */
public final class ShopMenu implements Menu<ShopMenu.State> {

    /** The state of the menu, which has none. */
    public enum State {
        /** The only state. */
        NONE
    }

    private final MenuKind kind;
    private final Supplier<Categories> categories;
    private final Supplier<EnchantmentRegistry> enchantments;
    private final Supplier<ShopFile> file;
    private final Messages messages;
    private final ShopPurchase<ItemStack> purchase;
    private final Map<String, Feature> features;
    private final BiConsumer<Player, Route> info;
    private final Items items;
    private final BooleanSupplier failTakesSlot;
    private final BooleanSupplier chances;

    /**
     * A feature button that opens a menu of its own.
     *
     * @param permission the permission a player needs to see the button and for it to do anything
     * @param open opens the menu of the feature for a player
     */
    public record Feature(String permission, Consumer<Player> open) {
    }

    /**
     * What the buttons of {@link ShopKind#PAGES} and {@link ShopKind#SCRAMBLER} need.
     *
     * @param offers the items for sale in effect
     * @param purchase buys an item, which the scrambler button does
     * @param open opens a route to the page of items for sale for a player
     * @param slots the inventory of a buyer
     */
    public record Items(Supplier<ShopOffers> offers, ShopItemPurchase<ItemStack> purchase,
                        BiConsumer<Player, Route> open, Function<Player, Slots<ItemStack>> slots) {
    }

    /**
     * @param kind the kind {@link ShopKind#kind} gave
     * @param categories the categories in effect
     * @param enchantments the enchantments in effect
     * @param file the layout file in effect
     * @param messages the language files
     * @param purchase buys a book of a category
     * @param features the feature buttons that open a menu, by action. Each reads its name and lore from
     *     {@code gui.shop.<action>} of the language file
     * @param info opens the enchantment info for a player, with the route its back button opens
     * @param items what the buttons of the other items for sale need
     * @param failTakesSlot whether a book that fails without destroying takes a place of a new enchantment, read at
     *     each draw
     */
    public ShopMenu(MenuKind kind, Supplier<Categories> categories, Supplier<EnchantmentRegistry> enchantments,
                    Supplier<ShopFile> file, Messages messages, ShopPurchase<ItemStack> purchase,
                    Map<String, Feature> features, BiConsumer<Player, Route> info, Items items,
                    BooleanSupplier failTakesSlot) {
        this(kind, categories, enchantments, file, messages, purchase, features, info, items, failTakesSlot,
            () -> true);
    }

    /**
     * @param kind the kind {@link ShopKind#kind} gave
     * @param categories the categories in effect
     * @param enchantments the enchantments in effect
     * @param file the layout file in effect
     * @param messages the language files
     * @param purchase buys a book of a category
     * @param features the feature buttons that open a menu, by action. Each reads its name and lore from
     *     {@code gui.shop.<action>} of the language file
     * @param info opens the enchantment info for a player, with the route its back button opens
     * @param items what the buttons of the other items for sale need
     * @param failTakesSlot whether a book that fails without destroying takes a place of a new enchantment, read at
     *     each draw
     * @param chances whether books have percents, read at each draw
     */
    public ShopMenu(MenuKind kind, Supplier<Categories> categories, Supplier<EnchantmentRegistry> enchantments,
                    Supplier<ShopFile> file, Messages messages, ShopPurchase<ItemStack> purchase,
                    Map<String, Feature> features, BiConsumer<Player, Route> info, Items items,
                    BooleanSupplier failTakesSlot, BooleanSupplier chances) {
        this.chances = chances;
        this.kind = kind;
        this.categories = categories;
        this.enchantments = enchantments;
        this.file = file;
        this.messages = messages;
        this.purchase = purchase;
        this.features = Map.copyOf(features);
        this.info = info;
        this.items = items;
        this.failTakesSlot = failTakesSlot;
    }

    @Override
    public MenuKind kind() {
        return kind;
    }

    @Override
    public State initial(Player viewer) {
        return State.NONE;
    }

    /**
     * Draws the button of each category the menu has an action for. A category with an enabled enchantment is a
     * button that buys; one with none is an icon that does nothing. A category button that buys shows the lore
     * {@link ShopKind#categoryLore} names. Each feature button that the
     * layout places, that opens a menu and whose permission the viewer has is drawn with the item of the layout. The
     * info button is drawn for a viewer with {@link InfoMenu#PERMISSION}. Each button of {@link ShopKind#PAGES} and
     * the scrambler button that the layout places, whose permission the viewer has and that sells at least one item
     * is drawn with the item of the layout. No other action is drawn.
     */
    @Override
    public void render(Frame<State> frame) {
        items(frame);
        for (Category category : categories.get().all()) {
            String id = category.id();
            String action = ShopKind.action(id);
            if (!kind.has(action)) {
                continue;
            }
            ShopButtonView view = ShopButtonView.of(category, ShopDraw.pool(enchantments.get(), id).size());
            Map<String, Component> values = ShopText.values(messages, frame.locale(), view.tags(), view.named());
            values.computeIfPresent("category", (tag, name) -> name.colorIfAbsent(category.color()));
            TagResolver[] resolvers = ShopText.resolvers(values);
            if (view.available()) {
                Frame.Spec buy = Frame.Spec.click(click -> {
                    if (click.player().hasPermission(ShopOpener.PERMISSION)) {
                        purchase.buy(new ShopPurchase.Buyer<>(click.player().getUniqueId(),
                            click.player().getName(), items.slots().apply(click.player())), category);
                    }
                }).with(resolvers);
                List<ItemLayout> placed = frame.layout().items(action);
                String lore = ShopKind.categoryLore(chances.getAsBoolean(), failTakesSlot.getAsBoolean());
                if (!lore.equals(ShopKind.CATEGORY_TEXT + ".lore") && !placed.isEmpty()) {
                    buy = buy.icon(new Icon.Button(placed.getFirst().material(), 1,
                        frame.text().label(frame.locale(), ShopKind.CATEGORY_TEXT + ".name", resolvers),
                        frame.text().lines(frame.locale(), lore, resolvers), false));
                }
                frame.action(action, buy);
            } else {
                frame.action(action, Frame.Spec.display().icon(new Icon.Button(
                    ShopLayouts.material(file.get().unavailable()), 1,
                    frame.text().label(frame.locale(), ShopKind.UNAVAILABLE_TEXT + ".name", resolvers),
                    frame.text().lines(frame.locale(), ShopKind.UNAVAILABLE_TEXT + ".lore", resolvers), false)));
            }
        }
        features.forEach((action, feature) -> {
            List<ItemLayout> placed = frame.layout().items(action);
            if (!kind.has(action) || placed.isEmpty() || !frame.viewer().hasPermission(feature.permission())) {
                return;
            }
            String text = "gui." + ShopKind.MENU + "." + action;
            frame.action(action, Frame.Spec.click(click -> {
                if (click.player().hasPermission(feature.permission())) {
                    feature.open().accept(click.player());
                }
            }).icon(new Icon.Button(placed.getFirst().material(), 1,
                frame.text().label(frame.locale(), text + ".name"), frame.text().lines(frame.locale(), text + ".lore"),
                false)));
        });
        if (!kind.has(ShopKind.INFO) || !frame.viewer().hasPermission(InfoMenu.PERMISSION)) {
            return;
        }
        file.get().buttons().stream().filter(button -> button.action().equals(ShopKind.INFO)).findFirst()
            .ifPresent(button -> frame.action(ShopKind.INFO, Frame.Spec.click(click -> {
                if (click.player().hasPermission(InfoMenu.PERMISSION)) {
                    info.accept(click.player(), frame.session().route());
                }
            }).icon(new Icon.Button(ShopLayouts.material(button.material()), 1,
                frame.text().label(frame.locale(), ShopKind.INFO_TEXT + ".name"),
                frame.text().lines(frame.locale(), ShopKind.INFO_TEXT + ".lore"), false))));
    }

    private void items(Frame<State> frame) {
        ShopOffers offers = items.offers().get();
        for (String group : ShopKind.PAGES) {
            List<ItemLayout> placed = placed(frame, group, offers);
            if (placed.isEmpty()) {
                continue;
            }
            String text = "gui." + ShopKind.MENU + "." + group;
            frame.action(group, Frame.Spec.click(click -> {
                if (allowed(click.player(), group)) {
                    items.open().accept(click.player(), new Route(ShopItemsKind.MENU, new ShopItemsView(group, 0),
                        frame.session().route()));
                }
            }).icon(new Icon.Button(placed.getFirst().material(), 1, frame.text().label(frame.locale(),
                text + ".name"), frame.text().lines(frame.locale(), text + ".lore"), false)));
        }
        List<ItemLayout> placed = placed(frame, ShopKind.SCRAMBLER, offers);
        if (placed.isEmpty()) {
            return;
        }
        ShopOffer offer = offers.group(ShopKind.SCRAMBLER).getFirst().offer();
        ShopButtonView view = ShopButtonView.of(offer, true);
        TagResolver[] resolvers =
            ShopText.resolvers(ShopText.values(messages, frame.locale(), view.tags(), view.named()));
        frame.action(ShopKind.SCRAMBLER, Frame.Spec.click(click -> {
            if (allowed(click.player(), ShopKind.SCRAMBLER)) {
                items.purchase().buy(new ShopPurchase.Buyer<>(click.player().getUniqueId(), click.player().getName(),
                    items.slots().apply(click.player())), offer);
            }
        }).icon(new Icon.Button(placed.getFirst().material(), 1,
            frame.text().label(frame.locale(), ShopKind.SCRAMBLER_TEXT + ".name", resolvers),
            frame.text().lines(frame.locale(), ShopKind.SCRAMBLER_TEXT + ".lore", resolvers), false)));
    }

    /**
     * The layout items of the button {@code group}, or none when the menu has no such action, the viewer lacks its
     * permission or it sells nothing.
     */
    private List<ItemLayout> placed(Frame<State> frame, String group, ShopOffers offers) {
        if (!kind.has(group) || !allowed(frame.viewer(), group) || offers.group(group).isEmpty()) {
            return List.of();
        }
        return frame.layout().items(group);
    }

    /** Whether {@code player} may open the shop and see and use its button {@code group}. */
    static boolean allowed(Player player, String group) {
        return player.hasPermission(ShopOpener.PERMISSION) && player.hasPermission(ShopKind.permission(group));
    }
}
