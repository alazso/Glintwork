package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.function.IntSupplier;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.ProtectionCrystalSettings;

/**
 * A death with protected drops, on items held as data containers and read and written as the server does. What
 * needs a server: that Paper gives the kept list back on respawn and saves it with the player, that a restart
 * between death and respawn loses nothing, and that the drops, the kept entries and the cursor and grid items are
 * the stacks of the inventory.
 */
class ProtectionCrystalDeathTest {

    private static final ItemState SWORD = ItemState.EMPTY.with("viper", 3);
    private static final ProtectionCrystalSettings LOSE = new ProtectionCrystalSettings(100, true);
    private static final ProtectionCrystalSettings KEEP = new ProtectionCrystalSettings(100, false);
    private static final ProtectionCrystalDeath.Settled NOTHING =
        new ProtectionCrystalDeath.Settled(List.of(), List.of());

    private final ItemData data = new ItemData(ForeignFormat.NONE);
    private final UnaryOperator<MemoryData> clear = item -> {
        data.write(item, data.read(item).state().withCrystal(false));
        return item;
    };
    private final Predicate<MemoryData> isProtected = item -> data.read(item).state().crystal();

    private ProtectionCrystalDeath.Settled settle(List<MemoryData> kept, List<MemoryData> loose, int room,
                                                  boolean keepInventory, ProtectionCrystalSettings settings) {
        return ProtectionCrystalDeath.settle(kept, loose, () -> room, keepInventory, settings, isProtected, clear);
    }

    private MemoryData item(ItemState state) {
        MemoryData item = new MemoryData();
        data.write(item, state);
        return item;
    }

    private List<Boolean> protectedDrops(List<MemoryData> drops) {
        return drops.stream().map(isProtected::test).toList();
    }

    @Test
    void aProtectedDropMovesToTheKeptListAndTheOtherDropsStay() {
        MemoryData dirt = item(ItemState.EMPTY.withSlots(1));
        MemoryData sword = item(SWORD.withCrystal(true));
        MemoryData bow = item(ItemState.EMPTY.with("glowing", 1));
        List<MemoryData> drops = new ArrayList<>(List.of(dirt, sword, bow));
        List<MemoryData> kept = new ArrayList<>();

        ProtectionCrystalDeath.Plan plan = ProtectionCrystalDeath.plan(protectedDrops(drops), false);

        assertThat(plan).isEqualTo(new ProtectionCrystalDeath.Plan(List.of(1)));
        assertThat(ProtectionCrystalDeath.move(plan, drops, kept)).isEqualTo(1);
        assertThat(drops).containsExactly(dirt, bow);
        assertThat(kept).singleElement().isSameAs(sword);
        assertThat(data.read(sword).state()).isEqualTo(SWORD.withCrystal(true));
    }

    @Test
    void withoutKeepInventoryTheFirstStepMovesEachProtectedDropAndChangesNoProtection() {
        MemoryData dirt = item(ItemState.EMPTY.withSlots(1));
        MemoryData sword = item(SWORD.withCrystal(true));
        MemoryData helmet = item(ItemState.EMPTY.with("glowing", 1).withCrystal(true));
        MemoryData other = item(SWORD);
        List<MemoryData> drops = new ArrayList<>(List.of(dirt, sword, helmet));
        List<MemoryData> kept = new ArrayList<>(List.of(other));

        assertThat(ProtectionCrystalDeath.keep(drops, kept, false, isProtected)).isEqualTo(2);

        assertThat(drops).containsExactly(dirt);
        assertThat(kept).containsExactly(other, sword, helmet);
        assertThat(data.read(sword).state()).isEqualTo(SWORD.withCrystal(true));
        assertThat(data.read(helmet).state().crystal()).isTrue();
    }

    @Test
    void underKeepInventoryNothingMovesAndNothingIsDuplicated() {
        MemoryData sword = item(SWORD.withCrystal(true));
        MemoryData inventory = item(SWORD.withCrystal(true));
        List<MemoryData> drops = new ArrayList<>(List.of(sword));
        List<MemoryData> kept = new ArrayList<>(List.of(inventory));

        ProtectionCrystalDeath.Plan plan = ProtectionCrystalDeath.plan(protectedDrops(drops), true);

        assertThat(plan).isEqualTo(new ProtectionCrystalDeath.Plan(List.of()));
        assertThat(ProtectionCrystalDeath.move(plan, drops, kept)).isZero();
        assertThat(ProtectionCrystalDeath.keep(drops, kept, true, isProtected)).isZero();
        assertThat(settle(kept, List.of(), 36, true, LOSE)).isEqualTo(NOTHING);
        assertThat(drops).containsExactly(sword);
        assertThat(kept).containsExactly(inventory);
        assertThat(data.read(sword).state().crystal()).isTrue();
        assertThat(data.read(inventory).state().crystal()).isTrue();
        assertThat(ProtectionCrystalDeath.plan(List.of(), true).kept()).isEmpty();
    }

