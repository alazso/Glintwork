package so.alaz.glintwork.item;

import java.util.List;
import java.util.Objects;
import java.util.function.BiConsumer;
import java.util.function.Predicate;
import org.bukkit.Location;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryMoveItemEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;

/**
 * Refuses a token that a hopper or a dropper moves into a composter. A listener for this event makes the server
 * build the event for every hopper move, so the plugin registers this class only where CrazyEnchantments tokens
 * are expected.
 */
public final class TokenFeedListener implements Listener {

    private final Predicate<@Nullable ItemStack> token;
    private final BiConsumer<Location, Runnable> nextTick;

    /**
     * @param token whether an item is a book or another token
     * @param nextTick runs a task one tick later on the thread that owns a location
     */
    public TokenFeedListener(Predicate<@Nullable ItemStack> token, BiConsumer<Location, Runnable> nextTick) {
        this.token = Objects.requireNonNull(token, "token");
        this.nextTick = Objects.requireNonNull(nextTick, "nextTick");
    }

    /**
     * The slot to swap with the first held slot so the stacks behind it move first, or -1 when nothing behind it
     * can move. A hopper stops at the first slot whose move is refused.
     *
     * @param held per slot, whether the slot holds a stack this listener refuses
     * @param empty per slot, whether the slot is empty
     * @return an array of the held slot and the slot to swap it with, or an empty array
     */
    public static int[] swap(List<Boolean> held, List<Boolean> empty) {
        int first = held.indexOf(true);
        if (first < 0) {
            return new int[0];
        }
        for (int slot = held.size() - 1; slot > first; slot--) {
            if (!held.get(slot) && !empty.get(slot)) {
                return new int[] {first, slot};
            }
        }
        return new int[0];
    }

    private boolean refused(@Nullable ItemStack item) {
        return item != null && !item.isEmpty() && item.getType().isCompostable() && token.test(item);
    }

    /**
     * A token of a material the composter does not take is left to the server, which refuses it. A refused token
     * in a hopper is moved behind the other stacks one tick later, because the stack count is not the real one
     * while the event runs.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onMove(InventoryMoveItemEvent event) {
        if (event.getDestination().getType() != InventoryType.COMPOSTER || !refused(event.getItem())) {
            return;
        }
        event.setCancelled(true);
        Inventory source = event.getSource();
        Location location = source.getLocation();
        if (source.getType() == InventoryType.HOPPER && location != null) {
            nextTick.accept(location, () -> reorder(source));
        }
    }

    private void reorder(Inventory hopper) {
        @Nullable ItemStack[] contents = hopper.getContents();
        List<Boolean> held = new java.util.ArrayList<>();
        List<Boolean> empty = new java.util.ArrayList<>();
        for (ItemStack stack : contents) {
            held.add(refused(stack));
            empty.add(stack == null || stack.isEmpty());
        }
        int[] swap = swap(held, empty);
        if (swap.length == 2) {
            ItemStack moved = contents[swap[0]];
            hopper.setItem(swap[0], contents[swap[1]]);
            hopper.setItem(swap[1], moved);
        }
    }
}
