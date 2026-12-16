package so.alaz.glintwork.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.JoinConfiguration;
import net.kyori.adventure.text.format.TextDecoration;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.enchanter.BlacksmithForge;
import so.alaz.glintwork.enchanter.BlacksmithNotice;
import so.alaz.glintwork.enchanter.BlacksmithPlan;
import so.alaz.glintwork.enchanter.BlacksmithSelection;
import so.alaz.glintwork.hook.BukkitSlots;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.BlacksmithItems;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.taffy.gui.Frame;
import so.alaz.taffy.gui.Icon;
import so.alaz.taffy.gui.ItemLayout;
import so.alaz.taffy.gui.Menu;
import so.alaz.taffy.gui.MenuKind;
import so.alaz.taffy.gui.MenuLayout;
import so.alaz.taffy.gui.MenuSession;
import so.alaz.taffy.gui.Menus;
import so.alaz.taffy.platform.Messages;

/**
 * The blacksmith menu. The player clicks two items in their own inventory to select them, and the menu shows copies
 * made for display of both, of the result, the changes with their prices, and buttons to confirm and to cancel.
 * The menu holds no item of a player, and a selection is slots with copies of what they held: closing the menu,
 * leaving the server or a stop of the plugin changes nothing. Only the confirm changes the inventory.
 */
public final class BlacksmithMenu implements Menu<BlacksmithSelection<ItemStack>> {

    /** The permission to open the blacksmith and to combine items in it. */
    public static final String PERMISSION = "glintwork.player.blacksmith";

    private final Menus menus;
    private final BooleanSupplier standby;
    private final Messages messages;
    private final BlacksmithForge<ItemStack> forge;
    private final BiFunction<UUID, BlacksmithNotice, CompletableFuture<?>> tell;
    private final BiConsumer<String, Throwable> errors;
    private final MenuKind kind = BlacksmithKind.kind();

    /**
     * @param menus the menus this one is registered with
     * @param standby whether Glintwork stands by, read at each opening and each confirm
     * @param messages the language files
     * @param forge plans and carries out a combination
     * @param tell delivers a notice to a player
     * @param errors takes each failure with the name of its source
     */
    public BlacksmithMenu(Menus menus, BooleanSupplier standby, Messages messages, BlacksmithForge<ItemStack> forge,
                          BiFunction<UUID, BlacksmithNotice, CompletableFuture<?>> tell,
                          BiConsumer<String, Throwable> errors) {
        this.menus = menus;
        this.standby = standby;
        this.messages = messages;
        this.forge = forge;
        this.tell = tell;
        this.errors = errors;
    }

    /** The layout of the menu: three rows of gray glass around the six actions. Needs a running server. */
    public static MenuLayout layout() {
        List<Material> materials = List.of(Material.LIGHT_GRAY_STAINED_GLASS_PANE,
            Material.LIGHT_GRAY_STAINED_GLASS_PANE, Material.ANVIL, Material.PAPER, Material.LIME_CONCRETE,
            Material.RED_CONCRETE);
        MenuLayout layout = MenuLayout.of(BlacksmithKind.MENU, BlacksmithKind.ROWS)
            .filler(Material.GRAY_STAINED_GLASS_PANE);
        for (int index = 0; index < BlacksmithKind.ACTIONS.size(); index++) {
            String action = BlacksmithKind.ACTIONS.get(index);
            layout = layout.item(ItemLayout.of(action, List.of(BlacksmithKind.SLOTS.get(index)),
                materials.get(index)).action(action));
        }
        return layout;
    }

    /**
     * Opens the blacksmith for {@code player} on the next tick, on the thread of the player. While Glintwork
     * stands by, the player is told so and nothing opens. Can be called on any thread.
     */
    public void open(Player player) {
        if (standby.getAsBoolean()) {
            player.sendMessage(messages.render(player.locale(), Refusal.Reason.STANDBY.key()));
            return;
        }
        menus.openLater(player, BlacksmithKind.MENU, null);
    }

