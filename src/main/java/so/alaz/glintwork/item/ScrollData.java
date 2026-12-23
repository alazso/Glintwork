package so.alaz.glintwork.item;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.Objects;
import java.util.Optional;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * The reader and writer of the scroll an item is. The data is the text {@code glintwork:scroll}, one of
 * {@code white}, {@code black} and {@code transmog}. Every scroll of one kind holds the same data.
 *
 * <p>An item without that key is the scroll its foreign data holds. A write stores no foreign form.
 */
public final class ScrollData {

    /** The key of the data that makes an item the scroll it is in Glintwork's own format. */
    public static final NamespacedKey SCROLL = new NamespacedKey(ItemData.NAMESPACE, "scroll");

    private final ForeignFormat foreign;

    /** @param foreign the format of another plugin to read */
    public ScrollData(ForeignFormat foreign) {
        this.foreign = Objects.requireNonNull(foreign, "foreign");
    }

    /** The scroll the item is, or empty for an item that is no scroll or whose scroll data is not one. */
    public Optional<Scroll> read(PersistentDataContainerView data) {
        if (!data.has(SCROLL)) {
            return foreign.scroll(data);
        }
        return data.has(SCROLL, PersistentDataType.STRING) ? Scroll.of(data.get(SCROLL, PersistentDataType.STRING))
            : Optional.empty();
    }

    /** Makes the item the scroll {@code scroll}. */
    public void write(PersistentDataContainer data, Scroll scroll) {
        data.set(SCROLL, PersistentDataType.STRING, scroll.id());
    }
}
