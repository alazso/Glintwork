package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static so.alaz.glintwork.mechanic.FarmRig.line;

import java.util.List;
import org.bukkit.block.BlockFace;
import org.bukkit.inventory.EquipmentSlot;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.Execution;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.TestActivations;

class SoilTillTest {

    private static final String GROUPS = """
        groups:
          hoe: {materials: [diamond_hoe]}
        block-groups:
          tillable: {materials: [grass_block, dirt, coarse_dirt]}
          coarse: {materials: [coarse_dirt]}
          rock: {materials: [stone]}
        """;
    private static final String TILLABLE = "blocks: tillable";
    private static final Pos ORIGIN = new Pos(0, 64, 0);

    private final FarmRig rig = new FarmRig(GROUPS);
    private final FakeWorld world = rig.world;
    private final FakeFarm farm = rig.farm;
    private final FakePlacer placer = rig.placer;

    SoilTillTest() throws Exception {
    }

    /** Grass on every place of the square of {@code radius} around the origin. */
    private void lawn(int radius) {
        world.fill(ORIGIN.offset(-radius, 0, -radius), ORIGIN.offset(radius, 0, radius), "grass_block");
    }

    private List<String> till(String options) throws Exception {
        return rig.use(SoilTill.ID, options, ORIGIN);
    }

    private long farmland() {
        return world.types.values().stream().filter(type -> type.equals("farmland")).count();
    }

    @Test
    void theEffectActsOnlyUnderBlockUseAndNeverOnAGeneratedEvent() {
        Effect effect = rig.effect(SoilTill.ID);

        assertThat(effect.triggers()).containsExactly(BuiltInTriggers.BLOCK_USE);
        assertThat(effect.onGenerated()).isFalse();
        assertThat(effect.stage()).isEqualTo(Effect.Stage.OUTCOME);
        assertThat(effect.description()).isNotBlank();
        assertThat(effect.options().names()).containsExactly("blocks", "exclude", "radius", "durability");
        assertThat(effect.options().options()).extracting(Option::description).contains(
            "The block group it acts on. The used block must be in it.",
            "per_block: each block tilled takes 1 durability. once: only the clicked block does.");
    }

    @Test
    void aLawnIsTilledAroundTheClickedBlockThroughThePlaceEventOfTheHoe() throws Exception {
        lawn(2);

        assertThat(till(TILLABLE)).containsExactly("soil_till tilled 8 of 8 more blocks.");

        assertThat(placer.calls).hasSize(8).allSatisfy(call -> {
            assertThat(call.type()).isEqualTo("farmland");
            assertThat(call.age()).isZero();
            assertThat(call.change()).isEqualTo(Protection.Change.ITEM_USE);
            assertThat(call.use().hand()).isEqualTo(EquipmentSlot.HAND);
            assertThat(FakeWorld.pos(call.use().against())).isEqualTo(call.pos());
        });
        assertThat(placer.calls).extracting(call -> farm.remainingAt(call.use().item()))
            .containsExactly(1000, 999, 998, 997, 996, 995, 994, 993);
        assertThat(farm.wears).containsExactly(1, 1, 1, 1, 1, 1, 1, 1);
        assertThat(world.type(ORIGIN)).isEqualTo("grass_block");
        assertThat(world.type(new Pos(2, 64, 0))).isEqualTo("grass_block");
        assertThat(farmland()).isEqualTo(8);
        assertThat(rig.lines()).contains(line("Tilled", "1 runs, 8 of 8 blocks tilled"));
    }

    @Test
    void aToolThatIsNotAHoeTillsNothingMore() throws Exception {
        lawn(1);
        farm.holdsHoe = false;

        assertThat(till(TILLABLE)).containsExactly(
            "soil_till works only with a hoe, which tills the used block itself, so nothing more was tilled.");
        assertThat(placer.calls).isEmpty();
    }

    /** Asserts that no block of the lawn turned into farmland and no durability was taken. */
    private void assertNothingTilled() {
        assertThat(placer.calls).isEmpty();
        assertThat(farm.wears).isEmpty();
        assertThat(farmland()).isZero();
    }

