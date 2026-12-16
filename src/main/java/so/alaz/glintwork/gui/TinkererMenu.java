package so.alaz.glintwork.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import io.papermc.paper.datacomponent.DataComponentTypes;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.TinkererFile;
import so.alaz.glintwork.enchanter.LostBookOpen;
import so.alaz.glintwork.enchanter.TinkererNotice;
import so.alaz.glintwork.enchanter.TinkererPayout;
import so.alaz.glintwork.enchanter.TinkererSale;
import so.alaz.glintwork.enchanter.TinkererSelection;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.taffy.gui.Cue;
import so.alaz.taffy.gui.Frame;
import so.alaz.taffy.gui.Icon;
import so.alaz.taffy.gui.ItemLayout;
import so.alaz.taffy.gui.Menu;
import so.alaz.taffy.gui.MenuKind;
import so.alaz.taffy.gui.MenuLayout;
import so.alaz.taffy.gui.MenuSession;
import so.alaz.taffy.gui.MenuText;
import so.alaz.taffy.gui.Menus;
import so.alaz.taffy.platform.Messages;

/**
 * The tinkerer: a player picks enchantment books and enchanted items in the player's own inventory, sees what each
 * pays and the total, and sells them all with one click. A click on a stack of the player's inventory picks it or
 * lets it go and never moves it; the menu shows copies made for display and holds no item of a player. The
 * selection is a set of slots with a copy of each stack, so closing the menu, leaving the server or a stop of the
 * plugin before the sale changes nothing. The sale runs as one exchange of {@link TinkererSale}. The menu shows,
 * lets go and sells only the picks whose slot still holds the copy, priced by the rates in effect, so the picks of
 * a sale that went through, or whose stacks stay taken, leave the menu and those of a sale that took nothing or
 * put everything back stay.
 */
public final class TinkererMenu implements Menu<TinkererSelection<ItemStack>>, Listener {

    /** The permission to open the tinkerer and to sell to it. */
    public static final String PERMISSION = "glintwork.player.tinkerer";

    private final Menus menus;
    private final Supplier<TinkererFile> rates;
    private final Function<ItemStack, TinkererPayout.Item> reader;
    private final TinkererSale<ItemStack> sale;
    private final Function<Player, LostBookOpen.Holder<ItemStack>> holders;
    private final Messages messages;
    private final BiFunction<UUID, TinkererNotice, CompletableFuture<?>> tell;
    private final BooleanSupplier standby;
    private final MenuKind kind = TinkererKind.kind();

    /**
     * @param menus the menus this one is registered with
     * @param rates the rates in effect
     * @param reader reads a stack as the tinkerer sees it
     * @param sale sells a selection
     * @param holders the player and the inventory of a sale
     * @param messages the language files
     * @param tell delivers a notice to a player
     * @param standby whether Glintwork stands by, read at each opening
     */
    public TinkererMenu(Menus menus, Supplier<TinkererFile> rates, Function<ItemStack, TinkererPayout.Item> reader,
                        TinkererSale<ItemStack> sale, Function<Player, LostBookOpen.Holder<ItemStack>> holders,
                        Messages messages, BiFunction<UUID, TinkererNotice, CompletableFuture<?>> tell,
                        BooleanSupplier standby) {
        this.menus = menus;
        this.rates = rates;
        this.reader = reader;
        this.sale = sale;
        this.holders = holders;
        this.messages = messages;
        this.tell = tell;
        this.standby = standby;
    }

    /**
     * The layout of the menu: the picks in the first four rows, then cancel, the total and confirm in the last
     * row. Needs a running server.
     */
    public static MenuLayout layout() {
        MenuLayout layout = MenuLayout.of(TinkererKind.MENU, TinkererKind.ROWS)
            .filler(Material.GRAY_STAINED_GLASS_PANE);
        for (int index = 0; index < TinkererKind.PICKS; index++) {
            String action = TinkererKind.pick(index);
            layout = layout.item(ItemLayout.of(action, List.of(index), Material.BOOK).action(action));
        }
        return layout
            .item(ItemLayout.of(TinkererKind.CANCEL, List.of(TinkererKind.CANCEL_SLOT), Material.BARRIER)
                .action(TinkererKind.CANCEL))
            .item(ItemLayout.of(TinkererKind.TOTAL, List.of(TinkererKind.TOTAL_SLOT), Material.EXPERIENCE_BOTTLE)
                .action(TinkererKind.TOTAL))
            .item(ItemLayout.of(TinkererKind.CONFIRM, List.of(TinkererKind.CONFIRM_SLOT), Material.EMERALD)
                .action(TinkererKind.CONFIRM));
    }

