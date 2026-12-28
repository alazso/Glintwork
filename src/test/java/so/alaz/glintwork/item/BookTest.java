package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.SplittableRandom;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Predicate;
import java.util.function.ToIntFunction;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.config.BookSettings;
import so.alaz.glintwork.item.Book.Band;
import so.alaz.glintwork.item.BookApply.Kind;
import so.alaz.glintwork.item.BookApply.Plan;
import so.alaz.glintwork.item.EnchantGate.Loss;
import so.alaz.glintwork.item.Verdict.Reason;
import so.alaz.taffy.platform.Messages;

class BookTest {

    private static final BookData BOOKS = new BookData(ForeignFormat.NONE);
    private static final ItemData ITEMS = new ItemData(ForeignFormat.NONE);

    private static final BookSettings DEFAULTS = BookSettings.DEFAULTS;
    private static final Book VIPER = new Book("viper", 2, 60, 30);
    private static final ToIntFunction<ItemState> UNASKED = state -> {
        throw new AssertionError("asked for the free places");
    };

    private final AtomicInteger rolls = new AtomicInteger();
    private final List<ItemState> asked = new ArrayList<>();
    private final GateLog gate = new GateLog();
    private BookSettings rules = DEFAULTS;
    private double roll;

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

    /** Books over Glintwork data alone, which every rule allows, with a limit of six free places. */
    private BookItems books() {
        Eligibility eligibility = mock(Eligibility.class);
        when(eligibility.check(any(Eligibility.Request.class))).thenReturn(Verdict.ALLOWED);
        when(eligibility.free(any(), anyInt(), any())).thenReturn(6);
        BookItems books = new BookItems(new ItemAccess(ITEMS, mock(Presentation.class)), BOOKS, eligibility,
            mock(Messages.class), () -> rules, () -> roll);
        books.gate(gate);
        return books;
    }

    /** A diamond sword without vanilla enchantments whose Glintwork data holds {@code state}. */
    private static MemoryItem sword(ItemState state) {
        MemoryItem item = new MemoryItem(Material.DIAMOND_SWORD, 1, new MemoryData()) {
            @Override
            public Map<Enchantment, Integer> getEnchantments() {
                return Map.of();
            }
        };
        ITEMS.write(item.data(), state);
        return item;
    }

    private static Applicant alex() {
        Player player = mock(Player.class);
        when(player.getName()).thenReturn("Alex");
        return Applicant.of(player);
    }

    @Test
    void aCancelledAddOrRaiseKeepsTheBookAndTheItemAndTellsNothing() {
        ItemState state = ItemState.EMPTY.with("rekt", 1).withWhiteScroll(true);
        ItemState held = state.with("viper", 1);
        Plan added = plan(VIPER, state, Verdict.ALLOWED, DEFAULTS, 0);
        Plan raised = plan(VIPER, held, Verdict.ALLOWED, DEFAULTS, 0);
        assertThat(List.of(added.kind(), raised.kind())).containsExactly(Kind.ADDED, Kind.UPGRADED);

        Plan addCancelled = BookApply.heard(added, state, asked -> false);
        Plan raiseCancelled = BookApply.heard(raised, held, asked -> false);

        assertThat(addCancelled.kind()).isEqualTo(Kind.CANCELLED);
        assertThat(addCancelled.next()).isEqualTo(state);
        assertThat(raiseCancelled.kind()).isEqualTo(Kind.CANCELLED);
        assertThat(raiseCancelled.next()).isEqualTo(held);
        assertThat(List.of(addCancelled, raiseCancelled)).allSatisfy(plan -> {
            assertThat(plan.message()).isNull();
            assertThat(plan.consumesBook()).isFalse();
        });
        assertThat(BookApply.heard(added, state, asked -> true)).isSameAs(added);
    }

    @Test
    void aCancelledDestroyLossOrProtectionIsAPlainFailureThatKeepsTheItem() {
        ItemState fresh = ItemState.EMPTY.with("rekt", 1);
        ItemState raise = fresh.with("viper", 1);
        BookSettings itemLost = new BookSettings(true, false, true, false);
        List<Plan> losses = List.of(plan(VIPER, fresh, Verdict.ALLOWED, DEFAULTS, 60),
            plan(VIPER, raise, Verdict.ALLOWED, DEFAULTS, 70), plan(VIPER, raise, Verdict.ALLOWED, itemLost, 70),
            plan(VIPER, fresh.withWhiteScroll(true), Verdict.ALLOWED, DEFAULTS, 60),
            plan(VIPER, raise.withWhiteScroll(true), Verdict.ALLOWED, DEFAULTS, 70));
        List<ItemState> held = List.of(fresh, raise, raise, fresh.withWhiteScroll(true),
            raise.withWhiteScroll(true));
        assertThat(losses).extracting(Plan::kind).containsExactly(Kind.DESTROYED, Kind.ENCHANT_LOST,
            Kind.DESTROYED, Kind.PROTECTED, Kind.PROTECTED);

        for (int index = 0; index < losses.size(); index++) {
            Plan asked = losses.get(index);
            List<Plan> heard = new ArrayList<>();

            Plan spared = BookApply.heard(asked, held.get(index), plan -> heard.add(plan) && false);

            assertThat(heard).as(asked.message()).containsExactly(asked);
            assertThat(spared.kind()).as(asked.message()).isEqualTo(Kind.FAILED);
            assertThat(spared.message()).isEqualTo("book.failed");
            assertThat(spared.next()).isEqualTo(held.get(index));
            assertThat(spared.consumesBook()).isTrue();
            assertThat(spared.details()).containsEntry("enchantment", "viper").containsEntry("level", "2")
                .doesNotContainKey("free");
        }
        assertThat(BookApply.heard(losses.get(3), held.get(3), plan -> false).next().whiteScroll()).isTrue();
    }

