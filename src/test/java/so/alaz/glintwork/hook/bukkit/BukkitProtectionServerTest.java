package so.alaz.glintwork.hook.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.Event;
import org.bukkit.event.block.BlockFertilizeEvent;
import org.bukkit.event.block.BlockGrowEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.PluginManager;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import org.mockito.Mockito;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.hook.ProtectionServer.Outcome;

class BukkitProtectionServerTest {

    private final BukkitProtectionServer server = new BukkitProtectionServer(new DamageWatch());
    private final Player player = Fakes.player("player");
    private final PluginManager plugins = mock(PluginManager.class);
    private final List<Event> fired = new ArrayList<>();
    private Consumer<Event> listener = event -> { };
    private final Block block = mock(Block.class);
    private final Block below = mock(Block.class);
    private final BlockState replaced = mock(BlockState.class);
    private final BlockData grass = mock(BlockData.class);
    private final BlockData farmland = mock(BlockData.class);
    private final BlockData wet = mock(BlockData.class);
    private BlockData current = grass;
    private MockedStatic<Bukkit> bukkit;

    @BeforeEach
    void startServer() {
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(Bukkit::getPluginManager).thenReturn(plugins);
        doAnswer(call -> {
            Event event = call.getArgument(0);
            fired.add(event);
            listener.accept(event);
            return null;
        }).when(plugins).callEvent(any(Event.class));
        when(block.getState()).thenReturn(replaced);
        when(block.getRelative(BlockFace.DOWN)).thenReturn(below);
        when(block.getBlockData()).thenAnswer(call -> current);
        doAnswer(call -> {
            current = call.getArgument(0);
            return null;
        }).when(block).setBlockData(any(BlockData.class), anyBoolean());
        doAnswer(call -> {
            current = call.getArgument(0);
            return null;
        }).when(block).setBlockData(any(BlockData.class));
        when(replaced.update(true, false)).thenAnswer(call -> {
            current = grass;
            return true;
        });
    }

    @AfterEach
    void stopServer() {
        bukkit.close();
        Mockito.framework().clearInlineMocks();
    }

    private <E extends Event> E only(Class<E> type) {
        assertThat(fired).hasSize(1).first().isInstanceOf(type);
        return type.cast(fired.getFirst());
    }

    @Test
    void aUsePassesItsItemHandAndBlockAgainstIntoThePlaceEvent() {
        ItemStack seed = mock(ItemStack.class);
        Block soil = mock(Block.class);

        assertThat(server.placeBlock(player, block, farmland, new Protection.Use(seed, EquipmentSlot.OFF_HAND, soil),
            true)).isEqualTo(Outcome.CHANGED);

        BlockPlaceEvent event = only(BlockPlaceEvent.class);
        assertThat(event.getBlockPlaced()).isSameAs(block);
        assertThat(event.getBlockReplacedState()).isSameAs(replaced);
        assertThat(event.getBlockAgainst()).isSameAs(soil);
        assertThat(event.getItemInHand()).isSameAs(seed);
        assertThat(event.getHand()).isEqualTo(EquipmentSlot.OFF_HAND);
        assertThat(event.getPlayer()).isSameAs(player);
        assertThat(event.canBuild()).isTrue();
        assertThat(current).isSameAs(farmland);
    }

    @Test
    void anItemUseWithAUseNamesItInThePlaceEvent() {
        ItemStack hoe = mock(ItemStack.class);

        assertThat(server.modifyBlock(player, block, farmland, Protection.Change.ITEM_USE,
            new Protection.Use(hoe, EquipmentSlot.HAND, block), true)).isEqualTo(Outcome.CHANGED);

        BlockPlaceEvent event = only(BlockPlaceEvent.class);
        assertThat(event.getBlockAgainst()).isSameAs(block);
        assertThat(event.getItemInHand()).isSameAs(hoe);
        assertThat(event.getHand()).isEqualTo(EquipmentSlot.HAND);
        assertThat(current).isSameAs(farmland);
    }

