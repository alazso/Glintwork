package so.alaz.glintwork.gui;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.KitClaim;
import so.alaz.glintwork.enchanter.KitEnchant;
import so.alaz.glintwork.enchanter.KitItem;
import so.alaz.taffy.gui.Frame;
import so.alaz.taffy.gui.Icon;
import so.alaz.taffy.gui.Menu;
import so.alaz.taffy.gui.MenuKind;
import so.alaz.taffy.gui.MenuSession;
import so.alaz.taffy.gui.Menus;
import so.alaz.taffy.gui.Pager;
import so.alaz.taffy.platform.Messages;

/**
 * The preview of one kit: the items a claim gives, then the items the kit shows and never gives, each as a copy
 * made for display only with one line for each enchantment that is switched on and one for an amount above one
 * stack, and a button that claims the kit as it was drawn. An entry whose copy cannot be made is left out. Every
 * render reads the kit in effect; a kit that is gone or switched off shows no item and no claim button, and a kit
 * that changed since the last render shows its claim button from the next tick on. The menu holds no item of a
 * player, and no click takes an item from it.
 */
public final class KitPreviewMenu implements Menu<KitPreviewView> {

    private final MenuKind kind = KitPreviewKind.kind();
    private final Menus menus;
    private final Supplier<Map<String, Kit>> kits;
    private final KitClaim<ItemStack> claim;
    private final Function<Player, KitClaim.Receiver<ItemStack>> receivers;
    private final Supplier<EnchantmentRegistry> enchantments;
    private final BiFunction<KitItem, Boolean, Optional<ItemStack>> copies;
    private final Messages messages;

    /**
     * @param menus the menus this one is registered with
     * @param kits the kits in effect, by id
     * @param claim claims a kit
     * @param receivers the player as a claim reads one
     * @param enchantments the enchantments in effect, which say whether a Glintwork enchantment is switched on
     * @param copies the copy of an item entry for display, given whether it glints as
     *     {@link KitEntryLine#glints} decides: no enchantment and no plugin data, with a glint when that holds or
     *     the item the entry names carries an enchantment itself, or empty when it cannot be made
     * @param messages the language files
     */
    public KitPreviewMenu(Menus menus, Supplier<Map<String, Kit>> kits, KitClaim<ItemStack> claim,
                          Function<Player, KitClaim.Receiver<ItemStack>> receivers,
                          Supplier<EnchantmentRegistry> enchantments,
                          BiFunction<KitItem, Boolean, Optional<ItemStack>> copies, Messages messages) {
        this.menus = Objects.requireNonNull(menus, "menus");
        this.kits = Objects.requireNonNull(kits, "kits");
        this.claim = Objects.requireNonNull(claim, "claim");
        this.receivers = Objects.requireNonNull(receivers, "receivers");
        this.enchantments = Objects.requireNonNull(enchantments, "enchantments");
        this.copies = Objects.requireNonNull(copies, "copies");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    @Override
    public MenuKind kind() {
        return kind;
    }

    @Override
    public Class<? super KitPreviewView> stateType() {
        return KitPreviewView.class;
    }

    /** No kit: the preview is opened from the list of kits with the kit to show. */
    @Override
    public KitPreviewView initial(Player viewer) {
        return new KitPreviewView("", 0);
    }

    /** {@code gui.kit-preview.title} with the name of the kit. */
    @Override
    public Component title(Frame<KitPreviewView> frame) {
        return frame.text().label(frame.locale(), KitPreviewKind.TITLE,
            Placeholder.component("kit", KitsMenu.name(messages, frame.locale(), frame.state().kit())));
    }

    /** Draws the page of items on show, the claim button and the footer. */
    @Override
    public void render(Frame<KitPreviewView> frame) {
        KitPreviewView view = frame.state();
        Locale locale = frame.locale();
        MenuSession<KitPreviewView> session = frame.session();
        Kit kit = kits.get().get(view.kit());
        boolean shown = kit != null && kit.enabled();
        List<Frame.Entry> entries = new ArrayList<>();
        if (shown) {
            EnchantmentRegistry registry = enchantments.get();
            Predicate<KitEnchant> on = enchantment -> enchantment.vanilla()
                || registry.find(enchantment.key()).filter(EnchantmentDefinition::enabled).isPresent();
            List<KitItem> items = new ArrayList<>(kit.items());
            items.addAll(kit.previewItems());
            for (KitItem item : items) {
                copies.apply(item, KitEntryLine.glints(item, on)).ifPresent(copy -> entries.add(Frame.Entry.display(
                    new Icon.Real(copy, Math.min(item.amount(), item.stackSize()),
                        lines(frame, KitEntryLine.of(item, on))))));
            }
        }
        Pager.Page page = frame.list(entries, view.page());
        if (entries.isEmpty()) {
            frame.empty();
        }
        if (shown && claimable(session, kit)) {
            frame.action(KitPreviewKind.CLAIM, Frame.Spec.click(click -> {
                if (click.player().hasPermission(KitsMenu.PERMISSION)) {
                    claim.claim(receivers.apply(click.player()), kit, notice -> menus.rerenderLater(session));
                }
            }).with(Placeholder.component("kit", KitsMenu.name(messages, locale, kit.id()))));
        }
        frame.footer(page, view::atPage, null);
    }

    /**
     * Whether this frame draws the claim button of {@code kit}, which the session keeps as the kit drawn last. A
     * frame that shows another kit than the last one leaves the button out and draws again on the next tick, where
     * the button lands in a slot that had none, whose clicks the menu drops for its click debounce.
     */
    private boolean claimable(MenuSession<KitPreviewView> session, Kit kit) {
        Object last = session.data();
        session.data(kit);
        if (last == null || last.equals(kit)) {
            return true;
        }
        menus.rerenderLater(session);
        return false;
    }

    private List<Component> lines(Frame<KitPreviewView> frame, List<KitEntryLine> lines) {
        Locale locale = frame.locale();
        return lines.stream().map(line -> {
            List<TagResolver> tags = new ArrayList<>(line.tags().entrySet().stream()
                .map(entry -> Placeholder.unparsed(entry.getKey(), entry.getValue())).toList());
            if (!line.enchantment().isEmpty()) {
                tags.add(Placeholder.component("enchantment", enchantment(locale, line)));
            }
            return frame.text().line(locale, line.key(), tags.toArray(TagResolver[]::new));
        }).toList();
    }

    /** The name of the enchantment of {@code line}: the vanilla name, or the lang key of a Glintwork one. */
    private Component enchantment(Locale locale, KitEntryLine line) {
        if (line.vanilla()) {
            return Component.translatable("enchantment." + line.enchantment().replace(':', '.'));
        }
        return ShopText.values(messages, locale, Map.of("enchantment", line.enchantment()),
            Map.of("enchantment", "enchant." + line.enchantment() + ".name")).get("enchantment");
    }
}