    @Test
    void aFailedBookThatTakesAPlaceIsAskedAndACancelKeepsThePlace() {
        ItemState state = ItemState.EMPTY.with("rekt", 1).withSlots(2);
        Plan taken = plan(VIPER, state, Verdict.ALLOWED, DEFAULTS, 90);
        assertThat(taken).extracting(Plan::kind, Plan::message).containsExactly(Kind.FAILED, "book.failed-slot");
        List<Plan> heard = new ArrayList<>();

        Plan kept = BookApply.heard(taken, state, plan -> heard.add(plan) && false);

        assertThat(heard).containsExactly(taken);
        assertThat(kept.kind()).isEqualTo(Kind.FAILED);
        assertThat(kept.message()).isEqualTo("book.failed");
        assertThat(kept.details()).doesNotContainKey("free");
        assertThat(kept.next()).isEqualTo(state);
        assertThat(kept.next().slots()).isEqualTo(2);
        assertThat(BookApply.heard(taken, state, plan -> true)).isSameAs(taken);

        BookItems books = books();
        MemoryItem sword = sword(state);
        Map<NamespacedKey, Object> before = sword.data().snapshot();
        roll = 90;
        gate.answer(call -> false);
        Applicant alex = alex();

        BookItems.Applied applied = books.apply(VIPER, 1, sword, alex, false);

        assertThat(gate.calls()).extracting(GateLog.Call::kind, GateLog.Call::loss, GateLog.Call::shielded)
            .containsExactly(tuple("destroy", Loss.SLOT, null));
        assertThat(applied.plan()).extracting(Plan::kind, Plan::message).containsExactly(Kind.FAILED, "book.failed");
        assertThat(applied.plan().consumesBook()).isTrue();
        assertThat(((MemoryItem) applied.item()).data().snapshot()).isEqualTo(before);
        assertThat(sword.data().snapshot()).isEqualTo(before);
        assertThat(books.applied()).isEqualTo(1);
    }

    @Test
    void onlyPlansThatChangeTheItemAreAsked() {
        ItemState state = ItemState.EMPTY.with("rekt", 1);
        Predicate<Plan> never = plan -> {
            throw new AssertionError("asked about " + plan.kind());
        };
        List<Plan> plans = List.of(plan(VIPER, state, refused(Reason.ITEM), DEFAULTS, 0),
            plan(VIPER, state, refused(Reason.CONFLICT), DEFAULTS, 0),
            plan(VIPER, state.with("viper", 1), Verdict.ALLOWED, DEFAULTS, 95),
            plan(VIPER, state, Verdict.ALLOWED, new BookSettings(true, true, false, false), 95),
            plan(VIPER, state.withSlots(-Integer.MAX_VALUE), Verdict.ALLOWED, DEFAULTS, 95));
        assertThat(plans).extracting(Plan::kind).containsExactly(Kind.PASS, Kind.REFUSED, Kind.FAILED, Kind.FAILED,
            Kind.FAILED);

        for (Plan plan : plans) {
            assertThat(BookApply.heard(plan, plan.next(), never)).isSameAs(plan);
        }
    }

    @Test
    void theClickOfACancelledPlanIsCancelledAsARefusalIs() {
        Plan cancelled = BookApply.heard(plan(VIPER, ItemState.EMPTY, Verdict.ALLOWED, DEFAULTS, 0), ItemState.EMPTY,
            plan -> false);
        assertThat(cancelled.kind()).isEqualTo(Kind.CANCELLED);

        assertThat(BookListener.cancels(org.bukkit.event.inventory.ClickType.LEFT, cancelled)).isTrue();
        assertThat(BookListener.cancels(org.bukkit.event.inventory.ClickType.RIGHT, cancelled)).isTrue();
        assertThat(BookListener.cancels(org.bukkit.event.inventory.ClickType.CREATIVE, cancelled)).isFalse();
    }

