package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

class BlockPlannerTest {

    private static final Pos ORIGIN = new Pos(0, 64, 0);
    private static final BlockSet STONE = new BlockSet(Set.of("stone", "granite", "chest"), Set.of("granite"));
    private static final BlockSet ORES = new BlockSet(Set.of("coal_ore", "iron_ore"), Set.of());
    private static final BlockSet LOGS = new BlockSet(Set.of("oak_log"), Set.of());
    private static final BlockSet MIXED = new BlockSet(Set.of("oak_log", "spruce_log"), Set.of());
    private static final BlockSet LEAVES = new BlockSet(Set.of("oak_leaves", "shroomlight"), Set.of());
    private static final BlockSet STEMS = new BlockSet(Set.of("crimson_stem"), Set.of());
    private static final BlockSet CAPS = new BlockSet(Set.of("nether_wart_block", "warped_wart_block"), Set.of());

    private final FakeWorld world = new FakeWorld();

    private static List<Pos> positions(Plan plan) {
        return plan.blocks().stream().map(Plan.Planned::pos).toList();
    }

    @Test
    void anAreaTakesTheSquareAroundTheMinedBlockNearestFirst() {
        world.fill(new Pos(-2, 60, -2), new Pos(2, 64, 2), "stone");

        Plan plan = BlockPlanner.area(world, ORIGIN, BlockFace.UP, 1, 1, STONE, 100);

        assertThat(positions(plan)).containsExactly(new Pos(0, 64, 1), new Pos(-1, 64, 0), new Pos(1, 64, 0),
            new Pos(0, 64, -1), new Pos(-1, 64, 1), new Pos(1, 64, 1), new Pos(-1, 64, -1), new Pos(1, 64, -1));
        assertThat(plan.blocks()).allSatisfy(planned -> assertThat(planned.type()).isEqualTo("stone"));
        assertThat(plan.capped()).isFalse();
        assertThat(plan.searchLimit()).isFalse();
        assertThat(plan.skipped()).isEmpty();
    }

    @Test
    void anAreaGoesDeeperIntoTheBlockFromTheFaceThatWasDug() {
        world.fill(new Pos(-2, 60, -2), new Pos(2, 68, 2), "stone");

        Plan down = BlockPlanner.area(world, ORIGIN, BlockFace.UP, 1, 3, STONE, 100);
        Plan north = BlockPlanner.area(new FakeWorld().fill(new Pos(-2, 60, -2), new Pos(2, 68, 2), "stone"),
            ORIGIN, BlockFace.NORTH, 1, 2, STONE, 100);
        Plan west = BlockPlanner.area(new FakeWorld().fill(new Pos(-2, 60, -2), new Pos(2, 68, 2), "stone"),
            ORIGIN, BlockFace.WEST, 0, 3, STONE, 100);

        assertThat(down.blocks()).hasSize(26);
        assertThat(positions(down)).allSatisfy(pos -> assertThat(pos.y()).isBetween(62, 64));
        assertThat(positions(north)).hasSize(17).allSatisfy(pos -> assertThat(pos.z()).isBetween(0, 1));
        assertThat(positions(west)).containsExactly(new Pos(1, 64, 0), new Pos(2, 64, 0));
    }