    @Test
    void withLoseProtectionOnDeathTheKeptItemLosesItsFlagAndKeepsTheRest() {
        MemoryData sword = item(SWORD.withCrystal(true).withWhiteScroll(true));
        MemoryData helmet = item(ItemState.EMPTY.with("glowing", 1).withCrystal(true));
        List<MemoryData> drops = new ArrayList<>(List.of(sword, item(ItemState.EMPTY.withSlots(2)), helmet));
        List<MemoryData> kept = new ArrayList<>();

        ProtectionCrystalDeath.keep(drops, kept, false, isProtected);
        assertThat(settle(kept, List.of(), 36, false, LOSE)).isEqualTo(NOTHING);

        assertThat(kept).containsExactly(sword, helmet);
        assertThat(drops).hasSize(1);
        assertThat(data.read(sword).state()).isEqualTo(SWORD.withWhiteScroll(true));
        assertThat(data.read(helmet).state()).isEqualTo(ItemState.EMPTY.with("glowing", 1));
        assertThat(sword.has(ItemData.CRYSTAL)).isFalse();
    }

    @Test
    void theLastStepClearsOnlyWhenTheDeathKeepsNoInventoryAndLoseProtectionOnDeathIsOn() {
        MemoryData sword = item(SWORD.withCrystal(true));
        MemoryData plain = item(SWORD);
        List<MemoryData> kept = new ArrayList<>(List.of(plain, sword));

        assertThat(settle(kept, List.of(), 36, true, LOSE)).isEqualTo(NOTHING);
        assertThat(data.read(sword).state().crystal()).isTrue();
        assertThat(settle(kept, List.of(), 36, false, KEEP)).isEqualTo(NOTHING);
        assertThat(data.read(sword).state().crystal()).isTrue();
        assertThat(settle(kept, List.of(), 36, true, KEEP)).isEqualTo(NOTHING);
        assertThat(data.read(sword).state().crystal()).isTrue();

        settle(kept, List.of(), 36, false, LOSE);

        assertThat(kept).containsExactly(plain, sword);
        assertThat(data.read(sword).state()).isEqualTo(SWORD);
        assertThat(data.read(plain).state()).isEqualTo(SWORD);
    }

    @Test
    void aDeathThatIsCancelledOrKeepsTheInventoryAfterTheFirstStepLeavesTheProtectionOnTheInventoryItem() {
        MemoryData sword = item(SWORD.withCrystal(true));
        MemoryData dirt = item(ItemState.EMPTY.withSlots(1));
        List<MemoryData> inventory = List.of(dirt, sword);

        List<MemoryData> cancelledDrops = new ArrayList<>(inventory);
        List<MemoryData> cancelledKept = new ArrayList<>();
        ProtectionCrystalDeath.keep(cancelledDrops, cancelledKept, false, isProtected);

        assertThat(cancelledKept).singleElement().isSameAs(sword);
        assertThat(data.read(sword).state()).isEqualTo(SWORD.withCrystal(true));

        List<MemoryData> drops = new ArrayList<>(inventory);
        List<MemoryData> kept = new ArrayList<>();
        ProtectionCrystalDeath.keep(drops, kept, false, isProtected);
        assertThat(settle(kept, List.of(), 36, true, LOSE)).isEqualTo(NOTHING);

        assertThat(kept).singleElement().isSameAs(sword);
        assertThat(data.read(sword).state()).isEqualTo(SWORD.withCrystal(true));
        assertThat(sword.has(ItemData.CRYSTAL)).isTrue();

        settle(kept, List.of(), 36, false, LOSE);

        assertThat(data.read(sword).state()).isEqualTo(SWORD);
    }

