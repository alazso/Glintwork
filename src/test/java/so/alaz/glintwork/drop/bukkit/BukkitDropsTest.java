package so.alaz.glintwork.drop.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import org.bukkit.Material;
import org.bukkit.block.BlockState;
import org.bukkit.block.Campfire;
import org.bukkit.block.Chest;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.bukkit.loot.LootTable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.drop.DropStats;
import so.alaz.glintwork.drop.DropTransforms;
import so.alaz.glintwork.engine.DropBox;
import so.alaz.taffy.platform.DiagnosticReport;

class BukkitDropsTest {

    private static Inventory inventory(boolean empty) {
        Inventory inventory = mock(Inventory.class);
        when(inventory.isEmpty()).thenReturn(empty);
        return inventory;
    }

    private static Chest chest(boolean empty, boolean lootTable) {
        Chest chest = mock(Chest.class);
        Inventory snapshot = inventory(empty);
        when(chest.getSnapshotInventory()).thenReturn(snapshot);
        when(chest.getLootTable()).thenReturn(lootTable ? mock(LootTable.class) : null);
        return chest;
    }

    private static ShulkerBox shulker(boolean lootTable) {
        ShulkerBox box = mock(ShulkerBox.class);
        Inventory snapshot = inventory(false);
        when(box.getSnapshotInventory()).thenReturn(snapshot);
        when(box.getLootTable()).thenReturn(lootTable ? mock(LootTable.class) : null);
        return box;
    }

    private static Campfire campfire(ItemStack... slots) {
        Campfire campfire = mock(Campfire.class);
        when(campfire.getSize()).thenReturn(slots.length);
        for (int slot = 0; slot < slots.length; slot++) {
            when(campfire.getItem(slot)).thenReturn(slots[slot]);
        }
        return campfire;
    }

    private static ItemStack stack(boolean empty) {
        ItemStack stack = mock(ItemStack.class);
        when(stack.isEmpty()).thenReturn(empty);
        return stack;
    }

    @Test
    void aBlockHeldItemsWhenItsContentsDropBesideIt() {
        assertThat(BukkitDrops.heldItems(chest(false, false))).isTrue();
        assertThat(BukkitDrops.heldItems(chest(true, false))).isFalse();
        assertThat(BukkitDrops.heldItems(chest(true, true))).isTrue();
        assertThat(BukkitDrops.heldItems(shulker(false))).isFalse();
        assertThat(BukkitDrops.heldItems(shulker(true))).isTrue();
        assertThat(BukkitDrops.heldItems(campfire(null, stack(true), stack(false)))).isTrue();
        assertThat(BukkitDrops.heldItems(campfire(null, stack(true)))).isFalse();
        assertThat(BukkitDrops.heldItems(mock(BlockState.class))).isFalse();
    }

    @Test
    void theBoxReadsTheBrokenTypeTheToolTheThreadAndThePlayer() {
        ItemStack silky = mock(ItemStack.class);
        Player player = mock(Player.class);
        PlayerInventory hands = mock(PlayerInventory.class);
        when(player.getInventory()).thenReturn(hands);
        when(hands.getItemInMainHand()).thenReturn(silky);
        when(player.isOnline()).thenReturn(true);
        BlockState ore = mock(BlockState.class);
        when(ore.getType()).thenReturn(Material.IRON_ORE);
        BlockDropItemEvent event = mock(BlockDropItemEvent.class);
        when(event.getBlockState()).thenReturn(ore);
        when(event.getPlayer()).thenReturn(player);
        boolean[] owned = {true};
        BukkitDrops drops = new BukkitDrops(new FurnaceRecipes(Collections::emptyIterator, (source, error) -> { }),
            new DropTransforms(new DropStats()), stack -> stack == silky, entity -> owned[0]);

        DropBox box = drops.box(event);
        assertThat(box.broken()).isEqualTo("iron_ore");
        assertThat(box.silkTouch()).isTrue();
        assertThat(box.heldItems()).isFalse();
        assertThat(box.owned()).isTrue();
        assertThat(box.present()).isTrue();

        when(player.isDead()).thenReturn(true);
        assertThat(drops.box(event).present()).isFalse();
        when(player.isDead()).thenReturn(false);
        when(player.isOnline()).thenReturn(false);
        DropBox left = drops.box(event);
        assertThat(left.owned()).isTrue();
        assertThat(left.present()).isFalse();
        when(player.isOnline()).thenReturn(true);

        owned[0] = false;
        when(hands.getItemInMainHand()).thenReturn(mock(ItemStack.class));
        DropBox elsewhere = drops.box(event);
        assertThat(elsewhere.silkTouch()).isFalse();
        assertThat(elsewhere.owned()).isFalse();
        assertThat(elsewhere.present()).isFalse();
    }

