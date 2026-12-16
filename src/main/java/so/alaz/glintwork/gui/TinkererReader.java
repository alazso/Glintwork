package so.alaz.glintwork.gui;

import io.papermc.paper.datacomponent.DataComponentTypes;
import io.papermc.paper.datacomponent.item.ItemEnchantments;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.enchanter.TinkererPayout;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.ItemAccess;
import so.alaz.glintwork.item.ItemView;

/**
 * Reads a stack as the tinkerer sees it: a book with its enchantment, a token, an item of a newer Glintwork, or an
 * item with its Glintwork enchantments and its vanilla enchantments, stored ones included, by key.
 */
public final class TinkererReader implements Function<ItemStack, TinkererPayout.Item> {

    private final Function<@Nullable ItemStack, Optional<Book>> books;
    private final Predicate<@Nullable ItemStack> token;
    private final ItemAccess items;

    /**
     * @param books reads the book an item is
     * @param token whether an item is a book or another token
     * @param items reads the Glintwork state of an item
     */
    public TinkererReader(Function<@Nullable ItemStack, Optional<Book>> books, Predicate<@Nullable ItemStack> token,
                          ItemAccess items) {
        this.books = books;
        this.token = token;
        this.items = items;
    }

    @Override
    public TinkererPayout.Item apply(ItemStack item) {
        Optional<Book> book = books.apply(item);
        if (book.isPresent()) {
            return new TinkererPayout.Item(TinkererPayout.Kind.BOOK,
                Map.of(book.get().enchantment(), book.get().level()), item.getAmount());
        }
        if (token.test(item)) {
            return new TinkererPayout.Item(TinkererPayout.Kind.TOKEN, Map.of(), item.getAmount());
        }
        ItemView view = items.view(item);
        if (view.source() == ItemView.Source.NEWER) {
            return new TinkererPayout.Item(TinkererPayout.Kind.NEWER, Map.of(), item.getAmount());
        }
        Map<String, Integer> enchantments = new LinkedHashMap<>(view.state().enchants());
        item.getEnchantments().forEach((enchantment, level) -> add(enchantments, enchantment, level));
        ItemEnchantments stored = item.getData(DataComponentTypes.STORED_ENCHANTMENTS);
        if (stored != null) {
            stored.enchantments().forEach((enchantment, level) -> add(enchantments, enchantment, level));
        }
        return new TinkererPayout.Item(TinkererPayout.Kind.ITEM, enchantments, item.getAmount());
    }

    private static void add(Map<String, Integer> enchantments, Enchantment enchantment, int level) {
        if (level > 0) {
            enchantments.merge(enchantment.getKey().asString(), level, Math::max);
        }
    }
}
