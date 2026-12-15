package so.alaz.glintwork.item;

import org.bukkit.inventory.ItemStack;

/** Brings what a player sees on an item in line with its state. */
public interface Presentation {

    /** Shows {@code state} on {@code item}. Called on a thread that may touch the item. */
    void present(ItemStack item, ItemState state);

    /**
     * Takes what an earlier {@link #present} put on {@code item} off it, also when another plugin changed those
     * lines since.
     *
     * @param shown the state of the item now
     */
    default void clear(ItemStack item, ItemState shown) {
        present(item, ItemState.EMPTY);
    }
}
