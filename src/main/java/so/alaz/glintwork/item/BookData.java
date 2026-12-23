package so.alaz.glintwork.item;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.Optional;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import so.alaz.glintwork.engine.Ids;

/**
 * The reader and writer of the book an item is. The data is the container {@code glintwork:book} with
 * {@code enchant}, {@code level}, {@code success}, {@code destroy} and {@code foreign}, the stamp of the foreign
 * book data written with it.
 *
 * <p>An item without that container is the book its foreign data holds. When the foreign book data changed
 * after Glintwork wrote the book, the foreign book is in effect.
 */
public final class BookData {

    /** The key of the data that makes an item the book it is in Glintwork's own format. */
    public static final NamespacedKey BOOK = new NamespacedKey(ItemData.NAMESPACE, "book");
    private static final NamespacedKey ENCHANT = new NamespacedKey(ItemData.NAMESPACE, "enchant");
    private static final NamespacedKey LEVEL = new NamespacedKey(ItemData.NAMESPACE, "level");
    private static final NamespacedKey SUCCESS = new NamespacedKey(ItemData.NAMESPACE, "success");
    private static final NamespacedKey DESTROY = new NamespacedKey(ItemData.NAMESPACE, "destroy");
    private static final NamespacedKey FOREIGN = new NamespacedKey(ItemData.NAMESPACE, "foreign");

    private final ForeignFormat foreign;

    /** @param foreign the format of another plugin to read and keep in step */
    public BookData(ForeignFormat foreign) {
        this.foreign = java.util.Objects.requireNonNull(foreign, "foreign");
    }

    /** The book the item is, or empty for an item that is no book or whose book data is not whole. */
    public Optional<Book> read(PersistentDataContainerView data) {
        if (!data.has(BOOK)) {
            return foreign.book(data);
        }
        PersistentDataContainer stored = data.has(BOOK, PersistentDataType.TAG_CONTAINER)
            ? data.get(BOOK, PersistentDataType.TAG_CONTAINER) : null;
        if (stored == null) {
            return Optional.empty();
        }
        Long stamp = stored.has(FOREIGN, PersistentDataType.LONG) ? stored.get(FOREIGN, PersistentDataType.LONG)
            : null;
        if (stamp != null && stamp != foreign.bookStamp(data)) {
            Optional<Book> changed = foreign.book(data);
            if (changed.isPresent()) {
                return changed;
            }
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

    /** Makes the item the book {@code book}, and brings the foreign book data in line with it. */
    public void write(PersistentDataContainer data, Book book) {
        PersistentDataContainer stored = data.getAdapterContext().newPersistentDataContainer();
        stored.set(ENCHANT, PersistentDataType.STRING, book.enchantment());
        stored.set(LEVEL, PersistentDataType.INTEGER, book.level());
        stored.set(SUCCESS, PersistentDataType.INTEGER, book.success());
        stored.set(DESTROY, PersistentDataType.INTEGER, book.destroy());
        if (foreign.mirrorBook(data, book)) {
            stored.set(FOREIGN, PersistentDataType.LONG, foreign.bookStamp(data));
        }
        data.set(BOOK, PersistentDataType.TAG_CONTAINER, stored);
    }

    private static Integer whole(PersistentDataContainer stored, NamespacedKey key) {
        return stored.has(key, PersistentDataType.INTEGER) ? stored.get(key, PersistentDataType.INTEGER) : null;
    }
}