    /**
     * Opens the tinkerer for {@code player} on the next tick, on the thread of the player. While Glintwork stands
     * by, the player is told so and nothing opens. Can be called on any thread.
     */
    public void open(Player player) {
        if (standby.getAsBoolean()) {
            player.sendMessage(messages.render(player.locale(), Refusal.Reason.STANDBY.key()));
            return;
        }
        menus.openLater(player, TinkererKind.MENU, null);
    }

    @Override
    public MenuKind kind() {
        return kind;
    }

    @Override
    public Class<? super TinkererSelection<ItemStack>> stateType() {
        return TinkererSelection.class;
    }

    /** A selection without picks, priced by the rates in effect. */
    @Override
    public TinkererSelection<ItemStack> initial(Player viewer) {
        return TinkererSelection.empty(rates.get());
    }

    /**
     * Draws each pick whose slot still holds its copy with what it pays by the rates in effect, the total, and the
     * buttons.
     */
    @Override
    public void render(Frame<TinkererSelection<ItemStack>> frame) {
        Locale locale = frame.locale();
        MenuText text = frame.text();
        TinkererSelection<ItemStack> selection = held(frame.state(), frame.viewer()).priced(rates.get(), reader);
        List<Integer> slots = new ArrayList<>(selection.picks().keySet());
        for (int index = 0; index < slots.size() && index < TinkererKind.PICKS; index++) {
            int slot = slots.get(index);
            TinkererSelection.Pick<ItemStack> pick = selection.picks().get(slot);
            List<Component> lore = new ArrayList<>(lines(text, locale,
                TinkererPayout.lines(TinkererPayout.Totals.of(pick.reward(), pick.amount()), selection.rates())));
            lore.addAll(text.lines(locale, TinkererKind.TEXT + "pick.lore"));
            frame.action(TinkererKind.pick(index), Frame.Spec.click(click -> toggle(session(click.session()),
                click.player(), slot)).icon(new Icon.Real(display(pick.snapshot()),
                pick.snapshot().getAmount(), lore)));
        }
        TinkererPayout.Totals totals = selection.totals();
        List<Component> total = new ArrayList<>();
        if (totals.empty()) {
            total.addAll(text.lines(locale, TinkererKind.TEXT + "total.empty"));
        } else {
            total.addAll(lines(text, locale, TinkererPayout.lines(totals, selection.rates())));
            total.addAll(text.lines(locale, TinkererKind.TEXT + "total.lore",
                ShopText.resolvers(Map.of("count", Component.text(selection.picks().size())))));
        }
        frame.action(TinkererKind.TOTAL, Frame.Spec.display().icon(new Icon.Button(Material.EXPERIENCE_BOTTLE, 1,
            text.label(locale, TinkererKind.TEXT + "total.name"), total, false)));
        frame.action(TinkererKind.CONFIRM, Frame.Spec.click(click -> confirm(session(click.session()),
            click.player())).icon(new Icon.Button(totals.empty() ? Material.GRAY_DYE : Material.EMERALD, 1,
            text.label(locale, TinkererKind.TEXT + "confirm.name"),
            text.lines(locale, TinkererKind.TEXT + (totals.empty() ? "confirm.empty" : "confirm.lore")), false)));
        frame.action(TinkererKind.CANCEL, Frame.Spec.click(click -> menus.closeLater(click.player()))
            .icon(new Icon.Button(Material.BARRIER, 1, text.label(locale, TinkererKind.TEXT + "cancel.name"),
                text.lines(locale, TinkererKind.TEXT + "cancel.lore"), false)));
    }

    /**
     * Picks or lets go the stack a player clicked in the player's own inventory while the tinkerer is open. The
     * click never moves an item. Taffy cancels every click of an open menu first.
     */
    @EventHandler(priority = EventPriority.HIGH)
    public void onClick(InventoryClickEvent event) {
        if (!(event.getView().getTopInventory().getHolder(false) instanceof MenuSession<?> open)
            || open.menu() != this || !(event.getWhoClicked() instanceof Player player)) {
            return;
        }
        event.setCancelled(true);
        if (event.getRawSlot() < event.getView().getTopInventory().getSize()
            || event.getClickedInventory() != player.getInventory()
            || (event.getClick() != ClickType.LEFT && event.getClick() != ClickType.RIGHT)
            || open.closed() || !open.viewer().getUniqueId().equals(player.getUniqueId())) {
            return;
        }
        toggle(session(open), player, event.getSlot());
    }

