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

    /** Whether every write is stopped now, as during standby. */
    public boolean stoodDown() {
        return standby.getAsBoolean();
    }

    /** What the item holds, with every note for the inspect command. The item is not changed. */
    public ItemView describe(@Nullable ItemStack item) {
        return item == null || item.isEmpty() ? ItemView.NONE : data.describe(item.getPersistentDataContainer());
    }

    /** What the item holds. An empty or absent item holds nothing. The item is not changed. */
    public ItemView view(@Nullable ItemStack item) {
        return item == null || item.isEmpty() ? ItemView.NONE : data.read(item.getPersistentDataContainer());
    }

    /**
     * Replaces the state of {@code item} with what {@code change} makes of it. The lore, the glint and the count
     * suffix after the name follow the new state.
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
        write(item, view, next);
        return Edit.CHANGED;
    }

    /**
     * Shows the state of {@code item} as a transmog scroll leaves it: see {@link Presentation#arrange}. An item
     * whose state the data of another plugin decides gets that state written as Glintwork data first.
     *
     * @return {@link Edit#UNCHANGED} when the item shows that already, and {@link Edit#REFUSED} when it is empty
     *     or holds data of a newer schema, or Glintwork stands by
     */
    public Edit arrange(@Nullable ItemStack item) {
        if (item == null || item.isEmpty() || standby.getAsBoolean()) {
            return Edit.REFUSED;
        }
        ItemView view = data.read(item.getPersistentDataContainer());
        if (!view.writable()) {
            return Edit.REFUSED;
        }
        if (data.foreignLeads(item.getPersistentDataContainer())) {
            write(item, view, view.state());
            presentation.arrange(item, view.state());
            return Edit.CHANGED;
        }
        return presentation.arrange(item, view.state()) ? Edit.CHANGED : Edit.UNCHANGED;
    }

    /**
     * Writes the state in effect of {@code item} as Glintwork data when {@link ItemData#settles} holds. The lore
     * and the glint follow as after any write.
     *
     * @return {@link Edit#UNCHANGED} when nothing settles, {@link Edit#REFUSED} for an empty item and on standby
     */
    public Edit settle(@Nullable ItemStack item) {
        if (item == null || item.isEmpty() || standby.getAsBoolean()) {
            return Edit.REFUSED;
        }
        if (!data.settles(item.getPersistentDataContainer())) {
            return Edit.UNCHANGED;
        }
        ItemView view = data.read(item.getPersistentDataContainer());
        write(item, view, view.state());
        return Edit.CHANGED;
    }

    private void write(ItemStack item, ItemView view, ItemState next) {
        ItemState held = data.foreignLeads(item.getPersistentDataContainer())
            ? data.foreign().read(item.getPersistentDataContainer()).state() : null;
        // The write of an empty state removes the keys of the count suffix, which the recount reads.
        presentation.recount(item, next);
        item.editPersistentDataContainer(container -> data.write(container, next));
        if (held != null) {
            presentation.clear(item, view.state());
        }
        java.util.List<net.kyori.adventure.text.Component> lore = item.lore();
        if (lore != null) {
            java.util.List<net.kyori.adventure.text.Component> kept = LoreBlock.outside(lore,
                presentation.marker(item), part -> data.foreign().withoutLore(part, view.state(), next, held));
            if (kept.size() != lore.size()) {
                item.lore(kept.isEmpty() ? null : kept);
            }
        }
        presentation.present(item, next);
    }

    /**
     * Writes the lore and glint of {@code item} anew from its state, and the number of its count suffix.
     *
     * @return {@code false} when the item is empty, holds data of a newer schema, or has its state decided by the
     *     data of another plugin, in which case nothing changed
     */
    public boolean refresh(@Nullable ItemStack item) {
        if (item == null || item.isEmpty() || standby.getAsBoolean()) {
            return false;
        }
        ItemView view = data.read(item.getPersistentDataContainer());
        if (!view.writable() || data.foreignLeads(item.getPersistentDataContainer())) {
            return false;
        }
        presentation.present(item, view.state());
        presentation.recount(item, view.state());
        return true;
    }

    /**
     * Whether a transmog scroll cannot put the lines of {@code item} in order because another plugin changed the
     * lines Glintwork wrote: see {@link Presentation#edited}. An item whose state the data of another plugin
     * decides gets its lines written anew first, so it is never edited. The item is not changed.
     */
    public boolean edited(@Nullable ItemStack item) {
        return item != null && !item.isEmpty() && !data.foreignLeads(item.getPersistentDataContainer())
            && presentation.edited(item);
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
