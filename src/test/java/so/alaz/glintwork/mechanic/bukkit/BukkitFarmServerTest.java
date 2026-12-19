package so.alaz.glintwork.mechanic.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Objects;
import org.bukkit.Material;
import org.bukkit.block.Block;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.mechanic.FarmServer;

class BukkitFarmServerTest {

    private final Player player = mock(Player.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final FakeItems items = new FakeItems();
    private final BukkitFarmServer server = new BukkitFarmServer(false, items);
    private final FarmServer.Source source = new FarmServer.Source(3, "wheat", seeds(1), mock(BlockData.class));

    BukkitFarmServerTest() {
        when(player.getInventory()).thenReturn(inventory);
    }

    /** A new plain stack of {@code amount} wheat seeds. */
    private static Stack seeds(int amount) {
        return new Stack(Material.WHEAT_SEEDS, amount, null);
    }

    @Test
    void theShieldRuleAppliesFromMinecraft26Point3On() {
        assertThat(BukkitFarmServer.shieldRule("26.1.2")).isFalse();
        assertThat(BukkitFarmServer.shieldRule("26.2")).isFalse();
        assertThat(BukkitFarmServer.shieldRule("26.3")).isTrue();
        assertThat(BukkitFarmServer.shieldRule("26.3.1")).isTrue();
        assertThat(BukkitFarmServer.shieldRule("27.0")).isTrue();
        assertThat(BukkitFarmServer.shieldRule("1.21.11")).isFalse();
        assertThat(BukkitFarmServer.shieldRule("snapshot")).isFalse();
    }

    @Test
    void aShieldInTheOffHandStopsTheHoeUnderTheShieldRuleUnlessThePlayerSneaks() {
        BukkitFarmServer ruled = new BukkitFarmServer(true, items);
        when(inventory.getItemInOffHand()).thenReturn(new Stack(Material.SHIELD, 1, null));

        assertThat(ruled.shieldStopsTilling(player)).isTrue();
        assertThat(server.shieldStopsTilling(player)).isFalse();

        when(player.isSneaking()).thenReturn(true);
        assertThat(ruled.shieldStopsTilling(player)).isFalse();

        when(player.isSneaking()).thenReturn(false);
        when(inventory.getItemInOffHand()).thenReturn(seeds(4));
        assertThat(ruled.shieldStopsTilling(player)).isFalse();
    }

    @Test
    void theHoeIsACopyOfOneOfAHoeInTheMainHandOnly() {
        Stack hoe = new Stack(Material.DIAMOND_HOE, 1, null);
        when(inventory.getItemInMainHand()).thenReturn(hoe);

        assertThat(server.hoe(player)).isEqualTo(new Stack(Material.DIAMOND_HOE, 1, null)).isNotSameAs(hoe);

        when(inventory.getItemInMainHand()).thenReturn(new Stack(Material.DIAMOND_SHOVEL, 1, null));
        assertThat(server.hoe(player)).isNull();
    }

    @Test
    void aPlainStackOfAnItemThatPlacesABlockIsASeed() {
        when(inventory.getItem(3)).thenReturn(seeds(5));

        FarmServer.Source found = server.source(player, 3);

        assertThat(found).isNotNull();
        assertThat(found.slot()).isEqualTo(3);
        assertThat(found.crop()).isEqualTo("wheat");
        assertThat(found.item()).isEqualTo(seeds(1));
        assertThat(found.data()).isSameAs(items.wheat);
    }

    @Test
    void aRenamedStackAnItemThatPlacesNoBlockAndAnEmptySlotAreNoSeed() {
        when(inventory.getItem(3)).thenReturn(new Stack(Material.WHEAT_SEEDS, 5, "Lucky seeds"));
        assertThat(server.source(player, 3)).isNull();

        when(inventory.getItem(3)).thenReturn(new Stack(Material.DIAMOND_HOE, 1, null));
        assertThat(server.source(player, 3)).isNull();

        when(inventory.getItem(3)).thenReturn(new Stack(Material.AIR, 0, null));
        assertThat(server.source(player, 3)).isNull();

        when(inventory.getItem(3)).thenReturn(null);
        assertThat(server.source(player, 3)).isNull();
    }

    @Test
    void aSlotThatHoldsAnEqualStackAfterThePlaceGivesOneItem() {
        when(inventory.getItem(3)).thenReturn(seeds(5));
        FarmServer.Snapshot before = server.snapshot(player, source);
        when(inventory.getItem(3)).thenReturn(seeds(5));

        assertThat(server.take(player, source, before)).isTrue();

        verify(inventory).setItem(3, seeds(4));
    }

    @Test
    void theLastItemEmptiesTheSlot() {
        when(inventory.getItem(3)).thenReturn(seeds(1));
        FarmServer.Snapshot before = server.snapshot(player, source);
        when(inventory.getItem(3)).thenReturn(seeds(1));

        assertThat(server.take(player, source, before)).isTrue();

        verify(inventory).setItem(3, null);
    }

    @Test
    void aSlotAPluginChangedOrEmptiedGivesNothing() {
        Stack held = seeds(5);
        when(inventory.getItem(3)).thenReturn(held);
        FarmServer.Snapshot before = server.snapshot(player, source);

        held.setAmount(4);
        assertThat(server.take(player, source, before)).isFalse();
        when(inventory.getItem(3)).thenReturn(new Stack(Material.WHEAT_SEEDS, 5, "Lucky seeds"));
        assertThat(server.take(player, source, before)).isFalse();
        when(inventory.getItem(3)).thenReturn(new Stack(Material.BEETROOT_SEEDS, 5, null));
        assertThat(server.take(player, source, before)).isFalse();
        when(inventory.getItem(3)).thenReturn(null);
        assertThat(server.take(player, source, before)).isFalse();

        FarmServer.Snapshot empty = server.snapshot(player, source);
        when(inventory.getItem(3)).thenReturn(seeds(5));
        assertThat(server.take(player, source, empty)).isFalse();

        when(inventory.getItem(3)).thenReturn(new Stack(Material.AIR, 0, null));
        FarmServer.Snapshot air = server.snapshot(player, source);
        when(inventory.getItem(3)).thenReturn(new Stack(Material.AIR, 0, null));
        assertThat(server.take(player, source, air)).isFalse();

        verify(inventory, never()).setItem(anyInt(), any());
    }

    @Test
    void theAgeIsReadOnlyFromABlockOfTheCrop() {
        Block block = mock(Block.class);
        Ageable carrots = mock(Ageable.class);
        when(carrots.getAge()).thenReturn(3);
        when(block.getType()).thenReturn(Material.CARROTS);
        when(block.getBlockData()).thenReturn(carrots);

        assertThat(server.age(block, "carrots")).isEqualTo(3);
        assertThat(server.age(block, "wheat")).isEqualTo(-1);

        when(block.getType()).thenReturn(Material.STONE);
        when(block.getBlockData()).thenReturn(mock(BlockData.class));
        assertThat(server.age(block, "stone")).isEqualTo(-1);
    }

    /**
     * A stack compared as the server compares its stacks, by value: two stacks are equal when they hold the same
     * item, amount and custom name, and similar when they are equal but for the amount. Each copy is a new stack.
     */
    private static final class Stack extends ItemStack {

        private final Material type;
        private final @Nullable String name;
        private int amount;

        Stack(Material type, int amount, @Nullable String name) {
            this.type = type;
            this.amount = amount;
            this.name = name;
        }

        @Override
        public Material getType() {
            return type;
        }

        @Override
        public int getAmount() {
            return amount;
        }

        @Override
        public void setAmount(int amount) {
            this.amount = amount;
        }

        @Override
        public boolean isEmpty() {
            return type == Material.AIR || amount <= 0;
        }

        @Override
        public ItemStack asOne() {
            return asQuantity(1);
        }

        @Override
        public ItemStack asQuantity(int quantity) {
            return new Stack(type, quantity, name);
        }

        @Override
        public Stack clone() {
            return new Stack(type, amount, name);
        }

        @Override
        public boolean isSimilar(@Nullable ItemStack stack) {
            return stack instanceof Stack other && other.type == type && Objects.equals(other.name, name);
        }

        @Override
        public boolean equals(Object other) {
            return other instanceof Stack stack && isSimilar(stack) && stack.amount == amount;
        }

        @Override
        public int hashCode() {
            return Objects.hash(type, amount, name);
        }

        @Override
        public String toString() {
            return amount + " " + type + (name == null ? "" : " named " + name);
        }
    }

    /**
     * Registries in which every item whose name ends in {@code _HOE} is a hoe, a shield is the only item that blocks
     * attacks, and wheat seeds are the only item that places a block: wheat, as {@link #wheat}.
     */
    private static final class FakeItems implements BukkitFarmServer.Items {

        final BlockData wheat = mock(BlockData.class);

        @Override
        public boolean hoe(Material type) {
            return type.name().endsWith("_HOE");
        }

        @Override
        public boolean blocksAttacks(ItemStack stack) {
            return stack.getType() == Material.SHIELD;
        }

        @Override
        public ItemStack plain(Material type) {
            return new Stack(type, 1, null);
        }

        @Override
        public BukkitFarmServer.@Nullable Placed block(Material type) {
            return type == Material.WHEAT_SEEDS ? new BukkitFarmServer.Placed("wheat", wheat) : null;
        }
    }
}
