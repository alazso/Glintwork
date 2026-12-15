package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.Optional;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;

class ScrollDataTest {

    private static final NamespacedKey OTHER = new NamespacedKey("other", "scroll");
    private static final ForeignFormat FOREIGN = new ForeignFormat() {
        @Override
        public Optional<Scroll> scroll(PersistentDataContainerView data) {
            return data.has(OTHER) ? Optional.of(Scroll.BLACK) : Optional.empty();
        }
    };

    private final ScrollData data = new ScrollData(FOREIGN);

    @Test
    void aWrittenScrollReadsToItsKindAndEveryScrollOfAKindHoldsTheSameData() {
        for (Scroll scroll : Scroll.values()) {
            MemoryData first = new MemoryData();
            MemoryData second = new MemoryData();

            data.write(first, scroll);
            data.write(second, scroll);

            assertThat(data.read(first)).contains(scroll);
            assertThat(first.snapshot()).containsOnlyKeys(ScrollData.SCROLL).isEqualTo(second.snapshot());
        }
    }

    @Test
    void theIdOfAScrollIsItsNameInLowerCase() {
        assertThat(Scroll.WHITE.id()).isEqualTo("white");
        assertThat(Scroll.of("transmog")).contains(Scroll.TRANSMOG);
        assertThat(Scroll.of("TRANSMOG")).isEmpty();
        assertThat(Scroll.of("grey")).isEmpty();
    }

    @Test
    void anItemWithoutGlintworkScrollDataIsTheScrollItsForeignDataHolds() {
        MemoryData foreign = new MemoryData();
        foreign.set(OTHER, PersistentDataType.STRING, "x");

        assertThat(data.read(foreign)).contains(Scroll.BLACK);
        assertThat(data.read(new MemoryData())).isEmpty();
    }

    @Test
    void scrollDataThatIsNoScrollIsNone() {
        MemoryData unknown = new MemoryData();
        unknown.set(ScrollData.SCROLL, PersistentDataType.STRING, "grey");
        unknown.set(OTHER, PersistentDataType.STRING, "x");
        MemoryData number = new MemoryData();
        number.set(ScrollData.SCROLL, PersistentDataType.INTEGER, 1);

        assertThat(data.read(unknown)).isEmpty();
        assertThat(data.read(number)).isEmpty();
        assertThat(new ScrollData(ForeignFormat.NONE).read(new MemoryData())).isEmpty();
    }
}
