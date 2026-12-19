package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import org.bukkit.entity.Player;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Protection.Action;
import so.alaz.glintwork.engine.Protection.Decision;

class MultiChangeTest {

    private static final List<Pos> TARGETS = List.of(new Pos(0, 64, 0), new Pos(1, 64, 0), new Pos(2, 64, 0),
        new Pos(3, 64, 0), new Pos(4, 64, 0));

    private final Player player = Fakes.player("farmer");
    private final FakeWorld.FakeHand hand = new FakeWorld.FakeHand();
    private final int[] perWindow = {64};
    private final MiningLimit limit = new MiningLimit(() -> perWindow[0], () -> 0L);

    /** A step that changes each target it is asked about, as a test sets, and records what it did. */
    private final class Script implements MultiChange.Step<Pos> {

        final Map<Pos, MultiChange.Next<Pos>> next = new HashMap<>();
        final Map<Pos, String> denials = new HashMap<>();
        final List<Pos> changed = new ArrayList<>();
        final List<Hand.State> after = new ArrayList<>();
        Function<Pos, MultiChange.Stop> stop = pos -> MultiChange.Stop.NONE;
        int wear;

        @Override
        public MultiChange.Next<Pos> next(Pos target) {
            return next.getOrDefault(target, MultiChange.Next.of(target));
        }

        @Override
        public int wear() {
            return wear;
        }

        @Override
        public Decision change(Pos change) {
            changed.add(change);
            String denial = denials.get(change);
            return denial == null ? Decision.allow(Action.PLACE_BLOCK) : Decision.deny(Action.PLACE_BLOCK, denial);
        }

        @Override
        public MultiChange.Stop after(Pos change, Hand.State now) {
            after.add(now);
            return stop.apply(change);
        }
    }

    private MultiChange.Result run(Script script, boolean creative, Budget budget) {
        return MultiChange.run(player, TARGETS, hand, 1, creative, budget, limit, script);
    }

    private MultiChange.Result run(Script script) {
        return run(script, false, new Budget(16, 64));
    }

    @Test
    void everyTargetIsChangedInOrderAndFinishedWithTheToolReadAgain() {
        Script script = new Script();

        MultiChange.Result result = run(script);

        assertThat(result).isEqualTo(new MultiChange.Result(5, 5, 0, "", 0, 0, 0, MultiChange.Stop.NONE));
        assertThat(result.unreached()).isZero();
        assertThat(script.changed).isEqualTo(TARGETS);
        assertThat(script.after).hasSize(5).allMatch(state -> state == hand.state);
        assertThat(hand.reads).isEqualTo(10);
    }

    @Test
    void aTargetThatChangedOrThatTheStepPassesOverIsCountedAndCostsNothing() {
        Script script = new Script();
        script.next.put(TARGETS.get(1), MultiChange.Next.changedSince());
        script.next.put(TARGETS.get(3), MultiChange.Next.pass());
        Budget budget = new Budget(16, 3);

        MultiChange.Result result = run(script, false, budget);

        assertThat(result).isEqualTo(new MultiChange.Result(5, 3, 0, "", 0, 1, 1, MultiChange.Stop.NONE));
        assertThat(result.unreached()).isZero();
        assertThat(script.changed).containsExactly(TARGETS.get(0), TARGETS.get(2), TARGETS.get(4));
        assertThat(budget.takeBlock()).isFalse();
    }

    @Test
    void aStepThatEndsTheRunLeavesTheRest() {
        Script script = new Script();
        script.next.put(TARGETS.get(2), MultiChange.Next.end(MultiChange.Stop.NO_SEED));

        MultiChange.Result result = run(script);

        assertThat(result.done()).isEqualTo(2);
        assertThat(result.stop()).isEqualTo(MultiChange.Stop.NO_SEED);
        assertThat(result.unreached()).isEqualTo(3);
    }

    @Test
    void aRefusalGivesItsBlockBackKeepsTheFirstReasonAndTheRunGoesOn() {
        Script script = new Script();
        script.denials.put(TARGETS.get(1), "WorldGuard denies building here");
        script.denials.put(TARGETS.get(2), Protection.SPAWN_PROTECTED);
        perWindow[0] = 3;
        Budget budget = new Budget(16, 4);

        MultiChange.Result result = run(script, false, budget);

        assertThat(result).isEqualTo(new MultiChange.Result(5, 3, 2, "WorldGuard denies building here", 0, 0, 0,
            MultiChange.Stop.NONE));
        assertThat(script.after).hasSize(3);
        assertThat(budget.takeBlock()).isTrue();
        assertThat(budget.takeBlock()).isFalse();
        assertThat(limit.take(player.getUniqueId())).isFalse();
    }

