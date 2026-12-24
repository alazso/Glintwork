package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.logging.Logger;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.ce.CeAliases;
import so.alaz.glintwork.ce.CeItemFormat;
import so.alaz.glintwork.ce.CeLore;
import so.alaz.glintwork.config.BookSettings;
import so.alaz.taffy.platform.Messages;

/** The lore of a book item with {@code books.chances} on and off, and what a refresh changes on an item. */
class BookLoreTest {

    private static final BookSettings OFF = new BookSettings(true, true, true, false, false);
    private static final NamespacedKey CE_BOOK = new NamespacedKey("crazyenchantments", "stored_enchantments");
    private static final String CE_JSON = "{\"name\":\"Viper\",\"success\":90,\"destroy\":10,\"level\":3}";
    private static final Book VIPER = new Book("viper", 3, 37, 12);

    @TempDir
    Path folder;

    private volatile BookSettings settings = BookSettings.DEFAULTS;
    private volatile boolean mirrored;
    private final CeItemFormat format = new CeItemFormat(CeAliases.load(), () -> mirrored,
        CeLore.of(CeAliases.load()));
    private final BookData data = new BookData(format);

    private Messages messages() {
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        return Messages.load(folder, () -> BookLoreTest.class.getResourceAsStream("/lang/en.yml"), logger, "en",
            true);
    }

    private BookItems books(Messages messages) {
        return new BookItems(mock(ItemAccess.class), data, mock(Eligibility.class), messages, () -> settings,
            () -> 0);
    }

    private static List<String> plain(List<? extends Component> lines) {
        return lines.stream().map(PlainTextComponentSerializer.plainText()::serialize).toList();
    }

    private MemoryItem own(Book book, BookItems books) {
        MemoryItem item = new MemoryItem(Material.BOOK, 1, new MemoryData());
        data.write(item.data(), book);
        item.lore(books.lore(book));
        return item;
    }

    @Test
    void withChancesOnTheLoreIsTheLoreOfTheLanguageFileWithBothPercents() {
        Messages messages = messages();
        BookItems books = books(messages);

        List<Component> lore = books.lore(VIPER);

        assertThat(lore).isEqualTo(messages.lines(null, "book.lore",
            Placeholder.component("name", books.name("viper")), Placeholder.unparsed("level", "III"),
            Placeholder.unparsed("success", "37"), Placeholder.unparsed("destroy", "12"),
            Placeholder.component("description", books.description("viper"))));
        assertThat(plain(lore)).contains("37% success", "12% destroy if it fails").hasSize(4);
        assertThat(books.sure()).isFalse();
    }

    @Test
    void withChancesOffTheLoreNamesNoPercent() {
        BookItems books = books(messages());
        settings = OFF;

        List<String> lore = plain(books.lore(VIPER));

        assertThat(books.sure()).isTrue();
        assertThat(lore).hasSize(2).noneSatisfy(line -> assertThat(line).containsAnyOf("%", "37", "12", "success",
            "destroy", "<"));
        assertThat(lore.getFirst()).isEqualTo(plain(List.of(books.description("viper"))).getFirst());
        assertThat(lore.getLast()).isEqualTo("Pick it up and click it on an item.");
    }

    @Test
    void atTheDefaultNoBookIsRefreshed() {
        BookItems books = books(messages());
        MemoryItem item = own(VIPER, books);
        Map<NamespacedKey, Object> before = item.data().snapshot();

        assertThat(books.refreshed(item)).isNull();
        assertThat(books.refreshed(new MemoryItem())).isNull();
        assertThat(books.refreshed(null)).isNull();
        assertThat(item.data().snapshot()).isEqualTo(before);
    }

    @Test
    void aBookMadeBeforeLosesItsPercentLinesAndGetsThemBackWithItsStoredPercents() {
        BookItems books = books(messages());
        MemoryItem made = own(VIPER, books);
        Map<NamespacedKey, Object> stored = made.data().snapshot();
        List<Component> shown = made.lore();

        settings = OFF;
        MemoryItem off = (MemoryItem) books.refreshed(made);

        assertThat(off).isNotNull().isNotSameAs(made);
        assertThat(plain(off.lore())).noneSatisfy(line -> assertThat(line).containsAnyOf("%", "37", "12"));
        assertThat(data.read(off.data())).contains(VIPER);
        assertThat(off.data().snapshot().get(BookData.BOOK)).isEqualTo(stored.get(BookData.BOOK));
        assertThat(off.data().has(BookItems.PLAIN)).isTrue();
        assertThat(made.lore()).isEqualTo(shown);
        assertThat(made.data().snapshot()).isEqualTo(stored);
        assertThat(books.refreshed(off)).as("a refreshed book is left as it is").isNull();

        settings = BookSettings.DEFAULTS;
        MemoryItem back = (MemoryItem) books.refreshed(off);

        assertThat(back).isNotNull();
        assertThat(back.lore()).isEqualTo(shown);
        assertThat(back.data().snapshot()).isEqualTo(stored);
        assertThat(books.refreshed(back)).isNull();
    }

    @Test
    void aCrazyEnchantmentsBookIsRefreshedWithoutATouchOfItsData() {
        BookItems books = books(messages());
        mirrored = true;
        MemoryItem ce = new MemoryItem(Material.BOOK, 1, new MemoryData());
        ce.data().set(CE_BOOK, PersistentDataType.STRING, CE_JSON);
        ce.lore(List.of(Component.text("10% Destroy Chance"), Component.text("90% Success Chance")));

        assertThat(books.refreshed(ce)).as("left alone at the default").isNull();
        settings = OFF;
        MemoryItem off = (MemoryItem) books.refreshed(ce);

        assertThat(off).isNotNull();
        assertThat(plain(off.lore())).noneSatisfy(line -> assertThat(line).containsAnyOf("%", "90", "10"));
        assertThat(off.data().get(CE_BOOK, PersistentDataType.STRING)).isEqualTo(CE_JSON);
        assertThat(off.data().has(BookData.BOOK)).isFalse();
        assertThat(data.read(off.data())).contains(new Book("viper", 3, 90, 10));

        settings = BookSettings.DEFAULTS;
        MemoryItem back = (MemoryItem) books.refreshed(off);

        assertThat(plain(back.lore())).contains("90% success", "10% destroy if it fails");
        assertThat(back.data().snapshot()).isEqualTo(ce.data().snapshot());
    }

    @Test
    void anItemThatIsNoBookIsNeverRefreshed() {
        BookItems books = books(messages());
        settings = OFF;
        MemoryItem marked = new MemoryItem();
        marked.data().set(BookItems.PLAIN, PersistentDataType.BYTE, (byte) 1);

        assertThat(books.refreshed(new MemoryItem())).isNull();
        settings = BookSettings.DEFAULTS;
        assertThat(books.refreshed(marked)).isNull();
    }
}
