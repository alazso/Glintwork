package so.alaz.glintwork.gui;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.enchanter.Kit;
import so.alaz.glintwork.enchanter.KitClaim;
import so.alaz.glintwork.enchanter.KitGate;
import so.alaz.glintwork.enchanter.KitNames;
import so.alaz.glintwork.enchanter.KitNotices;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.taffy.gui.Click;
import so.alaz.taffy.gui.Frame;
import so.alaz.taffy.gui.Icon;
import so.alaz.taffy.gui.ItemLayout;
import so.alaz.taffy.gui.Menu;
import so.alaz.taffy.gui.MenuKind;
import so.alaz.taffy.gui.MenuSession;
import so.alaz.taffy.gui.Menus;
import so.alaz.taffy.gui.Pager;
import so.alaz.taffy.gui.Route;
import so.alaz.taffy.platform.Messages;

/**
 * The list of kits: every enabled kit in the order of the kit menu, each as a button whose lines say whether the
 * viewer can claim it now, and a toggle that makes a left click show the preview, for a player without a right
 * click. A left click claims the kit as it was drawn; a right click opens its preview. Every render reads the kits
 * in effect, and the open menu draws itself again each second so that a wait counts down. The menu shows items
 * made for display only and holds no item of a player.
 */
public final class KitsMenu implements Menu<KitsView> {

    /** The permission to open the menu and to claim from it, asked again at each click. */
    public static final String PERMISSION = "glintwork.player.kits";
    /** The time between two draws of an open menu. */
    public static final Duration FRAME = Duration.ofSeconds(1);

    /** Makes the item of a kit whose icon names an item model or custom model data. */
    @FunctionalInterface
    public interface Icons {

        /**
         * The item of {@code icon} named {@code name}, with a glint when {@code glow} holds, or empty for an icon
         * that names no item model and no custom model data, which the menu draws by its material.
         */
        Optional<ItemStack> stack(Kit.Icon icon, boolean glow, Component name);
    }

    /**
     * What the menu reads besides the kits and the claim.
     *
     * @param standby whether Glintwork stands by, which keeps the menu closed and refuses every claim
     * @param enabled whether kits are switched on, which keeps the menu closed and refuses every claim when off
     * @param available whether {@code menus/kits.yml} read without a mistake at the start or at a reload since
     * @param messages the language files
     * @param icons makes the item of a kit with a model
     */
    public record Parts(BooleanSupplier standby, BooleanSupplier enabled, BooleanSupplier available,
                        Messages messages, Icons icons) {
    }

    private final MenuKind kind = KitsKind.kind();
    private final Menus menus;
    private final Supplier<Map<String, Kit>> kits;
    private final KitClaim<ItemStack> claim;
    private final Function<Player, KitClaim.Receiver<ItemStack>> receivers;
    private final Parts parts;

    /**
     * @param menus the menus this one and the preview are registered with
     * @param kits the kits in effect, by id
     * @param claim claims a kit
     * @param receivers the player as a claim reads one
     * @param parts what the menu reads besides
     */
    public KitsMenu(Menus menus, Supplier<Map<String, Kit>> kits, KitClaim<ItemStack> claim,
                    Function<Player, KitClaim.Receiver<ItemStack>> receivers, Parts parts) {
        this.menus = Objects.requireNonNull(menus, "menus");
        this.kits = Objects.requireNonNull(kits, "kits");
        this.claim = Objects.requireNonNull(claim, "claim");
        this.receivers = Objects.requireNonNull(receivers, "receivers");
        this.parts = Objects.requireNonNull(parts, "parts");
    }

    /**
     * Opens the list for {@code player} on the next tick, on the thread of the player. While Glintwork stands by,
     * while {@code menus/kits.yml} has a mistake from the start and while kits are switched off, the player is
     * told why and nothing opens. Can be called on any thread.
     */
    public void open(Player player) {
        String refused = parts.standby().getAsBoolean() ? Refusal.Reason.STANDBY.key()
            : !parts.available().getAsBoolean() ? KitGate.UNAVAILABLE
            : !parts.enabled().getAsBoolean() ? KitNotices.DISABLED : null;
        if (refused != null) {
            player.sendMessage(parts.messages().render(player.locale(), refused));
            return;
        }
        menus.openLater(player, KitsKind.MENU, null);
    }

    @Override
    public MenuKind kind() {
        return kind;
    }

    @Override
    public Class<? super KitsView> stateType() {
        return KitsView.class;
    }

    @Override
    public KitsView initial(Player viewer) {
        return KitsView.first();
    }

    @Override
    public Component title(Frame<KitsView> frame) {
        return frame.text().title(frame.locale(), frame.layout(), "gui." + KitsKind.MENU + ".title");
    }

    /** Starts the draw of each second. */
    @Override
    public void opened(MenuSession<KitsView> session, Player viewer) {
        menus.animate(session, FRAME, drawn -> true);
    }

