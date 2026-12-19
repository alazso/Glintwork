package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.mechanic.FarmRig.line;

import java.util.List;
import org.bukkit.block.BlockFace;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.TestActivations;

class CropGrowTest {

    private static final String GROUPS = """
        groups:
          hoe: {materials: [diamond_hoe]}
        block-groups:
          farm_crops: {materials: [wheat, carrots, potatoes, beetroots, nether_wart]}
          growers: {materials: [oak_sapling, grass_block, moss_block, torchflower, pitcher_plant, bamboo,
                                mangrove_propagule]}
          extra: {materials: [torchflower_crop, pitcher_crop, sweet_berry_bush, melon_stem]}
          beets: {materials: [beetroots]}
        """;
    private static final String GROW = "blocks: farm_crops";
    private static final Pos CROP = new Pos(0, 64, 0);

    private final FarmRig rig = new FarmRig(GROUPS);
    private final FakeWorld world = rig.world;
    private final FakeFarm farm = rig.farm;
    private final FakePlacer placer = rig.placer;

    CropGrowTest() throws Exception {
    }

    private List<String> grow(String options) throws Exception {
        return rig.use(CropGrow.ID, options, CROP);
    }

    private int age() {
        return world.crop(CROP).age();
    }

    @Test
    void theEffectActsOnlyUnderBlockUseAndNeverOnAGeneratedEvent() {
        Effect effect = rig.effect(CropGrow.ID);

        assertThat(effect.triggers()).containsExactly(BuiltInTriggers.BLOCK_USE);
        assertThat(effect.onGenerated()).isFalse();
        assertThat(effect.description()).isNotBlank();
        assertThat(effect.options().names()).containsExactly("blocks", "exclude", "stages", "cost");
        assertThat(effect.options().options()).extracting(Option::description).contains(
            "How many stages one success grows the crop, never past its last stage.",
            "The durability one use that grows the crop takes from the tool, before Unbreaking. 0 takes none.");
    }

    @Test
    void aYoungCropGrowsItsStagesThroughTheGrowthEventsAndChargesTheCostOnce() throws Exception {
        world.crop(CROP, "wheat", 2, 7);

        assertThat(grow(GROW)).containsExactly("crop_grow grew wheat from stage 2 to 5.");

        assertThat(age()).isEqualTo(5);
        assertThat(placer.calls).singleElement().satisfies(call -> {
            assertThat(call.pos()).isEqualTo(CROP);
            assertThat(call.type()).isEqualTo("wheat");
            assertThat(call.age()).isEqualTo(5);
            assertThat(call.change()).isEqualTo(Protection.Change.GROWTH);
            assertThat(call.use()).isNull();
        });
        assertThat(farm.wears).containsExactly(1);
        assertThat(farm.effects).containsExactly(CROP);

        world.crop(CROP, "wheat", 2, 7);
        assertThat(grow("blocks: farm_crops\nstages: 7\ncost: 2")).containsExactly(
            "crop_grow grew wheat from stage 2 to 7.");
        world.crop(CROP, "wheat", 6, 7);
        assertThat(grow(GROW)).containsExactly("crop_grow grew wheat from stage 6 to 7.");
        assertThat(farm.wears).containsExactly(1, 2, 1);
        assertThat(rig.lines()).contains(line("Grown", "3 runs, 9 stages on 3 crops, 0 already grown"));
    }

    @Test
    void theStagesMayGrowWithTheLevel() throws Exception {
        world.crop(CROP, "wheat", 0, 7);
        Activation activation = TestActivations.open(new Activation(BuiltInTriggers.BLOCK_USE, rig.player,
            "greenthumb", 3, Slot.MAIN_HAND).set(Keys.BLOCK, FakeWorld.block(0, 64, 0)).set(Keys.FACE, BlockFace.UP),
            new Budget(16, 64));

        rig.effect(CropGrow.ID).apply(activation, rig.options(CropGrow.ID,
            "blocks: farm_crops\nstages: {base: 1, per-level: 2}"));

        assertThat(TestActivations.notes(activation)).containsExactly("crop_grow grew wheat from stage 0 to 5.");
    }

    @Test
    void aFullyGrownCropIsLeftAndTakesNothing() throws Exception {
        world.crop(CROP, "wheat", 7, 7);

        assertThat(grow(GROW))
            .containsExactly("The crop wheat is fully grown, so nothing grew and the tool took no damage.");
        assertThat(placer.calls).isEmpty();
        assertThat(farm.wears).isEmpty();
        assertThat(farm.effects).isEmpty();
        assertThat(rig.lines()).contains(line("Grown", "1 runs, 0 stages on 0 crops, 1 already grown"));
    }

