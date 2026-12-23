package so.alaz.glintwork.item;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.Objects;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * The reader and writer of the protection crystal an item is. The data is the byte
 * {@code glintwork:protection_crystal}, which is 1 on every protection crystal. The protection a crystal gives an
 * item is part of the item state: see {@link ItemState#crystal}.
 *
 * <p>An item without that key is a protection crystal when its foreign data says so. A write stores no foreign
 * form.
 */
public final class ProtectionCrystalData {

    /** The key of the data that makes an item a protection crystal in Glintwork's own format. */
    public static final NamespacedKey PROTECTION_CRYSTAL =
        new NamespacedKey(ItemData.NAMESPACE, "protection_crystal");

    private final ForeignFormat foreign;

    /** @param foreign the format of another plugin to read */
    public ProtectionCrystalData(ForeignFormat foreign) {
        this.foreign = Objects.requireNonNull(foreign, "foreign");
    }

    /** Whether the item is a protection crystal. Protection crystal data that is not the byte 1 is none. */
    public boolean read(PersistentDataContainerView data) {
        if (!data.has(PROTECTION_CRYSTAL)) {
            return foreign.protectionCrystal(data);
        }
        return data.has(PROTECTION_CRYSTAL, PersistentDataType.BYTE)
            && data.get(PROTECTION_CRYSTAL, PersistentDataType.BYTE) == 1;
    }

    /** Makes the item a protection crystal. */
    public void write(PersistentDataContainer data) {
        data.set(PROTECTION_CRYSTAL, PersistentDataType.BYTE, (byte) 1);
    }
}
