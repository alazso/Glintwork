package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import io.papermc.paper.persistence.PersistentDataContainerView;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;

class SlotCrystalDataTest {

    private static final NamespacedKey OTHER = new NamespacedKey("other", "slot_crystal");
    private static final ForeignFormat FOREIGN = new ForeignFormat() {
        @Override
        public boolean slotCrystal(PersistentDataContainerView data) {
            return data.has(OTHER);
        }
    };

    private final SlotCrystalData data = new SlotCrystalData(FOREIGN);

    @Test
    void aWrittenSlotCrystalReadsAsOneAndEverySlotCrystalHoldsTheSameData() {
        MemoryData first = new MemoryData();
        MemoryData second = new MemoryData();

        data.write(first);
        data.write(second);

        assertThat(data.read(first)).isTrue();
        assertThat(first.snapshot()).containsOnlyKeys(SlotCrystalData.SLOT_CRYSTAL).isEqualTo(second.snapshot());
    }

    @Test
    void anItemWithoutGlintworkSlotCrystalDataIsASlotCrystalWhenItsForeignDataSaysSo() {
        MemoryData foreign = new MemoryData();
        foreign.set(OTHER, PersistentDataType.STRING, "");

        assertThat(data.read(foreign)).isTrue();
        assertThat(data.read(new MemoryData())).isFalse();
        assertThat(new SlotCrystalData(ForeignFormat.NONE).read(foreign)).isFalse();
        assertThat(ForeignFormat.NONE.slotCrystal(foreign)).isFalse();
    }

    @Test
    void slotCrystalDataThatIsNotTheByteOneIsNone() {
        MemoryData zero = new MemoryData();
        zero.set(SlotCrystalData.SLOT_CRYSTAL, PersistentDataType.BYTE, (byte) 0);
        zero.set(OTHER, PersistentDataType.STRING, "");
        MemoryData text = new MemoryData();
        text.set(SlotCrystalData.SLOT_CRYSTAL, PersistentDataType.STRING, "yes");

        assertThat(data.read(zero)).isFalse();
        assertThat(data.read(text)).isFalse();
    }
}
