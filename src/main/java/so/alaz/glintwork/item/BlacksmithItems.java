package so.alaz.glintwork.item;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.function.Predicate;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.ServerMaterials;
import so.alaz.glintwork.enchanter.BlacksmithPlan;

/** Reads items as the blacksmith sees them and makes its results and display copies. Needs a running server. */
public final class BlacksmithItems {

    private final ItemAccess items;
    private final BookItems books;
    private final Predicate<@Nullable ItemStack> token;

    /**
     * @param items reads and writes the stored enchantments
     * @param books reads and rewrites enchantment books
     * @param token whether an item is a book, dust, lost book, scroll, scrambler, crystal, bottle or other token
     */
    public BlacksmithItems(ItemAccess items, BookItems books, Predicate<@Nullable ItemStack> token) {
        this.items = Objects.requireNonNull(items, "items");
        this.books = Objects.requireNonNull(books, "books");
        this.token = Objects.requireNonNull(token, "token");
    }

    /** {@code item} as the blacksmith reads it. The item is not changed. */
    public BlacksmithPlan.Piece piece(ItemStack item) {
        Optional<Book> book = books.read(item);
        ItemView view = items.view(item);
        return new BlacksmithPlan.Piece(book.orElse(null), book.isEmpty() && token.test(item), view.writable(),
            view.state(), ServerMaterials.id(item.getType()), item.getEnchantments().size(), item.getAmount(),
            item.hasData(DataComponentTypes.CUSTOM_NAME)
                && !item.getPersistentDataContainer().has(ItemData.SUFFIX_OWN));
    }

    /**
     * A new stack of one item that is {@code first} with the result of {@code plan}: the book of the plan, or the
     * state of the plan with its lore and glint. Every other part of the item, its durability included, is that of
     * {@code first}. The foreign data of the stack follows where Glintwork keeps it in step.
     *
     * @throws IllegalStateException when the plan does not combine or the state cannot be written, as while
     *     Glintwork stands by
     */
    public ItemStack result(ItemStack first, BlacksmithPlan plan) {
        Book book = plan.book();
        if (book != null) {
            ItemStack result = books.rewrite(first, book);
            result.setAmount(1);
            return result;
        }
        ItemState state = plan.state();
        if (state == null) {
            throw new IllegalStateException("the plan does not combine");
        }
        ItemStack result = first.clone();
        result.setAmount(1);
        ItemAccess.Edit edit = items.edit(result, held -> state);
        if (edit == ItemAccess.Edit.REFUSED) {
            throw new IllegalStateException("the result cannot be written");
        }
        return result;
    }

    /**
     * A new stack that looks like {@code item} and holds no data, so that it is none of the items it shows: it has
     * no persistent data and no content, as the items of a container, the loot table of a container, the stacks
     * of a bundle or the projectiles of a loaded crossbow.
     */
    public static ItemStack display(ItemStack item) {
        ItemStack copy = item.clone();
        copy.editPersistentDataContainer(data -> List.copyOf(data.getKeys()).forEach(data::remove));
        copy.unsetData(DataComponentTypes.CONTAINER);
        copy.unsetData(DataComponentTypes.CONTAINER_LOOT);
        copy.unsetData(DataComponentTypes.BUNDLE_CONTENTS);
        copy.unsetData(DataComponentTypes.CHARGED_PROJECTILES);
        return copy;
    }
}
