package so.alaz.glintwork.item;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.Objects;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

/**
 * The reader and writer of the slot crystal an item is. The data is the byte {@code glintwork:slot_crystal}, which
 * is 1 on every slot crystal.
 *
 * <p>An item without that key is a slot crystal when its foreign data says so. A write stores no foreign form.
 */
public final class SlotCrystalData {

    /** The key of the data that makes an item a slot crystal in Glintwork's own format. */
    public static final NamespacedKey SLOT_CRYSTAL = new NamespacedKey(ItemData.NAMESPACE, "slot_crystal");

    private final ForeignFormat foreign;

    /** @param foreign the format of another plugin to read */
    public SlotCrystalData(ForeignFormat foreign) {
        this.foreign = Objects.requireNonNull(foreign, "foreign");
    }

    /** Whether the item is a slot crystal. Slot crystal data that is not the byte 1 is none. */
    public boolean read(PersistentDataContainerView data) {
        if (!data.has(SLOT_CRYSTAL)) {
            return foreign.slotCrystal(data);
        }
        return data.has(SLOT_CRYSTAL, PersistentDataType.BYTE) && data.get(SLOT_CRYSTAL, PersistentDataType.BYTE) == 1;
    }

    /** Makes the item a slot crystal. */
    public void write(PersistentDataContainer data) {
        data.set(SLOT_CRYSTAL, PersistentDataType.BYTE, (byte) 1);
    }
}
