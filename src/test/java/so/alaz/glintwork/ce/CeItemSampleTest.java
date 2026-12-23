package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.BookData;
import so.alaz.glintwork.item.ItemData;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.MemoryData;

class CeItemSampleTest {

    private final CeItemFormat format = new CeItemFormat(CeAliases.load(), () -> true, CeLore.of(CeAliases.load()));

    private final ItemData items = new ItemData(format);

    private static MemoryData text(NamespacedKey key, String value) {
        MemoryData data = new MemoryData();
        data.set(key, PersistentDataType.STRING, value);
        return data;
    }

    private static MemoryData flag(NamespacedKey key) {
        MemoryData data = new MemoryData();
        data.set(key, PersistentDataType.BYTE, (byte) 1);
        return data;
    }

    @Test
    void anItemWithCrazyEnchantmentsStateIsEnchanted() {
        MemoryData slots = new MemoryData();
        slots.set(CeItemFormat.SLOTS, PersistentDataType.INTEGER, 1);

        assertThat(CeItemSample.kind(format, items, text(CeItemFormat.ENCHANTS, "{\"enchants\":{\"Viper\":3}}")))
            .isEqualTo(CeItemSample.Kind.ENCHANTED);
        assertThat(CeItemSample.kind(format, items, slots)).isEqualTo(CeItemSample.Kind.ENCHANTED);
        assertThat(CeItemSample.kind(format, items, flag(CeItemFormat.WHITE_SCROLL)))
            .isEqualTo(CeItemSample.Kind.ENCHANTED);
        assertThat(CeItemSample.kind(format, items, flag(CeItemFormat.CRYSTAL))).isEqualTo(CeItemSample.Kind.ENCHANTED);
    }

    @Test
    void aBookADustAScrollACrystalAScramblerAndABottleAreTokens() {
        List<MemoryData> tokens = List.of(
            text(CeItemFormat.BOOK, "{\"name\":\"Viper\",\"level\":3,\"success\":90,\"destroy\":10}"),
            text(CeItemFormat.DUST, "{\"name\":\"SuccessDust\",\"chance\":25,\"min\":2,\"max\":30}"),
            text(CeItemFormat.SCROLL, "BlackScroll"), text(CeItemFormat.LOST_BOOK, "Common"),
            flag(CeItemFormat.SCRAMBLER), flag(CeItemFormat.PROTECTION_CRYSTAL), flag(CeItemFormat.SLOT_CRYSTAL),
            text(CeItemFormat.EXPERIENCE, "100"));

        assertThat(tokens).allSatisfy(token ->
            assertThat(CeItemSample.kind(format, items, token)).isEqualTo(CeItemSample.Kind.TOKEN));
    }

    @Test
    void anItemOfGlintworkOnlyOrWithoutDataIsNone() {
        assertThat(CeItemSample.kind(format, items, new MemoryData())).isEqualTo(CeItemSample.Kind.NONE);
        assertThat(CeItemSample.kind(format, items, text(new NamespacedKey("glintwork", "enchantments"), "viper:3")))
            .isEqualTo(CeItemSample.Kind.NONE);
    }

    @Test
    void anItemGlintworkWroteWithTheMirroredDataIsNone() {
        MemoryData sword = new MemoryData();
        items.write(sword, new ItemState(Map.of("viper", 3), 0, false, false));
        MemoryData book = new MemoryData();
        new BookData(format).write(book, new Book("viper", 3, 90, 10));

        assertThat(format.present(sword)).isTrue();
        assertThat(format.ceToken(book)).isPresent();
        assertThat(CeItemSample.kind(format, items, sword)).isEqualTo(CeItemSample.Kind.NONE);
        assertThat(CeItemSample.kind(format, items, book)).isEqualTo(CeItemSample.Kind.NONE);
    }

    @Test
    void anItemWhoseCrazyEnchantmentsDataChangedAfterGlintworkWroteItIsEnchanted() {
        MemoryData sword = new MemoryData();
        items.write(sword, new ItemState(Map.of("viper", 3), 0, false, false));
        sword.set(CeItemFormat.ENCHANTS, PersistentDataType.STRING, "{\"enchants\":{\"Viper\":5}}");

        assertThat(CeItemSample.kind(format, items, sword)).isEqualTo(CeItemSample.Kind.ENCHANTED);
    }

    @Test
    void aCounterWithoutPlayersIsDoneAtOnce() {
        CompletableFuture<CeItemSample> result = new CeItemSample.Counter(0).result();

        assertThat(result).isCompletedWithValue(new CeItemSample(0, 0, 0, 0, 0));
    }

    @Test
    void aCounterIsDoneOnceEveryPlayerWasCountedOrIsGone() {
        CeItemSample.Counter counter = new CeItemSample.Counter(3);

        counter.player(2, 1);
        counter.gone();
        assertThat(counter.result()).isNotDone();
        counter.player(0, 0);

        assertThat(counter.result()).isCompletedWithValue(new CeItemSample(3, 2, 1, 2, 1));
    }

    @Test
    void playersCountedFromManyThreadsAddUp() throws Exception {
        int players = 400;
        CeItemSample.Counter counter = new CeItemSample.Counter(players);
        ExecutorService pool = Executors.newFixedThreadPool(8);
        try {
            List<Future<?>> tasks = new ArrayList<>();
            for (int player = 0; player < players; player++) {
                int index = player;
                tasks.add(pool.submit(() -> {
                    if (index % 4 == 0) {
                        counter.gone();
                    } else {
                        counter.player(index % 2, 2);
                    }
                }));
            }
            for (Future<?> task : tasks) {
                task.get(10, TimeUnit.SECONDS);
            }
        } finally {
            pool.shutdownNow();
        }

        assertThat(counter.result().get(10, TimeUnit.SECONDS)).isEqualTo(new CeItemSample(400, 300, 300, 200, 600));
    }

    @Test
    void thePartialCountNamesThePlayersCountedSoFar() {
        CeItemSample.Counter counter = new CeItemSample.Counter(5);

        counter.player(1, 0);
        counter.player(0, 0);

        assertThat(counter.partial()).isEqualTo(new CeItemSample(5, 2, 1, 1, 0));
        assertThat(counter.result()).isNotDone();
    }

    @Test
    void theSentenceReadsForNoCountNobodyOnlineAndACount() {
        assertThat(CeItemSample.UNKNOWN.sentence()).isEqualTo("The items of the players online could not be counted.");
        assertThat(new CeItemSample(0, 0, 0, 0, 0).sentence()).isEqualTo("No player is online, so no item was counted."
            + " Items in the CrazyEnchantments format are read when next used.");
        assertThat(new CeItemSample(12, 12, 5, 31, 7).sentence()).isEqualTo("CrazyEnchantments items on the players"
            + " online, a sample: 31 enchanted, 7 stacks of books, dust and other tokens, on 5 of 12 players. Items"
            + " elsewhere are read when next used.");
        assertThat(new CeItemSample(12, 10, 5, 31, 7).sentence()).endsWith("on 5 of 10 players. Items elsewhere are"
            + " read when next used. 2 players could not be counted.");
    }
}
