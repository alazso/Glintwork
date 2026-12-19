package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.within;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.ToIntFunction;
import org.bukkit.NamespacedKey;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.config.BookSettings;
import so.alaz.glintwork.item.Book.Band;
import so.alaz.glintwork.item.BookApply.Kind;
import so.alaz.glintwork.item.BookApply.Plan;
import so.alaz.glintwork.item.Verdict.Reason;

class BookTest {

    private static final BookData BOOKS = new BookData(ForeignFormat.NONE);

    private static final BookSettings DEFAULTS = BookSettings.DEFAULTS;
    private static final Book VIPER = new Book("viper", 2, 60, 30);
    private static final ToIntFunction<ItemState> UNASKED = state -> {
        throw new AssertionError("asked for the free places");
    };

    private final AtomicInteger rolls = new AtomicInteger();
    private final List<ItemState> asked = new ArrayList<>();

    private Plan plan(Book book, ItemState state, Verdict verdict, BookSettings settings, double roll) {
        return plan(book, state, verdict, settings, roll, after -> {
            asked.add(after);
            return 6;
        });
    }

    private Plan plan(Book book, ItemState state, Verdict verdict, BookSettings settings, double roll,
                      ToIntFunction<ItemState> free) {
        return BookApply.plan(book, 1, state, 1, verdict, false, settings, () -> {
            rolls.incrementAndGet();
            return roll;
        }, free);
    }

    private static Verdict refused(Reason reason) {
        return new Verdict(reason, false, Map.of("other", "wither", "limit", "10", "max", "3"));
    }

    @ParameterizedTest(name = "{0}% success, {1}% destroy, roll {2}: {3}")
    @CsvSource({
        "60, 30, 0, SUCCESS", "60, 30, 59.999, SUCCESS", "60, 30, 60, DESTROY", "60, 30, 71.999, DESTROY",
        "60, 30, 72, FAIL", "60, 30, 89.999, FAIL", "60, 30, 99.999, FAIL",
        "100, 100, 0, SUCCESS", "100, 100, 99.999, SUCCESS", "100, 0, 99.999, SUCCESS",
        "0, 100, 0, DESTROY", "0, 100, 99.999, DESTROY", "0, 0, 0, FAIL", "0, 0, 99.999, FAIL",
        "90, 30, 89.999, SUCCESS", "90, 30, 90, DESTROY", "90, 30, 92.999, DESTROY", "90, 30, 93, FAIL",
        "90, 30, 99.999, FAIL", "90, 10, 90.999, DESTROY", "90, 10, 91, FAIL", "25, 35, 51.249, DESTROY",
        "25, 35, 51.25, FAIL", "15, 95, 95.749, DESTROY", "15, 95, 95.75, FAIL", "98, 50, 98.999, DESTROY",
        "98, 50, 99, FAIL", "99, 100, 99, DESTROY", "99, 100, 99.999, DESTROY", "50, 100, 99.999, DESTROY",
        "0, 1, 0.999, DESTROY", "0, 1, 1, FAIL", "1, 0, 0.999, SUCCESS", "1, 0, 1, FAIL",
    })
    void oneRollFallsInExactlyOneBand(int success, int destroy, double roll, Band band) {
        assertThat(new Book("viper", 1, success, destroy).band(roll)).isEqualTo(band);
    }

    @Test
    void theBandsHaveTheSizeOfThePercentsOverEveryRoll() {
        int[] counts = new int[3];
        for (int thousandth = 0; thousandth < 100_000; thousandth++) {
            counts[VIPER.band(thousandth / 1000.0).ordinal()]++;
        }
        assertThat(counts).containsExactly(60_000, 12_000, 28_000);
    }

    @Test
    void everyPairOfPercentsCutsTheRollsAtTheOddsOfCrazyEnchantments() {
        for (int success = 0; success <= 100; success++) {
            for (int destroy = 0; destroy <= 100; destroy++) {
                Book book = new Book("viper", 1, success, destroy);
                int[] counts = new int[3];
                for (int hundredth = 0; hundredth < 10_000; hundredth++) {
                    counts[book.band((hundredth + 0.5) / 100).ordinal()]++;
                }
                assertThat(counts).as("%d success, %d destroy", success, destroy)
                    .containsExactly(100 * success, destroy * (100 - success), (100 - success) * (100 - destroy));
            }
        }
    }