    @Test
    void withoutAUseThePlaceEventNamesAnItemOfTheBlockInTheMainHandAgainstTheBlockBelow() {
        ItemStack item = mock(ItemStack.class);
        when(farmland.getPlacementMaterial()).thenReturn(Material.WHEAT_SEEDS);

        try (MockedStatic<ItemStack> stacks = mockStatic(ItemStack.class)) {
            stacks.when(() -> ItemStack.of(Material.WHEAT_SEEDS)).thenReturn(item);
            assertThat(server.placeBlock(player, block, farmland, null, true)).isEqualTo(Outcome.CHANGED);
            assertThat(server.modifyBlock(player, block, farmland, Protection.Change.ITEM_USE, null, true))
                .isEqualTo(Outcome.CHANGED);
        }

        assertThat(fired).hasSize(2).allSatisfy(each -> {
            BlockPlaceEvent event = (BlockPlaceEvent) each;
            assertThat(event.getBlockAgainst()).isSameAs(below);
            assertThat(event.getItemInHand()).isSameAs(item);
            assertThat(event.getHand()).isEqualTo(EquipmentSlot.HAND);
        });
    }

    @Test
    void anAllowedPlaceKeepsTheBlockAListenerSetDuringTheEvent() {
        listener = event -> block.setBlockData(wet);

        assertThat(server.modifyBlock(player, block, farmland, Protection.Change.ITEM_USE,
            new Protection.Use(mock(ItemStack.class), EquipmentSlot.HAND, block), true)).isEqualTo(Outcome.CHANGED);

        InOrder order = inOrder(block, replaced, plugins);
        order.verify(block).setBlockData(farmland, false);
        order.verify(plugins).callEvent(any(BlockPlaceEvent.class));
        order.verify(replaced).update(true, false);
        order.verify(block).setBlockData(wet, true);
        verify(block, never()).setBlockData(farmland, true);
        assertThat(current).isSameAs(wet);
    }

    @Test
    void aPlaceThatGoesInAndComesOutUnbuildableWithoutACancelIsNotBuildableAndPutBack() {
        Protection.Use use = new Protection.Use(mock(ItemStack.class), EquipmentSlot.HAND, block);

        assertThat(server.modifyBlock(player, block, farmland, Protection.Change.ITEM_USE, use, false))
            .isEqualTo(Outcome.NOT_BUILDABLE);
        assertThat(only(BlockPlaceEvent.class).canBuild()).isFalse();
        verify(replaced).update(true, false);
        verify(block, never()).setBlockData(any(BlockData.class), Mockito.eq(true));
        assertThat(current).isSameAs(grass);
    }

    @Test
    void aListenerThatAllowsAnUnbuildablePlacePlacesTheBlock() {
        listener = event -> ((BlockPlaceEvent) event).setBuild(true);

        assertThat(server.placeBlock(player, block, farmland,
            new Protection.Use(mock(ItemStack.class), EquipmentSlot.HAND, below), false)).isEqualTo(Outcome.CHANGED);
        assertThat(current).isSameAs(farmland);
    }

    @Test
    void aPluginThatCancelsThePlaceOrMakesItUnbuildableCancelsItAndTheBlockIsPutBack() {
        Protection.Use use = new Protection.Use(mock(ItemStack.class), EquipmentSlot.HAND, below);
        listener = event -> ((BlockPlaceEvent) event).setBuild(false);
        assertThat(server.placeBlock(player, block, farmland, use, true)).isEqualTo(Outcome.CANCELLED);
        assertThat(current).isSameAs(grass);

        listener = event -> ((BlockPlaceEvent) event).setCancelled(true);
        assertThat(server.placeBlock(player, block, farmland, use, true)).isEqualTo(Outcome.CANCELLED);
        assertThat(server.placeBlock(player, block, farmland, use, false)).isEqualTo(Outcome.CANCELLED);
        assertThat(current).isSameAs(grass);
        verify(block, never()).setBlockData(any(BlockData.class), Mockito.eq(true));
    }

    @Test
    void aGrowthFiresTheGrowEventAndThenTheFertilizeEventWithOneState() {
        BlockState grown = state();

        assertThat(server.modifyBlock(player, block, farmland, Protection.Change.GROWTH, null, true))
            .isEqualTo(Outcome.CHANGED);

        assertThat(fired).hasSize(2);
        BlockGrowEvent grow = (BlockGrowEvent) fired.get(0);
        BlockFertilizeEvent fertilize = (BlockFertilizeEvent) fired.get(1);
        assertThat(grow.getBlock()).isSameAs(block);
        assertThat(grow.getNewState()).isSameAs(grown);
        assertThat(fertilize.getBlock()).isSameAs(block);
        assertThat(fertilize.getPlayer()).isSameAs(player);
        assertThat(fertilize.getBlocks()).containsExactly(grown);
        assertThat(grown.getBlockData()).isSameAs(farmland);
        verify(grown).update(true);
    }

