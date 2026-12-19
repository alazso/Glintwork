package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Protection;

class MultiBreakTest {

    private final FakeWorld world = new FakeWorld();
    private final FakeBreaker breaker = new FakeBreaker(world);
    private final Player player = Fakes.player("miner");
    private final Plan plan;
    private final Plan connected;

    MultiBreakTest() {
        world.fill(new Pos(1, 64, 0), new Pos(5, 64, 0), "stone");
        List<Plan.Planned> row = IntStream.rangeClosed(1, 5)
            .mapToObj(x -> new Plan.Planned(new Pos(x, 64, 0), "stone")).toList();
        plan = plan(row, false);
        connected = plan(row, true);
    }

    private static Plan plan(List<Plan.Planned> blocks, boolean connected) {
        return new Plan(blocks, Map.of(), 0, 0, false, false, false, new Pos(0, 64, 0), connected, false);
    }

    /** A plan of crops over a row of {@code type} at x 1 to 4, each set at {@code age} out of {@code maximum}. */
    private Plan crops(String type, int age, int maximum) {
        List<Plan.Planned> row = IntStream.rangeClosed(1, 4).mapToObj(x -> {
            world.crop(new Pos(x, 64, 0), type, age, maximum);
            return new Plan.Planned(new Pos(x, 64, 0), type);
        }).toList();
        return new Plan(row, Map.of(), 0, 0, false, false, false, new Pos(0, 64, 0), false, true);
    }

    private MultiBreak.Result run(Plan plan, Budget budget, MiningLimit limit, Wear wear) {
        return MultiBreak.run(player, plan, world, world.hand, 5, breaker, budget, limit, wear);
    }

    private MultiBreak.Result run(Budget budget, MiningLimit limit, Wear wear) {
        return run(plan, budget, limit, wear);
    }

    private MultiBreak.Result run(Plan plan) {
        return run(plan, new Budget(16, 64), new MiningLimit(() -> 64, () -> 0L), Wear.PER_BLOCK);
    }

    private MultiBreak.Result run() {
        return run(plan);
    }

    @Test
    void breaksEveryBlockOfThePlanInOrderThroughTheProtection() {
        MultiBreak.Result result = run();

        assertThat(result).isEqualTo(new MultiBreak.Result(5, 5, 0, "", 0, 0, 0, MultiBreak.Stop.NONE));
        assertThat(breaker.broken).containsExactlyElementsOf(plan.blocks().stream().map(Plan.Planned::pos).toList());
        assertThat(world.hand.state.remaining()).isEqualTo(995);
        assertThat(breaker.spared).containsOnly(false);
    }

    @Test
    void anAreaRunBreaksPastARefusedBlock() {
        breaker.refusals.put(new Pos(2, 64, 0), "WorldGuard denies building here");
        breaker.refusals.put(new Pos(4, 64, 0), "the block holds a block entity");

        MultiBreak.Result result = run();

        assertThat(result).isEqualTo(new MultiBreak.Result(5, 3, 2, "WorldGuard denies building here", 0, 0, 0,
            MultiBreak.Stop.NONE));
        assertThat(breaker.broken).containsExactly(new Pos(1, 64, 0), new Pos(3, 64, 0), new Pos(5, 64, 0));
    }

    @Test
    void aConnectedRunStopsAtARefusedBlock() {
        breaker.refusals.put(new Pos(2, 64, 0), "WorldGuard denies building here");

        MultiBreak.Result result = run(connected);

        assertThat(result).isEqualTo(new MultiBreak.Result(5, 1, 1, "WorldGuard denies building here", 0, 0, 3,
            MultiBreak.Stop.NONE));
        assertThat(breaker.broken).containsExactly(new Pos(1, 64, 0));
        assertThat(world.types).containsKeys(new Pos(3, 64, 0), new Pos(4, 64, 0), new Pos(5, 64, 0));
    }

    @Test
    void aBlockNextToAnyBrokenOneIsReached() {
        world.set(new Pos(1, 65, 1), "stone");
        world.set(new Pos(2, 66, 1), "stone");
        breaker.refusals.put(new Pos(1, 64, 0), "WorldGuard denies building here");
        Plan branch = plan(List.of(new Plan.Planned(new Pos(1, 64, 0), "stone"),
            new Plan.Planned(new Pos(1, 65, 1), "stone"), new Plan.Planned(new Pos(2, 66, 1), "stone")), true);

        MultiBreak.Result result = run(branch);

        assertThat(breaker.broken).containsExactly(new Pos(1, 65, 1), new Pos(2, 66, 1));
        assertThat(result.denied()).isEqualTo(1);
        assertThat(result.unreached()).isZero();
    }