    @ParameterizedTest(name = "{0}% success, {1}% destroy")
    @CsvSource({"90, 10", "25, 35", "60, 30", "15, 95", "40, 0", "0, 100", "1, 20", "99, 99"})
    void aMillionSeededRollsLandWithinFiveStandardErrorsOfTheOdds(int success, int destroy) {
        Book book = new Book("viper", 1, success, destroy);
        SplittableRandom random = new SplittableRandom(20_261_218L);
        int n = 1_000_000;
        int[] counts = new int[3];
        for (int i = 0; i < n; i++) {
            counts[book.band(random.nextDouble(100)).ordinal()]++;
        }
        double[] odds = {success / 100.0, (100 - success) * destroy / 10_000.0,
            (100 - success) * (100 - destroy) / 10_000.0};
        for (Band band : Band.values()) {
            double p = odds[band.ordinal()];
            assertThat((double) counts[band.ordinal()]).as(band.name())
                .isCloseTo(n * p, within(5 * Math.sqrt(n * p * (1 - p)) + 1));
        }
    }

    @Test
    void aBookKeepsItsRanges() {
        assertThatThrownBy(() -> new Book("viper", 0, 50, 50)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Book("viper", 1, 101, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Book("viper", 1, -1, 0)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Book("viper", 1, 0, 101)).isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new Book("viper", 1, 0, -1)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aBookIsStoredOnItsItemAndReadBack() {
        MemoryData data = new MemoryData();
        assertThat(BOOKS.read(data)).isEmpty();

        BOOKS.write(data, VIPER);

        assertThat(BOOKS.read(data)).contains(VIPER);
        assertThat(new ItemData(ForeignFormat.NONE).read(data)).isEqualTo(ItemView.NONE);
    }

    @ParameterizedTest(name = "{0}={1}")
    @CsvSource({"level, 0", "success, 101", "destroy, -1", "success, ", "level, "})
    void bookDataThatIsNotWholeIsNoBook(String key, Integer value) {
        MemoryData data = new MemoryData();
        BOOKS.write(data, VIPER);
        MemoryData stored = (MemoryData) data.get(BookData.BOOK, PersistentDataType.TAG_CONTAINER);
        NamespacedKey changed = new NamespacedKey(ItemData.NAMESPACE, key);
        if (value == null) {
            stored.remove(changed);
        } else {
            stored.set(changed, PersistentDataType.INTEGER, value);
        }
        data.set(BookData.BOOK, PersistentDataType.TAG_CONTAINER, stored);

        assertThat(BOOKS.read(data)).isEmpty();
    }

    @Test
    void aBookWithoutAValidEnchantmentIdIsNoBook() {
        MemoryData data = new MemoryData();
        BOOKS.write(data, VIPER);
        MemoryData stored = (MemoryData) data.get(BookData.BOOK, PersistentDataType.TAG_CONTAINER);
        NamespacedKey enchant = new NamespacedKey(ItemData.NAMESPACE, "enchant");
        stored.set(enchant, PersistentDataType.STRING, "Not An Id");
        data.set(BookData.BOOK, PersistentDataType.TAG_CONTAINER, stored);
        assertThat(BOOKS.read(data)).isEmpty();

        stored.remove(enchant);
        data.set(BookData.BOOK, PersistentDataType.TAG_CONTAINER, stored);
        assertThat(BOOKS.read(data)).isEmpty();

        data.set(BookData.BOOK, PersistentDataType.STRING, "text");
        assertThat(BOOKS.read(data)).isEmpty();
    }

    @ParameterizedTest(name = "{0}")
    @CsvSource({"UNKNOWN", "DISABLED", "ITEM"})
    void aBookThatDoesNotConcernTheItemLeavesTheClickAlone(Reason reason) {
        Plan plan = BookApply.plan(VIPER, 5, ItemState.EMPTY, 9, refused(reason), true, DEFAULTS, () -> 0, UNASKED);

        assertThat(plan.kind()).isEqualTo(Kind.PASS);
        assertThat(plan.message()).isNull();
        assertThat(plan.consumesBook()).isFalse();
    }

    @ParameterizedTest(name = "{0}: {1}")
    @CsvSource({"CONFLICT, policy.conflict", "LEVEL, policy.level", "LIMIT, policy.limit",
        "PERMISSION, policy.permission"})
    void aRefusalOfThePolicyUsesNothingAndRollsNothing(Reason reason, String message) {
        ItemState state = ItemState.EMPTY.with("wither", 1);

        Plan plan = plan(VIPER, state, refused(reason), DEFAULTS, 0, UNASKED);

        assertThat(plan.kind()).isEqualTo(Kind.REFUSED);
        assertThat(plan.next()).isSameAs(state);
        assertThat(plan.message()).isEqualTo(message);
        assertThat(plan.details()).containsEntry("other", "wither").containsEntry("enchantment", "viper")
            .containsEntry("level", "2");
        assertThat(plan.consumesBook()).isFalse();
        assertThat(rolls).hasValue(0);
    }

    @Test
    void stacksAndCreativeModeAreRefusedBeforeAnyRoll() {
        ItemState state = ItemState.EMPTY;
        java.util.function.DoubleSupplier never = () -> {
            throw new AssertionError("rolled");
        };

        assertThat(BookApply.plan(VIPER, 2, state, 1, Verdict.ALLOWED, false, DEFAULTS, never, UNASKED))
            .extracting(Plan::kind, Plan::message).containsExactly(Kind.REFUSED, "book.stacked-book");
        assertThat(BookApply.plan(VIPER, 1, state, 2, Verdict.ALLOWED, false, DEFAULTS, never, UNASKED))
            .extracting(Plan::kind, Plan::message).containsExactly(Kind.REFUSED, "book.stacked-item");
        assertThat(BookApply.plan(VIPER, 1, state, 1, Verdict.ALLOWED, true, DEFAULTS, never, UNASKED))
            .extracting(Plan::kind, Plan::message).containsExactly(Kind.REFUSED, "book.creative");
        assertThat(BookApply.plan(VIPER, 1, state, 1, Verdict.ALLOWED, true,
            new BookSettings(true, true, true, true), () -> 0, UNASKED).kind()).isEqualTo(Kind.ADDED);
    }

    @Test
    void successAddsTheEnchantmentAtTheLevelOfTheBook() {
        Plan plan = plan(VIPER, ItemState.EMPTY.with("rekt", 1), Verdict.ALLOWED, DEFAULTS, 59.9);

        assertThat(plan.kind()).isEqualTo(Kind.ADDED);
        assertThat(plan.next().enchants()).containsExactlyInAnyOrderEntriesOf(Map.of("rekt", 1, "viper", 2));
        assertThat(plan.message()).isEqualTo("book.added");
        assertThat(plan.consumesBook()).isTrue();
        assertThat(rolls).hasValue(1);
    }

    @Test
    void aFailUsesTheBookAndTakesAPlaceOnlyWhenTheSettingsSaySo() {
        ItemState state = ItemState.EMPTY.with("rekt", 1);

        Plan taken = plan(VIPER, state, Verdict.ALLOWED, DEFAULTS, 90);
        Plan kept = plan(VIPER, state, Verdict.ALLOWED, new BookSettings(true, true, false, false), 90);

        assertThat(taken.kind()).isEqualTo(Kind.FAILED);
        assertThat(taken.next()).isEqualTo(state.withSlots(-1));
        assertThat(taken.consumesBook()).isTrue();
        assertThat(kept.next()).isEqualTo(state);
        assertThat(plan(VIPER, state.withSlots(-1), Verdict.ALLOWED, DEFAULTS, 90).next().slots()).isEqualTo(-2);
    }

    @Test
    void aFailThatTakesAPlaceSaysSoAndNamesTheFreePlaces() {
        ItemState state = ItemState.EMPTY.with("rekt", 1);

        Plan plan = plan(VIPER, state, Verdict.ALLOWED, DEFAULTS, 90);

        assertThat(plan.kind()).isEqualTo(Kind.FAILED);
        assertThat(plan.next().slots()).isEqualTo(-1);
        assertThat(plan.message()).isEqualTo("book.failed-slot");
        assertThat(plan.details()).containsEntry("free", "6").containsEntry("enchantment", "viper");
        assertThat(asked).containsExactly(state.withSlots(-1));
    }

    @Test
    void aFailThatTakesNoPlaceKeepsThePlainMessageAndAsksNothing() {
        ItemState state = ItemState.EMPTY.with("rekt", 1);
        BookSettings keep = new BookSettings(true, true, false, false);

        assertThat(List.of(plan(VIPER, state, Verdict.ALLOWED, keep, 90, UNASKED),
            plan(VIPER, state.with("viper", 1), Verdict.ALLOWED, DEFAULTS, 95, UNASKED),
            plan(VIPER, state.withSlots(-Integer.MAX_VALUE), Verdict.ALLOWED, DEFAULTS, 90, UNASKED),
            plan(VIPER, state.withSlots(Integer.MIN_VALUE), Verdict.ALLOWED, DEFAULTS, 90, UNASKED)))
            .allSatisfy(plan -> {
                assertThat(plan.kind()).isEqualTo(Kind.FAILED);
                assertThat(plan.message()).isEqualTo("book.failed");
                assertThat(plan.details()).doesNotContainKey("free");
            });
    }

    @Test
    void aDestroyThatAWhiteScrollStopsTakesNoPlace() {
        ItemState state = ItemState.EMPTY.with("rekt", 1).withSlots(-2).withWhiteScroll(true);

        Plan plan = plan(VIPER, state, Verdict.ALLOWED, DEFAULTS, 60, UNASKED);

        assertThat(plan.kind()).isEqualTo(Kind.PROTECTED);
        assertThat(plan.next().slots()).isEqualTo(-2);
        assertThat(plan.message()).isEqualTo("book.protected");
        assertThat(plan.details()).doesNotContainKey("free");
    }

    @Test
    void aFailTakesNoPlaceBelowTheLowestSlotValueBothFormatsStore() {
        int lowest = -Integer.MAX_VALUE;

        assertThat(plan(VIPER, ItemState.EMPTY.withSlots(lowest + 1), Verdict.ALLOWED, DEFAULTS, 90).next().slots())
            .isEqualTo(lowest);
        assertThat(plan(VIPER, ItemState.EMPTY.withSlots(lowest), Verdict.ALLOWED, DEFAULTS, 90).next().slots())
            .isEqualTo(lowest);
        assertThat(plan(VIPER, ItemState.EMPTY.withSlots(Integer.MIN_VALUE), Verdict.ALLOWED, DEFAULTS, 90).next()
            .slots()).isEqualTo(lowest);
    }

    @ParameterizedTest(name = "{0} {1}: {2}")
    @CsvSource({
        "LEFT, SWAP_WITH_CURSOR, true", "RIGHT, SWAP_WITH_CURSOR, true", "CREATIVE, PLACE_ALL, true",
        "LEFT, NOTHING, true", "RIGHT, NOTHING, true", "SHIFT_LEFT, NOTHING, false", "LEFT, PLACE_ALL, false", "RIGHT, PLACE_ONE, false", "LEFT, PICKUP_ALL, false",
        "SHIFT_LEFT, MOVE_TO_OTHER_INVENTORY, false", "NUMBER_KEY, HOTBAR_SWAP, false",
        "DOUBLE_CLICK, COLLECT_TO_CURSOR, false", "MIDDLE, CLONE_STACK, false", "SHIFT_LEFT, SWAP_WITH_CURSOR, false",
    })
    void onlyAClickThatSwapsTheCursorWithTheItemAppliesABook(org.bukkit.event.inventory.ClickType click,
                                                            org.bukkit.event.inventory.InventoryAction action,
                                                            boolean applies) {
        assertThat(BookListener.swaps(click, action)).isEqualTo(applies);
    }

    @Test
    void aRefusalInTheCreativeInventoryLeavesTheClickAlone() {
        Plan refused = plan(VIPER, ItemState.EMPTY, refused(Reason.CONFLICT), DEFAULTS, 0);
        Plan added = plan(VIPER, ItemState.EMPTY, Verdict.ALLOWED, DEFAULTS, 0);
        Plan pass = plan(VIPER, ItemState.EMPTY, refused(Reason.ITEM), DEFAULTS, 0);
        org.bukkit.event.inventory.ClickType creative = org.bukkit.event.inventory.ClickType.CREATIVE;
        org.bukkit.event.inventory.ClickType left = org.bukkit.event.inventory.ClickType.LEFT;

        assertThat(BookListener.cancels(creative, refused)).isFalse();
        assertThat(BookListener.cancels(left, refused)).isTrue();
        assertThat(BookListener.cancels(creative, added)).isTrue();
        assertThat(BookListener.cancels(left, added)).isTrue();
        assertThat(BookListener.cancels(creative, pass)).isFalse();
        assertThat(BookListener.cancels(left, pass)).isFalse();
    }

    @Test
    void destroyRemovesTheItemOrOnlyItsProtection() {
        ItemState state = ItemState.EMPTY.with("rekt", 1);

        Plan gone = plan(VIPER, state, Verdict.ALLOWED, DEFAULTS, 60);
        Plan saved = plan(VIPER, state.withWhiteScroll(true), Verdict.ALLOWED, DEFAULTS, 60);

        assertThat(gone.kind()).isEqualTo(Kind.DESTROYED);
        assertThat(gone.next()).isNull();
        assertThat(gone.consumesBook()).isTrue();
        assertThat(saved.kind()).isEqualTo(Kind.PROTECTED);
        assertThat(saved.next()).isEqualTo(state);
        assertThat(saved.message()).isEqualTo("book.protected");
    }

    @Test
    void aRaiseThatAWhiteScrollSavesSaysTheEnchantmentWasAtStake() {
        ItemState state = ItemState.EMPTY.with("viper", 1).with("rekt", 1).withWhiteScroll(true);

        Plan enchantment = plan(VIPER, state, Verdict.ALLOWED, DEFAULTS, 70, UNASKED);
        Plan item = plan(VIPER, state, Verdict.ALLOWED, new BookSettings(true, false, true, false), 70, UNASKED);

        assertThat(enchantment.kind()).isEqualTo(Kind.PROTECTED);
        assertThat(enchantment.message()).isEqualTo("book.protected-enchant");
        assertThat(enchantment.details()).containsEntry("enchantment", "viper").doesNotContainKey("free");
        assertThat(enchantment.next()).isEqualTo(state.withWhiteScroll(false));
        assertThat(enchantment.next().level("viper")).isEqualTo(1);
        assertThat(enchantment.next().whiteScroll()).isFalse();
        assertThat(item).extracting(Plan::kind, Plan::message).containsExactly(Kind.PROTECTED, "book.protected");
    }

    @Test
    void aBookThatNeverFailsNeverUsesTheProtection() {
        ItemState state = ItemState.EMPTY.with("rekt", 1).withWhiteScroll(true);

        Plan plan = plan(new Book("viper", 2, 100, 100), state, Verdict.ALLOWED, DEFAULTS, 99.999);

        assertThat(plan.kind()).isEqualTo(Kind.ADDED);
        assertThat(plan.next()).isEqualTo(state.with("viper", 2));
        assertThat(plan.next().whiteScroll()).isTrue();
    }

    @Test
    void anUpgradeRaisesFailsOrLosesTheEnchantment() {
        ItemState state = ItemState.EMPTY.with("viper", 1).with("rekt", 1);
        BookSettings itemLost = new BookSettings(true, false, true, false);

        assertThat(plan(VIPER, state, Verdict.ALLOWED, DEFAULTS, 0)).extracting(Plan::kind, Plan::next)
            .containsExactly(Kind.UPGRADED, state.with("viper", 2));
        assertThat(plan(VIPER, state, Verdict.ALLOWED, DEFAULTS, 95)).extracting(Plan::kind, Plan::next)
            .containsExactly(Kind.FAILED, state);
        assertThat(plan(VIPER, state, Verdict.ALLOWED, DEFAULTS, 70)).extracting(Plan::kind, Plan::next)
            .containsExactly(Kind.ENCHANT_LOST, ItemState.EMPTY.with("rekt", 1));
        assertThat(plan(VIPER, state, Verdict.ALLOWED, itemLost, 70)).extracting(Plan::kind, Plan::next)
            .containsExactly(Kind.DESTROYED, null);
        assertThat(plan(VIPER, state.withWhiteScroll(true), Verdict.ALLOWED, itemLost, 70))
            .extracting(Plan::kind, Plan::next).containsExactly(Kind.PROTECTED, state);
    }

    @Test
    void aBookThatDoesNotRaiseTheLevelIsRefused() {
        ItemState same = ItemState.EMPTY.with("viper", 2);
        ItemState lower = ItemState.EMPTY.with("viper", 1);

        Plan plan = plan(VIPER, same, Verdict.ALLOWED, DEFAULTS, 0);
        assertThat(plan.kind()).isEqualTo(Kind.REFUSED);
        assertThat(plan.message()).isEqualTo("book.not-upgrade");
        assertThat(plan.details()).containsEntry("held", "2");
        assertThat(plan(VIPER, ItemState.EMPTY.with("viper", 3), Verdict.ALLOWED, DEFAULTS, 0).kind())
            .isEqualTo(Kind.REFUSED);
        assertThat(plan(VIPER, lower, Verdict.ALLOWED, new BookSettings(false, true, true, false), 0).kind())
            .isEqualTo(Kind.REFUSED);
        assertThat(rolls).hasValue(0);
    }
}
