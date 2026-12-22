package so.alaz.glintwork.engine.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.time.Duration;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Supplier;
import org.bukkit.GameMode;
import org.bukkit.Input;
import org.bukkit.World;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.EntityEquipment;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Held;
import so.alaz.glintwork.engine.IntervalPlan;
import so.alaz.glintwork.engine.IntervalStats;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.MotionCheck;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Pipeline;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.Scaled;
import so.alaz.glintwork.engine.Types;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.taffy.platform.DiagnosticReport;
import so.alaz.taffy.platform.Scheduler;

class IntervalTasksTest {

    private static final Duration SECOND = Duration.ofSeconds(1);
    private static final IntervalPlan NURSERY = new IntervalPlan(new TreeSet<>(Set.of("nursery")));

    /** An error a check cannot recover from. */
    private static final class Broken extends Error {
        Broken() {
            super("broken");
        }
    }

    private final EngineTypes types = EngineTypes.empty();
    private final Map<String, EnchantmentDefinition> definitions = new HashMap<>();
    private final Set<String> denied = new HashSet<>();
    private final List<String> ran = new ArrayList<>();
    private final List<String> errors = new ArrayList<>();
    private RuntimeException denyFails;
    private final Pipeline pipeline = new Pipeline(() -> EnchantmentRegistry.of(definitions.values()), types,
        new Random(7), (actor, id) -> {
            if (denyFails != null) {
                throw denyFails;
            }
            return denied.contains(id);
        }, () -> new Budget(8, 8), (source, error) -> errors.add(source), new ProjectileStats());

    private final Scheduler scheduler = mock(Scheduler.class);
    private final List<Runnable> runs = new ArrayList<>();
    private final List<Runnable> retirements = new ArrayList<>();
    private final List<ScheduledTask> tasks = new ArrayList<>();
    private final Set<ScheduledTask> cancelled = new HashSet<>();
    private boolean refuse;

    private final EquipmentReader equipment = mock(EquipmentReader.class);
    private final Map<Slot, Held> wearing = new EnumMap<>(Slot.class);
    private Slot unreadable;

    private boolean standby;
    private final IntervalStats stats = new IntervalStats();
    private final IntervalTasks intervals = new IntervalTasks(scheduler, equipment, pipeline, () -> standby, stats,
        (source, error) -> errors.add(source + ": " + error.getMessage()));

    private final Player steve = mock(Player.class);
    private final Input input = mock(Input.class);
    private final List<MotionCheck> motions = new ArrayList<>();

