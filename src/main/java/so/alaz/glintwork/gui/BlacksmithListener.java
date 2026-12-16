package so.alaz.glintwork.gui;

import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import so.alaz.glintwork.enchanter.BlacksmithSelection;
import so.alaz.taffy.gui.MenuSession;
import so.alaz.taffy.gui.Menus;

/**
 * Turns a click in the player's own inventory below an open blacksmith into a selection. The click is cancelled,
 * so the item never moves; the menus cancel every other click of the view themselves.
 */
public final class BlacksmithListener implements Listener {

    private final Menus menus;
    private final BlacksmithMenu menu;

    /**
     * @param menus the menus the blacksmith is registered with
     * @param menu the blacksmith
     */
    public BlacksmithListener(Menus menus, BlacksmithMenu menu) {
        this.menus = menus;
        this.menu = menu;
    }

    /**
     * Selects or unselects the clicked item when the click is a plain left or right click on a slot of the
     * player's inventory while the player's own blacksmith is open.
     */
    @EventHandler(priority = EventPriority.NORMAL)
    public void onClick(InventoryClickEvent event) {
        InventoryView view = event.getView();
        if (!(view.getTopInventory().getHolder(false) instanceof MenuSession<?> session)
            || !(event.getWhoClicked() instanceof Player player) || session.closed()
            || menus.session(player.getUniqueId()).orElse(null) != session || session.menu() != menu) {
            return;
        }
        event.setCancelled(true);
        if (event.getClickedInventory() != view.getBottomInventory()
            || event.getClick() != ClickType.LEFT && event.getClick() != ClickType.RIGHT) {
            return;
        }
        @SuppressWarnings("unchecked")
        MenuSession<BlacksmithSelection<ItemStack>> typed = (MenuSession<BlacksmithSelection<ItemStack>>) session;
        menu.select(typed, player, event.getSlot());
    }
}
