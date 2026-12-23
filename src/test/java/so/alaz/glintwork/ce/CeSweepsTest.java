package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;
import org.bukkit.Material;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.Furnace;
import org.bukkit.block.Hopper;
import org.bukkit.entity.Player;
import org.bukkit.entity.minecart.StorageMinecart;
import org.bukkit.inventory.DoubleChestInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.ce.SweepCursor.Area;
import so.alaz.glintwork.ce.SweepCursor.Slot;
import so.alaz.glintwork.item.MemoryItem;

class CeSweepsTest {

    private final SweepFixture server = new SweepFixture();
    private final SweepCursor cursor = new SweepCursor();
    private final CeSweepStats stats = new CeSweepStats();
    private final Set<Slot> pending = new HashSet<>();
    private final Set<Slot> skipped = new HashSet<>();
    private final Set<Slot> failing = new HashSet<>();
    private final List<Slot> converted = new ArrayList<>();
    private final AtomicInteger budget = new AtomicInteger(CeSweeps.SERVER_CONVERSIONS_PER_TICK);

    private void step(SweepCursor from) {
        CeSweeps.step(from, skipped::contains, pending::contains, slot -> {
            if (failing.contains(slot)) {
                return false;
            }
            pending.remove(slot);
            converted.add(slot);
            return true;
        }, budget, stats);
    }

    private void fill(Inventory inventory, int from, int to, String fixture) {
        for (int slot = from; slot < to; slot++) {
            inventory.setItem(slot, CeItems.fixture(fixture));
        }
    }

    private long left(Inventory inventory) {
        ItemStack[] slots = server.contents.get(inventory);
        int left = 0;
        for (ItemStack item : slots) {
            if (item != null && CeItems.READ_KEYS.stream().anyMatch(item.getPersistentDataContainer()::has)) {
                left++;
            }
        }
        return left;
    }

    @Test
    void atMostFourConversionsATick() {
        cursor.own(10, 0);
        for (int index = 0; index < 10; index++) {
            pending.add(new Slot(Area.INVENTORY, index));
        }

        step(cursor);

        assertThat(converted).hasSize(CeSweeps.CONVERSIONS_PER_TICK).hasSize(4);
        assertThat(cursor.peek()).isEqualTo(new Slot(Area.INVENTORY, 4));
        step(cursor);
        step(cursor);
        assertThat(converted).hasSize(10);
        assertThat(cursor.done()).isTrue();
        assertThat(stats.convertedCount()).isEqualTo(10);
    }

    @Test
    void atMostThirtyTwoSlotsATick() {
        cursor.own(41, 27);

        step(cursor);

        assertThat(stats.slotCount()).isEqualTo(CeSweeps.SLOTS_PER_TICK).isEqualTo(32);
        assertThat(cursor.peek()).isEqualTo(new Slot(Area.INVENTORY, 32));
        step(cursor);
        assertThat(cursor.peek()).isEqualTo(new Slot(Area.ENDER_CHEST, 23));
        step(cursor);
        assertThat(cursor.done()).isTrue();
        assertThat(stats.slotCount()).isEqualTo(68);
    }

    @Test
    void theServerBudgetStopsAllPlayersTogether() {
        List<SweepCursor> players = new ArrayList<>();
        for (int player = 0; player < 12; player++) {
            SweepCursor own = new SweepCursor();
            own.own(4, 0);
            players.add(own);
        }
        for (int index = 0; index < 4; index++) {
            pending.add(new Slot(Area.INVENTORY, index));
        }
        List<Slot> all = new ArrayList<>();

        for (SweepCursor own : players) {
            CeSweeps.step(own, slot -> false, pending::contains, all::add, budget, stats);
        }

        assertThat(all).hasSize(CeSweeps.SERVER_CONVERSIONS_PER_TICK).hasSize(40);
        assertThat(budget).hasValue(0);
        assertThat(players.get(10).peek()).isEqualTo(new Slot(Area.INVENTORY, 0));
        budget.set(CeSweeps.SERVER_CONVERSIONS_PER_TICK);
        CeSweeps.step(players.get(10), slot -> false, pending::contains, all::add, budget, stats);
        assertThat(all).hasSize(44);
        assertThat(players.get(10).done()).isTrue();
    }