    @Test
    void aToolWithNoMoreThanTheCostLeftGrowsNothingAndIsNeverBroken() throws Exception {
        world.crop(CROP, "wheat", 2, 7);
        world.hand.state = new Hand.State(true, true, false, 1, 1, 5);

        assertThat(grow(GROW))
            .containsExactly("The tool has 1 durability left, not more than the cost 1, so nothing grew.");
        assertThat(grow("blocks: farm_crops\ncost: 3"))
            .containsExactly("The tool has 1 durability left, not more than the cost 3, so nothing grew.");
        assertThat(placer.calls).isEmpty();

        world.hand.state = new Hand.State(true, true, false, 3, 1, 5);
        assertThat(grow(GROW)).containsExactly("crop_grow grew wheat from stage 2 to 5.");
        assertThat(world.hand.state.remaining()).isEqualTo(2);
        assertThat(rig.lines()).contains(
            line("Stops", "budget 0, player limit 0, tool 2, cancelled 0, out of seeds 0, seeds changed 0"));
    }

    @Test
    void anUnbreakableToolCreativeModeAndACostOf0TakeNothing() throws Exception {
        world.crop(CROP, "wheat", 0, 7);
        world.hand.state = new Hand.State(true, true, true, Integer.MAX_VALUE, 1, 5);
        assertThat(grow(GROW)).containsExactly("crop_grow grew wheat from stage 0 to 3.");

        world.hand.state = new Hand.State(true, true, false, 1, 1, 5);
        farm.creative = true;
        assertThat(grow(GROW)).containsExactly("crop_grow grew wheat from stage 3 to 6.");

        farm.creative = false;
        assertThat(grow("blocks: farm_crops\ncost: 0")).containsExactly("crop_grow grew wheat from stage 6 to 7.");
        assertThat(farm.wears).isEmpty();
    }

    @Test
    void aRefusedOrCancelledGrowthTakesNothingAndGivesItsBlockBack() throws Exception {
        world.crop(CROP, "wheat", 2, 7);
        placer.refusals.put(CROP, "WorldGuard denies building here");
        rig.perWindow[0] = 1;

        assertThat(rig.use(CropGrow.ID, GROW, CROP, BlockFace.UP, new Budget(16, 1)))
            .containsExactly("Protection stopped it: WorldGuard denies building here.");
        placer.refusals.clear();
        placer.cancels.add(CROP);
        Budget budget = new Budget(16, 1);
        assertThat(rig.use(CropGrow.ID, GROW, CROP, BlockFace.UP, budget))
            .containsExactly("Protection stopped it: " + Protection.GROWTH_CANCELLED + ".");

        assertThat(budget.takeBlock()).isTrue();
        assertThat(age()).isEqualTo(2);
        assertThat(farm.wears).isEmpty();
        assertThat(farm.effects).isEmpty();
        placer.cancels.clear();
        assertThat(rig.use(CropGrow.ID, GROW, CROP, BlockFace.UP, new Budget(16, 1)))
            .containsExactly("crop_grow grew wheat from stage 2 to 5.");
        assertThat(rig.lines()).contains(line("Refused", "1 by protection, 1 cancelled by a plugin"),
            line("Stops", "budget 0, player limit 0, tool 0, cancelled 1, out of seeds 0, seeds changed 0"));
    }

    @Test
    void theAgeTheEventsLeaveDecidesTheCharge() throws Exception {
        world.crop(CROP, "wheat", 2, 7);
        placer.fertilize = age -> -1;

        assertThat(grow(GROW)).containsExactly("A plugin left the crop wheat at stage 2, so the tool took no damage.");
        assertThat(farm.wears).isEmpty();
        assertThat(farm.effects).isEmpty();

        placer.fertilize = age -> 4;
        assertThat(grow(GROW)).containsExactly("crop_grow grew wheat from stage 2 to 4.");
        assertThat(farm.wears).containsExactly(1);

        placer.fertilize = age -> 1;
        assertThat(grow(GROW)).containsExactly("A plugin left the crop wheat at stage 1, so the tool took no damage.");
        placer.fertilize = age -> age;
        placer.listener = pos -> world.set(CROP, "dead_bush");
        assertThat(grow(GROW)).containsExactly("A plugin left the crop wheat at stage 1, so the tool took no damage.");
        assertThat(farm.wears).containsExactly(1);
    }

