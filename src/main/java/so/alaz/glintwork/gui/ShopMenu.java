package so.alaz.glintwork.gui;

import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.enchanter.ShopButtonView;
import so.alaz.glintwork.enchanter.ShopDraw;
import so.alaz.glintwork.enchanter.ShopPurchase;
import so.alaz.glintwork.hook.BukkitSlots;
import so.alaz.taffy.gui.Frame;
import so.alaz.taffy.gui.Icon;
import so.alaz.taffy.gui.Menu;
import so.alaz.taffy.gui.MenuKind;
import so.alaz.taffy.gui.Route;
import so.alaz.taffy.platform.Messages;

/**
 * The shop menu: one button for each category, which buys one random book of it, and the button that opens the
 * The shop menu: one button for each category, which buys one random book of it, and the buttons that open the
 * tinkerer and the enchantment info. The menu holds no item of a player, and a bought book goes to the inventory of
 * the buyer, never through the menu.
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
    private final Consumer<Player> tinkerer;
    private final BiConsumer<Player, Route> info;

    /**
     * @param kind the kind {@link ShopKind#kind} gave
     * @param categories the categories in effect
     * @param enchantments the enchantments in effect
     * @param file the layout file in effect
     * @param messages the language files
     * @param purchase buys a book of a category
     * @param tinkerer opens the tinkerer for a player
     * @param info opens the enchantment info for a player, with the route its back button opens
     */
    public ShopMenu(MenuKind kind, Supplier<Categories> categories, Supplier<EnchantmentRegistry> enchantments,
                    Supplier<ShopFile> file, Messages messages, ShopPurchase<ItemStack> purchase,
                    Consumer<Player> tinkerer, BiConsumer<Player, Route> info) {
        this.kind = kind;
        this.categories = categories;
        this.enchantments = enchantments;
        this.file = file;
        this.messages = messages;
        this.purchase = purchase;
        this.tinkerer = tinkerer;
        this.info = info;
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
     * button that buys; one with none is an icon that does nothing. The tinkerer button opens the tinkerer for a
     * player who may use it. The info button is drawn for a viewer with {@link InfoMenu#PERMISSION}. No other action
     * is drawn.
     */
    @Override
    public void render(Frame<State> frame) {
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
                frame.action(action, Frame.Spec.click(click -> {
                    if (click.player().hasPermission(ShopOpener.PERMISSION)) {
                        purchase.buy(new ShopPurchase.Buyer<>(click.player().getUniqueId(),
                            click.player().getName(), new BukkitSlots(click.player())), category);
                    }
                }).with(resolvers));
            } else {
                frame.action(action, Frame.Spec.display().icon(new Icon.Button(
                    ShopLayouts.material(file.get().unavailable()), 1,
                    frame.text().label(frame.locale(), ShopKind.UNAVAILABLE_TEXT + ".name", resolvers),
                    frame.text().lines(frame.locale(), ShopKind.UNAVAILABLE_TEXT + ".lore", resolvers), false)));
            }
        }
        Material material = file.get().buttons().stream()
            .filter(button -> button.action().equals(ShopKind.TINKERER)).findFirst()
            .map(button -> ShopLayouts.material(button.material())).orElse(Material.GRINDSTONE);
        frame.action(ShopKind.TINKERER, Frame.Spec.click(click -> {
            if (click.player().hasPermission(TinkererMenu.PERMISSION)) {
                tinkerer.accept(click.player());
            }
        }).icon(new Icon.Button(material, 1, frame.text().label(frame.locale(), ShopKind.TINKERER_TEXT + ".name"),
            frame.text().lines(frame.locale(), ShopKind.TINKERER_TEXT + ".lore"), false)));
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
}
