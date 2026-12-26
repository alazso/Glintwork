package so.alaz.glintwork.mechanic.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.type.PitcherCrop;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import so.alaz.glintwork.mechanic.BlockView;
import so.alaz.glintwork.mechanic.Crops;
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

    @Test
    void aBlockIsHarvestedWhenTheToolOfTheViewIsItsPreferredTool() {
        World world = mock(World.class);
        Block glass = mock(Block.class);
        Block obsidian = mock(Block.class);
        ItemStack tool = mock(ItemStack.class);
        when(world.getBlockAt(1, 64, 1)).thenReturn(glass);
        when(world.getBlockAt(2, 64, 1)).thenReturn(obsidian);
        when(glass.isPreferredTool(tool)).thenReturn(true);
        BukkitBlockView view = new BukkitBlockView(world, tool);

        assertThat(view.harvests(new Pos(1, 64, 1))).isTrue();
        assertThat(view.harvests(new Pos(2, 64, 1))).isFalse();
    }

    private static Block block(World world, int x, int z, Material type, BlockData data) {
        Block block = mock(Block.class);
        when(world.getBlockAt(x, 64, z)).thenReturn(block);
        when(block.getType()).thenReturn(type);
        when(block.getBlockData()).thenReturn(data);
        return block;
    }

    @Test
    void aCropIsReadFromItsAgeAndHalfAndABlockHangsOnTheSideItFacesAlong() {
        World world = mock(World.class);
        Chunk chunk = mock(Chunk.class);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.getChunkAt(0, 0, false)).thenReturn(chunk);
        when(chunk.isEntitiesLoaded()).thenReturn(true);
        Block air = mock(Block.class);
        when(air.getType()).thenReturn(Material.AIR);
        when(air.getBlockData()).thenReturn(mock(BlockData.class));
        when(world.getBlockAt(anyInt(), anyInt(), anyInt())).thenReturn(air);
        Ageable wheat = mock(Ageable.class);
        when(wheat.getAge()).thenReturn(5);
        when(wheat.getMaximumAge()).thenReturn(7);
        block(world, 2, 2, Material.WHEAT, wheat);
        PitcherCrop pitcher = mock(PitcherCrop.class);
        when(pitcher.getAge()).thenReturn(4);
        when(pitcher.getMaximumAge()).thenReturn(4);
        when(pitcher.getHalf()).thenReturn(Bisected.Half.TOP);
        block(world, 4, 2, Material.PITCHER_CROP, pitcher);
        block(world, 6, 2, Material.DIRT, mock(BlockData.class));
        Directional torch = mock(Directional.class);
        when(torch.getFacing()).thenReturn(BlockFace.EAST);
        block(world, 3, 5, Material.WALL_TORCH, torch);
        Directional observer = mock(Directional.class);
        when(observer.getFacing()).thenReturn(BlockFace.EAST);
        when(observer.isOccluding()).thenReturn(true);
        block(world, 9, 5, Material.OBSERVER, observer);
        MultipleFacing vine = mock(MultipleFacing.class);
        when(vine.hasFace(BlockFace.NORTH)).thenReturn(true);
        block(world, 5, 9, Material.VINE, vine);

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(world, 0, 0)).thenReturn(true);
            BukkitBlockView view = new BukkitBlockView(world, mock(ItemStack.class));

            assertThat(view.crop(new Pos(2, 64, 2))).isEqualTo(new Crops.Crop("wheat", 5, 7, false));
            assertThat(view.crop(new Pos(4, 64, 2))).isEqualTo(new Crops.Crop("pitcher_crop", 4, 4, true));
            assertThat(view.crop(new Pos(6, 64, 2))).isNull();
            assertThat(view.attached(new Pos(2, 64, 5))).isTrue();
            assertThat(view.attached(new Pos(4, 64, 5))).isFalse();
            assertThat(view.attached(new Pos(8, 64, 5))).isFalse();
            assertThat(view.attached(new Pos(5, 64, 8))).isTrue();
            assertThat(view.attached(new Pos(5, 64, 10))).isFalse();
            assertThat(view.attached(new Pos(15, 64, 5))).isTrue();
        }
    }
}
