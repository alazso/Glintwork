package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.OptionalInt;
import java.util.concurrent.atomic.AtomicBoolean;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.BookData;
import so.alaz.glintwork.item.Dust;
import so.alaz.glintwork.item.DustData;
import so.alaz.glintwork.item.ItemAccess;
import so.alaz.glintwork.item.ItemData;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.ItemView;
import so.alaz.glintwork.item.LostBookData;
import so.alaz.glintwork.item.MemoryData;
import so.alaz.glintwork.item.MemoryItem;
import so.alaz.glintwork.item.OwnTokens;
import so.alaz.glintwork.item.Presentation;
import so.alaz.glintwork.item.ProtectionCrystalData;
import so.alaz.glintwork.item.ScramblerData;
import so.alaz.glintwork.item.Scroll;
import so.alaz.glintwork.item.ScrollData;
import so.alaz.glintwork.item.SlotCrystalData;
import so.alaz.glintwork.item.Tokens;
import so.alaz.glintwork.item.XpBottleData;

class CeConversionTest {

    private static final ItemState SWORD = ItemState.EMPTY.with("doubledamage", 1).with("viper", 3)
        .with("lifesteal", 2);
    private static final NamespacedKey GKIT = new NamespacedKey(CeItemFormat.NAMESPACE, "gkit");
    private static final NamespacedKey RANDOM_NUMBER = new NamespacedKey(CeItemFormat.NAMESPACE, "random_number");

    private final AtomicBoolean finalized = new AtomicBoolean(true);
    private final CeAliases aliases = CeAliases.load();
    private final CeItemFormat format = new CeItemFormat(aliases, () -> !finalized.get(), CeLore.of(aliases));
    private final ItemData data = new ItemData(format);
    private final List<Throwable> errors = new ArrayList<>();
    private final ItemAccess access = new ItemAccess(data, new Quiet());
    private final CeConversion conversion = new CeConversion(format, data, access, finalized::get,
        (source, error) -> errors.add(error));
    private final BookData books = new BookData(format);
    private final Tokens tokens = new Tokens(format);

    static List<String> captured() {
        return CeItems.captured();
    }

    private List<Object> reads(MemoryItem item) {
        MemoryData held = item.data();
        return List.of(data.read(held).state(), books.read(held), new LostBookData(format).read(held),
            new DustData(format).read(held), new ScrollData(format).read(held), new ScramblerData(format).read(held),
            new SlotCrystalData(format).read(held), new ProtectionCrystalData(format).read(held),
            new XpBottleData(format).read(held), tokens.holds(held));
    }

    private MemoryItem converted(MemoryItem item) {
        ItemStack copy = conversion.convert(item);
        assertThat(copy).isNotNull().isNotSameAs(item);
        return (MemoryItem) copy;
    }

    private static MemoryItem sword(String enchants) {
        MemoryItem item = new MemoryItem();
        item.data().set(CeItemFormat.ENCHANTS, PersistentDataType.STRING, enchants);
        return item;
    }

    private static MemoryItem token(Material material, NamespacedKey key, String value) {
        MemoryData held = new MemoryData();
        held.set(key, PersistentDataType.STRING, value);
        return new MemoryItem(material, 1, held);
    }

