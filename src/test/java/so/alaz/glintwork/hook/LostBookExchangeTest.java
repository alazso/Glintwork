package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.enchanter.ShopFixtures.categories;
import static so.alaz.glintwork.enchanter.ShopFixtures.enchantment;
import static so.alaz.glintwork.enchanter.ShopFixtures.entry;
import static so.alaz.glintwork.enchanter.ShopFixtures.registry;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.IntUnaryOperator;
import java.util.random.RandomGenerator;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.enchanter.LostBookNotice;
import so.alaz.glintwork.enchanter.LostBookOpen;
import so.alaz.glintwork.enchanter.PurchaseGuard;
import so.alaz.taffy.hooks.Detected;
import so.alaz.taffy.hooks.EconomyProvider;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;

/** Lost books opened through the coordinator, with an inventory held in memory. */
class LostBookExchangeTest {

    private static final UUID PLAYER = new UUID(7, 9);
    private static final int STORAGE = 36;
    private static final int HELD = 4;
    private static final int OFF_HAND = 40;

    private final Categories categories = categories("categories:\n"
        + entry("rare", 40, "money", "{min: 35, max: 70}", "{min: 10, max: 25}", "{min: 2, max: 3}")
        + entry("bare", 20, "xp_levels", "50", "5", "1"));
    private final EnchantmentRegistry enchantments =
        registry(enchantment("viper", true, 5, "rare"), enchantment("off", false, 1, "bare"));
    private final MemorySlots slots = new MemorySlots(STORAGE);
    private final List<String> appended = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private final List<LostBookNotice> notices = new ArrayList<>();
    private final PurchaseGuard guard = new PurchaseGuard();
    private final ScriptedEconomy economy = new ScriptedEconomy();
    private final MemoryBars bars = new MemoryBars();
    private boolean standby;
    private IntUnaryOperator draw = bound -> bound - 1;
    private final ReviewList reviews = new ReviewList(List.of(), appended::add, line -> { },
        () -> Instant.parse("2026-03-04T05:06:07Z"), () -> "REF001");
    private final Detected<EconomyProvider> detected =
        new Detected<>(new HookStatus("Vault", HookState.ON, "1.7.3", null), economy);
    private final ExchangeCoordinator coordinator = new ExchangeCoordinator(new Currencies(bars, () -> detected),
        new FakeThreads(), reviews, () -> standby, (source, error) -> errors.add(source));
    private final LostBookOpen<String> opening = new LostBookOpen<>(() -> categories, () -> enchantments,
        book -> "book_" + book.enchantment() + "_" + book.level() + "_" + book.success() + "_" + book.destroy()
            + "*1",
        coordinator::run, guard, new RandomGenerator() {
            @Override
            public long nextLong() {
                throw new IllegalStateException("only bounded draws are answered");
            }

            @Override
            public int nextInt(int bound) {
                return draw.applyAsInt(bound);
            }
        }, (player, notice) -> {
            assertThat(player).isEqualTo(PLAYER);
            notices.add(notice);
            return CompletableFuture.completedFuture(true);
        }, (source, error) -> errors.add(source));

    private LostBookNotice open(int slot, String category) {
        assertThat(opening.open(new LostBookOpen.Holder<>(PLAYER, "Steve", slots), slot, slots.get(slot), category))
            .isTrue();
        assertThat(guard.held(PLAYER)).isFalse();
        assertThat(errors).isEmpty();
        assertThat(economy.calls).isEmpty();
        assertThat(bars.writes).isEmpty();
        assertThat(reviews.open()).isEmpty();
        return notices.getLast();
    }

    private void fill() {
        for (int slot = 0; slot < STORAGE; slot++) {
            slots.set(slot, "dirt*64");
        }
    }

    @Test
    void aSingleLostBookOpensInAFullInventory() {
        fill();
        slots.set(HELD, "lost_rare*1");

        LostBookNotice notice = open(HELD, "rare");

        assertThat(notice.opened()).isTrue();
        assertThat(notice.key()).isEqualTo("lost-book.opened");
        assertThat(slots.get(HELD)).isEqualTo("book_viper_3_70_25*1");
        for (int slot = 0; slot < STORAGE; slot++) {
            if (slot != HELD) {
                assertThat(slots.get(slot)).isEqualTo("dirt*64");
            }
        }
    }

    @Test
    void aStackOfTwoInAFullInventoryIsRefusedWithAMessageAndNothingIsConsumed() {
        fill();
        slots.set(HELD, "lost_rare*2");
        String[] before = slots.slots.clone();

        LostBookNotice notice = open(HELD, "rare");

        assertThat(notice.opened()).isFalse();
        assertThat(notice.key()).isEqualTo("lost-book.no-room");
        assertThat(slots.slots).containsExactly(before);
        assertThat(slots.get(HELD)).isEqualTo("lost_rare*2");
    }

