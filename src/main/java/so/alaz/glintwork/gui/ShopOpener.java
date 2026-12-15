package so.alaz.glintwork.gui;

import java.util.function.BooleanSupplier;
import org.bukkit.entity.Player;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.taffy.gui.Menus;
import so.alaz.taffy.platform.Messages;

/** Opens the shop for a player. The command and the enchanting table both open it here. */
public final class ShopOpener {

    /** The permission to open the shop and to buy from it. */
    public static final String PERMISSION = "glintwork.player.shop";

    private final Menus menus;
    private final BooleanSupplier standby;
    private final Messages messages;

    /**
     * @param menus holds the shop menu
     * @param standby whether Glintwork stands by, read at each call
     * @param messages the language files
     */
    public ShopOpener(Menus menus, BooleanSupplier standby, Messages messages) {
        this.menus = menus;
        this.standby = standby;
        this.messages = messages;
    }

    /**
     * Opens the shop for {@code player} on the next tick, on the thread of the player. While Glintwork stands by,
     * the player is told so and nothing opens. Can be called on any thread.
     */
    public void open(Player player) {
        if (standby.getAsBoolean()) {
            player.sendMessage(messages.render(player.locale(), Refusal.Reason.STANDBY.key()));
            return;
        }
        menus.openLater(player, ShopKind.MENU, null);
    }
}