    @Test
    void anAreaFromTheBottomSouthOrEastFaceDigsAwayFromThatFace() {
        world.fill(new Pos(-4, 60, -4), new Pos(4, 68, 4), "stone");

        Plan up = BlockPlanner.area(world, ORIGIN, BlockFace.DOWN, 1, 2, STONE, 100);
        Plan north = BlockPlanner.area(world, ORIGIN, BlockFace.SOUTH, 0, 3, STONE, 100);
        Plan west = BlockPlanner.area(world, ORIGIN, BlockFace.EAST, 0, 3, STONE, 100);
        Plan wide = BlockPlanner.area(world, ORIGIN, BlockFace.UP, BlockPlanner.MAX_RADIUS, 1, STONE, 100);

        assertThat(positions(up)).hasSize(17).allSatisfy(pos -> {
            assertThat(pos.y()).isBetween(64, 65);
            assertThat(pos.horizontal(ORIGIN)).isLessThanOrEqualTo(1);
        });
        assertThat(positions(north)).containsExactly(new Pos(0, 64, -1), new Pos(0, 64, -2));
        assertThat(positions(west)).containsExactly(new Pos(-1, 64, 0), new Pos(-2, 64, 0));
        assertThat(positions(wide)).hasSize(48).allSatisfy(pos -> {
            assertThat(pos.y()).isEqualTo(64);
            assertThat(pos.horizontal(ORIGIN)).isLessThanOrEqualTo(BlockPlanner.MAX_RADIUS);
        });
        assertThat(positions(wide).subList(24, 48)).allSatisfy(pos ->
            assertThat(pos.horizontal(ORIGIN)).isEqualTo(BlockPlanner.MAX_RADIUS));
    }

    @Test
    void anAreaPassesOverWhatTheGroupDoesNotHoldAndStopsAtItsLimit() {
        world.fill(new Pos(-1, 64, -1), new Pos(1, 64, 1), "stone");
        world.set(new Pos(1, 64, 0), "dirt");
        world.set(new Pos(-1, 64, 0), "granite");

        Plan all = BlockPlanner.area(world, ORIGIN, BlockFace.DOWN, 1, 1, STONE, 100);
        Plan capped = BlockPlanner.area(world, ORIGIN, BlockFace.DOWN, 1, 1, STONE, 2);

        assertThat(all.blocks()).hasSize(6);
        assertThat(all.skipped()).isEmpty();
        assertThat(positions(capped)).containsExactly(new Pos(0, 64, 1), new Pos(0, 64, -1));
        assertThat(capped.capped()).isTrue();
    }

    @Test
    void aChestAndTheBlocksThatHoldItUpAreLeftInPlace() {
        world.fill(new Pos(-1, 64, -1), new Pos(1, 64, 1), "stone");
        world.set(new Pos(1, 64, 1), "chest");
        world.entities.add(new Pos(1, 64, 1));
        world.set(new Pos(-1, 64, -1), "bedrockish");
        world.set(new Pos(-1, 64, 1), "stone");
        world.unbreakable.add(new Pos(-1, 64, 1));
        world.wrongTool.add(new Pos(1, 64, -1));

        Plan plan = BlockPlanner.area(world, ORIGIN, BlockFace.UP, 1, 1, STONE, 100);

        assertThat(positions(plan)).containsExactly(new Pos(-1, 64, 0), new Pos(0, 64, -1));
        assertThat(plan.skipped(Skip.BLOCK_ENTITY)).isEqualTo(1);
        assertThat(plan.skipped(Skip.SUPPORTS_BLOCK_ENTITY)).isEqualTo(2);
        assertThat(plan.skipped(Skip.UNBREAKABLE)).isEqualTo(1);
        assertThat(plan.skipped(Skip.WRONG_TOOL)).isEqualTo(1);
    }

    @Test
    void aBlockAnItemFrameHangsOnIsLeft() {
        world.fill(new Pos(-1, 64, -1), new Pos(1, 64, 1), "stone");
        world.hanging.add(new Pos(1, 64, 0));

        Plan plan = BlockPlanner.area(world, ORIGIN, BlockFace.UP, 1, 1, STONE, 100);

        assertThat(plan.blocks()).hasSize(7);
        assertThat(positions(plan)).doesNotContain(new Pos(1, 64, 0));
        assertThat(plan.skipped(Skip.HOLDS_HANGING)).isEqualTo(1);
        assertThat(plan.skipped()).hasSize(1);
    }

