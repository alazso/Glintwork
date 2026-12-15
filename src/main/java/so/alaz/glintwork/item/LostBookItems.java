package so.alaz.glintwork.item;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Supplier;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Category;
import so.alaz.taffy.platform.Messages;

/** Makes lost books and reads the category of one. Call it on a thread that may touch the items. */
public final class LostBookItems {

    private final LostBookData data;
    private final Supplier<Categories> categories;
    private final Messages messages;

    /**
     * @param data reads and writes the lost book an item is
     * @param categories the categories in effect
     * @param messages gives the name and lore of a lost book
     */
    public LostBookItems(LostBookData data, Supplier<Categories> categories, Messages messages) {
        this.data = Objects.requireNonNull(data, "data");
        this.categories = Objects.requireNonNull(categories, "categories");
        this.messages = Objects.requireNonNull(messages, "messages");
    }

    /**
     * A new stack of lost books of {@code category}. A category that is not in effect shows its id.
     *
     * @param amount the size of the stack, 1 to 64
     */
    public ItemStack create(String category, int amount) {
        ItemStack item = new ItemStack(Material.BOOK, amount);
        item.editPersistentDataContainer(container -> data.write(container, category));
        TagResolver[] tags = {Placeholder.component("category", name(category))};
        item.setData(DataComponentTypes.CUSTOM_NAME, messages.render((Locale) null, "lost-book.name", tags));
        item.lore(messages.lines(null, "lost-book.lore", tags));
        return item;
    }

    /** The category of the lost book {@code item} is, or empty. The category need not be one in effect. */
    public Optional<String> read(@Nullable ItemStack item) {
        return item == null || item.isEmpty() ? Optional.empty() : data.read(item.getPersistentDataContainer());
    }

    private Component name(String id) {
        Optional<Category> category = categories.get().find(id);
        if (category.isEmpty() || !messages.has(null, category.get().nameKey())) {
            return category.map(found -> Component.text(id, found.color())).orElseGet(() -> Component.text(id));
        }
        return messages.render((Locale) null, category.get().nameKey()).colorIfAbsent(category.get().color());
    }
}