    @Test
    void aGrowListenersChangeReachesTheFertilizeEventAndIsApplied() {
        BlockState grown = state();
        List<BlockData> seen = new ArrayList<>();
        listener = event -> {
            if (event instanceof BlockGrowEvent grow) {
                grow.getNewState().setBlockData(wet);
            } else if (event instanceof BlockFertilizeEvent fertilize) {
                seen.add(fertilize.getBlocks().getFirst().getBlockData());
            }
        };

        assertThat(server.modifyBlock(player, block, farmland, Protection.Change.GROWTH, null, true))
            .isEqualTo(Outcome.CHANGED);
        assertThat(seen).containsExactly(wet);
        verify(grown).update(true);
    }

    @Test
    void aCancelOfTheGrowOrTheFertilizeEventChangesNothing() {
        BlockState grown = state();
        listener = event -> {
            if (event instanceof BlockGrowEvent grow) {
                grow.setCancelled(true);
            }
        };
        assertThat(server.modifyBlock(player, block, farmland, Protection.Change.GROWTH, null, true))
            .isEqualTo(Outcome.CANCELLED);
        assertThat(fired).hasSize(1).first().isInstanceOf(BlockGrowEvent.class);

        listener = event -> {
            if (event instanceof BlockFertilizeEvent fertilize) {
                fertilize.setCancelled(true);
            }
        };
        assertThat(server.modifyBlock(player, block, farmland, Protection.Change.GROWTH, null, true))
            .isEqualTo(Outcome.CANCELLED);
        verify(grown, never()).update(anyBoolean());
    }

    @Test
    void aFertilizeListenerThatClearsTheListLeavesTheBlockAsItWas() {
        BlockState grown = state();
        listener = event -> {
            if (event instanceof BlockFertilizeEvent fertilize) {
                fertilize.getBlocks().clear();
            }
        };

        assertThat(server.modifyBlock(player, block, farmland, Protection.Change.GROWTH, null, true))
            .isEqualTo(Outcome.CHANGED);
        verify(grown, never()).update(anyBoolean());
        assertThat(current).isSameAs(grass);
    }

    @Test
    void anotherActorChangesTheBlockThroughItsChangeEventAndNamesNoItem() {
        LivingEntity mob = Fakes.living("mob");

        assertThat(server.placeBlock(mob, block, farmland, null, true)).isEqualTo(Outcome.CHANGED);
        assertThat(only(EntityChangeBlockEvent.class).getBlock()).isSameAs(block);
        assertThat(current).isSameAs(farmland);

        current = grass;
        listener = event -> ((EntityChangeBlockEvent) event).setCancelled(true);
        assertThat(server.modifyBlock(mob, block, farmland, Protection.Change.GROWTH, null, true))
            .isEqualTo(Outcome.CANCELLED);
        assertThat(current).isSameAs(grass);
    }

    @Test
    void aSpawnAsksTheWorldForAMobWithoutRandomTraits() {
        World world = mock(World.class);
        Location place = new Location(world, 0.5, 64, 0.5);
        Zombie zombie = mock(Zombie.class);
        Consumer<Zombie> setup = mob -> { };
        when(world.spawn(place, Zombie.class, false, setup)).thenReturn(zombie);

        assertThat(server.spawn(place, Zombie.class, setup)).isNull();
        when(zombie.isValid()).thenReturn(true);
        assertThat(server.spawn(place, Zombie.class, setup)).isSameAs(zombie);
        assertThat(server.spawn(new Location(null, 0.5, 64, 0.5), Zombie.class, setup)).isNull();
        verify(world, times(2)).spawn(place, Zombie.class, false, setup);
        verifyNoMoreInteractions(world);
    }

    /** A state of the block whose data is what was last set on it. */
    private BlockState state() {
        BlockState state = mock(BlockState.class);
        BlockData[] data = {grass};
        doAnswer(call -> {
            data[0] = call.getArgument(0);
            return null;
        }).when(state).setBlockData(any(BlockData.class));
        when(state.getBlockData()).thenAnswer(call -> data[0]);
        when(block.getState()).thenReturn(state);
        return state;
    }
}
