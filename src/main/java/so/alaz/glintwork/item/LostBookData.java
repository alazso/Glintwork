package so.alaz.glintwork.item;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.Objects;
import java.util.Optional;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import so.alaz.glintwork.engine.Ids;

/**
 * The reader and writer of the lost book an item is. The data is the container {@code glintwork:lost_book} with
 * {@code category}, the id of the category the book is drawn from.
 *
 * <p>An item without that container is the lost book its foreign data holds. A write stores no foreign form.
 */
public final class LostBookData {

    /** The key of the data that makes an item the lost book it is in Glintwork's own format. */
    public static final NamespacedKey LOST_BOOK = new NamespacedKey(ItemData.NAMESPACE, "lost_book");
    private static final NamespacedKey CATEGORY = new NamespacedKey(ItemData.NAMESPACE, "category");

    private final ForeignFormat foreign;

    /** @param foreign the format of another plugin to read */
    public LostBookData(ForeignFormat foreign) {
        this.foreign = Objects.requireNonNull(foreign, "foreign");
    }

    /**
     * The category of the lost book the item is, or empty for an item that is no lost book or whose lost book data
     * is not whole. The category need not be one in effect.
     */
    public Optional<String> read(PersistentDataContainerView data) {
        if (!data.has(LOST_BOOK)) {
            return foreign.lostBook(data);
        }
        PersistentDataContainer stored = data.has(LOST_BOOK, PersistentDataType.TAG_CONTAINER)
            ? data.get(LOST_BOOK, PersistentDataType.TAG_CONTAINER) : null;
        String category = stored != null && stored.has(CATEGORY, PersistentDataType.STRING)
            ? stored.get(CATEGORY, PersistentDataType.STRING) : null;
        return category != null && Ids.valid(category) ? Optional.of(category) : Optional.empty();
    }

    /** Makes the item a lost book of {@code category}. */
    public void write(PersistentDataContainer data, String category) {
        PersistentDataContainer stored = data.getAdapterContext().newPersistentDataContainer();
        stored.set(CATEGORY, PersistentDataType.STRING, category);
        data.set(LOST_BOOK, PersistentDataType.TAG_CONTAINER, stored);
    }
}