    @Test
    void aClickedBlockOutsideTheBlockGroupTillsNothingMore() throws Exception {
        lawn(1);

        assertThat(rig.use(SoilTill.ID, "blocks: rock", ORIGIN)).containsExactly(
            "The clicked block grass_block is not in the block group rock, so nothing more was tilled.");
        assertNothingTilled();
    }

    @Test
    void anExcludedClickedBlockTillsNothingMore() throws Exception {
        lawn(1);
        world.set(ORIGIN, "coarse_dirt");

        assertThat(till("blocks: tillable\nexclude: [coarse]")).containsExactly(
            "The clicked block coarse_dirt is excluded, so nothing more was tilled.");
        assertNothingTilled();

        world.set(ORIGIN, "grass_block");
        assertThat(till("blocks: tillable\nexclude: [rock, coarse]"))
            .containsExactly("soil_till tilled 8 of 8 more blocks.");
    }

    @Test
    void aClickedBlockAHoeDoesNotTillTillsNothingMore() throws Exception {
        lawn(1);
        world.set(ORIGIN, "coarse_dirt");

        assertThat(till(TILLABLE)).containsExactly(
            "The clicked block coarse_dirt does not turn into farmland under a hoe, so nothing more was tilled.");
        assertNothingTilled();
    }

    @Test
    void aBlockUsedFromBelowTillsNothingMore() throws Exception {
        lawn(1);
        world.set(ORIGIN, "dirt");

        assertThat(rig.use(SoilTill.ID, TILLABLE, ORIGIN, BlockFace.DOWN, new Budget(16, 64))).containsExactly(
            "The block was used from below, and a hoe tills only from above or a side, so nothing more was tilled.");
        assertNothingTilled();

        assertThat(rig.use(SoilTill.ID, TILLABLE, ORIGIN, BlockFace.NORTH, new Budget(16, 64)))
            .containsExactly("soil_till tilled 8 of 8 more blocks.");
    }

    @Test
    void aClickedBlockWithABlockOnTopTillsNothingMore() throws Exception {
        lawn(1);
        world.set(ORIGIN.offset(0, 1, 0), "short_grass");

        assertThat(till(TILLABLE)).containsExactly(
            "The clicked block has a block on top, so a hoe does not till it and nothing more was tilled.");
        assertNothingTilled();
    }

    @Test
    void aShieldThatStopsTheServersHoeTillsNothingMore() throws Exception {
        lawn(1);
        farm.shield = true;

        assertThat(till(TILLABLE)).containsExactly("The off hand holds a blocking item and the player is not"
            + " sneaking, so the hoe does not till and nothing more was tilled.");
        assertNothingTilled();

        farm.shield = false;
        assertThat(till(TILLABLE)).containsExactly("soil_till tilled 8 of 8 more blocks.");
    }

    @Test
    void aBlockProtectionRefusesIsPassedOverAtNoCost() throws Exception {
        lawn(1);
        placer.refusals.put(new Pos(0, 64, 1), "WorldGuard denies building here");
        placer.unbuildable.add(new Pos(-1, 64, 0));
        rig.perWindow[0] = 6;

        assertThat(rig.use(SoilTill.ID, TILLABLE, ORIGIN, BlockFace.UP, new Budget(16, 6))).containsExactly(
            "soil_till tilled 6 of 8 more blocks.",
            "Protection stopped 2 of them; the first: WorldGuard denies building here.");

        assertThat(world.type(new Pos(0, 64, 1))).isEqualTo("grass_block");
        assertThat(world.type(new Pos(-1, 64, 0))).isEqualTo("grass_block");
        assertThat(farm.wears).hasSize(6);
        assertThat(rig.lines()).contains(line("Refused", "2 by protection, 0 cancelled by a plugin"));
    }