    @Override
    public MenuKind kind() {
        return kind;
    }

    @Override
    public BlacksmithSelection<ItemStack> initial(Player viewer) {
        return BlacksmithSelection.empty();
    }

    /**
     * Selects or unselects the item in {@code slot} of the inventory of {@code player}, whose open blacksmith is
     * {@code session}, and draws the menu again. While nothing is selected, a stack of two or more equal books is
     * selected as a pair, both items at once. The item stays where it is. Call it on the thread of the player.
     *
     * @param slot the slot of the player's inventory
     */
    public void select(MenuSession<BlacksmithSelection<ItemStack>> session, Player player, int slot) {
        ItemStack held = player.getInventory().getItem(slot);
        @Nullable ItemStack copy = held == null || held.isEmpty() ? null : held.clone();
        session.state(session.state().click(slot, copy, copy != null && pairs(copy)));
        menus.rerender(session);
    }

    private boolean pairs(ItemStack item) {
        try {
            return forge.pairs(item);
        } catch (RuntimeException failure) {
            errors.accept(BlacksmithForge.KIND + ":pairs", failure);
            return false;
        }
    }

    /**
     * Brings the open blacksmith of {@code player} in line with {@code notice}: the selection is forgotten when it
     * is still the one the notice is about and no longer matches the inventory, and the menu is drawn again. Plays
     * the sound of an anvil for a combination that went through. Call it on the thread of the player.
     *
     * @param menus the menus the blacksmith is registered with
     */
    public static void after(Menus menus, Player player, BlacksmithNotice notice) {
        if (notice.done()) {
            player.playSound(player.getLocation(), Sound.BLOCK_ANVIL_USE, 1f, 1f);
        }
        menus.session(player.getUniqueId()).filter(session -> session.menu() instanceof BlacksmithMenu)
            .ifPresent(session -> {
                @SuppressWarnings("unchecked")
                MenuSession<BlacksmithSelection<ItemStack>> typed =
                    (MenuSession<BlacksmithSelection<ItemStack>>) session;
                typed.state(notice.next(typed.state()));
                menus.rerender(session);
            });
    }

    /** Draws the two items, the result, the summary and the two buttons. */
    @Override
    public void render(Frame<BlacksmithSelection<ItemStack>> frame) {
        BlacksmithSelection<ItemStack> selection = frame.state();
        BlacksmithSelection.Pick<ItemStack> first = selection.first();
        BlacksmithSelection.Pick<ItemStack> second = selection.second();
        frame.action(BlacksmithKind.FIRST, Frame.Spec.display().icon(first == null
            ? button(frame, Material.LIGHT_GRAY_STAINED_GLASS_PANE, BlacksmithKind.FIRST_TEXT, List.of())
            : shown(first.snapshot())));
        frame.action(BlacksmithKind.SECOND, Frame.Spec.display().icon(second == null
            ? button(frame, Material.LIGHT_GRAY_STAINED_GLASS_PANE, BlacksmithKind.SECOND_TEXT, List.of())
            : shown(second.snapshot())));
        BlacksmithPlan plan = selection.full() ? plan(selection, applicant(frame.viewer())) : null;
        List<Component> summary = plan == null ? List.of() : lines(frame.locale(), BlacksmithLines.of(plan));
        frame.action(BlacksmithKind.RESULT, Frame.Spec.display().icon(result(frame, first, plan, summary)));
        frame.action(BlacksmithKind.SUMMARY, Frame.Spec.display().icon(plan == null
            ? button(frame, Material.PAPER, BlacksmithKind.SUMMARY_TEXT, List.of())
            : new Icon.Button(Material.PAPER, 1, frame.text().label(frame.locale(),
                BlacksmithKind.SUMMARY_TEXT + ".name"), summary, false)));
        List<Component> price = plan == null || !plan.combines() ? List.of()
            : lines(frame.locale(), List.of(BlacksmithLines.total(plan)));
        frame.action(BlacksmithKind.CONFIRM, Frame.Spec.click(click -> confirm(click.player(), selection, plan))
            .icon(button(frame, Material.LIME_CONCRETE, BlacksmithKind.CONFIRM_TEXT, price)));
        frame.action(BlacksmithKind.CANCEL, Frame.Spec.click(click -> menus.closeLater(click.player()))
            .icon(button(frame, Material.RED_CONCRETE, BlacksmithKind.CANCEL_TEXT, List.of())));
    }