    private final Player player = mock(Player.class);
    private final PlayerInventory hands = mock(PlayerInventory.class);
    private final List<Item> items = new ArrayList<>();
    private final BlockDropItemEvent event = mock(BlockDropItemEvent.class);
    private final DropStats stats = new DropStats();
    private final List<ItemStack> given = new ArrayList<>();
    private final BukkitDrops drops = new BukkitDrops(
        new FurnaceRecipes(Collections::emptyIterator, (source, error) -> { }), new DropTransforms(stats),
        stack -> false, entity -> true);

    /** An unspawned item of one stone that fits the inventory whole, appended to the drops of {@link #event}. */
    private Item stone() {
        ItemStack stone = mock(ItemStack.class);
        when(stone.getAmount()).thenReturn(1);
        when(stone.clone()).thenReturn(stone);
        when(hands.addItem(stone)).thenAnswer(call -> {
            given.add(stone);
            return new HashMap<>();
        });
        Item item = mock(Item.class);
        when(item.getItemStack()).thenReturn(stone);
        items.add(item);
        return item;
    }

    private void dropping() {
        when(player.getInventory()).thenReturn(hands);
        when(player.isOnline()).thenReturn(true);
        when(event.getItems()).thenReturn(items);
        when(event.getPlayer()).thenReturn(player);
    }

    private static DropBox pickup() {
        DropBox box = new DropBox("stone", false, false, true, true);
        box.pickup();
        return box;
    }

    private String pickedUp() {
        return stats.lines(() -> 0).stream().filter(line -> line.label().equals("Picked up"))
            .map(DiagnosticReport.Line::value).findFirst().orElseThrow();
    }

    @Test
    void transformThenSettlePicksTheDropsUp() {
        dropping();
        stone();

        BukkitDrops.Shaped plain = drops.transform(event, new DropBox("stone", false, false, true, true));
        assertThat(plain.offered()).isEmpty();
        drops.settle(event, plain);
        assertThat(items).hasSize(1);
        assertThat(given).isEmpty();

        BukkitDrops.Shaped shaped = drops.transform(event, pickup());
        assertThat(shaped.result()).isEqualTo(DropTransforms.Result.NONE);
        assertThat(items).hasSize(1);
        assertThat(pickedUp()).isEqualTo("0 items, 0 left at the block, 0 already on the ground");

        drops.settle(event, shaped);
        assertThat(items).isEmpty();
        assertThat(pickedUp()).isEqualTo("1 items, 0 left at the block, 0 already on the ground");
    }

    @Test
    void settleTakesOnlyTheItemsTheListHeldWhenTheTransformsRan() {
        dropping();
        Item first = stone();
        Item taken = stone();
        BukkitDrops.Shaped shaped = drops.transform(event, pickup());
        items.remove(taken);
        Item added = stone();

        drops.settle(event, shaped);

        assertThat(shaped.offered()).containsExactly(first, taken);
        assertThat(items).containsExactly(added);
        assertThat(given).containsExactly(first.getItemStack());
    }

    @Test
    void aPlayerWhoLeftOrDiedBeforeTheDropStoodGetsNothing() {
        dropping();
        stone();
        BukkitDrops.Shaped shaped = drops.transform(event, pickup());

        when(player.isOnline()).thenReturn(false);
        drops.settle(event, shaped);
        when(player.isOnline()).thenReturn(true);
        when(player.isDead()).thenReturn(true);
        drops.settle(event, shaped);

        assertThat(items).hasSize(1);
        assertThat(given).isEmpty();
        assertThat(stats.lines(() -> 0)).filteredOn(line -> line.label().equals("Left as they were"))
            .singleElement().satisfies(line -> assertThat(line.value()).endsWith("2 after the player left or died"));
    }
}