    @Test
    void spawnProtectionIsARefusalAndTheRunGoesOn() throws Exception {
        lawn(1);
        placer.unbuildable.add(new Pos(0, 64, 1));

        assertThat(till(TILLABLE)).containsExactly("soil_till tilled 7 of 8 more blocks.",
            "Protection stopped 1 of them; the first: " + Protection.SPAWN_PROTECTED + ".");
        assertThat(farm.wears).hasSize(7);
    }

    @Test
    void aPlaceEventAPluginCancelledEndsTheRunWithoutWear() throws Exception {
        lawn(1);
        placer.cancels.add(new Pos(-1, 64, 0));

        assertThat(till(TILLABLE)).containsExactly("soil_till tilled 1 of 8 more blocks.",
            "The place event of one of them was cancelled (" + Protection.PLACE_CANCELLED
                + "), so the rest was left.");
        assertThat(placer.calls).hasSize(2);
        assertThat(farm.wears).containsExactly(1);
        assertThat(rig.lines()).contains(line("Refused", "0 by protection, 1 cancelled by a plugin"),
            line("Stops", "budget 0, player limit 0, tool 0, cancelled 1, out of seeds 0, seeds changed 0"));
    }

    @Test
    void aHoeWithThreeDurabilityLeftTillsTwoAndKeepsOneForTheClickedBlock() throws Exception {
        lawn(1);
        world.hand.state = new Hand.State(true, true, false, 3, 1, 5);

        assertThat(till(TILLABLE)).containsExactly("soil_till tilled 2 of 8 more blocks.",
            "It stopped so the hoe keeps the durability to till the clicked block.");
        assertThat(farm.wears).containsExactly(1, 1);
        assertThat(world.hand.state.remaining()).isEqualTo(1);
    }

    @Test
    void anUnbreakableHoeCreativeModeAndTheOnceRuleTakeNoDurability() throws Exception {
        lawn(1);
        world.hand.state = new Hand.State(true, true, true, Integer.MAX_VALUE, 1, 5);
        assertThat(till(TILLABLE)).containsExactly("soil_till tilled 8 of 8 more blocks.");

        lawn(1);
        world.hand.state = new Hand.State(true, true, false, 1, 1, 5);
        farm.creative = true;
        assertThat(till(TILLABLE)).containsExactly("soil_till tilled 8 of 8 more blocks.");

        lawn(1);
        farm.creative = false;
        assertThat(till("blocks: tillable\ndurability: once")).containsExactly("soil_till tilled 8 of 8 more blocks.");
        assertThat(farm.wears).isEmpty();
    }

    @Test
    void aHoeSwappedDuringThePlaceEventTakesNoWearAndEndsTheRun() throws Exception {
        lawn(1);
        placer.listener = pos -> world.hand.state = new Hand.State(true, false, false, 1000, 1, 5);

        assertThat(till(TILLABLE)).containsExactly("soil_till tilled 1 of 8 more blocks.",
            "It stopped because the enchanted tool left the main hand, changed or broke.");
        assertThat(farm.wears).isEmpty();
        assertThat(rig.lines()).contains(
            line("Stops", "budget 0, player limit 0, tool 1, cancelled 0, out of seeds 0, seeds changed 0"));
    }

    @Test
    void aMainHandThatHoldsNoHoeAtTheNextBlockEndsTheRun() throws Exception {
        lawn(1);
        placer.listener = pos -> farm.holdsHoe = false;

        assertThat(till(TILLABLE)).containsExactly("soil_till tilled 1 of 8 more blocks.",
            "It stopped because the enchanted tool left the main hand, changed or broke.");
        assertThat(placer.calls).hasSize(1);
        assertThat(farm.wears).containsExactly(1);
    }

    @Test
    void aHoeAListenerWoreDownDuringThePlaceEventTakesNoWearAndEndsTheRun() throws Exception {
        lawn(1);
        placer.listener = pos -> world.hand.state = new Hand.State(true, true, false, 1, 1, 5);

        assertThat(till(TILLABLE)).containsExactly("soil_till tilled 1 of 8 more blocks.",
            "It stopped so the hoe keeps the durability to till the clicked block.");
        assertThat(farm.wears).isEmpty();
    }