    @Test
    void aFertilizeListAPluginClearedTakesNothingAndGivesItsBlockBack() throws Exception {
        world.crop(CROP, "wheat", 2, 7);
        placer.fertilize = age -> -1;
        rig.perWindow[0] = 1;
        Budget budget = new Budget(16, 1);

        assertThat(rig.use(CropGrow.ID, GROW, CROP, BlockFace.UP, budget))
            .containsExactly("A plugin left the crop wheat at stage 2, so the tool took no damage.");

        assertThat(budget.takeBlock()).isTrue();
        assertThat(age()).isEqualTo(2);
        assertThat(farm.wears).isEmpty();
        assertThat(farm.effects).isEmpty();
        placer.fertilize = age -> age;
        assertThat(rig.use(CropGrow.ID, GROW, CROP, BlockFace.UP, new Budget(16, 1)))
            .containsExactly("crop_grow grew wheat from stage 2 to 5.");
        assertThat(rig.lines()).contains(
            line("Stops", "budget 0, player limit 0, tool 0, cancelled 0, out of seeds 0, seeds changed 0"));
    }

    @Test
    void aToolThatChangedDuringTheEventsTakesNothing() throws Exception {
        world.crop(CROP, "wheat", 2, 7);
        placer.listener = pos -> world.hand.state = new Hand.State(true, false, false, 1000, 1, 5);

        assertThat(grow(GROW)).containsExactly("crop_grow grew wheat from stage 2 to 5.",
            "The crop grew, but the enchanted tool left the main hand or changed, so it took no damage.");

        world.crop(CROP, "wheat", 2, 7);
        world.hand.state = new Hand.State(true, true, false, 1000, 1, 5);
        placer.listener = pos -> world.hand.state = new Hand.State(true, true, false, 1, 1, 5);
        assertThat(grow(GROW)).containsExactly("crop_grow grew wheat from stage 2 to 5.",
            "The crop grew, but the tool had no more than the cost left after the growth, so it took no damage.");
        assertThat(farm.wears).isEmpty();
        assertThat(farm.effects).containsExactly(CROP, CROP);
    }

    @Test
    void buildSaplingsGrassMossFlowersAndGrowthTimersAreNeverGrown() throws Exception {
        world.set(new Pos(0, 64, 0), "oak_sapling").set(new Pos(1, 64, 0), "grass_block")
            .set(new Pos(2, 64, 0), "moss_block").set(new Pos(3, 64, 0), "torchflower")
            .set(new Pos(4, 64, 0), "pitcher_plant");
        world.crop(new Pos(5, 64, 0), "bamboo", 0, 1).crop(new Pos(6, 64, 0), "mangrove_propagule", 2, 4);

        for (int x = 0; x <= 6; x++) {
            String type = world.type(new Pos(x, 64, 0));
            assertThat(rig.use(CropGrow.ID, "blocks: growers", new Pos(x, 64, 0), BlockFace.UP, new Budget(16, 64)))
                .containsExactly("The crop " + type + " has no later stage crop_grow grows, so nothing grew.");
        }
        assertThat(placer.calls).isEmpty();
        assertThat(farm.wears).isEmpty();
        assertThat(farm.effects).isEmpty();
        assertThat(rig.lines()).contains(line("Grown", "7 runs, 0 stages on 0 crops, 0 already grown"));
    }

    @Test
    void cropsOwnersAddGrowOnlyAsFarAsTheirLastStage() throws Exception {
        Pos torch = new Pos(0, 64, 0);
        Pos pitcher = new Pos(1, 64, 0);
        Pos berries = new Pos(2, 64, 0);
        Pos stem = new Pos(3, 64, 0);
        world.crop(torch, "torchflower_crop", 0, 1).crop(pitcher, "pitcher_crop", 1, 4)
            .crop(berries, "sweet_berry_bush", 1, 3).crop(stem, "melon_stem", 5, 7);
        String extra = "blocks: extra\nstages: 7";

        assertThat(rig.use(CropGrow.ID, extra, torch, BlockFace.UP, new Budget(16, 64)))
            .containsExactly("crop_grow grew torchflower_crop from stage 0 to 1.");
        assertThat(rig.use(CropGrow.ID, extra, torch, BlockFace.UP, new Budget(16, 64)))
            .containsExactly("The crop torchflower_crop has no later stage crop_grow grows, so nothing grew.");
        assertThat(rig.use(CropGrow.ID, extra, pitcher, BlockFace.UP, new Budget(16, 64)))
            .containsExactly("crop_grow grew pitcher_crop from stage 1 to 2.");
        assertThat(rig.use(CropGrow.ID, extra, pitcher, BlockFace.UP, new Budget(16, 64)))
            .containsExactly("The crop pitcher_crop has no later stage crop_grow grows, so nothing grew.");
        assertThat(rig.use(CropGrow.ID, extra, berries, BlockFace.UP, new Budget(16, 64)))
            .containsExactly("crop_grow grew sweet_berry_bush from stage 1 to 3.");
        assertThat(rig.use(CropGrow.ID, extra, stem, BlockFace.UP, new Budget(16, 64)))
            .containsExactly("crop_grow grew melon_stem from stage 5 to 7.");
        world.crop(pitcher, "pitcher_crop", 4, 4, true);
        assertThat(rig.use(CropGrow.ID, extra, pitcher, BlockFace.UP, new Budget(16, 64)))
            .containsExactly("The crop pitcher_crop has no later stage crop_grow grows, so nothing grew.");
        assertThat(farm.wears).containsExactly(1, 1, 1, 1);
    }