    @Test
    void aChangedBlockCarriesNoRunFurther() {
        world.set(new Pos(1, 64, 0), "dirt");

        MultiBreak.Result result = run(connected);

        assertThat(result).isEqualTo(new MultiBreak.Result(5, 0, 0, "", 0, 1, 4, MultiBreak.Stop.NONE));
        assertThat(breaker.broken).isEmpty();
        assertThat(run().broken()).isEqualTo(4);
    }

    @Test
    void aBreakAPluginCancelledEndsTheRun() {
        breaker.refusals.put(new Pos(3, 64, 0), Protection.BREAK_CANCELLED);

        MultiBreak.Result result = run();

        assertThat(result).isEqualTo(new MultiBreak.Result(5, 2, 0, "", 1, 0, 0, MultiBreak.Stop.CANCELLED));
    }

    @Test
    void aBlockThatChangedSinceItWasPlannedIsPassedOver() {
        world.set(new Pos(2, 64, 0), "gravel");
        world.types.remove(new Pos(3, 64, 0));
        world.entities.add(new Pos(4, 65, 0));
        world.unloaded.add(FakeWorld.chunk(0, 0));

        assertThat(run().changed()).isEqualTo(5);

        world.unloaded.clear();
        MultiBreak.Result result = run(new Budget(16, 2), new MiningLimit(() -> 2, () -> 0L), Wear.PER_BLOCK);

        assertThat(result.changed()).isEqualTo(3);
        assertThat(result.stop()).isEqualTo(MultiBreak.Stop.NONE);
        assertThat(breaker.broken).containsExactly(new Pos(1, 64, 0), new Pos(5, 64, 0));
    }

    @Test
    void aBlockThatNowHoldsUpAnItemFrameIsPassedOver() {
        world.hanging.add(new Pos(2, 64, 0));

        MultiBreak.Result result = run();

        assertThat(result).isEqualTo(new MultiBreak.Result(5, 4, 0, "", 0, 1, 0, MultiBreak.Stop.NONE));
        assertThat(breaker.broken).doesNotContain(new Pos(2, 64, 0));
        assertThat(world.type(new Pos(2, 64, 0))).isEqualTo("stone");
    }

    @Test
    void theBudgetAndThePlayersLimitEndTheRun() {
        assertThat(run(new Budget(16, 2), new MiningLimit(() -> 64, () -> 0L), Wear.PER_BLOCK))
            .isEqualTo(new MultiBreak.Result(5, 2, 0, "", 0, 0, 0, MultiBreak.Stop.BUDGET));

        world.fill(new Pos(1, 64, 0), new Pos(5, 64, 0), "stone");
        MiningLimit shared = new MiningLimit(() -> 3, () -> 0L);
        shared.take(player.getUniqueId());
        assertThat(run(new Budget(16, 64), shared, Wear.PER_BLOCK).stop()).isEqualTo(MultiBreak.Stop.PLAYER_LIMIT);
        assertThat(breaker.broken).hasSize(4);
    }

    @Test
    void aRefusedBlockCostsNothing() {
        breaker.refusals.put(new Pos(1, 64, 0), "WorldGuard denies building here");
        breaker.refusals.put(new Pos(2, 64, 0), "WorldGuard denies building here");

        MultiBreak.Result result = run(new Budget(16, 3), new MiningLimit(() -> 64, () -> 0L), Wear.PER_BLOCK);

        assertThat(result).isEqualTo(new MultiBreak.Result(5, 3, 2, "WorldGuard denies building here", 0, 0, 0,
            MultiBreak.Stop.NONE));
        assertThat(breaker.broken).containsExactly(new Pos(3, 64, 0), new Pos(4, 64, 0), new Pos(5, 64, 0));
    }