    @Test
    void theBookAsksTheGateAboutWhatItIsAboutToDoAndAWhiteScrollWithTheLossItStandsIn() {
        BookItems books = books();
        Applicant alex = alex();
        MemoryItem fresh = sword(ItemState.EMPTY.with("rekt", 1));
        MemoryItem raise = sword(ItemState.EMPTY.with("viper", 1));
        MemoryItem scrolledFresh = sword(ItemState.EMPTY.with("rekt", 1).withWhiteScroll(true));
        MemoryItem scrolledRaise = sword(ItemState.EMPTY.with("viper", 1).withWhiteScroll(true));
        BookSettings itemLost = new BookSettings(true, false, true, false);

        roll = 0;
        assertThat(books.apply(VIPER, 1, fresh, alex, false).plan().kind()).isEqualTo(Kind.ADDED);
        assertThat(books.apply(VIPER, 1, raise, alex, false).plan().kind()).isEqualTo(Kind.UPGRADED);
        roll = 60;
        assertThat(books.apply(VIPER, 1, fresh, alex, false).plan().kind()).isEqualTo(Kind.DESTROYED);
        assertThat(books.apply(VIPER, 1, raise, alex, false).plan().kind()).isEqualTo(Kind.ENCHANT_LOST);
        assertThat(books.apply(VIPER, 1, scrolledFresh, alex, false).plan().kind()).isEqualTo(Kind.PROTECTED);
        assertThat(books.apply(VIPER, 1, scrolledRaise, alex, false).plan().kind()).isEqualTo(Kind.PROTECTED);
        rules = itemLost;
        assertThat(books.apply(VIPER, 1, scrolledRaise, alex, false).plan().kind()).isEqualTo(Kind.PROTECTED);
        roll = 95;
        assertThat(books.apply(VIPER, 1, raise, alex, false).plan().kind()).isEqualTo(Kind.FAILED);

        assertThat(gate.calls()).extracting(GateLog.Call::kind, GateLog.Call::from, GateLog.Call::level,
            GateLog.Call::loss, GateLog.Call::shielded).containsExactly(
                tuple("apply", 0, 2, null, null), tuple("upgrade", 1, 2, null, null),
                tuple("destroy", 0, 2, Loss.ITEM, null), tuple("destroy", 0, 2, Loss.ENCHANTMENT, null),
                tuple("destroy", 0, 2, Loss.WHITE_SCROLL, Loss.ITEM),
                tuple("destroy", 0, 2, Loss.WHITE_SCROLL, Loss.ENCHANTMENT),
                tuple("destroy", 0, 2, Loss.WHITE_SCROLL, Loss.ITEM));
        assertThat(gate.calls()).allSatisfy(call -> {
            assertThat(call.origin().route()).isEqualTo(EnchantGate.Route.BOOK);
            assertThat(call.origin().holder()).isSameAs(alex.sender());
            assertThat(call.origin().plugin()).isNull();
            assertThat(call.applicant()).isSameAs(alex);
            assertThat(call.enchantment()).isEqualTo("viper");
            assertThat(call.bypassed()).isFalse();
        });
        assertThat(gate.calls().get(0).item()).isSameAs(fresh);
        assertThat(alex.sender()).isInstanceOf(Player.class);
    }

    @Test
    void aCancelledBookIsNotUsedUpAndACancelledLossUsesItUpAndKeepsTheItem() {
        BookItems books = books();
        Applicant alex = alex();
        MemoryItem sword = sword(ItemState.EMPTY.with("viper", 1).withWhiteScroll(true));
        Map<NamespacedKey, Object> before = sword.data().snapshot();
        gate.answer(call -> false);

        roll = 0;
        BookItems.Applied cancelled = books.apply(VIPER, 1, sword, alex, false);

        assertThat(cancelled.plan().kind()).isEqualTo(Kind.CANCELLED);
        assertThat(cancelled.item()).isSameAs(sword);
        assertThat(books.applied()).isZero();

        roll = 60;
        BookItems.Applied spared = books.apply(VIPER, 1, sword, alex, false);

        assertThat(spared.plan()).extracting(Plan::kind, Plan::message).containsExactly(Kind.FAILED, "book.failed");
        assertThat(spared.item()).isNotNull().isNotSameAs(sword);
        assertThat(((MemoryItem) spared.item()).data().snapshot()).isEqualTo(before);
        assertThat(sword.data().snapshot()).isEqualTo(before);
        assertThat(books.applied()).isEqualTo(1);

        gate.answer(call -> true);
        BookItems.Applied used = books.apply(VIPER, 1, sword, alex, false);

        assertThat(used.plan().kind()).isEqualTo(Kind.PROTECTED);
        assertThat(ITEMS.read(((MemoryItem) used.item()).data()).state().whiteScroll()).isFalse();
    }
}
