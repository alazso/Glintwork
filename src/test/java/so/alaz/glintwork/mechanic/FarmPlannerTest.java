package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;

class FarmPlannerTest {

    private static final Pos ORIGIN = new Pos(0, 64, 0);
    private static final BlockSet FARM_CROPS = new BlockSet(Set.of("wheat", "carrots", "potatoes", "beetroots",
        "nether_wart"), Set.of());
    private static final BlockSet TILLABLE = new BlockSet(Set.of("grass_block", "dirt"), Set.of());
    private static final BlockSet SOIL = new BlockSet(Set.of("farmland", "soul_sand"), Set.of());

    private final FakeWorld world = new FakeWorld();

    /** Grown wheat on every place of the square of {@code radius} around {@code center}, the center included. */
    private void field(Pos center, int radius, int age) {
        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                world.crop(center.offset(x, 0, z), "wheat", age, 7);
            }
        }
    }

    @Test
    void aHarvestTakesTheGrownCropsAroundTheMinedOneInTheOrderOfAnArea() {
        field(ORIGIN, 1, 7);
        world.crop(new Pos(1, 64, 0), "wheat", 3, 7);
        world.crop(new Pos(-1, 64, -1), "wheat", 0, 7);
        world.crop(new Pos(0, 64, -1), "carrots", 7, 7);
        FakeWorld stone = new FakeWorld().fill(new Pos(-1, 64, -1), new Pos(1, 64, 1), "stone");
        stone.types.remove(new Pos(1, 64, 0));
        stone.types.remove(new Pos(-1, 64, -1));

        Plan plan = FarmPlanner.harvest(world, ORIGIN, 1, FARM_CROPS, 100);

        assertThat(plan.blocks()).containsExactly(new Plan.Planned(new Pos(0, 64, 1), "wheat"),
            new Plan.Planned(new Pos(-1, 64, 0), "wheat"), new Plan.Planned(new Pos(0, 64, -1), "carrots"),
            new Plan.Planned(new Pos(-1, 64, 1), "wheat"), new Plan.Planned(new Pos(1, 64, 1), "wheat"),
            new Plan.Planned(new Pos(1, 64, -1), "wheat"));
        assertThat(plan.blocks().stream().map(Plan.Planned::pos)).containsExactlyElementsOf(BlockPlanner.area(stone,
            ORIGIN, BlockFace.UP, 1, 1, new BlockSet(Set.of("stone"), Set.of()), 100).blocks().stream()
            .map(Plan.Planned::pos).toList());
        assertThat(plan.skipped()).isEqualTo(Map.of(Skip.NOT_GROWN, 2));
        assertThat(plan.crops()).isTrue();
        assertThat(plan.connected()).isFalse();
        assertThat(plan.capped()).isFalse();
        assertThat(plan.origin()).isEqualTo(ORIGIN);
        assertThat(world.read).doesNotContain(ORIGIN);
    }

    @Test
    void aHarvestStaysInTheHorizontalPlaneOfTheMinedCropWhateverFaceWasHit() {
        field(ORIGIN.offset(0, 1, 0), 1, 7);
        field(ORIGIN, 1, 7);
        field(ORIGIN.offset(0, -1, 0), 1, 7);

        Plan plan = FarmPlanner.harvest(world, ORIGIN, 1, FARM_CROPS, 100);

        assertThat(plan.blocks()).hasSize(8).allSatisfy(planned -> assertThat(planned.pos().y()).isEqualTo(64));
        assertThat(world.read).allSatisfy(pos -> assertThat(pos.y()).isEqualTo(64));
    }

    @Test
    void aHarvestStopsAtItsLimit() {
        field(ORIGIN, 1, 7);

        Plan capped = FarmPlanner.harvest(world, ORIGIN, 1, FARM_CROPS, 3);
        Plan whole = FarmPlanner.harvest(world, ORIGIN, 1, FARM_CROPS, 8);

        assertThat(capped.blocks()).hasSize(3);
        assertThat(capped.capped()).isTrue();
        assertThat(whole.blocks()).hasSize(8);
        assertThat(whole.capped()).isFalse();
    }

    @Test
    void buildGrownCropsBesideAChestOrABeehiveAreHarvested() {
        field(ORIGIN, 1, 7);
        world.set(new Pos(2, 64, 0), "chest");
        world.entities.add(new Pos(2, 64, 0));
        world.set(new Pos(0, 64, 2), "beehive");
        world.entities.add(new Pos(0, 64, 2));
        world.hanging.add(new Pos(1, 64, 1));

        Plan plan = FarmPlanner.harvest(world, ORIGIN, 1, FARM_CROPS, 100);

        assertThat(plan.blocks()).hasSize(8);
        assertThat(plan.skipped()).isEmpty();
    }

    @Test
    void buildNoBlockWithoutARipeStageIsHarvestedOrStartsAHarvest() {
        List<Pos> ring = BlockPlanner.square(ORIGIN, BlockFace.UP, 3).subList(1, 19);
        Map<String, Integer> timers = Map.of("sugar_cane", 15, "cactus", 15, "bamboo", 1, "kelp", 25, "cave_vines", 25,
            "weeping_vines", 25, "twisting_vines", 25, "chorus_flower", 5, "mangrove_propagule", 4,
            "sweet_berry_bush", 3);
        List<String> blocks = List.of("melon", "pumpkin", "carved_pumpkin", "jack_o_lantern", "attached_melon_stem",
            "attached_pumpkin_stem", "torchflower", "pitcher_plant");
        List<String> types = new ArrayList<>(timers.keySet().stream().sorted().toList());
        types.addAll(blocks);
        for (int i = 0; i < types.size(); i++) {
            String type = types.get(i);
            if (timers.containsKey(type)) {
                world.crop(ring.get(i), type, timers.get(type), timers.get(type));
            } else {
                world.set(ring.get(i), type);
            }
        }
        world.crop(ORIGIN, "wheat", 7, 7);
        Set<String> members = new HashSet<>(types);
        members.add("wheat");

        Plan plan = FarmPlanner.harvest(world, ORIGIN, 3, new BlockSet(members, Set.of()), 256);

        assertThat(types).hasSize(18);
        assertThat(plan.blocks()).isEmpty();
        assertThat(plan.skipped()).isEqualTo(Map.of(Skip.NEVER_HARVESTED, 18));
        assertThat(ring).allSatisfy(pos ->
            assertThat(Crops.grown(world.crop(pos))).as(world.type(pos)).isFalse());
    }

    @Test
    void buildARadiusOfTwoHarvestsAcrossAOneBlockPath() {
        field(ORIGIN, 2, 7);
        world.fill(new Pos(1, 64, -2), new Pos(1, 64, 2), "cobblestone");

        Plan plan = FarmPlanner.harvest(world, ORIGIN, 2, FARM_CROPS, 100);

        assertThat(plan.blocks()).hasSize(19).extracting(Plan.Planned::pos).contains(new Pos(2, 64, 0))
            .doesNotContain(new Pos(1, 64, 0));
        assertThat(plan.skipped()).isEmpty();
    }

    @Test
    void aTillTakesTheRingAroundTheUsedBlockOnly() {
        world.fill(new Pos(-1, 64, -1), new Pos(1, 64, 1), "grass_block");
        world.set(new Pos(1, 64, 0), "dirt");
        world.set(new Pos(-1, 65, 1), "cave_air");

        Field field = FarmPlanner.till(world, ORIGIN, 1, TILLABLE);

        assertThat(field.targets()).containsExactly(new Pos(0, 64, 1), new Pos(-1, 64, 0), new Pos(1, 64, 0),
            new Pos(0, 64, -1), new Pos(-1, 64, 1), new Pos(1, 64, 1), new Pos(-1, 64, -1), new Pos(1, 64, -1));
        assertThat(field.skipped()).isEmpty();
        assertThat(world.read).doesNotContain(ORIGIN, ORIGIN.offset(0, 1, 0));
    }

    @Test
    void aTillLeavesEachBlockAHoeWouldNotTillOrWhoseNeighboursWouldDrop() {
        world.fill(new Pos(-1, 64, -1), new Pos(1, 64, 1), "dirt");
        world.set(new Pos(0, 65, 1), "short_grass");
        world.facing(new Pos(-2, 64, 0), "wall_torch", BlockFace.WEST);
        world.facing(new Pos(2, 64, 0), "ladder", BlockFace.EAST);
        world.facing(new Pos(0, 64, -2), "lever", BlockFace.NORTH);
        world.faces(new Pos(-1, 64, 2), "vine", BlockFace.NORTH);
        world.set(new Pos(2, 64, 1), "chest");
        world.entities.add(new Pos(2, 64, 1));
        world.hanging.add(new Pos(-1, 64, -1));

        Field field = FarmPlanner.till(world, ORIGIN, 1, TILLABLE);

        assertThat(field.targets()).containsExactly(new Pos(1, 64, -1));
        assertThat(field.skipped()).isEqualTo(Map.of(Skip.COVERED, 1, Skip.ATTACHED, 4,
            Skip.SUPPORTS_BLOCK_ENTITY, 1, Skip.HOLDS_HANGING, 1));
    }

    @Test
    void aBlockBesideATillIsLeftOnlyWhenSomethingHangsOnTheSideFacingIt() {
        world.fill(new Pos(-1, 64, -1), new Pos(1, 64, 1), "grass_block");
        world.facing(new Pos(2, 64, 0), "wall_torch", BlockFace.NORTH);
        world.facing(new Pos(-2, 64, 0), "observer", BlockFace.WEST);
        world.occluding.add(new Pos(-2, 64, 0));
        world.faces(new Pos(0, 64, 2), "vine", BlockFace.EAST);
        world.set(new Pos(1, 63, 1), "lantern");
        world.set(new Pos(-1, 63, 1), "chain");

        assertThat(FarmPlanner.till(world, ORIGIN, 1, TILLABLE).targets()).hasSize(8);
    }

    @Test
    void theAttachmentRuleTakesBlocksThatFaceAwayOrGrowTowardTheBlock() {
        assertThat(Faces.attached(BlockFace.EAST, false, BlockFace.EAST, false)).isTrue();
        assertThat(Faces.attached(BlockFace.WEST, false, BlockFace.WEST, false)).isTrue();
        assertThat(Faces.attached(BlockFace.EAST, false, BlockFace.NORTH, false)).isFalse();
        assertThat(Faces.attached(BlockFace.EAST, false, BlockFace.WEST, false)).isFalse();
        assertThat(Faces.attached(BlockFace.EAST, true, BlockFace.EAST, false)).isFalse();
        assertThat(Faces.attached(BlockFace.SOUTH, false, null, true)).isTrue();
        assertThat(Faces.attached(BlockFace.SOUTH, true, null, true)).isFalse();
        assertThat(Faces.attached(BlockFace.SOUTH, false, null, false)).isFalse();
        assertThat(Faces.SIDES).containsExactlyInAnyOrder(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH,
            BlockFace.WEST);
    }

    @Test
    void buildAWallTorchOnTheSideOfADirtTerraceKeepsItsBlockAsDirt() {
        world.fill(new Pos(-1, 64, -1), new Pos(1, 64, 1), "dirt");
        world.fill(new Pos(-1, 63, -1), new Pos(1, 63, 2), "dirt");
        world.facing(new Pos(1, 64, 2), "wall_torch", BlockFace.SOUTH);

        Field field = FarmPlanner.till(world, ORIGIN, 1, TILLABLE);

        assertThat(field.targets()).hasSize(7).doesNotContain(new Pos(1, 64, 1));
        assertThat(field.skipped()).isEqualTo(Map.of(Skip.ATTACHED, 1));
    }

    @Test
    void buildADirtCeilingIsTilledOverALanternButNotOverAHangingSignOrABell() {
        world.fill(new Pos(-1, 64, -1), new Pos(1, 64, 1), "dirt");
        world.set(new Pos(1, 63, 0), "lantern");
        world.set(new Pos(0, 63, -1), "chain");
        world.set(new Pos(0, 63, 1), "oak_hanging_sign");
        world.entities.add(new Pos(0, 63, 1));
        world.set(new Pos(-1, 63, 0), "bell");
        world.entities.add(new Pos(-1, 63, 0));

        Field field = FarmPlanner.till(world, ORIGIN, 1, TILLABLE);

        assertThat(field.targets()).hasSize(6).contains(new Pos(1, 64, 0), new Pos(0, 64, -1))
            .doesNotContain(new Pos(0, 64, 1), new Pos(-1, 64, 0));
        assertThat(field.skipped()).isEqualTo(Map.of(Skip.SUPPORTS_BLOCK_ENTITY, 2));
    }

    @Test
    void aDirtPathInTheGroupIsTilledAndCoarseOrRootedDirtIsNot() {
        world.set(new Pos(1, 64, 0), "dirt_path");
        world.set(new Pos(-1, 64, 0), "coarse_dirt");
        world.set(new Pos(0, 64, 1), "rooted_dirt");
        world.set(new Pos(0, 64, -1), "podzol");
        world.set(new Pos(1, 64, 1), "cobblestone");
        BlockSet all = new BlockSet(Set.of("grass_block", "dirt", "dirt_path", "coarse_dirt", "rooted_dirt",
            "podzol"), Set.of("podzol"));

        Field field = FarmPlanner.till(world, ORIGIN, 1, all);

        assertThat(field.targets()).containsExactly(new Pos(1, 64, 0));
        assertThat(field.skipped()).isEqualTo(Map.of(Skip.NOT_TILLABLE, 2));
        assertThat(FarmPlanner.TILLABLE).containsExactlyInAnyOrder("grass_block", "dirt", "dirt_path");
    }

    @Test
    void aBlockOfTheGroupThatHoldsABlockEntityIsNotTilled() {
        world.set(new Pos(1, 64, 0), "dirt");
        world.entities.add(new Pos(1, 64, 0));

        Field field = FarmPlanner.till(world, ORIGIN, 1, TILLABLE);

        assertThat(field.targets()).isEmpty();
        assertThat(field.skipped(Skip.BLOCK_ENTITY)).isEqualTo(1);
    }

    @Test
    void buildARadiusOfTwoTillsTheLawnAcrossAOneBlockPath() {
        world.fill(new Pos(-2, 64, -2), new Pos(2, 64, 2), "grass_block");
        world.fill(new Pos(1, 64, -2), new Pos(1, 64, 2), "cobblestone");

        Field field = FarmPlanner.till(world, ORIGIN, 2, TILLABLE);

        assertThat(field.targets()).hasSize(19).contains(new Pos(2, 64, 0), new Pos(2, 64, -2))
            .doesNotContain(new Pos(1, 64, 0));
        assertThat(field.skipped()).isEmpty();
    }

    @Test
    void buildALawnOnTheTopLayerOfTheWorldIsTilled() {
        Pos top = new Pos(0, FakeWorld.MAX_Y - 1, 0);
        world.fill(top.offset(-1, 0, -1), top.offset(1, 0, 1), "grass_block");

        Field field = FarmPlanner.till(world, top, 1, TILLABLE);

        assertThat(field.targets()).hasSize(8).allSatisfy(pos -> assertThat(pos.y()).isEqualTo(FakeWorld.MAX_Y - 1));
        assertThat(field.skipped()).isEmpty();
        assertThat(field.unloadedChunks() + field.unownedChunks()).isZero();
    }

    @Test
    void aPlantGoesAboveTheUsedSoilFirstThenAboveTheRing() {
        world.fill(new Pos(-1, 64, -1), new Pos(1, 64, 1), "farmland");
        world.set(new Pos(-1, 64, 0), "soul_sand");
        world.set(new Pos(1, 64, 1), "dirt");
        world.crop(new Pos(0, 65, 1), "wheat", 2, 7);

        Field field = FarmPlanner.plant(world, ORIGIN, 1, SOIL);

        assertThat(field.targets()).containsExactly(new Pos(0, 65, 0), new Pos(-1, 65, 0), new Pos(1, 65, 0),
            new Pos(0, 65, -1), new Pos(-1, 65, 1), new Pos(-1, 65, -1), new Pos(1, 65, -1));
        assertThat(field.skipped()).isEqualTo(Map.of(Skip.COVERED, 1));
        assertThat(field.skipped(Skip.ATTACHED)).isZero();
    }

    @Test
    void buildSoilUnderAnythingButAirIsNotPlanted() {
        world.fill(new Pos(-1, 64, -1), new Pos(1, 64, 0), "farmland");
        world.fill(new Pos(-1, 64, 1), new Pos(1, 64, 1), "soul_sand");
        world.set(new Pos(-1, 65, -1), "white_carpet");
        world.set(new Pos(0, 65, -1), "stone_pressure_plate");
        world.set(new Pos(1, 65, -1), "light");
        world.set(new Pos(-1, 65, 0), "snow");
        world.set(new Pos(1, 65, 0), "tripwire");
        world.set(new Pos(-1, 65, 1), "soul_fire");
        world.set(new Pos(0, 65, 1), "skeleton_skull");
        world.set(new Pos(1, 65, 1), "bubble_column");

        Field field = FarmPlanner.plant(world, ORIGIN, 1, SOIL);

        assertThat(field.targets()).containsExactly(new Pos(0, 65, 0));
        assertThat(field.skipped()).isEqualTo(Map.of(Skip.COVERED, 8));
    }

    @Test
    void buildFarmlandBesideAChestOrOverABarrelIsPlanted() {
        world.fill(new Pos(-1, 64, -1), new Pos(1, 64, 1), "farmland");
        world.set(new Pos(1, 64, 1), "chest");
        world.entities.add(new Pos(1, 64, 1));
        world.set(new Pos(2, 64, 0), "chest");
        world.entities.add(new Pos(2, 64, 0));
        world.set(new Pos(-1, 63, -1), "barrel");
        world.entities.add(new Pos(-1, 63, -1));

        Field field = FarmPlanner.plant(world, ORIGIN, 1, SOIL);

        assertThat(field.targets()).hasSize(8).contains(new Pos(1, 65, 0), new Pos(0, 65, 1), new Pos(-1, 65, -1))
            .doesNotContain(new Pos(1, 65, 1), new Pos(2, 65, 0));
        assertThat(field.skipped()).isEmpty();
    }

    @Test
    void buildARadiusOfTwoPlantsAcrossAOneBlockPath() {
        world.fill(new Pos(-2, 64, -2), new Pos(2, 64, 2), "farmland");
        world.fill(new Pos(1, 64, -2), new Pos(1, 64, 2), "cobblestone");

        Field field = FarmPlanner.plant(world, ORIGIN, 2, SOIL);

        assertThat(field.targets()).hasSize(20).contains(new Pos(2, 65, 0), new Pos(2, 65, -2))
            .doesNotContain(new Pos(1, 65, 0));
        assertThat(field.skipped()).isEmpty();
    }

    @Test
    void aChunkThatCannotBeReadIsCountedAndNotReadFurther() {
        Pos edge = new Pos(16, 64, 0);
        world.fill(new Pos(15, 64, -1), new Pos(17, 64, 1), "farmland");
        world.unloaded.add(FakeWorld.chunk(0, 0));
        world.unowned.add(FakeWorld.chunk(1, -1));

        Field plant = FarmPlanner.plant(world, edge, 1, SOIL);

        assertThat(plant.targets()).containsExactlyInAnyOrder(new Pos(16, 65, 0), new Pos(17, 65, 0),
            new Pos(16, 65, 1), new Pos(17, 65, 1), new Pos(15, 65, -1));
        assertThat(plant.unloadedChunks()).isEqualTo(1);
        assertThat(plant.unownedChunks()).isEqualTo(1);
        assertThat(world.read).doesNotContain(new Pos(15, 65, 0), new Pos(15, 65, 1), new Pos(16, 65, -1),
            new Pos(17, 65, -1));

        world.fill(new Pos(15, 64, -1), new Pos(17, 64, 1), "dirt");
        Field till = FarmPlanner.till(world, edge, 1, TILLABLE);
        field(edge, 1, 7);
        Plan harvest = FarmPlanner.harvest(world, edge, 1, FARM_CROPS, 100);

        assertThat(till.targets()).containsExactly(new Pos(17, 64, 1));
        assertThat(till.skipped()).isEqualTo(Map.of(Skip.ATTACHED, 3));
        assertThat(List.of(till.unloadedChunks(), till.unownedChunks(), harvest.unloadedChunks(),
            harvest.unownedChunks())).containsOnly(1);
        assertThat(harvest.blocks()).hasSize(4);
    }
}