    @Test
    void aRefusedBlockCostsThePlayerNothing() {
        breaker.refusals.put(new Pos(1, 64, 0), "WorldGuard denies building here");
        breaker.refusals.put(new Pos(2, 64, 0), "WorldGuard denies building here");

        MultiBreak.Result result = run(new Budget(16, 64), new MiningLimit(() -> 3, () -> 0L), Wear.PER_BLOCK);

        assertThat(result.broken()).isEqualTo(3);
        assertThat(result.stop()).isEqualTo(MultiBreak.Stop.NONE);
    }

    @Test
    void aCancelledBreakGivesItsBlockBack() {
        MiningLimit shared = new MiningLimit(() -> 3, () -> 0L);
        breaker.refusals.put(new Pos(1, 64, 0), Protection.BREAK_CANCELLED);
        assertThat(run(new Budget(16, 64), shared, Wear.PER_BLOCK).stop()).isEqualTo(MultiBreak.Stop.CANCELLED);

        breaker.refusals.clear();
        MultiBreak.Result second = run(new Budget(16, 64), shared, Wear.PER_BLOCK);

        assertThat(second.broken()).isEqualTo(3);
        assertThat(second.stop()).isEqualTo(MultiBreak.Stop.PLAYER_LIMIT);

        world.fill(new Pos(1, 64, 0), new Pos(5, 64, 0), "stone");
        Budget budget = new Budget(16, 3);
        breaker.refusals.put(new Pos(1, 64, 0), Protection.BREAK_CANCELLED);
        assertThat(run(budget, new MiningLimit(() -> 64, () -> 0L), Wear.PER_BLOCK).stop())
            .isEqualTo(MultiBreak.Stop.CANCELLED);

        breaker.refusals.clear();
        MultiBreak.Result third = run(budget, new MiningLimit(() -> 64, () -> 0L), Wear.PER_BLOCK);

        assertThat(third.broken()).isEqualTo(3);
        assertThat(third.stop()).isEqualTo(MultiBreak.Stop.BUDGET);
    }

    @Test
    void aBlockOverThePlayersLimitCostsTheRunNothing() {
        Budget budget = new Budget(16, 4);
        MultiBreak.Result first = run(budget, new MiningLimit(() -> 2, () -> 0L), Wear.PER_BLOCK);
        assertThat(first.broken()).isEqualTo(2);
        assertThat(first.stop()).isEqualTo(MultiBreak.Stop.PLAYER_LIMIT);

        MultiBreak.Result second = run(budget, new MiningLimit(() -> 64, () -> 0L), Wear.PER_BLOCK);

        assertThat(second.broken()).isEqualTo(2);
        assertThat(second.stop()).isEqualTo(MultiBreak.Stop.BUDGET);
    }

    @Test
    void theRunStopsBeforeABlockThatCouldBreakTheTool() {
        world.hand.state = new Hand.State(true, true, false, 3, 1, 5);

        MultiBreak.Result result = run();

        assertThat(result.broken()).isEqualTo(2);
        assertThat(result.stop()).isEqualTo(MultiBreak.Stop.TOOL_WORN);
        assertThat(world.hand.state.remaining()).isEqualTo(1);
    }

    @Test
    void anUnbreakableToolOrAToolSparedByTheRuleIsNotWornOut() {
        world.hand.state = new Hand.State(true, true, true, Integer.MAX_VALUE, 1, 5);
        assertThat(run().broken()).isEqualTo(5);

        world.fill(new Pos(1, 64, 0), new Pos(5, 64, 0), "stone");
        breaker.spared.clear();
        world.hand.state = new Hand.State(true, true, false, 2, 1, 5);
        MultiBreak.Result once = run(new Budget(16, 64), new MiningLimit(() -> 64, () -> 0L), Wear.ONCE);

        assertThat(once.broken()).isEqualTo(5);
        assertThat(breaker.spared).containsOnly(true);
        assertThat(world.hand.state.remaining()).isEqualTo(2);
        assertThat(Spared.covers(player.getUniqueId())).isFalse();
    }

    @Test
    void aToolThatIsNoLongerTheSameEndsTheRun() {
        breaker.duringBreak = () -> world.hand.state = new Hand.State(true, false, false, 1000, 1, 5);

        MultiBreak.Result result = run();

        assertThat(result).isEqualTo(new MultiBreak.Result(5, 1, 0, "", 0, 0, 0, MultiBreak.Stop.TOOL_GONE));
        assertThat(breaker.broken).containsExactly(new Pos(1, 64, 0));
        assertThat(world.types).containsKeys(new Pos(2, 64, 0), new Pos(5, 64, 0));
    }