    @Test
    void aBerryBushTheClickPicksGrowsOnlyForASneakingPlayer() throws Exception {
        Pos bush = new Pos(0, 64, 0);
        String extra = "blocks: extra\nstages: 7";
        String picked = "The click picks the berries of the crop sweet_berry_bush at stage 2, so nothing grew and the"
            + " tool took no damage; a click while sneaking can grow it.";
        world.crop(bush, "sweet_berry_bush", 2, 3);

        assertThat(rig.use(CropGrow.ID, extra, bush, BlockFace.UP, new Budget(16, 64))).containsExactly(picked);
        assertThat(world.crop(bush).age()).isEqualTo(2);
        assertThat(placer.calls).isEmpty();
        assertThat(farm.wears).isEmpty();
        assertThat(farm.effects).isEmpty();

        Budget budget = new Budget(16, 1);
        assertThat(rig.use(CropGrow.ID, extra, bush, BlockFace.UP, budget)).containsExactly(picked);
        assertThat(budget.takeBlock()).isTrue();

        rig.sneaking = true;
        assertThat(rig.use(CropGrow.ID, extra, bush, BlockFace.UP, new Budget(16, 64)))
            .containsExactly("crop_grow grew sweet_berry_bush from stage 2 to 3.");
        assertThat(farm.wears).containsExactly(1);
        assertThat(farm.effects).containsExactly(bush);

        rig.sneaking = false;
        assertThat(rig.use(CropGrow.ID, extra, bush, BlockFace.UP, new Budget(16, 64)))
            .containsExactly("The crop sweet_berry_bush has no later stage crop_grow grows, so nothing grew.");
        world.crop(bush, "sweet_berry_bush", 0, 3);
        assertThat(rig.use(CropGrow.ID, extra, bush, BlockFace.UP, new Budget(16, 64)))
            .containsExactly("crop_grow grew sweet_berry_bush from stage 0 to 3.");
        assertThat(farm.wears).containsExactly(1, 1);
        assertThat(rig.lines()).contains(line("Grown", "5 runs, 4 stages on 2 crops, 0 already grown"));
    }

    @Test
    void aClickOnABlockOutsideTheGroupGrowsNothing() throws Exception {
        world.crop(CROP, "wheat", 2, 7);

        assertThat(grow("blocks: beets"))
            .containsExactly("The clicked block wheat is not in the block group beets, so nothing grew.");
        world.crop(CROP, "beetroots", 1, 3);
        assertThat(grow("blocks: farm_crops\nexclude: [beets]"))
            .containsExactly("The clicked block beetroots is excluded, so nothing grew.");
        assertThat(placer.calls).isEmpty();
    }

    @Test
    void theBudgetAndThePlayersLimitGrowNothing() throws Exception {
        world.crop(CROP, "wheat", 2, 7);

        assertThat(rig.use(CropGrow.ID, GROW, CROP, BlockFace.UP, new Budget(16, 0))).isEmpty();
        rig.perWindow[0] = 0;
        Budget budget = new Budget(16, 1);
        assertThat(rig.use(CropGrow.ID, GROW, CROP, BlockFace.UP, budget))
            .containsExactly("The player's mining limit for this moment ran out, so the rest was left.");
        assertThat(budget.takeBlock()).isTrue();
        assertThat(placer.calls).isEmpty();
        assertThat(rig.lines()).contains(
            line("Stops", "budget 1, player limit 1, tool 0, cancelled 0, out of seeds 0, seeds changed 0"));
    }

    @Test
    void aCropBesideAChunkThatCannotBeReadGrowsNothingAndCountsTheRun() throws Exception {
        Pos edge = new Pos(15, 64, 0);
        world.crop(edge, "wheat", 2, 7);
        world.unloaded.add(FakeWorld.chunk(1, 0));

        assertThat(rig.use(CropGrow.ID, GROW, edge, BlockFace.UP, new Budget(16, 64))).containsExactly(
            "A chunk next to the clicked crop wheat is not loaded or belongs to another region, so nothing grew.");
        assertThat(placer.calls).isEmpty();
        assertThat(farm.wears).isEmpty();
        assertThat(world.crop(edge).age()).isEqualTo(2);
        assertThat(rig.lines()).contains(line("Grown", "1 runs, 0 stages on 0 crops, 0 already grown"),
            line("Chunks passed over", "1"));
    }
}