    /** Draws the page of kits on show, the toggle and the footer. */
    @Override
    public void render(Frame<KitsView> frame) {
        KitsView view = frame.state();
        Locale locale = frame.locale();
        MenuSession<KitsView> session = frame.session();
        List<Kit> shown = kits.get().values().stream().filter(Kit::enabled).sorted(Kit.MENU_ORDER).toList();
        boolean claimable = !parts.standby().getAsBoolean() && parts.enabled().getAsBoolean();
        KitGate.Claimer claimer = new KitGate.Claimer(frame.viewer().getUniqueId(),
            receivers.apply(frame.viewer()).permission());
        Pager.Page page = frame.list(shown.size(), view.page(), position -> {
            Kit kit = shown.get(position);
            KitButton button = KitButton.of(kit, view.previewing(), claimable, claim.gate().refusal(claimer,
                kit.id()));
            Component name = frame.text().label(locale, KitsKind.KIT_TEXT + ".name",
                Placeholder.component("kit", name(parts.messages(), locale, kit.id())));
            List<Component> lore = new ArrayList<>(description(frame, kit));
            lore.addAll(frame.text().lines(locale, button.key(), tags(button.tags())));
            return Frame.Entry.click(icon(kit, button.glow(), name, lore), click -> click(click, kit, button, session))
                .key(key(kit));
        });
        if (shown.isEmpty()) {
            frame.empty();
        }
        toggle(frame, view, session);
        frame.footer(page, view::atPage, null);
    }

    /**
     * The key of the button of {@code kit}: its id and the hash of the kit, so that a redraw with an edited kit makes
     * it a new entry, whose clicks the menu drops for its click debounce, and a redraw of an equal kit does not.
     */
    private static String key(Kit kit) {
        return kit.id() + ":" + Integer.toHexString(kit.hashCode());
    }

    /** The name of the kit {@code id} in {@code locale}: its lang key, or its id in title case. */
    static Component name(Messages messages, @Nullable Locale locale, String id) {
        return ShopText.values(messages, locale, Map.of("kit", KitNames.titled(id)), Map.of("kit", KitNames.key(id)))
            .get("kit");
    }

    /**
     * A claim of the kit as drawn, by a click that claims both on the button drawn and in the view in effect, or
     * else its preview. Nothing for a viewer without the permission.
     */
    private void click(Click click, Kit kit, KitButton button, MenuSession<KitsView> session) {
        Player player = click.player();
        if (!player.hasPermission(PERMISSION)) {
            return;
        }
        if (button.claims(click.type()) && !session.state().previewing()) {
            claim.claim(receivers.apply(player), kit, notice -> menus.rerenderLater(session));
            return;
        }
        menus.openLater(player, new Route(KitPreviewKind.MENU, new KitPreviewView(kit.id(), 0), session.route()));
    }

    /** The toggle: with the texts of {@code gui.kits.preview} while a left click claims, else of the claim mode. */
    private void toggle(Frame<KitsView> frame, KitsView view, MenuSession<KitsView> session) {
        Frame.Spec spec = Frame.Spec.click(click -> {
            if (click.player().hasPermission(PERMISSION)) {
                session.state(session.state().toggled());
                menus.rerenderLater(session);
            }
        });
        List<ItemLayout> placed = frame.layout().items(KitsKind.PREVIEW);
        if (view.previewing() && !placed.isEmpty()) {
            spec = spec.icon(new Icon.Button(placed.getFirst().material(), 1,
                frame.text().label(frame.locale(), KitsKind.CLAIM_MODE + ".name"),
                frame.text().lines(frame.locale(), KitsKind.CLAIM_MODE + ".lore"), true));
        }
        frame.action(KitsKind.PREVIEW, spec);
    }

    /** Each line of the description of the kit, through {@code gui.kits.kit.description}. */
    private List<Component> description(Frame<KitsView> frame, Kit kit) {
        String key = KitNames.descriptionKey(kit.id());
        if (!parts.messages().has(frame.locale(), key)) {
            return List.of();
        }
        return parts.messages().lines(frame.locale(), key).stream().map(line -> frame.text().line(frame.locale(),
            KitsKind.KIT_TEXT + ".description", Placeholder.component("line", line))).toList();
    }

    private Icon icon(Kit kit, boolean glow, Component name, List<Component> lore) {
        Optional<ItemStack> modelled = parts.icons().stack(kit.icon(), glow, name);
        if (modelled.isPresent()) {
            return new Icon.Real(modelled.get(), 1, lore);
        }
        Material material = Material.matchMaterial(kit.icon().material());
        return new Icon.Button(material == null ? Material.CHEST : material, 1, name, lore, glow);
    }

    private static TagResolver[] tags(Map<String, String> tags) {
        return tags.entrySet().stream().map(entry -> Placeholder.unparsed(entry.getKey(), entry.getValue()))
            .toArray(TagResolver[]::new);
    }
}
