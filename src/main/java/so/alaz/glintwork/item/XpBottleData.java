package so.alaz.glintwork.item;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.Objects;
import java.util.OptionalInt;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * The reader and writer of the bottle of experience an item is. The data is the whole number
 * {@code glintwork:experience}, the experience points the bottle holds, above zero.
 *
 * <p>An item without that key is the bottle its foreign data holds. A write stores no foreign form.
 */
public final class XpBottleData {

    /** The key of the data that makes an item the bottle of experience it is in Glintwork's own format. */
    public static final NamespacedKey EXPERIENCE = new NamespacedKey(ItemData.NAMESPACE, "experience");

    private final ForeignFormat foreign;

    /** @param foreign the format of another plugin to read */
    public XpBottleData(ForeignFormat foreign) {
        this.foreign = Objects.requireNonNull(foreign, "foreign");
    }

    /**
     * The points the item is a bottle of, or empty for an item that is no bottle. Bottle data that is not a whole
     * number above zero is none.
     */
    public OptionalInt read(PersistentDataContainerView data) {
        if (!data.has(EXPERIENCE)) {
            return foreign.experience(data);
        }
        Integer points = data.has(EXPERIENCE, PersistentDataType.INTEGER)
            ? data.get(EXPERIENCE, PersistentDataType.INTEGER) : null;
        return points == null || points < 1 ? OptionalInt.empty() : OptionalInt.of(points);
    }

    /**
     * Makes the item a bottle of {@code points}.
     *
     * @throws IllegalArgumentException when the points are not above zero
     */
    public void write(PersistentDataContainer data, int points) {
        if (points < 1) {
            throw new IllegalArgumentException("a bottle holds 1 point or more, not " + points);
        }
        data.set(EXPERIENCE, PersistentDataType.INTEGER, points);
    }
}
