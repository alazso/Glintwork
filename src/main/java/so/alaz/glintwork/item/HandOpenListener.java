package so.alaz.glintwork.item;

import java.util.Objects;
import java.util.Optional;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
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
import org.jspecify.annotations.Nullable;

/**
 * Opens the item a player right-clicks with, in the main hand or the off hand, when it is one that opens in
 * place: a lost book, a mystery dust or a bottle of experience. A click on a block that answers a click, such as
 * a chest, is left to the block and opens nothing, and so is a click on one of the few blocks the server counts
 * among them that do nothing, such as a fence or a pumpkin. Every other right click with such an item opens it
 * and uses neither the item nor the block. Does nothing on standby, for a spectator, and for a click whose item
 * use another plugin denied before {@link EventPriority#HIGH}.
 *
 * @param <T> what an item that opens holds
 */
public final class HandOpenListener<T> implements Listener {

    /** The slot of the off hand, as {@link so.alaz.glintwork.hook.Slots} counts it. */
    static final int OFF_HAND = 40;

    private final Function<@Nullable ItemStack, Optional<T>> reader;
    private final BooleanSupplier standby;
    private final Opening<T> opening;

    /**
     * Opens one item of a stack a player holds.
     *
     * @param <T> what the item holds
     */
    @FunctionalInterface
    public interface Opening<T> {

        /**
         * Opens one item of {@code held}. Called on the thread of the player.
         *
         * @param slot the index of the stack in the inventory of the player
         * @param held a copy of the stack
         * @param content what the item holds
         */
        void open(Player player, int slot, ItemStack held, T content);
    }

    /**
     * @param reader gives what an item holds when it is one that opens, else empty
     * @param standby whether Glintwork stands by
     * @param opening opens an item
     */
    public HandOpenListener(Function<@Nullable ItemStack, Optional<T>> reader, BooleanSupplier standby,
                            Opening<T> opening) {
        this.reader = Objects.requireNonNull(reader, "reader");
        this.standby = Objects.requireNonNull(standby, "standby");
        this.opening = Objects.requireNonNull(opening, "opening");
    }

    /**
     * Opens the item in the hand of the click and denies the use of the item and of the block. A right click in
     * the air arrives cancelled, so cancelled events are handled too.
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
        Optional<T> content = reader.apply(held);
        Block clicked = event.getClickedBlock();
        if (content.isEmpty() || !LostBookClick.opens(event.getAction(), event.useItemInHand() == Event.Result.DENY,
            event.useInteractedBlock() == Event.Result.DENY, player.isSneaking(),
            clicked != null && clicked.getType().isInteractable())) {
            return;
        }
        event.setUseItemInHand(Event.Result.DENY);
        event.setUseInteractedBlock(Event.Result.DENY);
        opening.open(player, slot, held.clone(), content.get());
    }
}
