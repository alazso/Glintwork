package so.alaz.glintwork.item;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.enchanter.ScrollApply;
import so.alaz.taffy.platform.Messages;

/**
 * Makes scrolls, reads the scroll an item is and changes the item a scroll is used on. Call it on a thread that
 * may touch the items.
 */
public final class ScrollItems {

    private final ScrollData data;
    private final ItemAccess items;
    private final Messages messages;

    /**
     * @param data reads and writes the scroll an item is
     * @param items reads and writes the state of the item a scroll is used on
     * @param messages gives the name and lore of a scroll
     */
    public ScrollItems(ScrollData data, ItemAccess items, Messages messages) {
        this.data = Objects.requireNonNull(data, "data");
        this.items = Objects.requireNonNull(items, "items");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    /** The material of a scroll of {@code scroll}. */
    public static Material material(Scroll scroll) {
        return switch (scroll) {
            case WHITE -> Material.PAPER;
            case BLACK -> Material.BLACK_DYE;
            case TRANSMOG -> Material.AMETHYST_SHARD;
        };
    }

    /**
     * A new stack of {@code scroll}. Its name and lore are {@code scroll.<kind>.name} and
     * {@code scroll.<kind>.lore} of the language file. Two stacks of one kind are equal items.
     *
     * @param amount the size of the stack, 1 to 64
     */
    public ItemStack create(Scroll scroll, int amount) {
        ItemStack item = new ItemStack(material(scroll), amount);
        item.editPersistentDataContainer(container -> data.write(container, scroll));
        String key = "scroll." + scroll.id();
        item.setData(DataComponentTypes.CUSTOM_NAME, messages.render((Locale) null, key + ".name"));
        item.lore(messages.lines(null, key + ".lore"));
        item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        return item;
    }

    /** The scroll {@code item} is, or empty. */
    public Optional<Scroll> read(@Nullable ItemStack item) {
        return item == null || item.isEmpty() ? Optional.empty() : data.read(item.getPersistentDataContainer());
    }

    /** What Glintwork keeps on {@code item}, or {@code null} when the item holds data of a newer schema. */
    public @Nullable ItemState state(ItemStack item) {
        ItemView view = items.view(item);
        return view.writable() ? view.state() : null;
    }

    /**
     * Whether {@code item} shows what a transmog scroll makes it show already, with the count suffix it shows kept
     * by Glintwork. The item is not changed.
     */
    public boolean arranged(ItemStack item) {
        return items.arrange(item.clone()) != ItemAccess.Edit.CHANGED;
    }

    /** Whether {@code item} holds a count suffix a transmog scroll appended to its name. */
    public boolean suffixed(ItemStack item) {
        return item.getPersistentDataContainer().has(ItemData.SUFFIX);
    }

    /**
     * Whether a transmog scroll cannot put the lines of {@code item} in order because another plugin changed the
     * lines Glintwork wrote. The item is not changed.
     */
    public boolean edited(ItemStack item) {
        return items.edited(item);
    }

    /**
     * A copy of {@code item} changed as {@code plan} says: the state the plan leaves, or for a transmog scroll the
     * order of its lines and the count suffix. {@code null} when the copy could not be changed.
     */
    public @Nullable ItemStack change(ItemStack item, ScrollApply.Plan plan) {
        ItemStack changed = item.clone();
        ItemState next = plan.next();
        ItemAccess.Edit edit = plan.scroll() == Scroll.TRANSMOG ? items.arrange(changed)
            : next == null ? ItemAccess.Edit.REFUSED : items.edit(changed, state -> next);
        return edit == ItemAccess.Edit.CHANGED ? changed : null;
    }
}
