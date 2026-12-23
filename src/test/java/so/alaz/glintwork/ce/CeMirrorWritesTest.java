package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.function.UnaryOperator;
import java.util.stream.Stream;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import so.alaz.glintwork.config.ProtectionCrystalSettings;
import so.alaz.glintwork.enchanter.ScramblerApply;
import so.alaz.glintwork.enchanter.ShopFixtures;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.BookData;
import so.alaz.glintwork.item.ItemData;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.MemoryData;
import so.alaz.glintwork.item.ProtectionCrystalDeath;

/** While mirroring is on, every write of Glintwork leaves CrazyEnchantments data that holds the same values. */
class CeMirrorWritesTest {

    private static final String UNKNOWN = "ServerOwnersOwn";
    private static final List<String> STATE_FIXTURES = List.of("items/enchanted-item",
        "items/white-scroll-protected-item", "items/crystal-protected-item", "items/limit-reducer-item",
        "built/negative-limit-reducer-item");

    private final CeAliases aliases = CeAliases.load();
    private final CeItemFormat format = new CeItemFormat(aliases, () -> true, CeLore.of(aliases));
    private final ItemData data = new ItemData(format);
    private final BookData books = new BookData(format);

    /** A write as a feature of Glintwork makes it. */
    private record Write(String name, UnaryOperator<ItemState> change) {

        @Override
        public String toString() {
            return name;
        }
    }

    static Stream<Arguments> writes() {
        List<Write> writes = List.of(
            new Write("add an enchantment", state -> state.with("glowing", 1)),
            new Write("raise a level", state -> state.with("viper", 4)),
            new Write("remove an enchantment", state -> state.without("lifesteal")),
            new Write("a white scroll", state -> state.withWhiteScroll(true)),
            new Write("a white scroll used up", state -> state.withWhiteScroll(false)),
            new Write("a protection crystal", state -> state.withCrystal(true)),
            new Write("a protection crystal taken off", state -> state.withCrystal(false)),
            new Write("a slot crystal", state -> state.withSlots(state.slots() + 1)),
            new Write("a slot lost to a failed book", state -> state.withSlots(state.slots() - 1)),
            new Write("a black scroll takes the last enchantments",
                state -> state.without("viper").without("lifesteal").without("doubledamage")));
        List<Arguments> cases = new ArrayList<>();
        for (String fixture : STATE_FIXTURES) {
            writes.forEach(write -> cases.add(Arguments.of(fixture, write)));
        }
        return cases.stream();
    }

