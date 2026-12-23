package so.alaz.glintwork.item;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.Objects;
import java.util.Optional;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * The reader and writer of the dust an item is. The data is the container {@code glintwork:dust} with
 * {@code kind}, one of {@code success}, {@code destroy}, {@code mystery} and {@code failed}, and {@code percent},
 * which a failed dust lacks. Every failed dust holds the same data.
 *
 * <p>An item without that container is the dust its foreign data holds. A write stores no foreign form.
 */
public final class DustData {

    /** The key of the data that makes an item the dust it is in Glintwork's own format. */
    public static final NamespacedKey DUST = new NamespacedKey(ItemData.NAMESPACE, "dust");
    private static final NamespacedKey KIND = new NamespacedKey(ItemData.NAMESPACE, "kind");
    private static final NamespacedKey PERCENT = new NamespacedKey(ItemData.NAMESPACE, "percent");

    private final ForeignFormat foreign;

    /** @param foreign the format of another plugin to read */
    public DustData(ForeignFormat foreign) {
        this.foreign = Objects.requireNonNull(foreign, "foreign");
    }

    /** The dust the item is, or empty for an item that is no dust or whose dust data is not whole. */
    public Optional<Dust> read(PersistentDataContainerView data) {
        if (!data.has(DUST)) {
            return foreign.dust(data);
        }
        PersistentDataContainer stored = data.has(DUST, PersistentDataType.TAG_CONTAINER)
            ? data.get(DUST, PersistentDataType.TAG_CONTAINER) : null;
        String id = stored != null && stored.has(KIND, PersistentDataType.STRING)
            ? stored.get(KIND, PersistentDataType.STRING) : null;
        Optional<Dust.Kind> kind = id == null ? Optional.empty() : Dust.Kind.of(id);
        if (kind.isEmpty()) {
            return Optional.empty();
        }
        Integer percent = stored.has(PERCENT, PersistentDataType.INTEGER)
            ? stored.get(PERCENT, PersistentDataType.INTEGER) : null;
        if (kind.get() == Dust.Kind.FAILED) {
            return percent == null ? Optional.of(Dust.FAILED) : Optional.empty();
        }
        return percent == null ? Optional.empty() : Dust.of(kind.get(), percent);
    }

    /** Makes the item the dust {@code dust}. */
    public void write(PersistentDataContainer data, Dust dust) {
        PersistentDataContainer stored = data.getAdapterContext().newPersistentDataContainer();
        stored.set(KIND, PersistentDataType.STRING, dust.kind().id());
        if (dust.kind() != Dust.Kind.FAILED) {
            stored.set(PERCENT, PersistentDataType.INTEGER, dust.percent());
        }
        data.set(DUST, PersistentDataType.TAG_CONTAINER, stored);
    }
}
