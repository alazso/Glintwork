package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.Optional;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;

class DustDataTest {

    private static final NamespacedKey OTHER = new NamespacedKey("other", "dust");
    private static final NamespacedKey KIND = new NamespacedKey(ItemData.NAMESPACE, "kind");
    private static final NamespacedKey PERCENT = new NamespacedKey(ItemData.NAMESPACE, "percent");
    private static final ForeignFormat FOREIGN = new ForeignFormat() {
        @Override
        public Optional<Dust> dust(PersistentDataContainerView data) {
            return Optional.ofNullable(data.get(OTHER, PersistentDataType.INTEGER))
                .map(percent -> new Dust(Dust.Kind.SUCCESS, percent));
        }
    };

    private final DustData data = new DustData(FOREIGN);

    private static MemoryData stored(String kind, Integer percent) {
        MemoryData inner = new MemoryData();
        if (kind != null) {
            inner.set(KIND, PersistentDataType.STRING, kind);
        }
        if (percent != null) {
            inner.set(PERCENT, PersistentDataType.INTEGER, percent);
        }
        MemoryData item = new MemoryData();
        item.set(DustData.DUST, PersistentDataType.TAG_CONTAINER, inner);
        return item;
    }

    @Test
    void aWrittenDustReadsToItsKindAndPercent() {
        for (Dust dust : new Dust[] {new Dust(Dust.Kind.SUCCESS, 25), new Dust(Dust.Kind.DESTROY, 1),
            new Dust(Dust.Kind.MYSTERY, 100), Dust.FAILED}) {
            MemoryData item = new MemoryData();

            data.write(item, dust);

            assertThat(data.read(item)).contains(dust);
            assertThat(item.snapshot()).containsOnlyKeys(DustData.DUST);
        }
    }

    @Test
    void everyFailedDustHoldsTheSameData() {
        MemoryData first = new MemoryData();
        MemoryData second = new MemoryData();

        data.write(first, Dust.FAILED);
        data.write(second, Dust.of(Dust.Kind.FAILED, 30).orElseThrow());

        assertThat(first.snapshot()).isEqualTo(second.snapshot());
        assertThat(first.get(DustData.DUST, PersistentDataType.TAG_CONTAINER).has(PERCENT)).isFalse();
    }

    @Test
    void anItemWithoutDustDataIsNoDust() {
        assertThat(data.read(new MemoryData())).isEmpty();
        assertThat(new DustData(ForeignFormat.NONE).read(new MemoryData())).isEmpty();
    }

    @Test
    void anItemWithoutGlintworkDataIsTheDustOfItsForeignData() {
        MemoryData item = new MemoryData();
        item.set(OTHER, PersistentDataType.INTEGER, 12);

        assertThat(data.read(item)).contains(new Dust(Dust.Kind.SUCCESS, 12));
    }

    @Test
    void glintworkDataDecidesOverForeignData() {
        MemoryData item = new MemoryData();
        item.set(OTHER, PersistentDataType.INTEGER, 12);
        data.write(item, new Dust(Dust.Kind.DESTROY, 4));

        assertThat(data.read(item)).contains(new Dust(Dust.Kind.DESTROY, 4));
    }

    @Test
    void dustDataThatIsNotWholeIsNoDust() {
        MemoryData text = new MemoryData();
        text.set(DustData.DUST, PersistentDataType.STRING, "success");

        assertThat(data.read(text)).isEmpty();
        assertThat(data.read(stored(null, 5))).isEmpty();
        assertThat(data.read(stored("shiny", 5))).isEmpty();
        assertThat(data.read(stored("success", null))).isEmpty();
        assertThat(data.read(stored("success", 0))).isEmpty();
        assertThat(data.read(stored("destroy", 101))).isEmpty();
        assertThat(data.read(stored("failed", 5))).isEmpty();
    }

    @Test
    void aDustHoldsAPercentItsKindAllows() {
        assertThat(Dust.of(Dust.Kind.SUCCESS, 1)).contains(new Dust(Dust.Kind.SUCCESS, 1));
        assertThat(Dust.of(Dust.Kind.MYSTERY, 100)).contains(new Dust(Dust.Kind.MYSTERY, 100));
        assertThat(Dust.of(Dust.Kind.DESTROY, 0)).isEmpty();
        assertThat(Dust.of(Dust.Kind.DESTROY, 101)).isEmpty();
        assertThat(Dust.of(Dust.Kind.FAILED, 50)).contains(Dust.FAILED);
        assertThatIllegalArgumentException().isThrownBy(() -> new Dust(Dust.Kind.FAILED, 1));
        assertThatIllegalArgumentException().isThrownBy(() -> new Dust(Dust.Kind.SUCCESS, 0));
        assertThatIllegalArgumentException().isThrownBy(() -> new Dust(Dust.Kind.MYSTERY, 101));
        assertThat(Dust.Kind.of("mystery")).contains(Dust.Kind.MYSTERY);
        assertThat(Dust.Kind.of("Mystery")).isEmpty();
        assertThat(Dust.Kind.FAILED.id()).isEqualTo("failed");
    }
}
