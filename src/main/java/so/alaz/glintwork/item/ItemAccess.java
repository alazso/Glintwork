package so.alaz.glintwork.item;

import java.util.function.UnaryOperator;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Reads and changes the state on an {@link ItemStack}. Call it on a thread that may touch the item. */
public final class ItemAccess {

    private final ItemData data;

    /** @param data the reader and writer of item state */
    public ItemAccess(ItemData data) {
        this.data = data;
    }

    /** What the item holds. An empty or absent item holds nothing. The item is not changed. */
    public ItemView view(@Nullable ItemStack item) {
        return item == null || item.isEmpty() ? ItemView.NONE : data.read(item.getPersistentDataContainer());
    }

    /**
     * Replaces the state of {@code item} with what {@code change} makes of it.
     *
     * @param change gets the state in effect and gives the new one
     * @return what happened to the item
     */
    public Edit edit(@Nullable ItemStack item, UnaryOperator<ItemState> change) {
        if (item == null || item.isEmpty()) {
            return Edit.REFUSED;
        }
        ItemView view = data.read(item.getPersistentDataContainer());
        if (!view.writable()) {
            return Edit.REFUSED;
        }
        ItemState next = change.apply(view.state());
        if (next.equals(view.state())) {
            return Edit.UNCHANGED;
        }
        item.editPersistentDataContainer(container -> data.write(container, next));
        return Edit.CHANGED;
    }

    /** The outcome of an edit. */
    public enum Edit {
        /** The item has the new state. */
        CHANGED,
        /** The new state equals the old one, and nothing was written. */
        UNCHANGED,
        /** The item is empty or holds data of a newer schema, and nothing was written. */
        REFUSED
    }
}