    @Test
    void theBudgetAndThePlayersLimitEndTheRun() throws Exception {
        lawn(1);
        assertThat(rig.use(SoilTill.ID, TILLABLE, ORIGIN, BlockFace.UP, new Budget(16, 4)))
            .containsExactly("soil_till tilled 4 of 8 more blocks.");

        lawn(1);
        rig.perWindow[0] = 6;
        Budget budget = new Budget(16, 3);
        assertThat(rig.use(SoilTill.ID, TILLABLE, ORIGIN, BlockFace.UP, budget)).containsExactly(
            "soil_till tilled 2 of 8 more blocks.",
            "The player's mining limit for this moment ran out, so the rest was left.");
        assertThat(budget.takeBlock()).isTrue();
        assertThat(budget.takeBlock()).isFalse();
        assertThat(rig.lines()).contains(
            line("Stops", "budget 1, player limit 1, tool 0, cancelled 0, out of seeds 0, seeds changed 0"));
    }

    @Test
    void buildALawnBesideAHouseKeepsEveryBlockSomethingHangsOnOrRestsOn() throws Exception {
        lawn(1);
        world.facing(new Pos(-2, 64, 0), "wall_torch", BlockFace.WEST);
        world.facing(new Pos(2, 64, -1), "ladder", BlockFace.EAST);
        world.set(new Pos(1, 65, 1), "white_carpet");
        world.set(new Pos(0, 64, 2), "chest");
        world.entities.add(new Pos(0, 64, 2));
        world.hanging.add(new Pos(-1, 64, -1));
        world.set(new Pos(1, 64, 0), "dirt_path");

        assertThat(till(TILLABLE)).containsExactly("soil_till tilled 2 of 2 more blocks.",
            "Left as they are: 1 with something on top, 1 next to a block entity, 1 holding up an item frame or"
                + " painting, 2 with something hanging on a side.");
        assertThat(world.type(new Pos(0, 64, -1))).isEqualTo("farmland");
        assertThat(world.type(new Pos(-1, 64, 1))).isEqualTo("farmland");

        assertThat(world.type(new Pos(-1, 64, 0))).isEqualTo("grass_block");
        assertThat(world.type(new Pos(1, 64, -1))).isEqualTo("grass_block");
        assertThat(world.type(new Pos(1, 64, 1))).isEqualTo("grass_block");
        assertThat(world.type(new Pos(0, 64, 1))).isEqualTo("grass_block");
        assertThat(world.type(new Pos(-1, 64, -1))).isEqualTo("grass_block");
        assertThat(world.type(new Pos(1, 64, 0))).isEqualTo("dirt_path");
        assertThat(rig.lines()).contains(line("Left", "5"));
    }

    @Test
    void aBlockThatChangedBeforeItsTurnIsPassedOver() throws Exception {
        lawn(1);
        placer.listener = pos -> world.set(new Pos(-1, 65, 0), "torch");

        assertThat(till(TILLABLE)).containsExactly("soil_till tilled 7 of 8 more blocks.",
            "1 changed before its turn and was left.");
        assertThat(world.type(new Pos(-1, 64, 0))).isEqualTo("grass_block");
    }

    @Test
    void aChunkThatCannotBeReadIsLeftAndNamed() throws Exception {
        world.fill(new Pos(16, 64, 0), new Pos(18, 64, 2), "grass_block");
        world.unowned.add(FakeWorld.chunk(0, 0));

        assertThat(rig.use(SoilTill.ID, TILLABLE, new Pos(17, 64, 1), BlockFace.UP, new Budget(16, 64)))
            .containsExactly("soil_till tilled 5 of 5 more blocks.",
                "1 chunk belongs to another region, so the blocks there were left.");
        assertThat(world.type(new Pos(16, 64, 0))).isEqualTo("grass_block");
        assertThat(world.type(new Pos(16, 64, 1))).isEqualTo("grass_block");
        assertThat(world.type(new Pos(16, 64, 2))).isEqualTo("grass_block");
        assertThat(world.type(new Pos(17, 64, 0))).isEqualTo("farmland");
        assertThat(world.type(new Pos(18, 64, 2))).isEqualTo("farmland");
        assertThat(rig.lines()).contains(line("Chunks passed over", "1"));

        assertThat(rig.use(SoilTill.ID, TILLABLE, new Pos(16, 64, 1), BlockFace.UP, new Budget(16, 64)))
            .containsExactly("A chunk next to the clicked block grass_block is not loaded or belongs to another"
                + " region, so nothing more was tilled.");
        assertThat(placer.calls).hasSize(5);
    }

