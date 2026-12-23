package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import net.kyori.adventure.text.Component;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.config.EnchantSettings;
import so.alaz.glintwork.config.ProtectionCrystalSettings;
import so.alaz.glintwork.enchanter.ProtectionCrystalApply;
import so.alaz.glintwork.enchanter.ScramblerApply;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.enchanter.SlotCrystalApply;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.BookData;
import so.alaz.glintwork.item.Dust;
import so.alaz.glintwork.item.DustData;
import so.alaz.glintwork.item.ItemData;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.ItemView;
import so.alaz.glintwork.item.LostBookData;
import so.alaz.glintwork.item.MemoryData;
import so.alaz.glintwork.item.ProtectionCrystalData;
import so.alaz.glintwork.item.ProtectionCrystalDeath;
import so.alaz.glintwork.item.ScramblerData;
import so.alaz.glintwork.item.Scroll;
import so.alaz.glintwork.item.ScrollData;
import so.alaz.glintwork.item.SlotCrystalData;
import so.alaz.glintwork.item.SlotLimit;
import so.alaz.glintwork.item.XpBottleData;

class CeItemFormatTest {

    private static final ItemState SWORD = ItemState.EMPTY.with("doubledamage", 1).with("viper", 3)
        .with("lifesteal", 2);

    private final AtomicBoolean mirrored = new AtomicBoolean(true);
    private final CeItemFormat format = new CeItemFormat(CeAliases.load(), mirrored::get, CeLore.of(CeAliases.load()));
    private final ItemData data = new ItemData(format);
    private final BookData books = new BookData(format);

    @Test
    void theEnchantedFixtureReadsToItsEnchantmentsAndLevels() throws IOException {
        ItemView view = data.read(fixture("items/enchanted-item"));

        assertThat(view.source()).isEqualTo(ItemView.Source.FOREIGN);
        assertThat(view.state()).isEqualTo(SWORD);
        assertThat(view.notes()).isEmpty();
    }

    @Test
    void theStateFixturesReadToTheirFlagsAndSlots() throws IOException {
        assertThat(data.read(fixture("items/white-scroll-protected-item")).state())
            .isEqualTo(SWORD.withWhiteScroll(true));
        assertThat(data.read(fixture("items/crystal-protected-item")).state()).isEqualTo(SWORD.withCrystal(true));
        assertThat(data.read(fixture("items/limit-reducer-item")).state()).isEqualTo(SWORD.withSlots(-1));
        assertThat(data.read(fixture("built/negative-limit-reducer-item")).state()).isEqualTo(SWORD.withSlots(1));
    }

    @Test
    void theBookFixtureReadsToItsEnchantmentLevelAndRates() throws IOException {
        MemoryData book = fixture("items/book");

        assertThat(books.read(book)).contains(new Book("viper", 3, 90, 10));
        assertThat(data.read(book)).isEqualTo(ItemView.NONE);
        assertThat(format.ceToken(book)).contains(new CeToken(CeToken.Kind.BOOK, "Viper", 3, 90, 10));
    }

    @Test
    void theInspectNoteOfACrazyEnchantmentsBookSaysDestroyIfItFails() throws IOException {
        assertThat(format.token(fixture("items/book"))).contains("The item is a CrazyEnchantments book of Viper at"
            + " level 3 (90 percent success, 10 percent destroy if it fails).");
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({
        "dust-success, DUST, SuccessDust, 25, 2, 30",
        "dust-destroy, DUST, DestroyDust, 5, 2, 10",
        "dust-mystery, DUST, MysteryDust, 30, 30, 30",
        "scroll-black, SCROLL, BlackScroll, 0, 0, 0",
        "scroll-white, SCROLL, WhiteScroll, 0, 0, 0",
        "scroll-transmog, SCROLL, TransmogScroll, 0, 0, 0",
        "lost-book-common, LOST_BOOK, Common, 0, 0, 0",
        "lost-book-rare, LOST_BOOK, Rare, 0, 0, 0",
        "lost-book-legendary, LOST_BOOK, Legendary, 0, 0, 0",
        "lost-book-mythical, LOST_BOOK, Mythical, 0, 0, 0",
        "scrambler, SCRAMBLER, '', 0, 0, 0",
        "protection-crystal, PROTECTION_CRYSTAL, '', 0, 0, 0",
        "slot-crystal, SLOT_CRYSTAL, '', 0, 0, 0",
        "xp-bottle, EXPERIENCE_BOTTLE, 100, 100, 0, 0"})
    void eachTokenFixtureReadsToItsKindAndValues(String name, CeToken.Kind kind, String held, int value, int first,
                                                 int second) throws IOException {
        MemoryData item = fixture("items/" + name);

        assertThat(format.ceToken(item)).contains(new CeToken(kind, held, value, first, second));
        assertThat(format.token(item)).get().asString().startsWith("The item is a CrazyEnchantments ");
        assertThat(data.read(item)).isEqualTo(ItemView.NONE);
        assertThat(books.read(item)).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"common", "rare", "legendary", "mythical"})
    void eachLostBookFixtureReadsToTheGlintworkCategoryOfItsName(String category) throws IOException {
        MemoryData item = fixture("items/lost-book-" + category);
        Map<NamespacedKey, Object> before = item.snapshot();

        assertThat(new LostBookData(format).read(item)).contains(category);
        assertThat(Files.readString(Path.of("src/main/resources/categories.yml"))).contains("\n  " + category + ":");
        assertThat(item.snapshot()).isEqualTo(before);
    }

