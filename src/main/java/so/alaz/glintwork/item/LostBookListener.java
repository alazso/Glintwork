package so.alaz.glintwork.item;

import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import org.bukkit.GameMode;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;

/**
 * Opens the lost book a player right-clicks with, in the main hand or the off hand. A click on a block that
 * answers a click, such as a chest, is left to the block and opens nothing, and so is a click on one of the few
 * blocks the server counts among them that do nothing, such as a fence or a pumpkin. Every other right click
 * with a lost book opens it and uses neither the item nor the block. Does nothing on standby, for a spectator,
 * and for a click whose item use another plugin denied before {@link EventPriority#HIGH}.
 */
public final class LostBookListener implements Listener {

    /** The slot of the off hand, as {@link so.alaz.glintwork.hook.Slots} counts it. */
    static final int OFF_HAND = 40;

    private final LostBookItems books;
    private final BooleanSupplier standby;
    private final Opening opening;

    /** Opens one lost book of a stack a player holds. */
    @FunctionalInterface
    public interface Opening {

        /**
         * Opens one lost book of {@code held}. Called on the thread of the player.
         *
         * @param slot the index of the stack in the inventory of the player
         * @param held a copy of the stack
         * @param category the category the lost book names
         */
        void open(Player player, int slot, ItemStack held, String category);
    }

    /**
     * @param books reads the category of a lost book
     * @param standby whether Glintwork stands by
     * @param opening opens a lost book
     */
    public LostBookListener(LostBookItems books, BooleanSupplier standby, Opening opening) {
        this.books = Objects.requireNonNull(books, "books");
        this.standby = Objects.requireNonNull(standby, "standby");
        this.opening = Objects.requireNonNull(opening, "opening");
    }

    /**
     * Opens the lost book in the hand of the click and denies the use of the item and of the block. A right click
     * in the air arrives cancelled, so cancelled events are handled too.
     */
    // Material.isInteractable also names blocks that do nothing on a click, such as a fence or a pumpkin.
    @SuppressWarnings("deprecation")
    @EventHandler(priority = EventPriority.HIGH)
    public void onInteract(PlayerInteractEvent event) {
        EquipmentSlot hand = event.getHand();
        if (standby.getAsBoolean() || (hand != EquipmentSlot.HAND && hand != EquipmentSlot.OFF_HAND)) {
            return;
        }
        Player player = event.getPlayer();
        if (player.getGameMode() == GameMode.SPECTATOR) {
            return;
        }
        int slot = hand == EquipmentSlot.HAND ? player.getInventory().getHeldItemSlot() : OFF_HAND;
        ItemStack held = player.getInventory().getItem(slot);
        Optional<String> category = books.read(held);
        Block clicked = event.getClickedBlock();
        if (category.isEmpty() || !LostBookClick.opens(event.getAction(), event.useItemInHand() == Event.Result.DENY,
            event.useInteractedBlock() == Event.Result.DENY, player.isSneaking(),
            clicked != null && clicked.getType().isInteractable())) {
            return;
        }
        event.setUseItemInHand(Event.Result.DENY);
        event.setUseInteractedBlock(Event.Result.DENY);
        opening.open(player, slot, held.clone(), category.get());
    }
}
