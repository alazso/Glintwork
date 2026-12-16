package so.alaz.glintwork.item;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.Locale;
import java.util.Objects;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.Messages;

/**
 * Makes protection crystals, reads whether an item is one and changes the protection of the item a crystal is
 * used on. Call it on a thread that may touch the items.
 */
public final class ProtectionCrystalItems {

    /** The material of a protection crystal. */
    public static final Material MATERIAL = Material.ECHO_SHARD;

    private final ProtectionCrystalData data;
    private final ItemAccess items;
    private final Messages messages;

    /**
     * @param data reads and writes the protection crystal an item is
     * @param items reads and writes the state of the item a crystal is used on
     * @param messages gives the name and lore of a crystal
     */
    public ProtectionCrystalItems(ProtectionCrystalData data, ItemAccess items, Messages messages) {
        this.data = Objects.requireNonNull(data, "data");
        this.items = Objects.requireNonNull(items, "items");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    /**
     * A new stack of protection crystals. Its name and lore are {@code protection-crystal.name} and
     * {@code protection-crystal.lore} of the language file. Two stacks are equal items.
     *
     * @param amount the size of the stack, 1 to 64
     */
    public ItemStack create(int amount) {
        ItemStack item = new ItemStack(MATERIAL, amount);
        item.editPersistentDataContainer(data::write);
        item.setData(DataComponentTypes.CUSTOM_NAME, messages.render((Locale) null, "protection-crystal.name"));
        item.lore(messages.lines(null, "protection-crystal.lore"));
        item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        return item;
    }

    /** Whether {@code item} is a protection crystal. */
    public boolean is(@Nullable ItemStack item) {
        return item != null && !item.isEmpty() && data.read(item.getPersistentDataContainer());
    }

    /** What Glintwork keeps on {@code item}, or {@code null} when the item holds data of a newer schema. */
    public @Nullable ItemState state(ItemStack item) {
        ItemView view = items.view(item);
        return view.writable() ? view.state() : null;
    }

    /** Whether a protection crystal protects {@code item}. The item is not changed. */
    public boolean kept(@Nullable ItemStack item) {
        return items.view(item).state().crystal();
    }

    /**
     * A copy of {@code item} with the state {@code next}, its lore in step. {@code null} when the copy could not be
     * changed.
     */
    public @Nullable ItemStack change(ItemStack item, ItemState next) {
        ItemStack changed = item.clone();
        return items.edit(changed, state -> next) == ItemAccess.Edit.CHANGED ? changed : null;
    }

    /**
     * {@code item} without its crystal protection, its lore in step, changed in place. An item that cannot be
     * changed is left as it is.
     *
     * @return {@code item}
     */
    public ItemStack clear(ItemStack item) {
        items.edit(item, state -> state.withCrystal(false));
        return item;
    }
}