    private @Nullable BlacksmithPlan plan(BlacksmithSelection<ItemStack> selection, Applicant applicant) {
        try {
            return forge.plan(selection, applicant);
        } catch (RuntimeException failure) {
            errors.accept(BlacksmithForge.KIND + ":plan", failure);
            return null;
        }
    }

    private Icon result(Frame<BlacksmithSelection<ItemStack>> frame,
                        BlacksmithSelection.@Nullable Pick<ItemStack> first, @Nullable BlacksmithPlan plan,
                        List<Component> summary) {
        if (first == null || plan == null) {
            return button(frame, Material.LIGHT_GRAY_STAINED_GLASS_PANE, BlacksmithKind.RESULT_TEXT, List.of());
        }
        Component refused = frame.text().label(frame.locale(), BlacksmithKind.REFUSED_TEXT + ".name");
        if (!plan.combines()) {
            return new Icon.Button(Material.BARRIER, 1, refused, summary, false);
        }
        try {
            return shown(forge.result(first.snapshot(), plan));
        } catch (RuntimeException failure) {
            if (!standby.getAsBoolean()) {
                errors.accept(BlacksmithForge.KIND + ":result", failure);
            }
            return new Icon.Button(Material.BARRIER, 1, refused, List.of(), false);
        }
    }

    private void confirm(Player player, BlacksmithSelection<ItemStack> selection, @Nullable BlacksmithPlan shown) {
        if (!player.hasPermission(PERMISSION)) {
            tell.apply(player.getUniqueId(), BlacksmithNotice.denied());
            return;
        }
        if (standby.getAsBoolean()) {
            player.sendMessage(messages.render(player.locale(), Refusal.Reason.STANDBY.key()));
            return;
        }
        BlacksmithForge.Smith<ItemStack> smith = new BlacksmithForge.Smith<>(player.getUniqueId(), player.getName(),
            applicant(player), new BukkitSlots(player));
        if (!forge.confirm(smith, selection, shown)) {
            tell.apply(player.getUniqueId(), BlacksmithNotice.busy());
        }
    }

    private static Applicant applicant(Player player) {
        return Applicant.of(player.getName(), Eligibility.permissions(player::isPermissionSet, player::hasPermission));
    }

    private static Icon shown(ItemStack item) {
        return new Icon.Real(BlacksmithItems.display(item), 1, List.of());
    }

    private static Icon button(Frame<BlacksmithSelection<ItemStack>> frame, Material material, String text,
                               List<Component> extra) {
        List<Component> lore = new ArrayList<>(frame.text().lines(frame.locale(), text + ".lore"));
        lore.addAll(extra);
        return new Icon.Button(material, 1, frame.text().label(frame.locale(), text + ".name"), lore, false);
    }

    private List<Component> lines(@Nullable Locale locale, List<BlacksmithLines.Line> lines) {
        return lines.stream().map(line -> line(locale, line)).toList();
    }

    private Component line(@Nullable Locale locale, BlacksmithLines.Line line) {
        Map<String, Component> values = ShopText.values(messages, locale, line.tags(), line.named());
        BlacksmithLines.Line reason = line.reason();
        if (reason != null) {
            values.put("reason", line(locale, reason));
        }
        if (!line.parts().isEmpty()) {
            values.put("parts", Component.join(JoinConfiguration.commas(true), lines(locale, line.parts())));
        }
        return messages.render(locale, line.key(), ShopText.resolvers(values))
            .decorationIfAbsent(TextDecoration.ITALIC, TextDecoration.State.FALSE);
    }
}
