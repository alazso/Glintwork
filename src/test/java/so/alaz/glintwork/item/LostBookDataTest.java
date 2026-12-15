package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;

import io.papermc.paper.persistence.PersistentDataContainerView;
import java.util.Optional;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;

class LostBookDataTest {

    private static final NamespacedKey OTHER = new NamespacedKey("other", "lost");
    private static final ForeignFormat FOREIGN = new ForeignFormat() {
        @Override
        public Optional<String> lostBook(PersistentDataContainerView data) {
            return Optional.ofNullable(data.get(OTHER, PersistentDataType.STRING));
        }
    };

    private final LostBookData data = new LostBookData(FOREIGN);

    @Test
    void aWrittenLostBookReadsToItsCategory() {
        MemoryData item = new MemoryData();

        data.write(item, "rare");

        assertThat(data.read(item)).contains("rare");
        assertThat(item.snapshot()).containsOnlyKeys(LostBookData.LOST_BOOK);
    }

    @Test
    void anItemWithoutLostBookDataIsNoLostBook() {
        assertThat(data.read(new MemoryData())).isEmpty();
        assertThat(new LostBookData(ForeignFormat.NONE).read(new MemoryData())).isEmpty();
    }

    @Test
    void anItemWithoutGlintworkDataIsTheLostBookOfItsForeignData() {
        MemoryData item = new MemoryData();
        item.set(OTHER, PersistentDataType.STRING, "legendary");

        assertThat(data.read(item)).contains("legendary");
    }

    @Test
    void glintworkDataDecidesOverForeignData() {
        MemoryData item = new MemoryData();
        item.set(OTHER, PersistentDataType.STRING, "legendary");
        data.write(item, "common");

        assertThat(data.read(item)).contains("common");
    }

    @Test
    void lostBookDataThatIsNotWholeIsNoLostBook() {
        MemoryData text = new MemoryData();
        text.set(LostBookData.LOST_BOOK, PersistentDataType.STRING, "rare");
        MemoryData empty = new MemoryData();
        empty.set(LostBookData.LOST_BOOK, PersistentDataType.TAG_CONTAINER, new MemoryData());
        MemoryData named = new MemoryData();
        data.write(named, "Not An Id");

        assertThat(data.read(text)).isEmpty();
        assertThat(data.read(empty)).isEmpty();
        assertThat(data.read(named)).isEmpty();
    }
}
