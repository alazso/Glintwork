package so.alaz.glintwork.item;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.Objects;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * The reader and writer of the scrambler an item is. The data is the byte {@code glintwork:scrambler}, which is
 * 1 on every scrambler.
 *
 * <p>An item without that key is a scrambler when its foreign data says so. A write stores no foreign form.
 */
public final class ScramblerData {

    /** The key of the data that makes an item a scrambler in Glintwork's own format. */
    public static final NamespacedKey SCRAMBLER = new NamespacedKey(ItemData.NAMESPACE, "scrambler");

    private final ForeignFormat foreign;

    /** @param foreign the format of another plugin to read */
    public ScramblerData(ForeignFormat foreign) {
        this.foreign = Objects.requireNonNull(foreign, "foreign");
    }

    /** Whether the item is a scrambler. Scrambler data that is not the byte 1 is none. */
    public boolean read(PersistentDataContainerView data) {
        if (!data.has(SCRAMBLER)) {
            return foreign.scrambler(data);
        }
        return data.has(SCRAMBLER, PersistentDataType.BYTE) && data.get(SCRAMBLER, PersistentDataType.BYTE) == 1;
    }

    /** Makes the item a scrambler. */
    public void write(PersistentDataContainer data) {
        data.set(SCRAMBLER, PersistentDataType.BYTE, (byte) 1);
    }
}
