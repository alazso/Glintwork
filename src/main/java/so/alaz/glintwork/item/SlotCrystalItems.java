package so.alaz.glintwork.item;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.Locale;
import java.util.Objects;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.Messages;

/**
 * Makes slot crystals, reads whether an item is one and changes the item a slot crystal is used on. Call it on a
 * thread that may touch the items.
 */
public final class SlotCrystalItems {

    /** The material of a slot crystal. */
    public static final Material MATERIAL = Material.PRISMARINE_CRYSTALS;

    private final SlotCrystalData data;
    private final ItemAccess items;
    private final Messages messages;

    /**
     * @param data reads and writes the slot crystal an item is
     * @param items reads and writes the state of the item a slot crystal is used on
     * @param messages gives the name and lore of a slot crystal
     */
    public SlotCrystalItems(SlotCrystalData data, ItemAccess items, Messages messages) {
        this.data = Objects.requireNonNull(data, "data");
        this.items = Objects.requireNonNull(items, "items");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    /**
     * A new stack of slot crystals. Its name and lore are {@code slot-crystal.name} and {@code slot-crystal.lore}
     * of the language file. Two stacks are equal items.
     *
     * @param amount the size of the stack, 1 to 64
     */
    public ItemStack create(int amount) {
        ItemStack item = new ItemStack(MATERIAL, amount);
        item.editPersistentDataContainer(data::write);
        item.setData(DataComponentTypes.CUSTOM_NAME, messages.render((Locale) null, "slot-crystal.name"));
        item.lore(messages.lines(null, "slot-crystal.lore"));
        item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        return item;
    }

    /** Whether {@code item} is a slot crystal. */
    public boolean is(@Nullable ItemStack item) {
        return item != null && !item.isEmpty() && data.read(item.getPersistentDataContainer());
    }

    /** What Glintwork keeps on {@code item}, or {@code null} when the item holds data of a newer schema. */
    public @Nullable ItemState state(ItemStack item) {
        ItemView view = items.view(item);
        return view.writable() ? view.state() : null;
    }

    /**
     * A copy of {@code item} with the state {@code next}, or {@code null} when the copy could not be changed. The
     * lore and the foreign form follow the new state.
     */
    public @Nullable ItemStack change(ItemStack item, ItemState next) {
        ItemStack changed = item.clone();
        return items.edit(changed, state -> next) == ItemAccess.Edit.CHANGED ? changed : null;
    }
}
