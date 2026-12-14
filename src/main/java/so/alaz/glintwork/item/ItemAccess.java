package so.alaz.glintwork.item;

import java.util.function.BooleanSupplier;
import java.util.function.UnaryOperator;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;

/** Reads and changes the state on an {@link ItemStack}, and keeps its lore and glint in step. Call it on a thread that may touch the item. */
public final class ItemAccess {

    private final ItemData data;
    private final Presentation presentation;
    private volatile BooleanSupplier standby = () -> false;

    /**
     * @param data the reader and writer of item state
     * @param presentation shows a written state on the item
     */
    public ItemAccess(ItemData data, Presentation presentation) {
        this.data = data;
        this.presentation = presentation;
    }

    /** Sets the check that stops every write while it answers {@code true}. */
    public void standDown(BooleanSupplier standby) {
        this.standby = java.util.Objects.requireNonNull(standby, "standby");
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
        if (item == null || item.isEmpty() || standby.getAsBoolean()) {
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
        presentation.present(item, next);
        return Edit.CHANGED;
    }

    /**
     * Writes the lore and glint of {@code item} anew from its state.
     *
     * @return {@code false} when the item is empty or holds data of a newer schema, in which case nothing changed
     */
    public boolean refresh(@Nullable ItemStack item) {
        if (item == null || item.isEmpty() || standby.getAsBoolean()) {
            return false;
        }
        ItemView view = data.read(item.getPersistentDataContainer());
        if (!view.writable()) {
            return false;
        }
        presentation.present(item, view.state());
        return true;
    }

    /** The outcome of an edit. */
    public enum Edit {
        /** The item has the new state. */
        CHANGED,
        /** The new state equals the old one, and nothing was written. */
        UNCHANGED,
        /** The item is empty or holds data of a newer schema, or Glintwork stands by, and nothing was written. */
        REFUSED
    }
}
