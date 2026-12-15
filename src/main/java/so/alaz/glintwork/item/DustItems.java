package so.alaz.glintwork.item;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.Messages;

/** Makes dust and reads the dust an item is. Call it on a thread that may touch the items. */
public final class DustItems {

    private final DustData data;
    private final Messages messages;

    /**
     * @param data reads and writes the dust an item is
     * @param messages gives the name and lore of a dust
     */
    public DustItems(DustData data, Messages messages) {
        this.data = Objects.requireNonNull(data, "data");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    /** The material of a dust of {@code kind}. */
    public static Material material(Dust.Kind kind) {
        return switch (kind) {
            case SUCCESS -> Material.GLOWSTONE_DUST;
            case DESTROY -> Material.REDSTONE;
            case MYSTERY -> Material.BLAZE_POWDER;
            case FAILED -> Material.GUNPOWDER;
        };
    }

    /**
     * A new stack of {@code dust}. Its name and lore are {@code dust.<kind>.name} and {@code dust.<kind>.lore} of
     * the language file, with the percent of the dust. Two stacks of an equal dust are equal items.
     *
     * @param amount the size of the stack, 1 to 64
     */
    public ItemStack create(Dust dust, int amount) {
        ItemStack item = new ItemStack(material(dust.kind()), amount);
        item.editPersistentDataContainer(container -> data.write(container, dust));
        TagResolver[] tags = {Placeholder.unparsed("percent", Integer.toString(dust.percent()))};
        String key = "dust." + dust.kind().id();
        item.setData(DataComponentTypes.CUSTOM_NAME, messages.render((Locale) null, key + ".name", tags));
        item.lore(messages.lines(null, key + ".lore", tags));
        return item;
    }

    /** The dust {@code item} is, or empty. */
    public Optional<Dust> read(@Nullable ItemStack item) {
        return item == null || item.isEmpty() ? Optional.empty() : data.read(item.getPersistentDataContainer());
    }
}