    private void toggle(MenuSession<TinkererSelection<ItemStack>> session, Player player, int slot) {
        if (!player.hasPermission(PERMISSION) || slot < 0 || slot >= TinkererKind.PICKS) {
            return;
        }
        if (sale.busy(player.getUniqueId())) {
            menus.play(player, Cue.FAIL);
            return;
        }
        ItemStack held = player.getInventory().getItem(slot);
        TinkererSelection.Toggle<ItemStack> toggle = held(session.state(), player)
            .toggle(slot, held == null || held.isEmpty() ? null : held.clone(), rates.get(), reader);
        session.state(toggle.selection());
        String refusal = toggle.refusal();
        if (refusal != null) {
            player.sendMessage(messages.render(player.locale(), refusal));
            menus.play(player, Cue.FAIL);
        }
        menus.rerender(session);
    }

    private void confirm(MenuSession<TinkererSelection<ItemStack>> session, Player player) {
        if (!player.hasPermission(PERMISSION)) {
            return;
        }
        if (sale.busy(player.getUniqueId())) {
            tell.apply(player.getUniqueId(), TinkererNotice.of(TinkererNotice.BUSY));
            return;
        }
        TinkererSelection<ItemStack> chosen = held(session.state(), player);
        session.state(chosen);
        TinkererFile current = rates.get();
        if (!chosen.rates().equals(current)) {
            session.state(chosen.priced(current, reader));
            menus.rerender(session);
            tell.apply(player.getUniqueId(), TinkererNotice.of(TinkererNotice.CHANGED));
            return;
        }
        if (!sale.sell(holders.apply(player), chosen)) {
            tell.apply(player.getUniqueId(), TinkererNotice.of(TinkererNotice.BUSY));
        }
    }

    /**
     * Updates the tinkerer {@code online} has open, if any, once {@code notice} was delivered, as
     * {@link TinkererSelection#told} does: after a sale that went through, or one whose stacks stay taken, it holds
     * no pick, and after any other notice only the picks whose slot still holds the copy of the pick. Draws
     * nothing. Call it on the thread of the player.
     */
    public void told(Player online, TinkererNotice notice) {
        menus.session(online.getUniqueId())
            .filter(open -> open.menu() == this && !open.closed())
            .map(TinkererMenu::session)
            .ifPresent(session -> session.state(session.state().told(notice, online.getInventory()::getItem,
                TinkererMenu::same, rates.get())));
    }

    /** {@code selection} with only the picks whose slot of {@code player} still holds the copy of the pick. */
    private static TinkererSelection<ItemStack> held(TinkererSelection<ItemStack> selection, Player player) {
        PlayerInventory inventory = player.getInventory();
        return selection.held(inventory::getItem, TinkererMenu::same);
    }

    private static boolean same(@Nullable ItemStack held, ItemStack snapshot) {
        return held != null && !held.isEmpty() && held.equals(snapshot);
    }

    private List<Component> lines(MenuText text, @Nullable Locale locale, List<TinkererPayout.Line> lines) {
        List<Component> rendered = new ArrayList<>();
        for (TinkererPayout.Line line : lines) {
            TagResolver[] resolvers = ShopText.resolvers(ShopText.values(messages, locale, line.tags(),
                line.named()));
            rendered.add(text.line(locale, line.key(), resolvers));
        }
        return rendered;
    }

    /**
     * A copy of the stack for display: without the plugin data, so that it is no book or token, and without its
     * enchantments and stored enchantments, so that it is no enchanted item or book, and without the items it
     * holds (a container, a bundle, the projectiles of a loaded crossbow), with the glint kept.
     */
    private static ItemStack display(ItemStack item) {
        ItemStack copy = item.clone();
        copy.editPersistentDataContainer(data -> List.copyOf(data.getKeys()).forEach(data::remove));
        copy.unsetData(DataComponentTypes.ENCHANTMENTS);
        copy.unsetData(DataComponentTypes.STORED_ENCHANTMENTS);
        copy.unsetData(DataComponentTypes.CONTAINER);
        copy.unsetData(DataComponentTypes.CONTAINER_LOOT);
        copy.unsetData(DataComponentTypes.BUNDLE_CONTENTS);
        copy.unsetData(DataComponentTypes.CHARGED_PROJECTILES);
        copy.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        return copy;
    }

    @SuppressWarnings("unchecked")
    private static MenuSession<TinkererSelection<ItemStack>> session(MenuSession<?> session) {
        return (MenuSession<TinkererSelection<ItemStack>>) session;
    }
}