    @Test
    void theRolledBookFollowsTheRangesOfTheCategory() {
        slots.set(0, "lost_rare*1");
        slots.set(1, "lost_rare*1");

        draw = bound -> 0;
        LostBookNotice lowest = open(0, "rare");
        draw = bound -> bound - 1;
        LostBookNotice highest = open(1, "rare");

        assertThat(slots.get(0)).isEqualTo("book_viper_2_35_10*1");
        assertThat(slots.get(1)).isEqualTo("book_viper_3_70_25*1");
        assertThat(lowest.tags()).containsEntry("enchantment", "viper").containsEntry("level", "II")
            .containsEntry("success", "35").containsEntry("destroy", "10").containsEntry("category", "rare");
        assertThat(highest.tags()).containsEntry("level", "III").containsEntry("success", "70")
            .containsEntry("destroy", "25");
        assertThat(highest.named()).containsEntry("enchantment", "enchant.viper.name")
            .containsEntry("category", "category.rare.name");
    }

    @Test
    void aStackWithAFreeSlotLosesOneLostBookAndGainsTheBook() {
        slots.set(HELD, "lost_rare*2");

        LostBookNotice notice = open(HELD, "rare");

        assertThat(notice.opened()).isTrue();
        assertThat(slots.get(HELD)).isEqualTo("lost_rare*1");
        assertThat(slots.get(0)).isEqualTo("book_viper_3_70_25*1");
    }

    @Test
    void aSingleLostBookInTheOffHandOpensInTheOffHand() {
        fill();
        slots.set(OFF_HAND, "lost_rare*1");

        LostBookNotice notice = open(OFF_HAND, "rare");

        assertThat(notice.opened()).isTrue();
        assertThat(slots.get(OFF_HAND)).isEqualTo("book_viper_3_70_25*1");
    }

    @Test
    void aStackInTheOffHandOfAFullInventoryIsRefused() {
        fill();
        slots.set(OFF_HAND, "lost_rare*3");

        LostBookNotice notice = open(OFF_HAND, "rare");

        assertThat(notice.key()).isEqualTo("lost-book.no-room");
        assertThat(slots.get(OFF_HAND)).isEqualTo("lost_rare*3");
    }

    @Test
    void aLostBookOfAnUnknownCategoryIsRefusedAndNotConsumed() {
        slots.set(HELD, "lost_epic*1");

        LostBookNotice notice = open(HELD, "epic");

        assertThat(notice).isEqualTo(LostBookNotice.unknown("epic"));
        assertThat(notice.key()).isEqualTo("lost-book.unknown-category");
        assertThat(notice.tags()).containsEntry("category", "epic");
        assertThat(slots.get(HELD)).isEqualTo("lost_epic*1");
    }

    @Test
    void aLostBookOfACategoryWithNoEnabledEnchantmentIsRefusedAndNotConsumed() {
        slots.set(HELD, "lost_bare*1");

        LostBookNotice notice = open(HELD, "bare");

        assertThat(notice.opened()).isFalse();
        assertThat(notice.key()).isEqualTo("lost-book.category-empty");
        assertThat(notice.named()).containsEntry("category", "category.bare.name");
        assertThat(slots.get(HELD)).isEqualTo("lost_bare*1");
    }

    @Test
    void aSlotThatNoLongerHoldsTheClickedStackIsRefused() {
        slots.set(HELD, "lost_rare*1");

        assertThat(opening.open(new LostBookOpen.Holder<>(PLAYER, "Steve", slots), HELD, "lost_rare*5", "rare"))
            .isTrue();

        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.opened()).isFalse();
            assertThat(notice.key()).isEqualTo("exchange.refused.slots");
        });
        assertThat(slots.get(HELD)).isEqualTo("lost_rare*1");
        assertThat(slots.get(0)).isNull();
    }

    @Test
    void standbyOpensNothing() {
        slots.set(HELD, "lost_rare*1");
        standby = true;

        LostBookNotice notice = open(HELD, "rare");

        assertThat(notice.key()).isEqualTo("exchange.refused.standby");
        assertThat(slots.get(HELD)).isEqualTo("lost_rare*1");
    }

    @Test
    void aGiveThatFailsPutsTheLostBookBack() {
        slots.set(HELD, "lost_rare*2");
        slots.addFailure = new IllegalStateException("the slot is gone");

        assertThat(opening.open(new LostBookOpen.Holder<>(PLAYER, "Steve", slots), HELD, "lost_rare*2", "rare"))
            .isTrue();

        assertThat(notices).singleElement().satisfies(notice -> {
            assertThat(notice.opened()).isFalse();
            assertThat(notice.key()).isEqualTo("exchange.reverted");
        });
        assertThat(slots.get(HELD)).isEqualTo("lost_rare*2");
        assertThat(guard.held(PLAYER)).isFalse();
    }
}
