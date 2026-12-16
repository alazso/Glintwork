package so.alaz.glintwork.item;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.Messages;

/** Makes bottles of experience and reads the points a bottle holds. Call it on a thread that may touch the items. */
public final class XpBottleItems {

    /** The material of a bottle. */
    public static final Material MATERIAL = Material.EXPERIENCE_BOTTLE;

    private final XpBottleData data;
    private final Messages messages;

    /**
     * @param data reads and writes the points of a bottle
     * @param messages gives the name and lore of a bottle
     */
    public XpBottleItems(XpBottleData data, Messages messages) {
        this.data = Objects.requireNonNull(data, "data");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    /**
     * A new stack of bottles of {@code points} each. Its name and lore are {@code xp-bottle.name} and
     * {@code xp-bottle.lore} of the language file, with the points. Two stacks of an equal number of points are
     * equal items, so they stack.
     *
     * @param points the experience points of one bottle, 1 or more
     * @param amount the size of the stack, 1 to 64
     */
    public ItemStack create(int points, int amount) {
        ItemStack item = new ItemStack(MATERIAL, amount);
        item.editPersistentDataContainer(container -> data.write(container, points));
        TagResolver[] tags = {Placeholder.unparsed("points", Integer.toString(points))};
        item.setData(DataComponentTypes.CUSTOM_NAME, messages.render((Locale) null, "xp-bottle.name", tags));
        item.lore(messages.lines(null, "xp-bottle.lore", tags));
        return item;
    }

    /** The points {@code item} is a bottle of, or empty. */
    public Optional<Integer> read(@Nullable ItemStack item) {
        if (item == null || item.isEmpty()) {
            return Optional.empty();
        }
        OptionalInt points = data.read(item.getPersistentDataContainer());
        return points.isPresent() ? Optional.of(points.getAsInt()) : Optional.empty();
    }
}
