package so.alaz.glintwork.item;

import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;

/** Brings what a player sees on an item in line with its state. */
public interface Presentation {

    /** Shows {@code state} on {@code item}. Called on a thread that may touch the item. */
    void present(ItemStack item, ItemState state);

    /**
     * Shows {@code state} on {@code item} as a transmog scroll leaves it: the lines in the order in effect, in
     * their place among the lore of other plugins, and the count suffix after the name, or no suffix when
     * {@code state} holds no enchantment. Changes nothing when the item shows that text already and keeps the
     * suffix it shows, or when {@link #edited} holds. A name that shows the right count without a kept suffix gets
     * the suffix of Glintwork in place of that count. Called on a thread that may touch the item.
     *
     * @return whether the text the item shows changed
     */
    boolean arrange(ItemStack item, ItemState state);

    /**
     * Brings the count suffix an earlier {@link #arrange} put after the name of {@code item} in step with the
     * number of enchantments of {@code state}. With none, the suffix goes and the name before it is the name
     * again. An item without such a suffix is left alone. When the name no longer shows the suffix, because it was
     * renamed to a name that does not end in a count or the custom name was removed, the name is left alone and
     * the suffix is no longer kept. Called on a thread that may touch the item.
     */
    void recount(ItemStack item, ItemState state);

    /**
     * Whether another plugin changed the lines an earlier {@link #present} put on {@code item}, so that they are
     * not found again. Changes nothing.
     */
    boolean edited(ItemStack item);

    /**
     * The marker of the lines an earlier {@link #present} put on {@code item}, or {@code null} when it put none.
     * Changes nothing.
     */
    default LoreBlock.@Nullable Marker marker(ItemStack item) {
        return null;
    }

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