    private void untouched(MemoryItem item) {
        Map<NamespacedKey, Object> before = item.data().snapshot();
        List<Object> read = reads(item);

        assertThat(conversion.pending(item)).isFalse();
        assertThat(conversion.convert(item)).isNull();

        assertThat(item.data().snapshot()).isEqualTo(before);
        assertThat(reads(item)).isEqualTo(read);
        assertThat(errors).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("captured")
    void everyFixtureConvertsToTheSameStateAndTokenAndHoldsNoKeyGlintworkReads(String name) {
        MemoryItem item = CeItems.fixture(name);
        List<Object> before = reads(item);
        boolean nothing = name.equals("items/dust-failed");

        assertThat(conversion.pending(item)).isEqualTo(!nothing);
        MemoryItem after = nothing ? item : converted(item);

        assertThat(reads(after)).isEqualTo(before);
        assertThat(CeItems.READ_KEYS).noneMatch(after.data()::has);
        assertThat(after.data().has(ItemData.FOREIGN_KEY)).isFalse();
        assertThat(format.present(after.data())).isFalse();
        assertThat(format.token(after.data())).isEmpty();
        assertThat(after.getAmount()).isEqualTo(item.getAmount());
        assertThat(after.getType()).isEqualTo(item.getType());
        boolean state = !data.read(item.data()).state().isEmpty();
        assertThat(OwnTokens.carries(after.data())).isEqualTo(!nothing && !state);
        assertThat(data.read(after.data()).source())
            .isEqualTo(state ? ItemView.Source.GLINTWORK : ItemView.Source.NONE);
        assertThat(errors).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("captured")
    void convertingAConvertedItemGivesNothing(String name) {
        MemoryItem item = CeItems.fixture(name);
        MemoryItem after = name.equals("items/dust-failed") ? item : converted(item);

        untouched(after);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("captured")
    void beforeTheFinalizeNothingIsPending(String name) {
        finalized.set(false);

        untouched(CeItems.fixture(name));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("captured")
    void theOriginalStackIsNeverChanged(String name) {
        MemoryItem item = CeItems.fixture(name);
        Map<NamespacedKey, Object> before = item.data().snapshot();
        List<Component> lore = item.lore();

        conversion.convert(item);

        assertThat(item.data().snapshot()).isEqualTo(before);
        assertThat(item.lore()).isEqualTo(lore);
    }

    @Test
    void aTokenKeepsItsNameAndLoreAndAnEnchantedItemLosesOnlyTheCrazyEnchantmentsLines() {
        MemoryItem book = CeItems.fixture("items/book");
        MemoryItem sword = CeItems.fixture("items/enchanted-item");
        List<Component> lore = new ArrayList<>(sword.lore());
        lore.add(1, Component.text("Signed by Steve"));
        sword.lore(lore);

        assertThat(converted(book).lore()).isEqualTo(book.lore());
        assertThat(converted(sword).lore()).extracting(PlainTextComponentSerializer.plainText()::serialize)
            .containsExactly("Signed by Steve");
    }

    @Test
    void aStackKeepsItsAmountAndMaterial() {
        MemoryItem dust = CeItems.fixture("items/dust-success");
        dust.setAmount(64);
        MemoryItem scrolls = CeItems.fixture("items/scroll-black");
        scrolls.setAmount(16);

        MemoryItem sugar = converted(dust);
        MemoryItem paper = converted(scrolls);

        assertThat(sugar.getAmount()).isEqualTo(64);
        assertThat(sugar.getType()).isEqualTo(Material.SUGAR);
        assertThat(new DustData(format).read(sugar.data())).contains(new Dust(Dust.Kind.SUCCESS, 25));
        assertThat(paper.getAmount()).isEqualTo(16);
        assertThat(paper.getType()).isEqualTo(scrolls.getType());
        assertThat(new ScrollData(format).read(paper.data())).contains(Scroll.BLACK);
    }

    @Test
    void anUnknownEnchantmentKeyStaysWithItsLevel() {
        MemoryItem item = sword("{\"enchants\":{\"Viper\":3,\"ServerOwnersOwn\":7}}");

        MemoryItem after = converted(item);

        assertThat(after.data().get(CeItemFormat.ENCHANTS, PersistentDataType.STRING))
            .isEqualTo("{\"enchants\":{\"ServerOwnersOwn\":7}}");
        assertThat(data.read(after.data()).state()).isEqualTo(ItemState.EMPTY.with("viper", 3));
        assertThat(data.describe(after.data()).notes()).singleElement().asString().contains("ServerOwnersOwn");
        untouched(after);
        untouched(sword("{\"enchants\":{\"ServerOwnersOwn\":7}}"));
    }

    @Test
    void keysGlintworkDoesNotReadStay() {
        MemoryItem item = CeItems.fixture("items/enchanted-item");
        item.data().set(GKIT, PersistentDataType.STRING, "starter");
        item.data().set(RANDOM_NUMBER, PersistentDataType.INTEGER, 4711);

        MemoryItem after = converted(item);

        assertThat(after.data().get(GKIT, PersistentDataType.STRING)).isEqualTo("starter");
        assertThat(after.data().get(RANDOM_NUMBER, PersistentDataType.INTEGER)).isEqualTo(4711);
        assertThat(data.read(after.data()).state()).isEqualTo(SWORD);
        MemoryItem kit = new MemoryItem();
        kit.data().set(GKIT, PersistentDataType.STRING, "starter");
        untouched(kit);
    }

    @Test
    void anUnreadableCrazyEnchantsValueLeavesTheItemUntouched() {
        MemoryItem item = sword("not json {");
        item.data().set(CeItemFormat.WHITE_SCROLL, PersistentDataType.BYTE, (byte) 1);
        item.data().set(CeItemFormat.SLOTS, PersistentDataType.INTEGER, 1);

        untouched(item);
    }

    @Test
    void aKnownKeyWithALevelGlintworkDoesNotReadLeavesTheItemUntouched() {
        untouched(sword("{\"enchants\":{\"Viper\":0,\"LifeSteal\":2}}"));
        untouched(sword("{\"enchants\":{\"Viper\":\"three\"}}"));
        MemoryItem reducer = CeItems.fixture("items/enchanted-item");
        reducer.data().set(CeItemFormat.SLOTS, PersistentDataType.STRING, "1");
        untouched(reducer);
    }

    @Test
    void aBookOfAnUnknownEnchantmentStaysACrazyEnchantmentsBook() {
        untouched(token(Material.BOOK, CeItemFormat.BOOK,
            "{\"name\":\"ServerOwnersOwn\",\"success\":90,\"destroy\":10,\"level\":3}"));
        untouched(token(Material.BOOK, CeItemFormat.BOOK, "{\"name\":\"Viper\",\"success\":90,\"level\":3}"));
        untouched(token(Material.BOOK, CeItemFormat.BOOK,
            "{\"name\":\"Viper\",\"success\":90,\"destroy\":10,\"level\":0}"));
    }

    @Test
    void aGlintworkBookKeepsACrazyEnchantmentsFormItCannotRead() {
        MemoryItem item = new MemoryItem(Material.BOOK, 1, new MemoryData());
        books.write(item.data(), new Book("my_custom", 2, 80, 20));
        item.data().set(CeItemFormat.BOOK, PersistentDataType.STRING,
            "{\"name\":\"ServerOwnersOwn\",\"success\":90,\"destroy\":10,\"level\":3}");

        untouched(item);
    }

    @Test
    void aMirroredGlintworkBookLosesTheCrazyEnchantmentsForm() {
        finalized.set(false);
        MemoryItem item = new MemoryItem(Material.BOOK, 3, new MemoryData());
        books.write(item.data(), new Book("viper", 2, 80, 20));
        assertThat(item.data().has(CeItemFormat.BOOK)).isTrue();
        finalized.set(true);

        MemoryItem after = converted(item);

        assertThat(after.data().snapshot()).containsOnlyKeys(BookData.BOOK);
        assertThat(books.read(after.data())).contains(new Book("viper", 2, 80, 20));
        assertThat(after.getAmount()).isEqualTo(3);
        untouched(after);
    }

    @Test
    void aMirroredBookCrazyEnchantmentsChangedKeepsTheRatesInEffect() {
        finalized.set(false);
        MemoryItem item = new MemoryItem(Material.BOOK, 1, new MemoryData());
        books.write(item.data(), new Book("viper", 2, 80, 20));
        item.data().set(CeItemFormat.BOOK, PersistentDataType.STRING,
            "{\"name\":\"Viper\",\"success\":40,\"destroy\":60,\"level\":2}");
        finalized.set(true);

        assertThat(books.read(converted(item).data())).contains(new Book("viper", 2, 40, 60));
    }

    @Test
    void aBookWithARateOutside0To100KeepsTheRateInEffect() {
        MemoryItem item = token(Material.BOOK, CeItemFormat.BOOK,
            "{\"name\":\"Viper\",\"success\":150,\"destroy\":-5,\"level\":3}");
        assertThat(books.read(item.data())).contains(new Book("viper", 3, 100, 0));

        MemoryItem after = converted(item);

        assertThat(books.read(after.data())).contains(new Book("viper", 3, 100, 0));
        assertThat(after.data().has(CeItemFormat.BOOK)).isFalse();
    }

    @Test
    void aLostBookOfACategoryNameThatIsNoIdStays() {
        untouched(token(Material.BOOK, CeItemFormat.LOST_BOOK, "Very Rare!"));
    }

    @Test
    void aDustOutside1To100Stays() {
        untouched(token(Material.SUGAR, CeItemFormat.DUST, "{\"name\":\"SuccessDust\",\"chance\":0}"));
        untouched(token(Material.SUGAR, CeItemFormat.DUST, "{\"name\":\"DestroyDust\",\"chance\":101}"));
        untouched(token(Material.SUGAR, CeItemFormat.DUST, "{\"name\":\"OtherDust\",\"chance\":5}"));
    }

    @Test
    void aBottleOfTextStaysAndAScrollOfAnotherKindStays() {
        untouched(token(Material.EXPERIENCE_BOTTLE, CeItemFormat.EXPERIENCE, "lots"));
        untouched(token(Material.EXPERIENCE_BOTTLE, CeItemFormat.EXPERIENCE, "0"));
        untouched(token(Material.PAPER, CeItemFormat.SCROLL, "GreyScroll"));
    }

    @Test
    void aBottleKeepsItsPoints() {
        MemoryItem after = converted(token(Material.EXPERIENCE_BOTTLE, CeItemFormat.EXPERIENCE, " 40 "));

        assertThat(new XpBottleData(format).read(after.data())).isEqualTo(OptionalInt.of(40));
        assertThat(after.data().snapshot()).containsOnlyKeys(XpBottleData.EXPERIENCE);
    }

    @Test
    void aTokenGlintworkAlreadyHoldsAsItsOwnKeepsItsCrazyEnchantmentsKey() {
        MemoryItem item = token(Material.PAPER, CeItemFormat.SCROLL, "WhiteScroll");
        new ScrollData(format).write(item.data(), Scroll.BLACK);

        untouched(item);
    }

    @Test
    void aNegativeLimitReducerKeepsItsExtraSlots() {
        MemoryItem after = converted(CeItems.fixture("built/negative-limit-reducer-item"));

        assertThat(data.read(after.data()).state()).isEqualTo(SWORD.withSlots(1));
        assertThat(after.data().has(CeItemFormat.SLOTS)).isFalse();
    }

    @Test
    void theLargestNumberOfLostSlotsSurvives() {
        MemoryItem lost = CeItems.fixture("items/enchanted-item");
        lost.data().set(CeItemFormat.SLOTS, PersistentDataType.INTEGER, Integer.MAX_VALUE);
        MemoryItem gained = CeItems.fixture("items/enchanted-item");
        gained.data().set(CeItemFormat.SLOTS, PersistentDataType.INTEGER, Integer.MIN_VALUE);

        assertThat(data.read(converted(lost).data()).state()).isEqualTo(SWORD.withSlots(-Integer.MAX_VALUE));
        assertThat(data.read(converted(gained).data()).state()).isEqualTo(SWORD.withSlots(Integer.MAX_VALUE));
    }

    @Test
    void anItemWithOnlyAProtectionOrNoEntryIsConverted() {
        MemoryItem flagged = new MemoryItem();
        flagged.data().set(CeItemFormat.CRYSTAL, PersistentDataType.BYTE, (byte) 1);
        MemoryItem empty = sword("{\"enchants\":{}}");

        assertThat(data.read(converted(flagged).data()).state()).isEqualTo(ItemState.EMPTY.withCrystal(true));
        assertThat(converted(empty).data().isEmpty()).isTrue();
    }

    @Test
    void anItemCrazyEnchantmentsChangedAfterAMirroredWriteKeepsTheValuesInEffect() {
        finalized.set(false);
        MemoryItem item = CeItems.fixture("items/enchanted-item");
        data.write(item.data(), SWORD.with("my_custom", 2).withSlots(1));
        item.data().set(CeItemFormat.ENCHANTS, PersistentDataType.STRING, "{\"enchants\":{\"Viper\":5,\"Hulk\":1}}");
        item.data().set(CeItemFormat.WHITE_SCROLL, PersistentDataType.BOOLEAN, true);
        ItemState inEffect = ItemState.EMPTY.with("viper", 5).with("my_custom", 2).with("hulk", 1).withSlots(1)
            .withWhiteScroll(true);
        assertThat(data.read(item.data()).state()).isEqualTo(inEffect);
        finalized.set(true);

        MemoryItem after = converted(item);

        assertThat(data.read(after.data())).isEqualTo(new ItemView(inEffect, ItemView.Source.GLINTWORK, List.of()));
        assertThat(CeItems.READ_KEYS).noneMatch(after.data()::has);
        assertThat(after.data().has(ItemData.FOREIGN_KEY)).isFalse();
    }

    @Test
    void enchantmentsOnlyGlintworkHasStayThroughTheConversion() {
        finalized.set(false);
        MemoryItem item = CeItems.fixture("items/crystal-protected-item");
        ItemState written = SWORD.withCrystal(true).with("my_custom", 2).withSlots(2);
        data.write(item.data(), written);
        assertThat(format.read(item.data()).state()).isEqualTo(SWORD.withCrystal(true));
        finalized.set(true);

        MemoryItem after = converted(item);

        assertThat(data.read(after.data()).state()).isEqualTo(written);
        assertThat(format.present(after.data())).isFalse();
    }

    @Test
    void aStampWithoutCrazyEnchantmentsDataGoes() {
        MemoryItem item = new MemoryItem();
        data.write(item.data(), ItemState.EMPTY.with("my_custom", 2));
        item.data().set(ItemData.FOREIGN_KEY, PersistentDataType.LONG, 42L);

        MemoryItem after = converted(item);

        assertThat(after.data().has(ItemData.FOREIGN_KEY)).isFalse();
        assertThat(data.read(after.data()).state()).isEqualTo(ItemState.EMPTY.with("my_custom", 2));
    }

    @Test
    void anItemOfANewerSchemaIsLeftAlone() {
        MemoryItem item = CeItems.fixture("items/enchanted-item");
        item.data().set(new NamespacedKey(ItemData.NAMESPACE, "schema"), PersistentDataType.INTEGER,
            ItemData.SCHEMA + 1);

        untouched(item);
    }

    @Test
    void anEmptyItemIsNeverPending() {
        MemoryItem air = new MemoryItem(Material.AIR, 0, CeItems.fixture("items/book").data()) {
            @Override
            public boolean isEmpty() {
                return true;
            }
        };

        assertThat(conversion.pending(null)).isFalse();
        assertThat(conversion.pending(air)).isFalse();
        assertThat(conversion.convert(air)).isNull();
    }

    @Test
    void standbyLeavesAStateItemAsItIsAndReports() {
        access.standDown(() -> true);
        MemoryItem item = CeItems.fixture("items/enchanted-item");
        Map<NamespacedKey, Object> before = item.data().snapshot();

        assertThat(conversion.convert(item)).isNull();

        assertThat(item.data().snapshot()).isEqualTo(before);
        assertThat(errors).hasSize(1);
    }

    @Test
    void aFailedCheckGivesNullAndReports() {
        Presentation breaking = new Quiet() {
            @Override
            public void present(ItemStack item, ItemState state) {
                item.editPersistentDataContainer(held -> data.write(held, state.with("glowing", 1)));
            }
        };
        CeConversion broken = new CeConversion(format, data, new ItemAccess(data, breaking), finalized::get,
            (source, error) -> {
                assertThat(source).isEqualTo(CeConversion.SOURCE).isEqualTo("ce:finalize");
                errors.add(error);
            });
        MemoryItem item = CeItems.fixture("items/enchanted-item");
        Map<NamespacedKey, Object> before = item.data().snapshot();

        assertThat(broken.pending(item)).isTrue();
        assertThat(broken.convert(item)).isNull();

        assertThat(item.data().snapshot()).isEqualTo(before);
        assertThat(errors).singleElement().isInstanceOf(IllegalStateException.class)
            .extracting(Throwable::getMessage).asString().contains("DIAMOND_SWORD", "did not keep its data");
        assertThat(broken.convert(CeItems.fixture("items/book"))).isNotNull();
    }

    /** A presentation that shows nothing. */
    private static class Quiet implements Presentation {

        @Override
        public void present(ItemStack item, ItemState state) {
        }

        @Override
        public boolean arrange(ItemStack item, ItemState state) {
            return false;
        }

        @Override
        public void recount(ItemStack item, ItemState state) {
        }

        @Override
        public boolean edited(ItemStack item) {
            return false;
        }
    }
}