    @Test
    void aSkippedHandSlotIsLeftForTheNextTrigger() {
        cursor.own(3, 0);
        pending.add(new Slot(Area.INVENTORY, 1));
        skipped.add(new Slot(Area.INVENTORY, 1));

        step(cursor);

        assertThat(converted).isEmpty();
        assertThat(cursor.done()).isTrue();
        skipped.clear();
        cursor.own(3, 0);
        step(cursor);
        assertThat(converted).containsExactly(new Slot(Area.INVENTORY, 1));
    }

    @Test
    void aPendingItemThatIsLeftCountsAsLeftAndThePassGoesOn() {
        cursor.own(3, 0);
        pending.add(new Slot(Area.INVENTORY, 0));
        pending.add(new Slot(Area.INVENTORY, 2));
        failing.add(new Slot(Area.INVENTORY, 0));

        step(cursor);

        assertThat(converted).containsExactly(new Slot(Area.INVENTORY, 2));
        assertThat(stats.leftCount()).isEqualTo(1);
        assertThat(stats.convertedCount()).isEqualTo(1);
        assertThat(cursor.done()).isTrue();
    }

    @Test
    void aPassEndsWhenEverySlotWasSeen() {
        cursor.own(5, 2);

        step(cursor);

        assertThat(cursor.done()).isTrue();
        assertThat(stats.slotCount()).isEqualTo(7);
        step(cursor);
        assertThat(stats.slotCount()).isEqualTo(7);
    }

    @Test
    void theStatsGiveTheDiagnosticsLines() {
        stats.converted();
        stats.converted();
        stats.left();
        stats.slot();

        assertThat(stats.lines(true)).extracting(Object::toString).hasSize(4)
            .anyMatch(line -> line.contains("CrazyEnchantments import finalized") && line.contains("yes"))
            .anyMatch(line -> line.contains("Items converted since start") && line.contains("2"))
            .anyMatch(line -> line.contains("Items left in CrazyEnchantments form") && line.contains("1"));
        assertThat(stats.lines(false)).extracting(Object::toString).anyMatch(line -> line.contains("no"));
    }

    @Test
    void theSweepOfAPlayerEndsOnceEverySlotWasSeen() {
        Player steve = server.player(1);
        fill(steve.getInventory(), 0, 6, "items/enchanted-item");
        fill(steve.getEnderChest(), 0, 3, "items/book");
        server.sweeps.start();

        server.sweeps.own(steve);
        assertThat(server.sweeps.running()).isEqualTo(1);
        server.tick();
        assertThat(server.stats.convertedCount()).isEqualTo(4);
        int ticks = 1 + server.settle();

        assertThat(ticks).isEqualTo(3);
        assertThat(server.sweeps.running()).isZero();
        assertThat(left(steve.getInventory())).isZero();
        assertThat(left(steve.getEnderChest())).isZero();
        assertThat(server.stats.convertedCount()).isEqualTo(9);
        assertThat(server.stats.leftCount()).isZero();
        assertThat(server.errors).isEmpty();
    }

    @Test
    void nothingIsSweptBeforeTheFinalizeOrOnStandby() {
        Player steve = server.player(1);
        fill(steve.getInventory(), 0, 3, "items/enchanted-item");
        Inventory chest = server.chest(27);
        server.finalized.set(false);

        server.sweeps.own(steve);
        server.sweeps.opened(steve, chest);
        server.sweeps.all();
        assertThat(server.sweeps.running()).isZero();
        server.finalized.set(true);
        server.standby.set(true);
        server.sweeps.own(steve);
        server.sweeps.closed(steve);

        assertThat(server.sweeps.running()).isZero();
        assertThat(server.steps).isEmpty();
        assertThat(left(steve.getInventory())).isEqualTo(3);
    }

    @Test
    void aSweepThatRunsEndsWhenStandbyStarts() {
        Player steve = server.player(1);
        fill(steve.getInventory(), 0, 9, "items/enchanted-item");
        server.sweeps.own(steve);
        server.tick();
        server.standby.set(true);

        server.tick();

        assertThat(server.sweeps.running()).isZero();
        assertThat(server.steps).isEmpty();
        assertThat(left(steve.getInventory())).isEqualTo(5);
    }

    @Test
    void theSweepWaitsWhileAnExchangeIsInFlight() {
        Player steve = server.player(1);
        fill(steve.getInventory(), 0, 3, "items/enchanted-item");
        server.busy.add(steve.getUniqueId());

        server.sweeps.own(steve);
        server.tick();
        server.tick();
        assertThat(left(steve.getInventory())).isEqualTo(3);
        assertThat(server.sweeps.running()).isEqualTo(1);
        server.busy.clear();
        server.settle();

        assertThat(left(steve.getInventory())).isZero();
    }

