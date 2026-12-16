package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.Arrays;
import java.util.stream.Stream;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;

class ProtectionCrystalDataTest {

    private static final NamespacedKey OTHER = new NamespacedKey("other", "crystal");
    private static final ForeignFormat FOREIGN = new ForeignFormat() {
        @Override
        public boolean protectionCrystal(PersistentDataContainerView data) {
            return data.has(OTHER);
        }
    };

    private final ProtectionCrystalData data = new ProtectionCrystalData(FOREIGN);

    @Test
    void aCrystalIsAnEchoShardWhichNoOtherGlintworkItemIsMadeOf() {
        Stream<Material> others = Stream.of(Stream.of(Material.BOOK, ScramblerItems.MATERIAL,
                Material.PRISMARINE_CRYSTALS), Arrays.stream(Dust.Kind.values()).map(DustItems::material),
            Arrays.stream(Scroll.values()).map(ScrollItems::material)).flatMap(stream -> stream);

        assertThat(ProtectionCrystalItems.MATERIAL).isEqualTo(Material.ECHO_SHARD);
        assertThat(others).doesNotContain(ProtectionCrystalItems.MATERIAL);
    }

    @Test
    void aWrittenCrystalReadsAsOneAndEveryCrystalHoldsTheSameData() {
        MemoryData first = new MemoryData();
        MemoryData second = new MemoryData();

        data.write(first);
        data.write(second);

        assertThat(data.read(first)).isTrue();
        assertThat(first.snapshot()).containsOnlyKeys(ProtectionCrystalData.PROTECTION_CRYSTAL)
            .isEqualTo(second.snapshot());
    }

    @Test
    void theTokenKeyIsNotTheKeyOfTheProtectionItGives() {
        MemoryData crystal = new MemoryData();
        data.write(crystal);

        assertThat(ProtectionCrystalData.PROTECTION_CRYSTAL).isNotEqualTo(ItemData.CRYSTAL);
        assertThat(new ItemData(ForeignFormat.NONE).read(crystal)).isEqualTo(ItemView.NONE);
    }

    @Test
    void anItemWithoutGlintworkCrystalDataIsACrystalWhenItsForeignDataSaysSo() {
        MemoryData foreign = new MemoryData();
        foreign.set(OTHER, PersistentDataType.BYTE, (byte) 1);

        assertThat(data.read(foreign)).isTrue();
        assertThat(data.read(new MemoryData())).isFalse();
        assertThat(new ProtectionCrystalData(ForeignFormat.NONE).read(foreign)).isFalse();
        assertThat(ForeignFormat.NONE.protectionCrystal(foreign)).isFalse();
    }

    @Test
    void crystalDataThatIsNotTheByteOneIsNone() {
        MemoryData zero = new MemoryData();
        zero.set(ProtectionCrystalData.PROTECTION_CRYSTAL, PersistentDataType.BYTE, (byte) 0);
        zero.set(OTHER, PersistentDataType.BYTE, (byte) 1);
        MemoryData text = new MemoryData();
        text.set(ProtectionCrystalData.PROTECTION_CRYSTAL, PersistentDataType.STRING, "yes");

        assertThat(data.read(zero)).isFalse();
        assertThat(data.read(text)).isFalse();
    }
}