    @Test
    void aProtectedItemOnTheCursorOrInTheGridIsTakenAndKeptOnceTheDeathStands() {
        MemoryData cursor = item(SWORD.withCrystal(true));
        MemoryData plain = item(SWORD);
        MemoryData helmet = item(ItemState.EMPTY.with("glowing", 1).withCrystal(true));
        MemoryData inventory = item(SWORD.withCrystal(true));
        List<MemoryData> kept = new ArrayList<>(List.of(inventory));
        List<MemoryData> loose = Arrays.asList(cursor, null, plain, helmet);

        assertThat(settle(kept, loose, 36, true, LOSE)).isEqualTo(NOTHING);
        assertThat(kept).containsExactly(inventory);

        assertThat(settle(kept, loose, 36, false, KEEP))
            .isEqualTo(new ProtectionCrystalDeath.Settled(List.of(0, 3), List.of()));
        assertThat(kept).containsExactly(inventory, cursor, helmet);
        assertThat(data.read(cursor).state().crystal()).isTrue();
        assertThat(data.read(inventory).state().crystal()).isTrue();
        assertThat(loose).containsExactly(cursor, null, plain, helmet);

        List<MemoryData> cleared = new ArrayList<>();
        MemoryData grid = item(SWORD.withCrystal(true));

        assertThat(settle(cleared, Arrays.asList(null, grid), 36, false, LOSE).kept()).containsExactly(1);
        assertThat(cleared).containsExactly(grid);
        assertThat(data.read(grid).state()).isEqualTo(SWORD);
    }

    @Test
    void theDeathLogicHoldsNoStateSoTheProtectionLivesOnlyInTheItem() {
        MemoryData sword = item(SWORD.withCrystal(true));
        List<MemoryData> drops = new ArrayList<>(List.of(sword));
        List<MemoryData> kept = new ArrayList<>();

        ProtectionCrystalDeath.move(ProtectionCrystalDeath.plan(protectedDrops(drops), false), drops, kept);

        assertThat(Arrays.stream(ProtectionCrystalDeath.class.getDeclaredFields())
            .filter(field -> !field.isSynthetic())).isEmpty();
        assertThat(Arrays.stream(ProtectionCrystalDeath.class.getDeclaredMethods())
            .filter(method -> !method.isSynthetic())).allMatch(method -> Modifier.isStatic(method.getModifiers()));
        assertThat(drops).isEmpty();
        assertThat(kept).containsExactly(sword);
        assertThat(new ItemData(ForeignFormat.NONE).read(kept.getFirst()).state())
            .isEqualTo(SWORD.withCrystal(true));
    }

    @Test
    void anUnprotectedDeathMovesNothingAndClearsNothing() {
        assertThat(ProtectionCrystalDeath.plan(List.of(false, false), false))
            .isEqualTo(new ProtectionCrystalDeath.Plan(List.of()));
    }

    @Test
    void aPlanNamesEachDropOnceInOrder() {
        assertThatIllegalArgumentException().isThrownBy(() -> new ProtectionCrystalDeath.Plan(List.of(2, 1)));
        assertThatIllegalArgumentException().isThrownBy(() -> new ProtectionCrystalDeath.Plan(List.of(1, 1)));
        assertThatIllegalArgumentException().isThrownBy(() -> new ProtectionCrystalDeath.Plan(List.of(-1)));
        assertThat(new ProtectionCrystalDeath.Plan(List.of(0, 3)).kept()).containsExactly(0, 3);
    }

    @Test
    void withNoRoomEveryProtectedLooseItemIsLeftToDropWithItsProtection() {
        MemoryData cursor = item(SWORD.withCrystal(true));
        MemoryData plain = item(SWORD);
        MemoryData grid = item(ItemState.EMPTY.with("glowing", 1).withCrystal(true));
        MemoryData inventory = item(SWORD.withCrystal(true));
        List<MemoryData> kept = new ArrayList<>(List.of(inventory));
        List<MemoryData> loose = Arrays.asList(cursor, null, plain, grid);

        assertThat(settle(kept, loose, 0, false, LOSE))
            .isEqualTo(new ProtectionCrystalDeath.Settled(List.of(), List.of(0, 3)));

        assertThat(kept).containsExactly(inventory);
        assertThat(data.read(inventory).state().crystal()).isFalse();
        assertThat(data.read(cursor).state().crystal()).isTrue();
        assertThat(data.read(grid).state().crystal()).isTrue();
        assertThat(loose).containsExactly(cursor, null, plain, grid);
    }