    @Test
    void theSweepWaitsWhileThePlayerSeesAMenuOfAPlugin() {
        Player steve = server.player(1);
        fill(steve.getInventory(), 0, 3, "items/enchanted-item");
        Inventory menu = server.inventory(Inventory.class, 54, mock(InventoryHolder.class));
        fill(menu, 0, 3, "items/book");
        server.show(steve, menu);

        server.sweeps.opened(steve, menu);
        assertThat(server.sweeps.running()).isZero();
        server.sweeps.own(steve);
        server.tick();
        server.tick();
        assertThat(left(steve.getInventory())).isEqualTo(3);
        server.show(steve, null);
        server.sweeps.closed(steve);
        server.settle();

        assertThat(left(steve.getInventory())).isZero();
        assertThat(left(menu)).isEqualTo(3);
    }

    @Test
    void theEnderChestOfAnotherPlayerIsNeverTouched() {
        Player steve = server.player(1);
        Player alex = server.player(2);
        fill(alex.getEnderChest(), 0, 3, "items/book");
        fill(steve.getInventory(), 0, 1, "items/book");
        server.show(steve, alex.getEnderChest());

        server.sweeps.opened(steve, alex.getEnderChest());
        server.sweeps.own(steve);
        server.tick();
        server.tick();

        assertThat(left(alex.getEnderChest())).isEqualTo(3);
        assertThat(left(steve.getInventory())).isEqualTo(1);
        server.show(steve, steve.getEnderChest());
        server.settle();
        assertThat(left(steve.getInventory())).isZero();
    }

    @Test
    void theHandsAreLeftAloneWhileAnItemIsInUse() {
        Player steve = server.player(1);
        when(steve.getInventory().getHeldItemSlot()).thenReturn(2);
        fill(steve.getInventory(), 2, 3, "items/enchanted-item");
        fill(steve.getInventory(), CeSweeps.OFF_HAND, CeSweeps.OFF_HAND + 1, "items/enchanted-item");
        fill(steve.getInventory(), 5, 6, "items/enchanted-item");
        fill(steve.getEnderChest(), 2, 3, "items/book");
        server.active.add(steve);

        server.sweeps.own(steve);
        server.settle();
        assertThat(left(steve.getInventory())).isEqualTo(2);
        assertThat(left(steve.getEnderChest())).isZero();
        server.active.clear();
        server.sweeps.own(steve);
        server.settle();

        assertThat(left(steve.getInventory())).isZero();
    }

    @Test
    void aContainerOfAnotherRegionIsDropped() {
        Player steve = server.player(1);
        Inventory chest = server.chest(27);
        fill(chest, 0, 9, "items/book");
        server.show(steve, chest);
        server.sweeps.opened(steve, chest);
        server.tick();
        assertThat(left(chest)).isEqualTo(5);

        server.unowned.add(chest.getLocation());
        server.settle();

        assertThat(left(chest)).isEqualTo(5);
        assertThat(server.sweeps.running()).isZero();
    }

    @Test
    void bothHalvesOfADoubleChestMustBeOwned() {
        Player steve = server.player(1);
        DoubleChestInventory chest = server.inventory(DoubleChestInventory.class, 54,
            mock(DoubleChest.class));
        Inventory left = server.chest(27);
        Inventory right = server.chest(27);
        when(chest.getLeftSide()).thenReturn(left);
        when(chest.getRightSide()).thenReturn(right);
        fill(chest, 0, 9, "items/book");
        server.show(steve, chest);
        server.sweeps.opened(steve, chest);
        server.tick();
        assertThat(left(chest)).isEqualTo(5);

        server.unowned.add(right.getLocation());
        server.settle();

        assertThat(left(chest)).isEqualTo(5);
    }

    @Test
    void aChestMinecartIsSweptWhileItsEntityIsOwned() {
        Player steve = server.player(1);
        StorageMinecart cart = mock(StorageMinecart.class);
        Inventory inside = server.inventory(Inventory.class, 27, cart);
        fill(inside, 0, 6, "items/book");
        server.show(steve, inside);

        server.sweeps.opened(steve, inside);
        server.tick();
        assertThat(left(inside)).isEqualTo(2);
        when(server.server.isOwnedByCurrentRegion(cart)).thenReturn(false);
        server.settle();

        assertThat(left(inside)).isEqualTo(2);
    }

