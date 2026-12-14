package so.alaz.glintwork.item;

import org.bukkit.inventory.ItemStack;

/** Brings what a player sees on an item in line with its state. */
public interface Presentation {

    /** Shows {@code state} on {@code item}. Called on a thread that may touch the item. */
    void present(ItemStack item, ItemState state);
}
