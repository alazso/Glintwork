package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.OptionalInt;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;

class XpBottleDataTest {

    private static final NamespacedKey OTHER = new NamespacedKey("other", "experience");
    private static final ForeignFormat FOREIGN = new ForeignFormat() {
        @Override
        public OptionalInt experience(PersistentDataContainerView data) {
            return data.has(OTHER, PersistentDataType.INTEGER)
                ? OptionalInt.of(data.get(OTHER, PersistentDataType.INTEGER)) : OptionalInt.empty();
        }
    };

    private final XpBottleData data = new XpBottleData(FOREIGN);

    @Test
    void aWrittenBottleReadsAsItsPointsAndBottlesOfTheSameAmountHoldTheSameData() {
        MemoryData first = new MemoryData();
        MemoryData second = new MemoryData();

        data.write(first, 250);
        data.write(second, 250);

        assertThat(data.read(first)).hasValue(250);
        assertThat(first.snapshot()).containsOnlyKeys(XpBottleData.EXPERIENCE).isEqualTo(second.snapshot());
        assertThatIllegalArgumentException().isThrownBy(() -> data.write(new MemoryData(), 0));
    }

    @Test
    void anItemWithoutGlintworkBottleDataIsTheBottleItsForeignDataHolds() {
        MemoryData foreign = new MemoryData();
        foreign.set(OTHER, PersistentDataType.INTEGER, 40);

        assertThat(data.read(foreign)).hasValue(40);
        assertThat(data.read(new MemoryData())).isEmpty();
        assertThat(new XpBottleData(ForeignFormat.NONE).read(foreign)).isEmpty();
    }

    @Test
    void bottleDataThatIsNotAWholeNumberAboveZeroIsNone() {
        MemoryData zero = new MemoryData();
        zero.set(XpBottleData.EXPERIENCE, PersistentDataType.INTEGER, 0);
        zero.set(OTHER, PersistentDataType.INTEGER, 40);
        MemoryData text = new MemoryData();
        text.set(XpBottleData.EXPERIENCE, PersistentDataType.STRING, "100");

        assertThat(data.read(zero)).isEmpty();
        assertThat(data.read(text)).isEmpty();
    }
}