    @Test
    void aPositionOutsideTheWorldOrInAChunkThatCannotBeReadIsLeft() {
        world.fill(new Pos(-1, FakeWorld.MIN_Y, -1), new Pos(1, FakeWorld.MIN_Y + 1, 1), "stone");
        world.fill(new Pos(14, 64, -1), new Pos(17, 64, 1), "stone");
        world.unloaded.add(FakeWorld.chunk(1, 0));
        world.unowned.add(FakeWorld.chunk(1, -1));

        Plan bottom = BlockPlanner.area(world, new Pos(0, FakeWorld.MIN_Y + 1, 0), BlockFace.UP, 1, 3, STONE, 100);
        Plan edge = BlockPlanner.area(world, new Pos(15, 64, 0), BlockFace.UP, 1, 1, STONE, 100);

        assertThat(bottom.blocks()).hasSize(17);
        assertThat(positions(edge)).containsExactly(new Pos(15, 64, 1), new Pos(14, 64, 0), new Pos(15, 64, -1),
            new Pos(14, 64, 1), new Pos(14, 64, -1));
        assertThat(edge.unloadedChunks()).isEqualTo(1);
        assertThat(edge.unownedChunks()).isEqualTo(1);
    }

    @Test
    void aVeinFollowsFacesEdgesAndCornersNearestFirst() {
        world.set(new Pos(1, 65, 1), "coal_ore");
        world.set(new Pos(2, 66, 2), "coal_ore");
        world.set(new Pos(0, 63, 0), "iron_ore");
        world.set(new Pos(5, 64, 0), "coal_ore");

        Plan plan = BlockPlanner.vein(world, ORIGIN, "coal_ore", 4, ORES, false, 100);
        Plan coal = BlockPlanner.vein(world, ORIGIN, "coal_ore", 4, ORES, true, 100);

        assertThat(positions(plan)).containsExactly(new Pos(0, 63, 0), new Pos(1, 65, 1), new Pos(2, 66, 2));
        assertThat(positions(coal)).containsExactly(new Pos(1, 65, 1), new Pos(2, 66, 2));
    }

    @Test
    void aVeinStopsAtItsDepthItsLimitAndItsReach() {
        world.fill(new Pos(1, 64, 0), new Pos(30, 64, 0), "coal_ore");

        assertThat(positions(BlockPlanner.vein(world, ORIGIN, "coal_ore", 2, ORES, false, 100)))
            .containsExactly(new Pos(1, 64, 0), new Pos(2, 64, 0));
        Plan capped = BlockPlanner.vein(world, ORIGIN, "coal_ore", 10, ORES, false, 3);
        assertThat(positions(capped)).containsExactly(new Pos(1, 64, 0), new Pos(2, 64, 0), new Pos(3, 64, 0));
        assertThat(capped.capped()).isTrue();
        Plan far = BlockPlanner.vein(world, ORIGIN, "coal_ore", 40, ORES, false, 100);
        assertThat(far.blocks()).hasSize(BlockPlanner.REACH);
        assertThat(far.capped()).isFalse();
    }

    @Test
    void aVeinDoesNotWalkThroughABlockItLeaves() {
        world.fill(new Pos(1, 64, 0), new Pos(4, 64, 0), "coal_ore");
        world.wrongTool.add(new Pos(1, 64, 0));

        Plan plan = BlockPlanner.vein(world, ORIGIN, "coal_ore", 8, ORES, false, 100);

        assertThat(plan.blocks()).isEmpty();
        assertThat(plan.skipped(Skip.WRONG_TOOL)).isEqualTo(1);
    }

    @Test
    void aSearchReadsEachPositionOnceAndAtMostTheReadLimit() {
        world.fill(new Pos(-12, 52, -12), new Pos(12, 76, 12), "coal_ore");

        Plan plan = BlockPlanner.vein(world, ORIGIN, "coal_ore", 40, ORES, false, 100_000);

        assertThat(plan.searchLimit()).isTrue();
        assertThat(world.read).hasSize(BlockPlanner.MAX_READS);
        assertThat(new HashSet<>(world.read)).hasSize(BlockPlanner.MAX_READS);
        assertThat(world.read).doesNotContain(ORIGIN);
    }

