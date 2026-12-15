package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import io.papermc.paper.persistence.PersistentDataContainerView;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;

class ScramblerDataTest {

    private static final NamespacedKey OTHER = new NamespacedKey("other", "scrambler");
    private static final ForeignFormat FOREIGN = new ForeignFormat() {
        @Override
        public boolean scrambler(PersistentDataContainerView data) {
            return data.has(OTHER);
        }
    };

    private final ScramblerData data = new ScramblerData(FOREIGN);

    @Test
    void aWrittenScramblerReadsAsOneAndEveryScramblerHoldsTheSameData() {
        MemoryData first = new MemoryData();
        MemoryData second = new MemoryData();

        data.write(first);
        data.write(second);

        assertThat(data.read(first)).isTrue();
        assertThat(first.snapshot()).containsOnlyKeys(ScramblerData.SCRAMBLER).isEqualTo(second.snapshot());
    }

    @Test
    void anItemWithoutGlintworkScramblerDataIsAScramblerWhenItsForeignDataSaysSo() {
        MemoryData foreign = new MemoryData();
        foreign.set(OTHER, PersistentDataType.BYTE, (byte) 1);

        assertThat(data.read(foreign)).isTrue();
        assertThat(data.read(new MemoryData())).isFalse();
        assertThat(new ScramblerData(ForeignFormat.NONE).read(foreign)).isFalse();
    }

    @Test
    void scramblerDataThatIsNotTheByteOneIsNone() {
        MemoryData zero = new MemoryData();
        zero.set(ScramblerData.SCRAMBLER, PersistentDataType.BYTE, (byte) 0);
        zero.set(OTHER, PersistentDataType.BYTE, (byte) 1);
        MemoryData text = new MemoryData();
        text.set(ScramblerData.SCRAMBLER, PersistentDataType.STRING, "yes");

        assertThat(data.read(zero)).isFalse();
        assertThat(data.read(text)).isFalse();
    }
}
