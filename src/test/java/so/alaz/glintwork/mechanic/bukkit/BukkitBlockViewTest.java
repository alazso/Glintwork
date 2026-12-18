package so.alaz.glintwork.mechanic.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import so.alaz.glintwork.mechanic.BlockView;
import so.alaz.glintwork.mechanic.Pos;

class BukkitBlockViewTest {

    @Test
    void anItemFrameOnAWallHangsOnTheBlockBehindIt() {
        BoundingBox frame = new BoundingBox(0.125, 64.125, 1.0, 0.875, 64.875, 1.0625);

        assertThat(BukkitBlockView.supports(frame, BlockFace.NORTH)).containsExactly(new Pos(0, 64, 0));
        assertThat(frame).isEqualTo(new BoundingBox(0.125, 64.125, 1.0, 0.875, 64.875, 1.0625));
    }

    @Test
    void aPaintingTwoBlocksWideAndHighHangsOnItsFourWallBlocks() {
        BoundingBox painting = new BoundingBox(0.0, 64.0, 1.0, 2.0, 66.0, 1.0625);

        assertThat(BukkitBlockView.supports(painting, BlockFace.NORTH)).containsExactlyInAnyOrder(new Pos(0, 64, 0),
            new Pos(1, 64, 0), new Pos(0, 65, 0), new Pos(1, 65, 0));
    }

    @Test
    void anItemFrameOnAFloorOrACeilingHangsOnTheBlockBelowOrAbove() {
        BoundingBox floor = new BoundingBox(0.125, 64.0, 0.125, 0.875, 64.0625, 0.875);
        BoundingBox ceiling = new BoundingBox(0.125, 64.9375, 0.125, 0.875, 65.0, 0.875);

        assertThat(BukkitBlockView.supports(floor, BlockFace.DOWN)).containsExactly(new Pos(0, 63, 0));
        assertThat(BukkitBlockView.supports(ceiling, BlockFace.UP)).containsExactly(new Pos(0, 65, 0));
    }

    @Test
    void aPaintingAtNegativeCoordinatesHangsOnTheBlockBehindIt() {
        BoundingBox painting = new BoundingBox(-2.0, 64.0, -5.0, -1.9375, 65.0, -4.0);

        assertThat(BukkitBlockView.supports(painting, BlockFace.WEST)).containsExactly(new Pos(-3, 64, -5));
    }

    @Test
    void aBlockIsReadOnlyInAChunkWhoseEntitiesAreLoadedAndSaysWhetherItIsPassable() {
        World world = mock(World.class);
        Chunk chunk = mock(Chunk.class);
        Block grass = mock(Block.class);
        Block stone = mock(Block.class);
        when(world.getMinHeight()).thenReturn(-64);
        when(world.getMaxHeight()).thenReturn(320);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.getChunkAt(0, 0, false)).thenReturn(chunk);
        when(world.getBlockAt(5, 64, 5)).thenReturn(grass);
        when(world.getBlockAt(6, 64, 5)).thenReturn(stone);
        when(grass.getType()).thenReturn(Material.SHORT_GRASS);
        when(grass.isPassable()).thenReturn(true);
        when(stone.getType()).thenReturn(Material.STONE);
        ItemStack tool = mock(ItemStack.class);

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(world, 0, 0)).thenReturn(true);
            when(chunk.isEntitiesLoaded()).thenReturn(true);
            BukkitBlockView loaded = new BukkitBlockView(world, tool);
            BlockView.Cell open = loaded.cell(new Pos(5, 64, 5), type -> false);
            BlockView.Cell shut = loaded.cell(new Pos(6, 64, 5), type -> false);
            when(chunk.isEntitiesLoaded()).thenReturn(false);
            BlockView.Cell unloaded = new BukkitBlockView(world, tool).cell(new Pos(5, 64, 5), type -> false);

            assertThat(open.access()).isEqualTo(BlockView.Access.READ);
            assertThat(open.type()).isEqualTo("short_grass");
            assertThat(open.passable()).isTrue();
            assertThat(shut.type()).isEqualTo("stone");
            assertThat(shut.passable()).isFalse();
            assertThat(unloaded.access()).isEqualTo(BlockView.Access.UNLOADED);
        }
    }
}