    /** The part of {@code state} CrazyEnchantments can hold: aliased enchantments, lost slots and both flags. */
    private ItemState holdable(ItemState state) {
        ItemState held = new ItemState(java.util.Map.of(), Math.min(state.slots(), 0), state.whiteScroll(),
            state.crystal());
        for (java.util.Map.Entry<String, Integer> enchant : state.enchants().entrySet()) {
            if (aliases.key(enchant.getKey()).isPresent()) {
                held = held.with(enchant.getKey(), enchant.getValue());
            }
        }
        return held;
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("writes")
    void afterTheWriteCrazyEnchantmentsDecodesTheSameState(String fixture, Write write) {
        MemoryData item = CeItems.fixture(fixture).data();
        ItemState next = write.change().apply(data.read(item).state());

        assertThat(data.write(item, next)).isTrue();

        assertThat(data.read(item).state()).isEqualTo(next);
        assertThat(data.read(item).notes()).isEmpty();
        assertThat(format.read(item).state()).isEqualTo(holdable(next));
        assertThat(format.read(item).readable()).isTrue();
        assertThat(item.has(ItemData.FOREIGN_KEY)).isEqualTo(!next.isEmpty());
    }

    @ParameterizedTest(name = "{0}: {1}")
    @MethodSource("writes")
    void theUnknownKeyIsStillThere(String fixture, Write write) {
        MemoryData item = CeItems.fixture(fixture).data();
        item.set(CeItemFormat.ENCHANTS, PersistentDataType.STRING,
            "{\"enchants\":{\"DoubleDamage\":1,\"" + UNKNOWN + "\":7,\"Viper\":3,\"LifeSteal\":2}}");
        ItemState next = write.change().apply(data.read(item).state());

        data.write(item, next);

        assertThat(item.get(CeItemFormat.ENCHANTS, PersistentDataType.STRING)).contains("\"" + UNKNOWN + "\":7");
        assertThat(format.read(item).state()).isEqualTo(holdable(next));
        assertThat(data.describe(item).notes()).anyMatch(note -> note.contains(UNKNOWN));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("stateFixtures")
    void anEnchantmentOnlyGlintworkHasLeavesTheCrazyEnchantmentsStateAsItWas(String fixture) {
        MemoryData item = CeItems.fixture(fixture).data();
        ItemState held = data.read(item).state();

        data.write(item, held.with("my_custom", 2));

        assertThat(data.read(item).state()).isEqualTo(held.with("my_custom", 2));
        assertThat(format.read(item).state()).isEqualTo(holdable(held));
    }

    static List<String> stateFixtures() {
        return STATE_FIXTURES;
    }

    @Test
    void aProtectionUsedUpOnDeathLeavesBothFormsWithoutIt() {
        MemoryData item = CeItems.fixture("items/crystal-protected-item").data();
        ItemState held = data.read(item).state();
        List<MemoryData> drops = new ArrayList<>(List.of(item));
        List<MemoryData> kept = new ArrayList<>();

        ProtectionCrystalDeath.keep(drops, kept, false, drop -> data.read(drop).state().crystal());
        ProtectionCrystalDeath.settle(kept, List.of(), () -> 0, false, ProtectionCrystalSettings.DEFAULTS,
            drop -> data.read(drop).state().crystal(), drop -> {
                data.write(drop, data.read(drop).state().withCrystal(false));
                return drop;
            });

        assertThat(kept).containsExactly(item);
        assertThat(data.read(item).state()).isEqualTo(held.withCrystal(false));
        assertThat(format.read(item).state()).isEqualTo(held.withCrystal(false));
        assertThat(item.has(CeItemFormat.CRYSTAL)).isFalse();
    }

    @Test
    void aBookRewrittenByADustHoldsTheNewRatesInBothForms() {
        MemoryData item = CeItems.fixture("items/book").data();
        Book held = books.read(item).orElseThrow();
        Book dusted = new Book(held.enchantment(), held.level(), Math.min(100, held.success() + 7),
            Math.max(0, held.destroy() - 4));

        books.write(item, dusted);

        assertThat(books.read(item)).contains(dusted);
        assertThat(format.book(item)).contains(dusted);
    }

    @Test
    void aBookRewrittenByAScramblerHoldsTheNewRatesInBothForms() {
        MemoryData item = CeItems.fixture("items/book").data();
        Book held = books.read(item).orElseThrow();
        ScramblerApply.Plan plan = ScramblerApply.plan(new ScramblerApply.Target(held, false, 1, true, false), false,
            ShopFixtures.shipped(), ShopFixtures.registry(ShopFixtures.enchantment("viper", true, 3, "legendary")),
            ShopFixtures.scripted(5, 7));

        books.write(item, Objects.requireNonNull(plan.next()));

        assertThat(books.read(item)).contains(plan.next()).isNotEqualTo(java.util.Optional.of(held));
        assertThat(format.book(item)).contains(plan.next());
    }

    @Test
    void aBookOfAnEnchantmentOnlyGlintworkHasCarriesNoCrazyEnchantmentsForm() {
        MemoryData item = new MemoryData();

        books.write(item, new Book("my_custom", 1, 100, 0));

        assertThat(item.has(CeItemFormat.BOOK)).isFalse();
        assertThat(books.read(item)).contains(new Book("my_custom", 1, 100, 0));
    }
}