    IntervalTasksTest() {
        types.effects().register(Types.effect("mark", "Records that it ran.", OptionSchema.NONE,
            (activation, options) -> ran.add(activation.actor().getName() + ":" + activation.enchantment() + ":"
                + activation.trigger())));
        types.effects().register(Types.effect("crash", "Throws an error.", OptionSchema.NONE, (activation, options) -> {
            throw new Broken();
        }));
        types.effects().register(Types.effect("motion", "Records how the wearer moved.", OptionSchema.NONE,
            (activation, options) -> motions.add(activation.get(Keys.MOTION).orElseThrow())));
        define("nursery", true, "mark");
        define("walker", true, "motion");
        define("crasher", true, "crash");
        define("asleep", false, "mark");
        when(scheduler.repeatingEntity(any(Entity.class), any(Runnable.class), any(Runnable.class),
            any(Duration.class), any(Duration.class))).thenAnswer(call -> {
                Runnable retired = call.getArgument(2);
                if (refuse) {
                    retired.run();
                    return null;
                }
                runs.add(call.getArgument(1));
                retirements.add(retired);
                ScheduledTask task = mock(ScheduledTask.class);
                when(task.cancel()).thenAnswer(cancel -> {
                    cancelled.add(task);
                    return ScheduledTask.CancelledState.CANCELLED_BY_CALLER;
                });
                when(task.isCancelled()).thenAnswer(read -> cancelled.contains(task));
                tasks.add(task);
                return task;
            });
        when(equipment.held(any(), any(Slot.class))).thenAnswer(call -> {
            Slot slot = call.getArgument(1);
            if (slot == unreadable) {
                throw new IllegalStateException("unreadable " + slot.id());
            }
            return wearing.get(slot);
        });
        when(steve.getUniqueId()).thenReturn(new UUID(0, 1));
        when(steve.getName()).thenReturn("steve");
        when(steve.isOnline()).thenReturn(true);
        when(steve.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(steve.getEquipment()).thenReturn(mock(EntityEquipment.class));
        World world = mock(World.class);
        when(world.getUID()).thenReturn(new UUID(0, 9));
        when(steve.getWorld()).thenReturn(world);
        when(steve.getCurrentInput()).thenReturn(input);
    }

    private void define(String id, boolean enabled, String effect) {
        definitions.put(id, new EnchantmentDefinition(id, enabled, 5, Set.of("armor"), Set.of(), Set.of(), Set.of(),
            List.of(new TriggerBinding(BuiltInTriggers.INTERVAL, Scaled.constant(100), Duration.ZERO, false, false,
                Options.NONE, List.of(), List.of(new TypeUse(effect, Options.NONE)))), List.of(), null));
    }

    private void wear(Slot slot, String id, int level) {
        wearing.put(slot, new Held(slot, StoredEnchant.of(ItemState.EMPTY.with(id, level),
            EnchantmentRegistry.of(definitions.values()))));
    }

    /** Runs the check of the latest task started. */
    private void check() {
        runs.getLast().run();
    }

    private String value(String label) {
        return stats.lines(intervals::live).stream().filter(line -> line.label().equals(label))
            .map(DiagnosticReport.Line::value).findFirst().orElseThrow();
    }

    private static String ended(int nothing, int left, int standby, int found, int errors) {
        return nothing + " nothing to run, " + left + " left or died, " + standby + " standby, " + found
            + " found stopped, " + errors + " errors";
    }

    @Test
    void wearingAKeyStartsOneTaskOnThePlayerOnceASecond() {
        intervals.refresh(steve, NURSERY);
        intervals.refresh(steve, NURSERY);

        verify(scheduler).repeatingEntity(eq(steve), any(Runnable.class), any(Runnable.class), eq(SECOND),
            eq(SECOND));
        assertThat(intervals.live()).isOne();
        assertThat(value("Interval tasks")).isEqualTo("1 running, 1 started");
    }

    @Test
    void aRunFiresTheIntervalTriggerForWhatThePlayerWears() {
        wear(Slot.CHEST, "nursery", 2);
        intervals.refresh(steve, NURSERY);

        check();
        check();

        assertThat(ran).containsExactly("steve:nursery:interval", "steve:nursery:interval");
        assertThat(pipeline.trace().checks(steve.getUniqueId())).singleElement()
            .satisfies(kept -> assertThat(kept.key()).isEqualTo("nursery#0#interval"));
        assertThat(value("Interval checks")).isEqualTo("2 run, 0 skipped dead or spectating");
        assertThat(tasks.getFirst().isCancelled()).isFalse();
    }

    @Test
    void aRunPutsHowThePlayerMovedSinceTheCheckBeforeOnTheActivation() {
        wear(Slot.CHEST, "walker", 1);
        intervals.refresh(steve, new IntervalPlan(new TreeSet<>(Set.of("walker"))));

        check();
        when(steve.getX()).thenReturn(3.0);
        when(steve.getZ()).thenReturn(-4.0);
        when(input.isForward()).thenReturn(true);
        check();

        assertThat(motions).hasSize(2);
        assertThat(motions.getFirst().first()).isTrue();
        assertThat(motions.getLast().first()).isFalse();
        assertThat(motions.getLast().distance()).isEqualTo(5);
        assertThat(motions.getLast().steered()).isTrue();
        assertThat(motions.getLast().moving(1, Duration.ofMinutes(1))).isTrue();
    }

    @Test
    void sprintingCountsAsSteering() {
        wear(Slot.CHEST, "walker", 1);
        intervals.refresh(steve, new IntervalPlan(new TreeSet<>(Set.of("walker"))));
        check();

        when(steve.getX()).thenReturn(5.0);
        check();
        when(steve.getX()).thenReturn(10.0);
        when(steve.isSprinting()).thenReturn(true);
        check();
        when(steve.isSprinting()).thenReturn(false);
        when(steve.isGliding()).thenReturn(true);
        when(steve.getX()).thenReturn(30.0);
        check();
        when(steve.isGliding()).thenReturn(false);
        when(steve.isSwimming()).thenReturn(true);
        when(steve.getX()).thenReturn(32.0);
        check();

        assertThat(motions).extracting(MotionCheck::steered).containsExactly(false, false, true, true, true);
    }

    @Test
    void eachKeyOfTheInputCountsAsSteering() {
        wear(Slot.CHEST, "walker", 1);
        intervals.refresh(steve, new IntervalPlan(new TreeSet<>(Set.of("walker"))));
        check();

        List<Supplier<Boolean>> keys = List.of(input::isBackward, input::isLeft, input::isRight,
            input::isJump);
        for (Supplier<Boolean> key : keys) {
            when(key.get()).thenReturn(true);
            check();
            when(key.get()).thenReturn(false);
        }
        check();

        assertThat(motions).extracting(MotionCheck::steered).containsExactly(false, true, true, true, true, false);
    }

    @Test
    void aPlayerInAMinecartRidesIt() {
        wear(Slot.CHEST, "walker", 1);
        intervals.refresh(steve, new IntervalPlan(new TreeSet<>(Set.of("walker"))));
        Minecart cart = mock(Minecart.class);
        when(cart.getType()).thenReturn(EntityType.MINECART);
        when(steve.getVehicle()).thenReturn(cart);

        check();

        assertThat(motions).singleElement().satisfies(motion -> assertThat(motion.vehicle()).isEqualTo("minecart"));
    }

    @Test
    void aNewTaskStartsItsMotionOver() {
        wear(Slot.CHEST, "walker", 1);
        IntervalPlan walker = new IntervalPlan(new TreeSet<>(Set.of("walker")));
        intervals.refresh(steve, walker);
        check();
        check();

        intervals.stop(steve, IntervalStats.Ended.LEFT_OR_DIED);
        intervals.refresh(steve, walker);
        check();

        assertThat(runs).hasSize(2);
        assertThat(motions).extracting(MotionCheck::first).containsExactly(true, false, true);
    }

    @Test
    void aRunOnADeadOrSpectatingPlayerFiresNothing() {
        wear(Slot.CHEST, "nursery", 2);
        intervals.refresh(steve, NURSERY);

        when(steve.isDead()).thenReturn(true);
        check();
        when(steve.isDead()).thenReturn(false);
        when(steve.getGameMode()).thenReturn(GameMode.SPECTATOR);
        check();

        assertThat(ran).isEmpty();
        assertThat(value("Interval checks")).isEqualTo("0 run, 2 skipped dead or spectating");
        assertThat(intervals.live()).isOne();
        assertThat(tasks.getFirst().isCancelled()).isFalse();
    }

    @Test
    void aRunOnStandbyStops() {
        wear(Slot.CHEST, "nursery", 2);
        intervals.refresh(steve, NURSERY);
        standby = true;

        check();

        assertThat(ran).isEmpty();
        assertThat(tasks.getFirst().isCancelled()).isTrue();
        assertThat(intervals.live()).isZero();
        assertThat(value("Interval tasks ended")).isEqualTo(ended(0, 0, 1, 0, 0));
    }

    @Test
    void aRefreshOnStandbyStopsTheTicket() {
        intervals.refresh(steve, NURSERY);
        standby = true;

        intervals.refresh(steve, NURSERY);

        assertThat(tasks).singleElement().satisfies(task -> assertThat(task.isCancelled()).isTrue());
        assertThat(intervals.live()).isZero();
        assertThat(value("Interval tasks ended")).isEqualTo(ended(0, 0, 1, 0, 0));
    }

    @Test
    void aRunWithNothingToAnswerStops() {
        wear(Slot.CHEST, "nursery", 2);
        intervals.refresh(steve, NURSERY);
        wearing.clear();
        wear(Slot.CHEST, "asleep", 2);

        check();

        assertThat(ran).isEmpty();
        assertThat(tasks.getFirst().isCancelled()).isTrue();
        assertThat(intervals.live()).isZero();
        assertThat(value("Interval tasks ended")).isEqualTo(ended(1, 0, 0, 0, 0));
    }

    @Test
    void aRunOfADeniedKeyStopsWithoutATrace() {
        wear(Slot.CHEST, "nursery", 2);
        intervals.refresh(steve, NURSERY);
        denied.add("nursery");

        check();

        assertThat(ran).isEmpty();
        assertThat(pipeline.trace().checks(steve.getUniqueId())).isEmpty();
        assertThat(intervals.live()).isZero();
        assertThat(value("Interval tasks ended")).isEqualTo(ended(1, 0, 0, 0, 0));
    }

    @Test
    void anErrorStopsTheTicket() {
        wear(Slot.CHEST, "crasher", 1);
        intervals.refresh(steve, new IntervalPlan(new TreeSet<>(Set.of("crasher"))));

        assertThatThrownBy(this::check).isInstanceOf(Broken.class);

        assertThat(tasks.getFirst().isCancelled()).isTrue();
        assertThat(intervals.live()).isZero();
        assertThat(value("Interval tasks ended")).isEqualTo(ended(0, 0, 0, 0, 1));
    }

    @Test
    void anExceptionIsReportedOnceAndTheTaskGoesOn() {
        wear(Slot.CHEST, "nursery", 2);
        intervals.refresh(steve, NURSERY);
        denyFails = new IllegalStateException("no permissions");

        check();
        check();

        assertThat(errors).containsExactly("interval check: no permissions");
        assertThat(tasks.getFirst().isCancelled()).isFalse();
        assertThat(intervals.live()).isOne();

        denyFails = null;
        check();
        assertThat(ran).containsExactly("steve:nursery:interval");
    }

    @Test
    void aSlotThatCannotBeReadIsLeftOutAndTheOtherSlotsRun() {
        wear(Slot.HEAD, "crasher", 1);
        wear(Slot.CHEST, "nursery", 2);
        unreadable = Slot.HEAD;
        intervals.refresh(steve, NURSERY);

        check();
        check();

        assertThat(ran).containsExactly("steve:nursery:interval", "steve:nursery:interval");
        assertThat(errors).containsExactly("interval check, slot head: unreadable head");
        assertThat(intervals.live()).isOne();
    }

    @Test
    void anArmorStandMannequinOrMobWearingIntervalKeysGetsNoTask() {
        List<LivingEntity> statues = List.of(mock(ArmorStand.class), mock(Mannequin.class), mock(Zombie.class));
        for (LivingEntity entity : statues) {
            when(entity.getUniqueId()).thenReturn(UUID.randomUUID());
            intervals.refresh(entity, NURSERY);
            intervals.stop(entity, IntervalStats.Ended.LEFT_OR_DIED);
        }

        verify(scheduler, never()).repeatingEntity(any(), any(), any(), any(), any());
        assertThat(intervals.live()).isZero();
        assertThat(value("Interval tasks ended")).isEqualTo(ended(0, 0, 0, 0, 0));
    }

    @Test
    void aPlayerWhoIsNotOnlineGetsNoTask() {
        when(steve.isOnline()).thenReturn(false);

        intervals.refresh(steve, NURSERY);

        verify(scheduler, never()).repeatingEntity(any(), any(), any(), any(), any());
        assertThat(intervals.live()).isZero();
    }

    @Test
    void takingTheLastPieceOffStopsTheTaskAtOnce() {
        intervals.refresh(steve, NURSERY);

        intervals.refresh(steve, IntervalPlan.of(List.of(), id -> false));

        assertThat(tasks.getFirst().isCancelled()).isTrue();
        assertThat(intervals.live()).isZero();
        assertThat(value("Interval tasks ended")).isEqualTo(ended(1, 0, 0, 0, 0));
    }

    @Test
    void quitThenRetiredCountsOneEnd() {
        intervals.refresh(steve, NURSERY);

        intervals.stop(steve, IntervalStats.Ended.LEFT_OR_DIED);
        retirements.getFirst().run();

        assertThat(tasks.getFirst().isCancelled()).isTrue();
        assertThat(intervals.live()).isZero();
        assertThat(value("Interval tasks ended")).isEqualTo(ended(0, 1, 0, 0, 0));
    }

    @Test
    void aRefusedStartLeavesNoTask() {
        refuse = true;

        intervals.refresh(steve, NURSERY);

        assertThat(intervals.live()).isZero();
        assertThat(value("Interval tasks")).isEqualTo("0 running, 0 started");
        assertThat(value("Interval tasks ended")).isEqualTo(ended(0, 0, 0, 0, 0));
    }

    @Test
    void closeCancelsEveryTaskAndCountsNoEnd() {
        intervals.refresh(steve, NURSERY);

        intervals.close();
        intervals.stop(steve, IntervalStats.Ended.LEFT_OR_DIED);

        assertThat(tasks.getFirst().isCancelled()).isTrue();
        assertThat(intervals.live()).isZero();
        assertThat(value("Interval tasks ended")).isEqualTo(ended(0, 0, 0, 0, 0));
    }
}