    @Test
    void theRoomKeepsTheFirstProtectedLooseItemsAndLeavesTheRestToDrop() {
        MemoryData cursor = item(SWORD.withCrystal(true));
        MemoryData first = item(ItemState.EMPTY.with("glowing", 1).withCrystal(true));
        MemoryData second = item(SWORD.withCrystal(true));
        List<MemoryData> kept = new ArrayList<>();
        List<MemoryData> loose = Arrays.asList(cursor, item(SWORD), null, first, second);

        assertThat(settle(kept, loose, 2, false, KEEP))
            .isEqualTo(new ProtectionCrystalDeath.Settled(List.of(0, 3), List.of(4)));

        assertThat(kept).containsExactly(cursor, first);
        assertThat(data.read(second).state().crystal()).isTrue();
        assertThat(settle(new ArrayList<>(), loose, 3, false, LOSE))
            .isEqualTo(new ProtectionCrystalDeath.Settled(List.of(0, 3, 4), List.of()));
    }

    @Test
    void theRoomIsAskedOnceTheKeptItemsLostTheirProtectionAndNotUnderKeepInventory() {
        MemoryData inventory = item(SWORD.withCrystal(true));
        MemoryData cursor = item(SWORD.withCrystal(true));
        List<MemoryData> kept = new ArrayList<>(List.of(inventory));
        List<Boolean> seen = new ArrayList<>();
        IntSupplier room = () -> {
            seen.add(data.read(inventory).state().crystal());
            return 0;
        };

        assertThat(ProtectionCrystalDeath.settle(kept, List.of(cursor), room, true, LOSE, isProtected, clear))
            .isEqualTo(NOTHING);
        assertThat(seen).isEmpty();
        assertThat(ProtectionCrystalDeath.settle(kept, List.of(cursor), room, false, LOSE, isProtected, clear))
            .isEqualTo(new ProtectionCrystalDeath.Settled(List.of(), List.of(0)));
        assertThat(seen).containsExactly(false);
    }

    @Test
    void theRoomCountsTheStorageSlotsTheServerEmptiesLessTheKeptEntriesNoSlotTakes() {
        List<String> full = Collections.nCopies(36, "stick");

        assertThat(ProtectionCrystalDeath.room(full, List.of(), full)).isZero();
        assertThat(ProtectionCrystalDeath.room(full, List.of(), List.of())).isEqualTo(36);
        assertThat(ProtectionCrystalDeath.room(Arrays.asList("sword", null, "dirt", "stone"), List.of(),
            List.of("sword"))).isEqualTo(3);
        assertThat(ProtectionCrystalDeath.room(Arrays.asList("sword", "sword", null), List.of(), List.of("sword")))
            .isEqualTo(2);
        assertThat(ProtectionCrystalDeath.room(Arrays.asList("sword", null), List.of(), List.of("sword", "bow")))
            .isZero();
        assertThat(ProtectionCrystalDeath.room(Arrays.asList(null, null), List.of(), List.of("bow")))
            .isEqualTo(1);
        assertThat(ProtectionCrystalDeath.room(Collections.singletonList(null), List.of(), List.of("bow", "axe")))
            .isZero();
    }

    @Test
    void theEquipmentSlotsTakeKeptEntriesAfterTheStorageSlots() {
        assertThat(ProtectionCrystalDeath.room(Collections.singletonList(null), Arrays.asList(null, "helmet"),
            List.of("helmet"))).isEqualTo(1);
        assertThat(ProtectionCrystalDeath.room(Collections.singletonList(null), List.of(), List.of("helmet")))
            .isZero();
        assertThat(ProtectionCrystalDeath.room(List.of("helmet"), List.of("helmet"), List.of("helmet"))).isZero();
        assertThat(ProtectionCrystalDeath.room(Arrays.asList("helmet", null), List.of("helmet"),
            List.of("helmet", "helmet"))).isEqualTo(1);
    }

    @Test
    void settledCopiesItsIndices() {
        List<Integer> kept = new ArrayList<>(List.of(1));
        ProtectionCrystalDeath.Settled settled = new ProtectionCrystalDeath.Settled(kept, List.of(2));
        kept.add(3);

        assertThat(settled.kept()).containsExactly(1);
        assertThat(settled.dropped()).containsExactly(2);
    }
}