    @Test
    void onlyBlocksAndEntitiesThatHoldItemsAreContainers() {
        Player steve = server.player(1);

        assertThat(CeSweeps.container(server.chest(27))).isTrue();
        assertThat(CeSweeps.container(server.inventory(Inventory.class, 5, mock(Hopper.class)))).isTrue();
        assertThat(CeSweeps.container(server.inventory(Inventory.class, 54,
            mock(DoubleChest.class)))).isTrue();
        assertThat(CeSweeps.container(server.inventory(Inventory.class, 27,
            mock(StorageMinecart.class)))).isTrue();
        assertThat(CeSweeps.container(server.inventory(Inventory.class, 27, null))).isFalse();
        assertThat(CeSweeps.container(server.inventory(Inventory.class, 27,
            mock(InventoryHolder.class)))).isFalse();
        assertThat(CeSweeps.container(server.inventory(Inventory.class, 27, steve))).isFalse();
        assertThat(CeSweeps.container(server.inventory(Inventory.class, 3, mock(Furnace.class)))).isFalse();
        assertThat(CeSweeps.container(steve.getEnderChest())).isFalse();
    }

    @Test
    void aPlayerWhoLeavesEndsTheSweep() {
        Player steve = server.player(1);
        fill(steve.getInventory(), 0, 9, "items/enchanted-item");
        server.sweeps.own(steve);
        server.tick();

        server.sweeps.left(steve);
        server.sweeps.left(steve);

        assertThat(server.sweeps.running()).isZero();
        assertThat(server.steps).isEmpty();
        assertThat(left(steve.getInventory())).isEqualTo(5);
    }

    @Test
    void aPlayerWhoseTaskRetiresOrIsRefusedHasNoSweep() {
        Player steve = server.player(1);
        server.sweeps.own(steve);
        server.retirements.get(steve).run();
        assertThat(server.sweeps.running()).isZero();

        server.refuseTasks = true;
        server.sweeps.own(steve);

        assertThat(server.sweeps.running()).isZero();
    }

    @Test
    void closingEndsEverySweepAndTheRefill() {
        Player steve = server.player(1);
        fill(steve.getInventory(), 0, 9, "items/enchanted-item");
        server.sweeps.start();
        server.sweeps.start();
        server.sweeps.own(steve);
        assertThat(server.refill).isNotNull();

        server.sweeps.close();

        assertThat(server.sweeps.running()).isZero();
        assertThat(server.steps).isEmpty();
        assertThat(server.refill).isNull();
    }

    @Test
    void fortyConversionsATickOnTheWholeServer() {
        List<Player> players = new ArrayList<>();
        for (int number = 1; number <= 12; number++) {
            Player player = server.player(number);
            fill(player.getInventory(), 0, 8, "items/enchanted-item");
            players.add(player);
        }
        server.sweeps.start();
        server.sweeps.all();
        assertThat(server.sweeps.running()).isEqualTo(12);

        server.tick();
        assertThat(server.stats.convertedCount()).isEqualTo(CeSweeps.SERVER_CONVERSIONS_PER_TICK);
        server.tick();
        assertThat(server.stats.convertedCount()).isEqualTo(80);
        server.settle();

        assertThat(server.stats.convertedCount()).isEqualTo(96);
        assertThat(players).allSatisfy(player -> assertThat(left(player.getInventory())).isZero());
    }

    @Test
    void anItemThatDoesNotKeepItsDataStaysInItsSlot() {
        Player steve = server.player(1);
        ItemStack broken = new MemoryItem(Material.DIAMOND_SWORD, 1,
            CeItems.fixture("items/enchanted-item").data()) {
            @Override
            public MemoryItem clone() {
                MemoryItem copy = super.clone();
                copy.setAmount(2);
                return copy;
            }
        };
        steve.getInventory().setItem(0, broken);
        fill(steve.getInventory(), 1, 2, "items/book");

        server.sweeps.own(steve);
        server.settle();

        assertThat(steve.getInventory().getItem(0)).isSameAs(broken);
        assertThat(server.stats.leftCount()).isEqualTo(1);
        assertThat(server.stats.convertedCount()).isEqualTo(1);
        assertThat(server.errors).hasSize(1);
    }
}