    @Test
    void buildALawnOnTheTopLayerOfTheWorldIsTilled() throws Exception {
        Pos top = new Pos(0, FakeWorld.MAX_Y - 1, 0);
        world.fill(top.offset(-1, 0, -1), top.offset(1, 0, 1), "grass_block");

        assertThat(rig.use(SoilTill.ID, TILLABLE, top, BlockFace.UP, new Budget(16, 64)))
            .containsExactly("soil_till tilled 8 of 8 more blocks.");
        assertThat(farmland()).isEqualTo(8);
        assertThat(world.type(top)).isEqualTo("grass_block");
        assertThat(farm.wears).containsExactly(1, 1, 1, 1, 1, 1, 1, 1);
    }

    @Test
    void aUseThatCannotRunSaysWhy() throws Exception {
        lawn(1);
        Options options = rig.options(SoilTill.ID, TILLABLE);
        Activation[] inner = new Activation[1];
        Execution.run(new Execution.Frame("other", 1, new Budget(1, 1)), () -> {
            inner[0] = rig.activation(ORIGIN, BlockFace.UP, new Budget(16, 64));
            rig.effect(SoilTill.ID).apply(inner[0], options);
        });
        assertThat(TestActivations.notes(inner[0]))
            .containsExactly("soil_till does not run on a use an enchantment caused.");

        Activation offHand = TestActivations.open(new Activation(BuiltInTriggers.BLOCK_USE, rig.player, "tiller", 1,
            Slot.OFF_HAND).set(Keys.BLOCK, FakeWorld.block(0, 64, 0)), new Budget(16, 64));
        rig.effect(SoilTill.ID).apply(offHand, options);
        assertThat(TestActivations.notes(offHand))
            .containsExactly("soil_till works only with the tool in the main hand.");

        Activation mob = TestActivations.open(new Activation(BuiltInTriggers.BLOCK_USE, Fakes.living("mob"), "tiller",
            1, Slot.MAIN_HAND).set(Keys.BLOCK, FakeWorld.block(0, 64, 0)), new Budget(16, 64));
        rig.effect(SoilTill.ID).apply(mob, options);
        assertThat(TestActivations.notes(mob)).containsExactly("soil_till works only with the tool in the main hand.");

        Activation blockless = TestActivations.open(new Activation(BuiltInTriggers.BLOCK_USE, rig.player, "tiller", 1,
            Slot.MAIN_HAND), new Budget(16, 64));
        rig.effect(SoilTill.ID).apply(blockless, options);
        assertThat(TestActivations.notes(blockless)).isEmpty();

        world.hand.state = new Hand.State(true, true, false, 1000, 1, 0);
        assertThat(till(TILLABLE))
            .containsExactly("It stopped because the enchanted tool left the main hand, changed or broke.");

        world.hand.state = new Hand.State(true, true, false, 1000, 1, 5);
        rig.groups("groups:\n  hoe: {materials: [diamond_hoe]}\nblock-groups:\n  rock: {materials: [stone]}\n");
        Activation reloaded = rig.activation(ORIGIN, BlockFace.UP, new Budget(16, 64));
        rig.effect(SoilTill.ID).apply(reloaded, options);
        assertThat(TestActivations.notes(reloaded))
            .containsExactly("The block group tillable no longer exists, so nothing changed.");
        assertThat(placer.calls).isEmpty();
    }
}
