package so.alaz.glintwork.item;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.Optional;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import so.alaz.glintwork.engine.Ids;

/**
 * The reader and writer of the book an item is. The data is the container {@code glintwork:book} with
 * {@code enchant}, {@code level}, {@code success} and {@code destroy}.
 */
public final class BookData {

    static final NamespacedKey BOOK = new NamespacedKey(ItemData.NAMESPACE, "book");
    private static final NamespacedKey ENCHANT = new NamespacedKey(ItemData.NAMESPACE, "enchant");
    private static final NamespacedKey LEVEL = new NamespacedKey(ItemData.NAMESPACE, "level");
    private static final NamespacedKey SUCCESS = new NamespacedKey(ItemData.NAMESPACE, "success");
    private static final NamespacedKey DESTROY = new NamespacedKey(ItemData.NAMESPACE, "destroy");

    private BookData() {
    }

    /** The book the item is, or empty for an item that is no book or whose book data is not whole. */
    public static Optional<Book> read(PersistentDataContainerView data) {
        PersistentDataContainer stored = data.has(BOOK, PersistentDataType.TAG_CONTAINER)
            ? data.get(BOOK, PersistentDataType.TAG_CONTAINER) : null;
        if (stored == null) {
            return Optional.empty();
        }
        String id = stored.has(ENCHANT, PersistentDataType.STRING) ? stored.get(ENCHANT, PersistentDataType.STRING)
            : null;
        Integer level = whole(stored, LEVEL);
        Integer success = whole(stored, SUCCESS);
        Integer destroy = whole(stored, DESTROY);
        if (id == null || !Ids.valid(id) || level == null || success == null || destroy == null || level < 1
            || success < 0 || success > 100 || destroy < 0 || destroy > 100) {
            return Optional.empty();
        }
        return Optional.of(new Book(id, level, success, destroy));
    }

    /** Makes the item the book {@code book}. */
    public static void write(PersistentDataContainer data, Book book) {
        PersistentDataContainer stored = data.getAdapterContext().newPersistentDataContainer();
        stored.set(ENCHANT, PersistentDataType.STRING, book.enchantment());
        stored.set(LEVEL, PersistentDataType.INTEGER, book.level());
        stored.set(SUCCESS, PersistentDataType.INTEGER, book.success());
        stored.set(DESTROY, PersistentDataType.INTEGER, book.destroy());
        data.set(BOOK, PersistentDataType.TAG_CONTAINER, stored);
    }

    private static Integer whole(PersistentDataContainer stored, NamespacedKey key) {
        return stored.has(key, PersistentDataType.INTEGER) ? stored.get(key, PersistentDataType.INTEGER) : null;
    }
}