    @Test
    void theRunStopsWhenTheEnchantedToolLeavesTheHand() {
        for (Hand.State gone : List.of(new Hand.State(false, false, false, 0, 0, 0),
            new Hand.State(true, true, false, 100, 1, 4))) {
            world.fill(new Pos(1, 64, 0), new Pos(5, 64, 0), "stone");
            breaker.duringBreak = () -> world.hand.state = gone;
            world.hand.state = new Hand.State(true, true, false, 100, 1, 5);
            MultiBreak.Result result = run();
            assertThat(result.broken()).isEqualTo(1);
            assertThat(result.stop()).isEqualTo(MultiBreak.Stop.TOOL_GONE);
        }
    }

    @Test
    void inAPlanOfCropsACropThatIsNoLongerGrownOrNoLongerThereIsPassedOver() {
        Plan field = crops("wheat", 7, 7);
        world.crop(new Pos(2, 64, 0), "wheat", 3, 7);
        world.crop(new Pos(3, 64, 0), "carrots", 7, 7);

        MultiBreak.Result result = run(field);

        assertThat(result).isEqualTo(new MultiBreak.Result(4, 2, 0, "", 0, 2, 0, MultiBreak.Stop.NONE));
        assertThat(breaker.broken).containsExactly(new Pos(1, 64, 0), new Pos(4, 64, 0));
        assertThat(world.type(new Pos(2, 64, 0))).isEqualTo("wheat");
        assertThat(world.type(new Pos(3, 64, 0))).isEqualTo("carrots");

        world.unloaded.add(FakeWorld.chunk(0, 0));
        assertThat(run(crops("wheat", 7, 7)).changed()).isEqualTo(4);
    }

    @Test
    void nothingAroundAGrownCropKeepsItFromBreaking() {
        Plan field = crops("wheat", 7, 7);
        world.set(new Pos(1, 64, 1), "chest");
        world.entities.add(new Pos(1, 64, 1));
        world.entities.add(new Pos(2, 65, 0));
        world.hanging.add(new Pos(3, 64, 0));

        MultiBreak.Result result = run(field);

        assertThat(result).isEqualTo(new MultiBreak.Result(4, 4, 0, "", 0, 0, 0, MultiBreak.Stop.NONE));
        assertThat(world.type(new Pos(1, 64, 1))).isEqualTo("chest");
    }

    @Test
    void aHoeWithOneDurabilityLeftBreaksEveryCropThatBreaksAtOnce() {
        world.hand.state = new Hand.State(true, true, false, 1, 1, 5);

        MultiBreak.Result result = run(crops("wheat", 7, 7));

        assertThat(result).isEqualTo(new MultiBreak.Result(4, 4, 0, "", 0, 0, 0, MultiBreak.Stop.NONE));
        assertThat(world.hand.state.remaining()).isEqualTo(1);
    }

    @Test
    void aToolWithOneDurabilityLeftStillStopsBeforeABlockThatWearsIt() {
        world.hand.state = new Hand.State(true, true, false, 1, 1, 5);
        assertThat(run()).isEqualTo(new MultiBreak.Result(5, 0, 0, "", 0, 0, 0, MultiBreak.Stop.TOOL_WORN));

        world.hand.state = new Hand.State(true, true, false, 2, 1, 5);
        MultiBreak.Result pods = run(crops("cocoa", 2, 2));

        assertThat(pods).isEqualTo(new MultiBreak.Result(4, 1, 0, "", 0, 0, 0, MultiBreak.Stop.TOOL_WORN));
        assertThat(breaker.broken).containsExactly(new Pos(1, 64, 0));
        assertThat(world.hand.state.remaining()).isEqualTo(1);
    }

    @Test
    void aBlockThatChangedIsPassedOverBeforeTheWornToolStopsTheRun() {
        world.hand.state = new Hand.State(true, true, false, 1, 1, 5);
        world.set(new Pos(1, 64, 0), "dirt");

        assertThat(run()).isEqualTo(new MultiBreak.Result(5, 0, 0, "", 0, 1, 0, MultiBreak.Stop.TOOL_WORN));
    }
}
