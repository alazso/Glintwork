package so.alaz.glintwork.item;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.Locale;
import java.util.Objects;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.Messages;

/** Makes scramblers and reads whether an item is one. Call it on a thread that may touch the items. */
public final class ScramblerItems {

    /** The material of a scrambler. */
    public static final Material MATERIAL = Material.SUNFLOWER;

    private final ScramblerData data;
    private final ItemAccess items;
    private final Messages messages;

    /**
     * @param data reads and writes the scrambler an item is
     * @param items reads the state of the item a scrambler is clicked on
     * @param messages gives the name and lore of a scrambler
     */
    public ScramblerItems(ScramblerData data, ItemAccess items, Messages messages) {
        this.data = Objects.requireNonNull(data, "data");
        this.items = Objects.requireNonNull(items, "items");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    /**
     * A new stack of scramblers. Its name and lore are {@code scrambler.name} and {@code scrambler.lore} of the
     * language file. Two stacks are equal items.
     *
     * @param amount the size of the stack, 1 to 64
     */
    public ItemStack create(int amount) {
        ItemStack item = new ItemStack(MATERIAL, amount);
        item.editPersistentDataContainer(data::write);
        item.setData(DataComponentTypes.CUSTOM_NAME, messages.render((Locale) null, "scrambler.name"));
        item.lore(messages.lines(null, "scrambler.lore"));
        item.setData(DataComponentTypes.ENCHANTMENT_GLINT_OVERRIDE, true);
        return item;
    }

    /** Whether {@code item} is a scrambler. */
    public boolean is(@Nullable ItemStack item) {
        return item != null && !item.isEmpty() && data.read(item.getPersistentDataContainer());
    }

    /** Whether {@code item} has a Glintwork enchantment or a protection. The item is not changed. */
    public boolean marked(ItemStack item) {
        ItemState state = items.view(item).state();
        return !state.enchants().isEmpty() || state.whiteScroll() || state.crystal();
    }
}