    @Test
    void theBottleFixtureHoldsItsPointsAndOtherExperienceTextIsNone() throws IOException {
        assertThat(format.experience(fixture("items/xp-bottle"))).hasValue(100);
        assertThat(new XpBottleData(format).read(fixture("items/xp-bottle"))).hasValue(100);
        assertThat(format.experience(fixture("items/book"))).isEmpty();
        for (String text : List.of("0", "-5", "lots", " 40 ")) {
            MemoryData bottle = new MemoryData();
            bottle.set(CeItemFormat.EXPERIENCE, PersistentDataType.STRING, text);
            assertThat(format.experience(bottle)).as(text).isEqualTo(text.equals(" 40 ")
                ? OptionalInt.of(40) : OptionalInt.empty());
        }
    }

    @Test
    void onlyALostBookIsReadAsALostBook() throws IOException {
        assertThat(format.lostBook(fixture("items/book"))).isEmpty();
        assertThat(format.lostBook(fixture("items/scroll-black"))).isEmpty();
        assertThat(format.lostBook(new MemoryData())).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"success, SUCCESS, 25", "destroy, DESTROY, 5", "mystery, MYSTERY, 30"})
    void eachDustFixtureReadsToTheGlintworkDustOfItsKindAndPercent(String name, Dust.Kind kind, int percent)
        throws IOException {
        MemoryData item = fixture("items/dust-" + name);
        Map<NamespacedKey, Object> before = item.snapshot();

        assertThat(new DustData(format).read(item)).contains(new Dust(kind, percent));
        assertThat(item.snapshot()).isEqualTo(before);
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"white, WHITE", "black, BLACK", "transmog, TRANSMOG"})
    void eachScrollFixtureReadsToTheGlintworkScrollOfItsKind(String name, Scroll scroll) throws IOException {
        MemoryData item = fixture("items/scroll-" + name);
        Map<NamespacedKey, Object> before = item.snapshot();

        assertThat(new ScrollData(format).read(item)).contains(scroll);
        assertThat(item.snapshot()).isEqualTo(before);
    }

    @Test
    void onlyAKnownScrollIsReadAsAScroll() throws IOException {
        MemoryData other = new MemoryData();
        other.set(CeItemFormat.SCROLL, PersistentDataType.STRING, "GreyScroll");
        MemoryData number = new MemoryData();
        number.set(CeItemFormat.SCROLL, PersistentDataType.INTEGER, 1);

        assertThat(format.scroll(other)).isEmpty();
        assertThat(format.scroll(number)).isEmpty();
        assertThat(format.scroll(fixture("items/white-scroll-protected-item"))).isEmpty();
        assertThat(format.scroll(fixture("items/dust-success"))).isEmpty();
    }

    @Test
    void onlyAWholeDustIsReadAsADust() throws IOException {
        assertThat(format.dust(fixture("items/dust-failed"))).isEmpty();
        assertThat(format.dust(fixture("items/book"))).isEmpty();
        assertThat(format.dust(new MemoryData())).isEmpty();
        assertThat(format.dust(dust("{\"name\":\"OtherDust\",\"chance\":5}"))).isEmpty();
        assertThat(format.dust(dust("{\"name\":\"SuccessDust\"}"))).isEmpty();
        assertThat(format.dust(dust("{\"name\":\"SuccessDust\",\"chance\":0}"))).isEmpty();
        assertThat(format.dust(dust("{\"name\":\"DestroyDust\",\"chance\":101}"))).isEmpty();
        assertThat(format.dust(dust("{\"chance\":5}"))).isEmpty();
        assertThat(format.dust(dust("not json"))).isEmpty();
    }

    private static MemoryData dust(String stored) {
        MemoryData item = new MemoryData();
        item.set(CeItemFormat.DUST, PersistentDataType.STRING, stored);
        return item;
    }

    @Test
    void failedDustAndEnchantedItemsAreNoTokens() throws IOException {
        assertThat(format.ceToken(fixture("items/dust-failed"))).isEmpty();
        assertThat(format.ceToken(fixture("items/enchanted-item"))).isEmpty();
    }

    @Test
    void readingAFixtureChangesNothing() throws IOException {
        for (JsonElement name : json("manifest.json").getAsJsonArray("items")) {
            MemoryData item = fixture("items/" + name.getAsString());
            Map<NamespacedKey, Object> before = item.snapshot();

            data.read(item);
            data.describe(item);
            books.read(item);
            format.token(item);

            assertThat(item.snapshot()).as(name.getAsString()).isEqualTo(before);
        }
    }

    @Test
    void readingTheEnchantedFixtureStoresNoStamp() throws IOException {
        MemoryData item = fixture("items/enchanted-item");

        assertThat(data.read(item).state()).isEqualTo(SWORD);
        assertThat(item.has(ItemData.FOREIGN_KEY)).isFalse();
        assertThat(data.foreignLeads(item)).isTrue();
    }

    @Test
    void afterEachWriteTheCrazyEnchantmentsDataDecodesToTheSameState() throws IOException {
        MemoryData item = fixture("items/white-scroll-protected-item");

        agree(item, data.read(item).state().with("glowing", 1));
        agree(item, data.read(item).state().with("viper", 4));
        agree(item, data.read(item).state().without("lifesteal"));
        agree(item, data.read(item).state().withWhiteScroll(false));
        agree(item, data.read(item).state().withSlots(-2));
        agree(item, data.read(item).state().withCrystal(true));

        assertThat(string(item, CeItemFormat.ENCHANTS))
            .isEqualTo("{\"enchants\":{\"DoubleDamage\":1,\"Glowing\":1,\"Viper\":4}}");
        assertThat(item.get(CeItemFormat.SLOTS, PersistentDataType.INTEGER)).isEqualTo(2);
        assertThat(item.has(CeItemFormat.WHITE_SCROLL)).isFalse();
        assertThat(item.get(CeItemFormat.CRYSTAL, PersistentDataType.BOOLEAN)).isTrue();
    }

    @Test
    void removingTheLastEnchantmentRemovesBothFormats() throws IOException {
        MemoryData item = fixture("items/enchanted-item");

        data.write(item, data.read(item).state().without("viper").without("lifesteal"));
        assertThat(format.read(item).state()).isEqualTo(ItemState.EMPTY.with("doubledamage", 1));
        data.write(item, data.read(item).state().without("doubledamage"));

        assertThat(item.isEmpty()).isTrue();
        assertThat(data.read(item)).isEqualTo(ItemView.NONE);
    }

    @Test
    void addedSlotsStayWithGlintworkBecauseCrazyEnchantmentsCannotHoldThem() throws IOException {
        MemoryData item = fixture("built/negative-limit-reducer-item");

        data.write(item, data.read(item).state().with("viper", 4));

        assertThat(item.has(CeItemFormat.SLOTS)).isFalse();
        assertThat(data.read(item).state()).isEqualTo(SWORD.with("viper", 4).withSlots(1));
        assertThat(data.read(item).notes()).isEmpty();
    }

    @Test
    void anEnchantmentCrazyEnchantmentsDoesNotHaveIsStoredByGlintworkOnly() throws IOException {
        MemoryData item = fixture("items/enchanted-item");

        data.write(item, data.read(item).state().with("my_custom", 2));

        assertThat(format.read(item).state()).isEqualTo(SWORD);
        assertThat(data.read(item).state()).isEqualTo(SWORD.with("my_custom", 2));
    }

    @Test
    void anItemCrazyEnchantmentsChangedAfterwardsIsReadFromCrazyEnchantments() throws IOException {
        MemoryData item = fixture("items/enchanted-item");
        data.write(item, data.read(item).state().with("my_custom", 2).withSlots(1));
        assertThat(data.read(item).notes()).isEmpty();

        item.set(CeItemFormat.ENCHANTS, PersistentDataType.STRING, "{\"enchants\":{\"Viper\":5,\"Hulk\":1}}");
        item.set(CeItemFormat.WHITE_SCROLL, PersistentDataType.BOOLEAN, true);

        ItemView view = data.read(item);
        assertThat(view.source()).isEqualTo(ItemView.Source.GLINTWORK);
        assertThat(view.state()).isEqualTo(ItemState.EMPTY.with("viper", 5).with("my_custom", 2).with("hulk", 1)
            .withSlots(1).withWhiteScroll(true));
        assertThat(view.notes()).first().asString().contains("changed after Glintwork wrote the item");

        data.write(item, view.state().with("hulk", 2));
        assertThat(data.read(item).notes()).isEmpty();
        assertThat(format.read(item).state().enchants()).containsOnly(Map.entry("viper", 5), Map.entry("hulk", 2));
    }

    @Test
    void theSameCrazyEnchantmentsValuesInAnotherOrderGiveTheSameState() throws IOException {
        MemoryData item = fixture("items/enchanted-item");
        data.write(item, data.read(item).state().with("viper", 4));
        ItemState written = data.read(item).state();

        item.set(CeItemFormat.ENCHANTS, PersistentDataType.STRING,
            "{\"enchants\":{\"LifeSteal\":2,\"Viper\":4,\"DoubleDamage\":1}}");

        assertThat(data.read(item).state().enchants()).containsExactlyInAnyOrderEntriesOf(written.enchants());
    }

    @Test
    void crazyEnchantmentsRemovingItsLastEnchantmentRemovesItHere() throws IOException {
        MemoryData item = fixture("items/enchanted-item");
        data.write(item, data.read(item).state().with("viper", 4));

        item.remove(CeItemFormat.ENCHANTS);

        assertThat(data.read(item).state()).isEqualTo(ItemState.EMPTY);
    }

    @Test
    void anUnknownKeyIsNotedAndKeptThroughAnUpgradeAndAnEmptying() {
        MemoryData item = new MemoryData();
        item.set(CeItemFormat.ENCHANTS, PersistentDataType.STRING,
            "{\"enchants\":{\"viper\":2,\"ServerOwnersOwn\":7}}");

        ItemView view = data.read(item);
        assertThat(view.state()).isEqualTo(ItemState.EMPTY.with("viper", 2));
        assertThat(view.notes()).singleElement().asString().contains("ServerOwnersOwn").contains("unknown");

        data.write(item, view.state().with("viper", 3));
        assertThat(string(item, CeItemFormat.ENCHANTS))
            .isEqualTo("{\"enchants\":{\"Viper\":3,\"ServerOwnersOwn\":7}}");
        assertThat(data.read(item).notes()).isEmpty();
        assertThat(data.describe(item).notes()).singleElement().asString().contains("ServerOwnersOwn");

        data.write(item, ItemState.EMPTY);
        assertThat(string(item, CeItemFormat.ENCHANTS)).isEqualTo("{\"enchants\":{\"ServerOwnersOwn\":7}}");
        assertThat(item.snapshot()).containsOnlyKeys(CeItemFormat.ENCHANTS);
        assertThat(data.read(item).state()).isEqualTo(ItemState.EMPTY);

        mirrored.set(false);
        data.write(item, ItemState.EMPTY.with("viper", 1));
        assertThat(string(item, CeItemFormat.ENCHANTS)).isEqualTo("{\"enchants\":{\"ServerOwnersOwn\":7}}");
        assertThat(data.read(item).state()).isEqualTo(ItemState.EMPTY.with("viper", 1));
    }

    @Test
    void withoutMirroringAWriteRemovesTheCrazyEnchantmentsState() throws IOException {
        mirrored.set(false);
        MemoryData item = fixture("items/white-scroll-protected-item");

        data.write(item, data.read(item).state().with("viper", 4));

        assertThat(format.present(item)).isFalse();
        assertThat(item.has(ItemData.FOREIGN_KEY)).isFalse();
        assertThat(data.read(item).state()).isEqualTo(SWORD.with("viper", 4).withWhiteScroll(true));
    }

    @Test
    void entriesThatAreNotLevelsAndDataOfAnotherFormAreNotedAndNotRead() {
        MemoryData item = new MemoryData();
        item.set(CeItemFormat.ENCHANTS, PersistentDataType.STRING,
            "{\"enchants\":{\"Viper\":0,\"Hulk\":\"two\",\"VIPER\":2,\"viper\":1}}");
        assertThat(data.read(item).state()).isEqualTo(ItemState.EMPTY.with("viper", 2));
        assertThat(data.read(item).notes()).hasSize(2).anyMatch(note -> note.contains("Viper"))
            .anyMatch(note -> note.contains("Hulk"));

        item.set(CeItemFormat.ENCHANTS, PersistentDataType.STRING, "not json {");
        assertThat(data.read(item).state()).isEqualTo(ItemState.EMPTY);
        assertThat(data.read(item).notes()).singleElement().asString().contains("not in the form");

        item.set(CeItemFormat.ENCHANTS, PersistentDataType.INTEGER, 4);
        assertThat(data.read(item).state()).isEqualTo(ItemState.EMPTY);
        assertThat(data.read(item).notes()).singleElement().asString().contains("not in the form");
    }

    @Test
    void aBookGlintworkWritesCarriesTheCrazyEnchantmentsFormAndFollowsItsChanges() throws IOException {
        MemoryData item = fixture("items/book");

        books.write(item, new Book("viper", 3, 95, 5));
        assertThat(string(item, CeItemFormat.BOOK))
            .isEqualTo("{\"name\":\"Viper\",\"success\":95,\"destroy\":5,\"level\":3}");
        assertThat(books.read(item)).contains(new Book("viper", 3, 95, 5));
        assertThat(format.book(item)).contains(new Book("viper", 3, 95, 5));

        item.set(CeItemFormat.BOOK, PersistentDataType.STRING,
            "{\"name\":\"Viper\",\"success\":40,\"destroy\":60,\"level\":3}");
        assertThat(books.read(item)).contains(new Book("viper", 3, 40, 60));

        books.write(item, new Book("my_custom", 1, 100, 0));
        assertThat(item.has(CeItemFormat.BOOK)).isFalse();
        assertThat(books.read(item)).contains(new Book("my_custom", 1, 100, 0));

        mirrored.set(false);
        books.write(item, new Book("viper", 1, 100, 0));
        assertThat(item.has(CeItemFormat.BOOK)).isFalse();
    }

    @Test
    void theScramblerFixtureIsAScramblerAndNoOtherFixtureIs() throws IOException {
        MemoryData item = fixture("items/scrambler");
        Map<NamespacedKey, Object> before = item.snapshot();

        assertThat(new ScramblerData(format).read(item)).isTrue();
        assertThat(item.snapshot()).isEqualTo(before);
        assertThat(format.scrambler(fixture("items/book"))).isFalse();
        assertThat(format.scrambler(fixture("items/scroll-white"))).isFalse();
        assertThat(format.scrambler(fixture("items/dust-success"))).isFalse();
    }

    @Test
    void theSlotCrystalFixtureIsASlotCrystalAndNoOtherFixtureIs() throws IOException {
        MemoryData item = fixture("items/slot-crystal");
        Map<NamespacedKey, Object> before = item.snapshot();

        assertThat(new SlotCrystalData(format).read(item)).isTrue();
        assertThat(item.snapshot()).isEqualTo(before);
        assertThat(format.slotCrystal(fixture("items/scrambler"))).isFalse();
        assertThat(format.slotCrystal(fixture("items/protection-crystal"))).isFalse();
        assertThat(format.slotCrystal(fixture("items/limit-reducer-item"))).isFalse();
    }

    @Test
    void anItemImportedWithANegativeLimitReducerKeepsItsExtraSlots() throws IOException {
        MemoryData item = fixture("built/negative-limit-reducer-item");
        ItemState imported = data.read(item).state();
        SlotLimit slots = SlotLimit.of(EnchantSettings.DEFAULTS, imported.slots(), List.of());

        assertThat(imported.slots()).isEqualTo(1);
        assertThat(slots.limit()).isEqualTo(EnchantSettings.DEFAULTS.baseLimit() + 1);

        SlotCrystalApply.Plan crystal = SlotCrystalApply.plan(
            new SlotCrystalApply.Target(false, false, 1, true, true, imported), false,
            state -> SlotLimit.of(EnchantSettings.DEFAULTS, state.slots(), List.of()));
        data.write(item, Objects.requireNonNull(crystal.next()));
        data.write(item, data.read(item).state().with("viper", 4));

        assertThat(data.read(item).state()).isEqualTo(SWORD.with("viper", 4).withSlots(2));
        assertThat(SlotLimit.of(EnchantSettings.DEFAULTS, data.read(item).state().slots(), List.of()).limit())
            .isEqualTo(EnchantSettings.DEFAULTS.baseLimit() + 2);
        assertThat(item.has(CeItemFormat.SLOTS)).isFalse();
    }

    @Test
    void aPositiveLimitReducerTakesSlotsAndASlotCrystalGivesThemBackInBothFormats() throws IOException {
        MemoryData item = fixture("items/limit-reducer-item");
        ItemState imported = data.read(item).state();

        assertThat(SlotLimit.of(EnchantSettings.DEFAULTS, imported.slots(), List.of()).limit())
            .isEqualTo(EnchantSettings.DEFAULTS.baseLimit() - 1);
        agree(item, imported.withSlots(imported.slots() - 1));
        assertThat(item.get(CeItemFormat.SLOTS, PersistentDataType.INTEGER)).isEqualTo(2);
        agree(item, data.read(item).state().withSlots(-1));
        assertThat(item.get(CeItemFormat.SLOTS, PersistentDataType.INTEGER)).isEqualTo(1);
        agree(item, data.read(item).state().withSlots(0));
        assertThat(item.has(CeItemFormat.SLOTS)).isFalse();
    }

    @Test
    void aCrazyEnchantmentsBookRerolledByAScramblerKeepsItsFormInStep() throws IOException {
        MemoryData item = fixture("items/book");
        Book held = books.read(item).orElseThrow();
        ScramblerApply.Plan plan = ScramblerApply.plan(new ScramblerApply.Target(held, false, 1, true, false), false,
            ShopFixtures.shipped(), ShopFixtures.registry(ShopFixtures.enchantment("viper", true, 3, "legendary")),
            ShopFixtures.scripted(5, 7));

        books.write(item, Objects.requireNonNull(plan.next()));

        assertThat(books.read(item)).contains(new Book("viper", 3, 30, 22));
        assertThat(string(item, CeItemFormat.BOOK))
            .isEqualTo("{\"name\":\"Viper\",\"success\":30,\"destroy\":22,\"level\":3}");
    }

    @Test
    void aBookOfAnUnknownEnchantmentOrWithoutItsValuesIsNoGlintworkBook() {
        MemoryData item = new MemoryData();
        item.set(CeItemFormat.BOOK, PersistentDataType.STRING,
            "{\"name\":\"ServerOwnersOwn\",\"success\":90,\"destroy\":10,\"level\":3}");
        assertThat(books.read(item)).isEmpty();
        assertThat(format.ceToken(item)).contains(new CeToken(CeToken.Kind.BOOK, "ServerOwnersOwn", 3, 90, 10));

        item.set(CeItemFormat.BOOK, PersistentDataType.STRING,
            "{\"name\":\"ServerOwnersOwn\",\"success\":190,\"destroy\":10,\"level\":3}");
        assertThat(books.read(item)).isEmpty();
        assertThat(format.token(item)).contains("The item is a CrazyEnchantments book of ServerOwnersOwn at level 3"
            + " (190 percent success, 10 percent destroy if it fails).");
        item.set(CeItemFormat.BOOK, PersistentDataType.STRING,
            "{\"name\":\"Viper\",\"success\":190,\"destroy\":10,\"level\":0}");
        assertThat(books.read(item)).isEmpty();
        assertThat(format.token(item)).contains("The item is a CrazyEnchantments book of Viper at level 0"
            + " (190 percent success, 10 percent destroy if it fails).");
        item.set(CeItemFormat.BOOK, PersistentDataType.STRING, "{\"name\":\"Viper\"}");
        assertThat(books.read(item)).isEmpty();
    }

    @Test
    void aCrazyEnchantmentsBookWithARateOutside0To100ReadsAtTheNearestEnd() {
        String stored = "{\"name\":\"Viper\",\"success\":190,\"destroy\":10,\"level\":3}";
        MemoryData item = new MemoryData();
        item.set(CeItemFormat.BOOK, PersistentDataType.STRING, stored);

        assertThat(books.read(item)).contains(new Book("viper", 3, 100, 10));
        assertThat(string(item, CeItemFormat.BOOK)).isEqualTo(stored);
        assertThat(format.ceToken(item)).contains(new CeToken(CeToken.Kind.BOOK, "Viper", 3, 190, 10));
        assertThat(format.token(item)).contains("The item is a CrazyEnchantments book of Viper at level 3 (190"
            + " percent success, 10 percent destroy if it fails, counted as 100 and 10).");

        books.write(item, new Book("viper", 3, 100, 5));
        assertThat(string(item, CeItemFormat.BOOK))
            .isEqualTo("{\"name\":\"Viper\",\"success\":100,\"destroy\":5,\"level\":3}");
        assertThat(format.token(item)).contains("The item is a CrazyEnchantments book of Viper at level 3 (100"
            + " percent success, 5 percent destroy if it fails).");

        item.set(CeItemFormat.BOOK, PersistentDataType.STRING,
            "{\"name\":\"Viper\",\"success\":-5,\"destroy\":150,\"level\":3}");
        assertThat(books.read(item)).contains(new Book("viper", 3, 0, 100));
        assertThat(format.token(item)).contains("The item is a CrazyEnchantments book of Viper at level 3 (-5"
            + " percent success, 150 percent destroy if it fails, counted as 0 and 100).");
    }

    @Test
    void addedSlotsTakeTheChangeCrazyEnchantmentsMade() throws IOException {
        MemoryData item = fixture("items/enchanted-item");
        data.write(item, SWORD.withSlots(2));

        item.set(CeItemFormat.SLOTS, PersistentDataType.INTEGER, 1);

        assertThat(data.read(item).state()).isEqualTo(SWORD.withSlots(1));
        data.write(item, data.read(item).state().with("viper", 4));
        assertThat(item.has(CeItemFormat.SLOTS)).isFalse();
        assertThat(data.read(item).state()).isEqualTo(SWORD.with("viper", 4).withSlots(1));
    }

    @Test
    void whatCrazyEnchantmentsAddsToAnItemWrittenWithoutMirroringIsAddedToTheState() {
        mirrored.set(false);
        MemoryData item = new MemoryData();
        data.write(item, ItemState.EMPTY.with("lifesteal", 2).withSlots(1));
        assertThat(data.foreignLeads(item)).isFalse();
        mirrored.set(true);

        item.set(CeItemFormat.ENCHANTS, PersistentDataType.STRING, "{\"enchants\":{\"Viper\":3}}");
        item.set(CeItemFormat.SLOTS, PersistentDataType.INTEGER, 1);
        item.set(CeItemFormat.CRYSTAL, PersistentDataType.BOOLEAN, true);

        ItemState merged = ItemState.EMPTY.with("lifesteal", 2).with("viper", 3).withCrystal(true);
        assertThat(data.read(item).state()).isEqualTo(merged);
        assertThat(data.foreignLeads(item)).isTrue();
        agree(item, merged.with("viper", 4));
    }

    @Test
    void damagedCrazyEnchantmentsDataOnAnItemGlintworkWroteChangesNothing() throws IOException {
        MemoryData item = fixture("items/enchanted-item");
        data.write(item, SWORD.with("viper", 4));

        item.set(CeItemFormat.ENCHANTS, PersistentDataType.STRING, "not json {");

        assertThat(data.read(item).state()).isEqualTo(SWORD.with("viper", 4));
        assertThat(data.read(item).notes()).singleElement().asString().contains("not in the form");
        assertThat(data.foreignLeads(item)).isFalse();
        assertThat(data.write(item, SWORD.with("viper", 5))).isTrue();
        assertThat(data.read(item).state()).isEqualTo(SWORD.with("viper", 5));
        assertThat(string(item, CeItemFormat.ENCHANTS)).isEqualTo("not json {");
        assertThat(data.foreignLeads(item)).isFalse();
    }

    @ParameterizedTest(name = "mirrored {0}")
    @CsvSource({"true", "false"})
    void anUnreadableCrazyEnchantmentsValueSurvivesASlotCrystal(boolean mirror) {
        mirrored.set(mirror);
        MemoryData item = new MemoryData();
        item.set(CeItemFormat.ENCHANTS, PersistentDataType.STRING, "{broken");
        ItemState imported = data.read(item).state();

        SlotCrystalApply.Plan crystal = SlotCrystalApply.plan(
            new SlotCrystalApply.Target(false, false, 1, true, true, imported), false,
            state -> SlotLimit.of(EnchantSettings.DEFAULTS, state.slots(), List.of()));
        assertThat(crystal.next()).isEqualTo(ItemState.EMPTY.withSlots(1));
        assertThat(data.write(item, Objects.requireNonNull(crystal.next()))).isTrue();

        assertThat(string(item, CeItemFormat.ENCHANTS)).isEqualTo("{broken");
        assertThat(data.read(item).state()).isEqualTo(ItemState.EMPTY.withSlots(1));
        assertThat(data.foreignLeads(item)).isFalse();
        assertThat(data.write(item, data.read(item).state().with("viper", 2))).isTrue();
        assertThat(string(item, CeItemFormat.ENCHANTS)).isEqualTo("{broken");
        assertThat(data.read(item).state()).isEqualTo(ItemState.EMPTY.withSlots(1).with("viper", 2));
    }

    @Test
    void theLargestNumberOfLostSlotsIsRead() {
        MemoryData item = new MemoryData();
        item.set(CeItemFormat.SLOTS, PersistentDataType.INTEGER, Integer.MIN_VALUE);

        assertThat(data.read(item).state().slots()).isEqualTo(Integer.MAX_VALUE);
    }

    @Test
    void theLargestNumberOfLostSlotsIsMirroredAsLostSlots() {
        MemoryData item = new MemoryData();

        assertThat(format.mirror(item, ItemState.EMPTY.withSlots(Integer.MIN_VALUE))).isTrue();

        assertThat(item.get(CeItemFormat.SLOTS, PersistentDataType.INTEGER)).isEqualTo(Integer.MAX_VALUE);
        assertThat(format.read(item).state().slots()).isEqualTo(-Integer.MAX_VALUE);
    }

    @Test
    void staleLinesOfCrazyEnchantmentsAreRemovedAndOtherLinesStay(@TempDir Path folder) throws IOException {
        Files.writeString(folder.resolve("Enchantments.yml"),
            "Enchantments:\n  LifeSteal:\n    Name: '&7Soul <red>Drain'\n  Viper:\n    Name: '\u0417\u043c\u0435\u044f'\n");
        Files.writeString(folder.resolve("config.yml"), "Settings:\n  WhiteScroll:\n    ProtectedName: '&b&lSAFE'\n");
        List<Exception> failures = new java.util.ArrayList<>();
        CeAliases aliases = CeAliases.load();
        CeItemFormat known = new CeItemFormat(aliases, () -> true, CeLore.load(aliases, folder, failures::add));
        Component white = Component.text("\u00a7b\u00a7lSAFE");
        Component crystal = Component.text("Ancient Protection");
        List<Component> others = List.of(Component.text("Forged by Steve II"), Component.text("Haste II"),
            Component.text("Glowing"), Component.text("Soul Drain IV"));
        List<Component> lore = new java.util.ArrayList<>(List.of(Component.text("DoubleDamage I"),
            Component.text("\u0417\u043c\u0435\u044f III"), Component.text("Soul Drain II"), white, crystal));
        lore.addAll(others);
        ItemState held = SWORD.withWhiteScroll(true).withCrystal(true);

        assertThat(failures).isEmpty();
        assertThat(known.withoutLore(lore, held, held, held))
            .containsExactly(others.get(0), others.get(1), others.get(2), others.get(3));
        assertThat(known.withoutLore(lore, held, held.withWhiteScroll(false), null)).hasSize(7)
            .doesNotContain(white, crystal);
        assertThat(known.withoutLore(lore, held, held.withCrystal(false), null)).hasSize(7)
            .doesNotContain(crystal, white);
        assertThat(known.withoutLore(lore, SWORD, SWORD, null)).isEqualTo(lore);
        assertThat(known.withoutLore(lore, SWORD, SWORD.withCrystal(true), null)).hasSize(8).doesNotContain(crystal);
        assertThat(format.withoutLore(lore, held, ItemState.EMPTY, held)).hasSize(8)
            .doesNotContain(Component.text("DoubleDamage I"));
    }

    @Test
    void theProtectionLineOfCrazyEnchantmentsGoesWhileGlintworkShowsItsOwn(@TempDir Path folder) throws IOException {
        Files.writeString(folder.resolve("config.yml"), "Settings:\n  WhiteScroll:\n    ProtectedName: '&b&lSAFE'\n");
        CeAliases aliases = CeAliases.load();
        CeItemFormat known = new CeItemFormat(aliases, () -> true, CeLore.load(aliases, folder, failure -> { }));
        Component white = Component.text("§b§lSAFE");
        Component signed = Component.text("Signed by Steve");
        List<Component> lore = List.of(white, signed);
        ItemState kept = SWORD.withWhiteScroll(true);

        assertThat(known.withoutLore(lore, kept, kept, null)).containsExactly(signed);
        assertThat(known.withoutLore(lore, kept, kept.with("haste", 1), kept)).containsExactly(signed);
        assertThat(known.withoutLore(lore, SWORD, kept, null)).containsExactly(signed);
        assertThat(known.withoutLore(lore, SWORD, SWORD.with("haste", 1), null)).isEqualTo(lore);
        Component crystal = Component.text("\u00a76Ancient Protection");
        List<Component> protectedLore = List.of(crystal, signed);
        ItemState protectedSword = SWORD.withCrystal(true);
        assertThat(known.withoutLore(protectedLore, protectedSword, protectedSword, null)).containsExactly(signed);
        assertThat(known.withoutLore(protectedLore, SWORD, protectedSword, null)).containsExactly(signed);
        assertThat(known.withoutLore(protectedLore, protectedSword, SWORD, null)).containsExactly(signed);
        assertThat(known.withoutLore(protectedLore, SWORD, SWORD, null)).isEqualTo(protectedLore);
    }

    @Test
    void theProtectionCrystalFixtureIsAGlintworkProtectionCrystalAndNoOtherFixtureIs() throws IOException {
        MemoryData item = fixture("items/protection-crystal");
        Map<NamespacedKey, Object> before = item.snapshot();

        assertThat(new ProtectionCrystalData(format).read(item)).isTrue();
        assertThat(item.snapshot()).isEqualTo(before);
        assertThat(data.read(item)).isEqualTo(ItemView.NONE);
        for (String other : List.of("book", "scroll-white", "scrambler", "slot-crystal", "crystal-protected-item")) {
            assertThat(new ProtectionCrystalData(format).read(fixture("items/" + other))).as(other).isFalse();
        }
    }

    @Test
    void anItemCrazyEnchantmentsProtectedIsKeptOnDeathAndLosesBothFormsOfTheFlag() throws IOException {
        MemoryData item = fixture("items/crystal-protected-item");
        List<MemoryData> drops = new java.util.ArrayList<>(List.of(item));
        List<MemoryData> kept = new java.util.ArrayList<>();

        die(drops, kept);

        assertThat(drops).isEmpty();
        assertThat(kept).containsExactly(item);
        assertThat(data.read(item).state()).isEqualTo(SWORD);
        assertThat(item.has(CeItemFormat.CRYSTAL)).isFalse();
        assertThat(format.read(item).state()).isEqualTo(SWORD);
    }

    @ParameterizedTest(name = "mirrored {0}")
    @CsvSource({"true", "false"})
    void anUnreadableCrazyEnchantmentsValueOnAProtectedItemSurvivesTheDeathThatClearsIt(boolean mirror) {
        mirrored.set(mirror);
        MemoryData item = new MemoryData();
        item.set(CeItemFormat.ENCHANTS, PersistentDataType.STRING, "{\"enchants\":[\"Viper\"]}");
        item.set(CeItemFormat.CRYSTAL, PersistentDataType.BOOLEAN, true);
        List<MemoryData> drops = new java.util.ArrayList<>(List.of(item));
        List<MemoryData> kept = new java.util.ArrayList<>();

        die(drops, kept);

        assertThat(kept).containsExactly(item);
        assertThat(data.read(item).state().crystal()).isFalse();
        assertThat(item.has(CeItemFormat.CRYSTAL)).isFalse();
        assertThat(string(item, CeItemFormat.ENCHANTS)).isEqualTo("{\"enchants\":[\"Viper\"]}");
    }

    private void die(List<MemoryData> drops, List<MemoryData> kept) {
        Predicate<MemoryData> isProtected = drop -> data.read(drop).state().crystal();
        ProtectionCrystalDeath.keep(drops, kept, false, isProtected);
        ProtectionCrystalDeath.settle(kept, List.of(), () -> 0, false, ProtectionCrystalSettings.DEFAULTS,
            isProtected, drop -> {
                data.write(drop, data.read(drop).state().withCrystal(false));
                return drop;
            });
    }

    @Test
    void aCrystalOnACrazyEnchantmentsItemKeepsTheCrazyEnchantmentsFlagInStep() throws IOException {
        MemoryData item = fixture("items/enchanted-item");
        ProtectionCrystalApply.Plan plan = ProtectionCrystalApply.plan(
            new ProtectionCrystalApply.Target(false, false, 1, true, true, data.read(item).state()), false,
            ProtectionCrystalSettings.DEFAULTS, ShopFixtures.scripted());

        data.write(item, Objects.requireNonNull(plan.next()));

        assertThat(item.get(CeItemFormat.CRYSTAL, PersistentDataType.BOOLEAN)).isTrue();
        assertThat(format.read(item).state()).isEqualTo(SWORD.withCrystal(true));
        mirrored.set(false);
        data.write(item, data.read(item).state().withSlots(-1));
        assertThat(item.has(CeItemFormat.CRYSTAL)).isFalse();
        assertThat(data.read(item).state()).isEqualTo(SWORD.withCrystal(true).withSlots(-1));
    }

    @Test
    void theLoreOfTheFixturesIsRecognisedFromTheKeysAlone() throws IOException {
        CeLore lore = CeLore.of(CeAliases.load());
        List<String> lines = new java.util.ArrayList<>();
        json("items/enchanted-item.json").getAsJsonArray("lore-plain").forEach(line -> lines.add(line.getAsString()));

        assertThat(lines).containsExactly("DoubleDamage I", "LifeSteal II", "Viper III");
        assertThat(lore.enchantLine(lines.get(0), "DoubleDamage", 1)).isTrue();
        assertThat(lore.enchantLine(lines.get(1), "LifeSteal", 2)).isTrue();
        assertThat(lore.enchantLine(lines.get(2), "Viper", 3)).isTrue();
        assertThat(lore.enchantLine("Viper 3", "Viper", 3)).isTrue();
        assertThat(lore.enchantLine("Viper IV", "Viper", 3)).isFalse();
        assertThat(lore.enchantLine("Viper", "Viper", 3)).isFalse();
        assertThat(lore.whiteScrollLine("PROTECTED")).isFalse();
    }

    @Test
    void aBrokenFileIsReportedAndTheOtherFileIsStillRead(@TempDir Path folder) throws IOException {
        Files.writeString(folder.resolve("Enchantments.yml"), "Enchantments: [unclosed\n  x: {");
        Files.writeString(folder.resolve("config.yml"), "Settings:\n  WhiteScroll:\n    ProtectedName: '&b&lSAFE'\n");
        List<Exception> failures = new java.util.ArrayList<>();

        CeLore lore = CeLore.load(CeAliases.load(), folder, failures::add);

        assertThat(failures).hasSize(1);
        assertThat(lore.whiteScrollLine("\u00a7bSAFE")).isTrue();
        assertThat(lore.crystalLine("\u00a76Ancient Protection")).isTrue();
        assertThat(lore.enchantLine("Viper III", "viper", 3)).isTrue();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"items/enchanted-item", "items/white-scroll-protected-item", "items/crystal-protected-item",
        "items/limit-reducer-item", "built/negative-limit-reducer-item"})
    void eachStateFixtureIsRedundant(String name) throws IOException {
        assertThat(format.redundant(fixture(name))).isTrue();
    }

    @Test
    void onlyStateGlintworkReadsInFullIsRedundant() throws IOException {
        assertThat(format.redundant(new MemoryData())).isFalse();
        assertThat(format.redundant(fixture("items/book"))).isFalse();
        assertThat(format.redundant(enchants("{\"enchants\":{\"ServerOwnersOwn\":7}}"))).isFalse();
        assertThat(format.redundant(enchants("not json {"))).isFalse();
        assertThat(format.redundant(enchants("{\"enchants\":{\"Viper\":0}}"))).isFalse();
        assertThat(format.redundant(enchants("{\"enchants\":{\"Viper\":3,\"Hulk\":\"two\"}}"))).isFalse();
        assertThat(format.redundant(enchants("{\"enchants\":{\"Viper\":2.5}}"))).isFalse();
        assertThat(format.redundant(enchants("{\"enchants\":{}}"))).isTrue();
        assertThat(format.redundant(enchants("{\"enchants\":{\"Viper\":3,\"ServerOwnersOwn\":7}}"))).isTrue();
    }

    @Test
    void aLimitReducerOfAnotherTypeIsNotRedundant() {
        MemoryData text = enchants("{\"enchants\":{\"Viper\":3}}");
        text.set(CeItemFormat.SLOTS, PersistentDataType.STRING, "1");
        MemoryData whole = new MemoryData();
        whole.set(CeItemFormat.SLOTS, PersistentDataType.INTEGER, 1);
        MemoryData flags = enchants("{\"enchants\":{\"ServerOwnersOwn\":7}}");
        flags.set(CeItemFormat.WHITE_SCROLL, PersistentDataType.BYTE, (byte) 1);
        MemoryData unreadable = enchants("not json {");
        unreadable.set(CeItemFormat.CRYSTAL, PersistentDataType.BYTE, (byte) 1);

        assertThat(format.redundant(text)).isFalse();
        assertThat(format.redundant(whole)).isTrue();
        assertThat(format.redundant(flags)).isTrue();
        assertThat(format.redundant(unreadable)).isFalse();
    }

    private static MemoryData enchants(String stored) {
        MemoryData item = new MemoryData();
        item.set(CeItemFormat.ENCHANTS, PersistentDataType.STRING, stored);
        return item;
    }

    private void agree(MemoryData item, ItemState next) {
        assertThat(data.write(item, next)).isTrue();
        assertThat(data.read(item).state()).isEqualTo(next);
        assertThat(data.read(item).notes()).isEmpty();
        ItemState decoded = format.read(item).state();
        assertThat(decoded.enchants()).containsExactlyInAnyOrderEntriesOf(next.enchants());
        assertThat(decoded.slots()).isEqualTo(next.slots());
        assertThat(decoded.whiteScroll()).isEqualTo(next.whiteScroll());
        assertThat(decoded.crystal()).isEqualTo(next.crystal());
    }

    private static String string(MemoryData item, NamespacedKey key) {
        return item.get(key, PersistentDataType.STRING);
    }

    private static MemoryData fixture(String name) throws IOException {
        MemoryData item = new MemoryData();
        for (JsonElement element : json(name + ".json").getAsJsonArray("persistent-data")) {
            JsonObject entry = element.getAsJsonObject();
            NamespacedKey key = NamespacedKey.fromString(entry.get("key").getAsString());
            switch (entry.get("type").getAsString()) {
                case "string" -> item.set(key, PersistentDataType.STRING, entry.get("value").getAsString());
                case "byte" -> item.set(key, PersistentDataType.BYTE, entry.get("value").getAsByte());
                case "integer" -> item.set(key, PersistentDataType.INTEGER, entry.get("value").getAsInt());
                default -> throw new IllegalStateException(entry.toString());
            }
        }
        return item;
    }

    private static JsonObject json(String path) throws IOException {
        try (InputStream in = CeItemFormatTest.class.getResourceAsStream("/ce/2.9.0/" + path);
             Reader reader = new InputStreamReader(in, StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }
}