    @Test
    void aCancelledEventGivesItsBlockBackAndEndsTheRun() {
        for (String reason : List.of(Protection.PLACE_CANCELLED, Protection.GROWTH_CANCELLED)) {
            Script script = new Script();
            script.denials.put(TARGETS.get(1), reason);
            Budget budget = new Budget(16, 2);

            MultiChange.Result result = run(script, false, budget);

            assertThat(result).isEqualTo(new MultiChange.Result(5, 1, 0, "", 1, 0, 0, MultiChange.Stop.CANCELLED));
            assertThat(result.unreached()).isEqualTo(3);
            assertThat(budget.takeBlock()).isTrue();
        }
    }

    @Test
    void theBudgetAndThePlayersLimitEndTheRun() {
        Script script = new Script();
        assertThat(run(script, false, new Budget(16, 2)).stop()).isEqualTo(MultiChange.Stop.BUDGET);

        perWindow[0] = 3;
        Budget budget = new Budget(16, 64);
        MultiChange.Result result = run(new Script(), false, budget);

        assertThat(result.done()).isEqualTo(1);
        assertThat(result.stop()).isEqualTo(MultiChange.Stop.PLAYER_LIMIT);
        assertThat(budget.takeBlock()).isTrue();
        for (int taken = 1; taken < 63; taken++) {
            budget.takeBlock();
        }
        assertThat(budget.takeBlock()).isFalse();
    }

    @Test
    void aToolThatLeftTheHandEndsTheRunBeforeTheNextTarget() {
        Script script = new Script();
        script.stop = pos -> {
            hand.state = new Hand.State(true, true, false, 1000, 1, 0);
            return MultiChange.Stop.NONE;
        };

        MultiChange.Result result = run(script);

        assertThat(result.done()).isEqualTo(1);
        assertThat(result.stop()).isEqualTo(MultiChange.Stop.TOOL_GONE);

        hand.state = new Hand.State(true, false, false, 1000, 1, 5);
        assertThat(run(new Script()).done()).isZero();
        hand.state = new Hand.State(false, false, false, 0, 0, 0);
        assertThat(run(new Script()).stop()).isEqualTo(MultiChange.Stop.TOOL_GONE);
    }

    @Test
    void aChangeThatCouldBreakTheToolIsNotMadeOutsideCreativeAndForABreakableTool() {
        Script script = new Script();
        script.wear = 2;
        hand.state = new Hand.State(true, true, false, 2, 1, 5);

        MultiChange.Result result = run(script);
        assertThat(result.done()).isZero();
        assertThat(result.stop()).isEqualTo(MultiChange.Stop.TOOL_WORN);

        assertThat(run(script, true, new Budget(16, 64)).done()).isEqualTo(5);
        hand.state = new Hand.State(true, true, true, 0, 1, 5);
        assertThat(run(script).done()).isEqualTo(5);
        hand.state = new Hand.State(true, true, false, 3, 1, 5);
        assertThat(run(script).done()).isEqualTo(5);
        script.wear = 0;
        hand.state = new Hand.State(true, true, false, 0, 1, 5);
        assertThat(run(script).done()).isEqualTo(5);
    }

    @Test
    void aStepThatStopsAfterAChangeEndsTheRunWithItsReason() {
        Script script = new Script();
        script.stop = pos -> pos.equals(TARGETS.get(1)) ? MultiChange.Stop.SEEDS_CHANGED : MultiChange.Stop.NONE;

        MultiChange.Result result = run(script);

        assertThat(result).isEqualTo(new MultiChange.Result(5, 2, 0, "", 0, 0, 0,
            MultiChange.Stop.SEEDS_CHANGED));
        assertThat(result.unreached()).isEqualTo(3);
    }

    @Test
    void aNextThatChangesNeedsAChange() {
        assertThatNullPointerException().isThrownBy(() -> MultiChange.Next.of(null));
        assertThat(MultiChange.Next.of("farmland")).isEqualTo(new MultiChange.Next<>("farmland", false,
            MultiChange.Stop.NONE));
        assertThat(MultiChange.Next.<String>changedSince().changed()).isTrue();
        assertThat(MultiChange.Next.<String>pass()).isEqualTo(new MultiChange.Next<String>(null, false,
            MultiChange.Stop.NONE));
    }
}