    @Test
    void theSameBlocksGiveTheSamePlan() {
        world.fill(new Pos(-3, 60, -3), new Pos(3, 68, 3), "iron_ore");
        FakeWorld copy = new FakeWorld();
        for (int y = 68; y >= 60; y--) {
            copy.fill(new Pos(3, y, 3), new Pos(-3, y, -3), "iron_ore");
        }

        assertThat(BlockPlanner.vein(world, ORIGIN, "iron_ore", 3, ORES, false, 40))
            .isEqualTo(BlockPlanner.vein(copy, ORIGIN, "iron_ore", 3, ORES, false, 40));
    }

    @Test
    void plansSayWhetherTheyAreConnected() {
        tree();
        world.fill(new Pos(-1, 64, 1), new Pos(1, 64, 1), "stone");
        world.set(new Pos(1, 64, -1), "coal_ore");

        Plan area = BlockPlanner.area(world, ORIGIN, BlockFace.UP, 1, 1, STONE, 100);
        Plan vein = BlockPlanner.vein(world, ORIGIN, "coal_ore", 4, ORES, false, 100);
        Plan tree = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 100);
        Plan logs = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, null, 100);

        assertThat(List.of(area, vein, tree, logs)).allSatisfy(plan -> {
            assertThat(plan.origin()).isEqualTo(ORIGIN);
            assertThat(plan.blocks()).isNotEmpty();
        });
        assertThat(area.connected()).isFalse();
        assertThat(vein.connected()).isTrue();
        assertThat(tree.connected()).isTrue();
        assertThat(logs.connected()).isTrue();
    }

    @Test
    void noMiningPlanIsAPlanOfCrops() {
        tree();
        world.fill(new Pos(-1, 64, 1), new Pos(1, 64, 1), "stone");
        world.set(new Pos(1, 64, -1), "coal_ore");

        assertThat(List.of(BlockPlanner.area(world, ORIGIN, BlockFace.UP, 1, 1, STONE, 100),
            BlockPlanner.vein(world, ORIGIN, "coal_ore", 4, ORES, false, 100),
            BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 100),
            BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, null, 100)))
            .allSatisfy(plan -> assertThat(plan.crops()).isFalse());
    }

    /** A trunk from y 64 to 70 with leaves around its top, and logs below the mined one. */
    private void tree() {
        world.fill(new Pos(0, 60, 0), new Pos(0, 70, 0), "oak_log");
        world.fill(new Pos(-2, 68, -2), new Pos(2, 71, 2), "oak_leaves");
        world.fill(new Pos(0, 68, 0), new Pos(0, 70, 0), "oak_log");
        world.set(new Pos(1, 63, 0), "oak_log");
    }

    @Test
    void aTreeTakesTheLogsAboveTheMinedOneAndNeverTheLeaves() {
        tree();
        world.set(new Pos(3, 69, 0), "oak_log");

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 100);

        assertThat(positions(plan)).containsExactly(new Pos(0, 65, 0), new Pos(0, 66, 0), new Pos(0, 67, 0),
            new Pos(0, 68, 0), new Pos(0, 69, 0), new Pos(0, 70, 0));
        assertThat(plan.noCanopy()).isFalse();
        assertThat(world.read).noneMatch(pos -> pos.y() < 64);
        assertThat(world.read).doesNotContain(new Pos(3, 69, 0), new Pos(4, 69, 0));
    }

    @Test
    void aTrunkTwoBlocksWideIsTakenWhole() {
        world.fill(new Pos(-2, 69, -2), new Pos(3, 72, 3), "oak_leaves");
        world.fill(new Pos(0, 64, 0), new Pos(1, 70, 1), "oak_log");

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 100);

        assertThat(plan.blocks()).hasSize(27).allSatisfy(planned -> assertThat(planned.type()).isEqualTo("oak_log"));
        assertThat(positions(plan)).doesNotContain(ORIGIN);
        assertThat(plan.noCanopy()).isFalse();
    }

    @Test
    void aTreeWalksNoFurtherThanItsReach() {
        world.set(ORIGIN, "oak_log");
        world.fill(new Pos(0, 65, 0), new Pos(30, 65, 0), "oak_log");

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 2);

        assertThat(plan.noCanopy()).isTrue();
        assertThat(plan.blocks()).isEmpty();
        assertThat(world.read).isNotEmpty()
            .allSatisfy(pos -> assertThat(pos.horizontal(ORIGIN)).isLessThanOrEqualTo(BlockPlanner.REACH))
            .anySatisfy(pos -> assertThat(pos.horizontal(ORIGIN)).isEqualTo(BlockPlanner.REACH));
    }

    @Test
    void aTreeStopsAtTheReadLimit() {
        world.fill(new Pos(-16, 64, -16), new Pos(16, 80, 16), "oak_log");

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 2);

        assertThat(plan.searchLimit()).isTrue();
        assertThat(world.read).hasSize(BlockPlanner.MAX_READS);
        assertThat(plan.noCanopy()).isTrue();
    }

    @Test
    void aTreeAtItsLimitDoesNotCountTheLogsItWalksPast() {
        tree();
        world.set(new Pos(1, 66, 0), "oak_log");
        world.wrongTool.add(new Pos(1, 66, 0));

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 1);

        assertThat(positions(plan)).containsExactly(new Pos(0, 65, 0));
        assertThat(world.read).contains(new Pos(1, 66, 0));
        assertThat(plan.skipped()).isEmpty();
        assertThat(plan.capped()).isTrue();
    }

    @Test
    void aTreeAtItsLimitWalksOnUntilItMeetsTheCanopy() {
        tree();

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 2);

        assertThat(positions(plan)).containsExactly(new Pos(0, 65, 0), new Pos(0, 66, 0));
        assertThat(plan.capped()).isTrue();
        assertThat(plan.noCanopy()).isFalse();
    }

    @Test
    void logsWithoutNaturalLeavesAreTakenForABuild() {
        world.fill(new Pos(0, 64, 0), new Pos(4, 66, 0), "oak_log");
        world.set(new Pos(0, 67, 0), "oak_leaves");
        world.placed.add(new Pos(0, 67, 0));

        Plan cabin = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 2);
        Plan anyLogs = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, null, 100);
        Plan cappedLogs = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, null, 3);

        assertThat(cabin.blocks()).isEmpty();
        assertThat(cabin.noCanopy()).isTrue();
        assertThat(cabin.capped()).isFalse();
        assertThat(anyLogs.blocks()).hasSize(14);
        assertThat(anyLogs.noCanopy()).isFalse();
        assertThat(cappedLogs.blocks()).hasSize(3);
        assertThat(cappedLogs.capped()).isTrue();
    }

    @Test
    void aLogTheToolCannotHarvestEndsTheWalkThere() {
        world.fill(new Pos(0, 64, 0), new Pos(0, 66, 0), "oak_log");
        world.set(new Pos(0, 67, 0), "oak_leaves");
        world.set(new Pos(1, 65, 0), "oak_log");
        world.wrongTool.add(new Pos(1, 65, 0));
        world.set(new Pos(2, 66, 0), "oak_log");

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 100);

        assertThat(positions(plan)).containsExactly(new Pos(0, 65, 0), new Pos(0, 66, 0));
        assertThat(plan.skipped(Skip.WRONG_TOOL)).isEqualTo(1);
        assertThat(world.read).doesNotContain(new Pos(2, 66, 0));
    }

    @Test
    void shroomlightBesideTheTopOfAStemIsNoCanopy() {
        world.fill(new Pos(0, 64, 0), new Pos(0, 68, 0), "oak_log");
        world.set(new Pos(1, 68, 0), "shroomlight");

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 100);

        assertThat(plan.noCanopy()).isTrue();
        assertThat(plan.blocks()).isEmpty();
    }

    @Test
    void naturalLeavesBesideALogWallAreNoCanopy() {
        world.fill(new Pos(0, 64, 0), new Pos(4, 66, 0), "oak_log");
        world.set(new Pos(5, 65, 0), "oak_leaves");
        world.set(new Pos(2, 65, 1), "oak_leaves");

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 100);

        assertThat(plan.noCanopy()).isTrue();
        assertThat(plan.blocks()).isEmpty();
    }

    @Test
    void aLeafBesideATrunkBelowItsTopIsNoCanopy() {
        world.fill(new Pos(0, 64, 0), new Pos(0, 70, 0), "oak_log");
        world.set(new Pos(1, 66, 0), "oak_leaves");

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 100);

        assertThat(plan.noCanopy()).isTrue();
        assertThat(plan.blocks()).isEmpty();
    }

    @Test
    void aLogWithAnotherLogAboveItIsNoCrown() {
        world.fill(new Pos(0, 64, 0), new Pos(0, 66, 0), "oak_log");
        world.set(new Pos(1, 67, 0), "oak_log");
        world.set(new Pos(0, 67, 0), "oak_leaves");

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 100);

        assertThat(plan.noCanopy()).isTrue();
        assertThat(plan.blocks()).isEmpty();
    }

    @Test
    void aCrownThatCannotBeReadIsNoCrown() {
        Pos origin = new Pos(15, 64, 0);
        world.fill(origin, new Pos(15, 66, 0), "oak_log");
        world.fill(new Pos(14, 67, 0), new Pos(15, 67, 0), "oak_leaves");
        world.unloaded.add(FakeWorld.chunk(1, 0));

        Plan plan = BlockPlanner.tree(world, origin, "oak_log", LOGS, false, LEAVES, 100);

        assertThat(plan.noCanopy()).isTrue();
        assertThat(plan.blocks()).isEmpty();
        assertThat(plan.unloadedChunks()).isEqualTo(1);
    }

    @Test
    void aSolidBlockRightOnTopOfALogIsNoCrown() {
        world.fill(new Pos(0, 64, 0), new Pos(4, 66, 0), "oak_log");
        world.fill(new Pos(0, 67, 0), new Pos(4, 67, 0), "oak_planks");
        world.set(new Pos(2, 67, 1), "oak_leaves");

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 100);

        assertThat(plan.noCanopy()).isTrue();
        assertThat(plan.blocks()).isEmpty();
    }

    @Test
    void aSillUnderGlassIsNoCrown() {
        world.fill(new Pos(0, 64, 0), new Pos(6, 67, 0), "oak_log");
        world.fill(new Pos(2, 66, 0), new Pos(4, 66, 0), "glass");
        world.set(new Pos(3, 66, 1), "oak_leaves");

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 100);

        assertThat(plan.noCanopy()).isTrue();
        assertThat(plan.blocks()).isEmpty();
    }

    @Test
    void aLeafOnTheMinedLogIsNoCrown() {
        world.set(ORIGIN, "oak_log");
        world.set(new Pos(0, 65, 0), "oak_leaves");

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 100);

        assertThat(plan.noCanopy()).isTrue();
        assertThat(plan.blocks()).isEmpty();
    }

    @Test
    void aRowAtTheLevelOfTheMinedLogIsNotWalked() {
        world.fill(new Pos(-1, 64, -1), new Pos(1, 64, 1), "oak_log");
        world.fill(new Pos(2, 64, 0), new Pos(8, 64, 0), "oak_log");
        world.fill(new Pos(0, 64, 0), new Pos(0, 68, 0), "oak_log");
        world.fill(new Pos(-1, 69, -1), new Pos(1, 69, 1), "oak_leaves");

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 100);

        assertThat(positions(plan)).containsExactly(new Pos(0, 65, 0), new Pos(0, 66, 0), new Pos(0, 67, 0),
            new Pos(0, 68, 0));
        assertThat(plan.skipped()).isEmpty();
    }

    @Test
    void aFenceUnderTheLowestLeavesIsNoTree() {
        world.fill(new Pos(0, 64, 0), new Pos(10, 64, 0), "oak_log");
        world.fill(new Pos(4, 65, 0), new Pos(6, 65, 0), "oak_leaves");
        world.fill(new Pos(3, 65, 1), new Pos(7, 65, 1), "oak_leaves");

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 100);

        assertThat(plan.noCanopy()).isTrue();
        assertThat(plan.blocks()).isEmpty();
    }

    @Test
    void aFenceLogBesideATrunkFellsTheTreeAboveIt() {
        world.fill(new Pos(-2, 66, -2), new Pos(2, 67, 2), "oak_leaves");
        world.fill(new Pos(-1, 68, -1), new Pos(1, 69, 1), "oak_leaves");
        world.fill(new Pos(0, 64, 0), new Pos(0, 68, 0), "oak_log");
        world.fill(new Pos(1, 64, 0), new Pos(6, 64, 0), "oak_log");

        Plan beside = BlockPlanner.tree(world, new Pos(1, 64, 0), "oak_log", LOGS, false, LEAVES, 100);
        Plan away = BlockPlanner.tree(world, new Pos(2, 64, 0), "oak_log", LOGS, false, LEAVES, 100);

        assertThat(beside.noCanopy()).isFalse();
        assertThat(positions(beside)).containsExactly(new Pos(0, 65, 0), new Pos(0, 64, 0), new Pos(0, 66, 0),
            new Pos(0, 67, 0), new Pos(0, 68, 0));
        assertThat(away.noCanopy()).isTrue();
        assertThat(away.blocks()).isEmpty();
    }

    @Test
    void aCrownMayLieOnABranch() {
        world.fill(new Pos(0, 64, 0), new Pos(0, 68, 0), "oak_log");
        world.fill(new Pos(1, 68, 0), new Pos(2, 68, 0), "oak_log");
        world.set(new Pos(2, 69, 0), "oak_leaves");

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 100);

        assertThat(plan.noCanopy()).isFalse();
        assertThat(plan.blocks()).hasSize(6);
    }

    @Test
    void aVineRightAboveTheTopLogKeepsTheCrown() {
        world.fill(new Pos(0, 64, 0), new Pos(0, 68, 0), "oak_log");
        world.fill(new Pos(-1, 69, -1), new Pos(1, 69, 1), "oak_leaves");
        world.set(new Pos(0, 69, 0), "vine");

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 100);

        assertThat(plan.noCanopy()).isFalse();
        assertThat(plan.blocks()).hasSize(4);
    }

    @Test
    void aStemUnderWartBlocksIsAHugeFungus() {
        world.fill(new Pos(0, 64, 0), new Pos(0, 68, 0), "crimson_stem");
        world.fill(new Pos(-1, 69, -1), new Pos(1, 69, 1), "nether_wart_block");
        FakeWorld lit = new FakeWorld().fill(new Pos(0, 64, 0), new Pos(0, 68, 0), "crimson_stem")
            .set(new Pos(0, 69, 0), "shroomlight").set(new Pos(1, 68, 0), "shroomlight");

        Plan fungus = BlockPlanner.tree(world, ORIGIN, "crimson_stem", STEMS, false, CAPS, 100);
        Plan build = BlockPlanner.tree(lit, ORIGIN, "crimson_stem", STEMS, false, CAPS, 100);

        assertThat(fungus.noCanopy()).isFalse();
        assertThat(fungus.blocks()).hasSize(4);
        assertThat(build.noCanopy()).isTrue();
        assertThat(build.blocks()).isEmpty();
    }

    @Test
    void aHugeStemIsTakenWholeFromACornerOfItsBase() {
        world.fill(new Pos(-1, 69, -1), new Pos(3, 69, 3), "warped_wart_block");
        world.fill(new Pos(0, 64, 0), new Pos(2, 68, 2), "crimson_stem");
        FakeWorld sparse = new FakeWorld().fill(new Pos(-1, 69, -1), new Pos(3, 69, 3), "warped_wart_block")
            .fill(new Pos(0, 64, 0), new Pos(2, 68, 2), "crimson_stem")
            .fill(new Pos(2, 65, 2), new Pos(2, 68, 2), "air");

        Plan whole = BlockPlanner.tree(world, ORIGIN, "crimson_stem", STEMS, false, CAPS, 100);
        Plan corner = BlockPlanner.tree(sparse, ORIGIN, "crimson_stem", STEMS, false, CAPS, 100);

        assertThat(whole.blocks()).hasSize(44);
        assertThat(corner.blocks()).hasSize(39);
        assertThat(positions(corner)).doesNotContain(new Pos(2, 64, 2));
    }

    @Test
    void naturalLeavesOnTopOfOpenLogsCountAsTheirCanopy() {
        world.fill(new Pos(0, 64, 0), new Pos(4, 66, 0), "oak_log");
        world.set(new Pos(2, 67, 0), "oak_leaves");

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", LOGS, false, LEAVES, 100);

        assertThat(plan.noCanopy()).isFalse();
        assertThat(plan.blocks()).hasSize(14);
    }

    @Test
    void aLogOfAnotherKindIsNotWalked() {
        world.fill(new Pos(0, 64, 0), new Pos(0, 68, 0), "oak_log");
        world.fill(new Pos(-1, 69, -1), new Pos(1, 69, 1), "oak_leaves");
        world.fill(new Pos(1, 66, -1), new Pos(3, 66, 1), "spruce_log");

        Plan oak = BlockPlanner.tree(world, ORIGIN, "oak_log", MIXED, true, LEAVES, 100);
        Plan any = BlockPlanner.tree(world, ORIGIN, "oak_log", MIXED, false, LEAVES, 100);

        assertThat(positions(oak)).containsExactly(new Pos(0, 65, 0), new Pos(0, 66, 0), new Pos(0, 67, 0),
            new Pos(0, 68, 0));
        assertThat(oak.noCanopy()).isFalse();
        assertThat(any.blocks()).hasSize(13);
    }

    @Test
    void aLogOfAnotherKindAboveALogHidesItsCrown() {
        world.fill(new Pos(0, 64, 0), new Pos(0, 66, 0), "oak_log");
        world.set(new Pos(0, 67, 0), "oak_leaves");
        world.set(new Pos(1, 67, 0), "spruce_log");

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", MIXED, true, LEAVES, 100);

        assertThat(plan.noCanopy()).isTrue();
        assertThat(plan.blocks()).isEmpty();
    }

    @Test
    void aLogOfAnotherKindOnALogAtTheMinedLevelLetsThatLogFall() {
        world.fill(new Pos(0, 64, 0), new Pos(0, 68, 0), "oak_log");
        world.fill(new Pos(-1, 69, -1), new Pos(1, 69, 1), "oak_leaves");
        world.set(new Pos(1, 64, 0), "oak_log");
        world.set(new Pos(1, 65, 0), "spruce_log");

        Plan plan = BlockPlanner.tree(world, ORIGIN, "oak_log", MIXED, true, LEAVES, 100);

        assertThat(positions(plan)).containsExactly(new Pos(0, 65, 0), new Pos(1, 64, 0), new Pos(0, 66, 0),
            new Pos(0, 67, 0), new Pos(0, 68, 0));
    }
}
