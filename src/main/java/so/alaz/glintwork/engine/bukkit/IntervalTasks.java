package so.alaz.glintwork.engine.bukkit;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;
import java.util.function.BooleanSupplier;
import org.bukkit.GameMode;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Held;
import so.alaz.glintwork.engine.IntervalPlan;
import so.alaz.glintwork.engine.IntervalStats;
import so.alaz.glintwork.engine.IntervalTickets;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.MotionCheck;
import so.alaz.glintwork.engine.Pipeline;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.taffy.platform.Scheduler;

/**
 * Runs the {@code interval} trigger once a second for each online player who wears or holds, in a slot where it is
 * active, an enchantment the trigger runs: one repeating task on the thread that owns the player, kept by
 * {@link IntervalTickets}. A mob, an armor stand or a mannequin never gets one.
 *
 * <p>Each check skips a dead player and a player in spectator mode, reads the six slots again, each on its own, and
 * ends the task when nothing it reads answers the trigger or Glintwork stands by. Otherwise it compares how the player
 * stands and steers with the check before, through the tracker of its ticket, and puts that on each activation under
 * {@link Keys#MOTION}. An exception in a check is reported once and the task goes on; any other error ends the task
 * and is thrown on.
 *
 * <p>{@link #close} and {@link #live} may be called from any thread; every other method runs on the thread that owns
 * the entity.
 */
public final class IntervalTasks {

    private static final String SOURCE = "interval check";

    private final IntervalTickets<Player> tickets;
    private final EquipmentReader equipment;
    private final Pipeline pipeline;
    private final BooleanSupplier standby;
    private final IntervalStats stats;
    private final BiConsumer<String, Throwable> errors;
    private final Set<String> reported = ConcurrentHashMap.newKeySet();

    /**
     * @param scheduler runs each task on the thread that owns its player
     * @param equipment reads what a player wears and holds
     * @param pipeline runs the enchantments that answer the trigger
     * @param standby whether Glintwork stands by
     * @param stats counts the tasks and their checks
     * @param errors receives the first exception of each source
     */
    public IntervalTasks(Scheduler scheduler, EquipmentReader equipment, Pipeline pipeline, BooleanSupplier standby,
                         IntervalStats stats, BiConsumer<String, Throwable> errors) {
        this.equipment = equipment;
        this.pipeline = pipeline;
        this.standby = standby;
        this.stats = stats;
        this.errors = errors;
        this.tickets = new IntervalTickets<>((ticket, retired, delay) -> handle(scheduler.repeatingEntity(
            ticket.owner(), () -> run(ticket), retired, delay, IntervalTickets.PERIOD)), stats);
    }

    private static IntervalTickets.@Nullable Handle handle(@Nullable ScheduledTask task) {
        return task == null ? null : new IntervalTickets.Handle() {
            @Override
            public void cancel() {
                task.cancel();
            }

            @Override
            public boolean cancelled() {
                return task.isCancelled();
            }
        };
    }

    /**
     * Starts or ends the task of {@code entity} as {@code plan} says. Does nothing for an entity that is not a player.
     * A player that is not online gets no task, and on standby the task ends.
     */
    public void refresh(LivingEntity entity, IntervalPlan plan) {
        if (!(entity instanceof Player player)) {
            return;
        }
        if (standby.getAsBoolean()) {
            tickets.stop(player.getUniqueId(), IntervalStats.Ended.STANDBY);
            return;
        }
        tickets.refresh(player.getUniqueId(), player, plan.wanted() && player.isOnline());
    }

    /** Ends the task of {@code entity}, if it has one, counted under {@code why}. */
    public void stop(LivingEntity entity, IntervalStats.Ended why) {
        tickets.stop(entity.getUniqueId(), why);
    }

    /** Cancels every task, counting no end. Callable from any thread. */
    public void close() {
        tickets.close();
    }

    /** The number of players with a task. Callable from any thread. */
    public int live() {
        return tickets.live();
    }

    private void run(IntervalTickets.Ticket<Player> ticket) {
        Player player = ticket.owner();
        UUID id = player.getUniqueId();
        try {
            if (standby.getAsBoolean()) {
                tickets.stop(id, ticket, IntervalStats.Ended.STANDBY);
                return;
            }
            if (player.isDead() || player.getGameMode() == GameMode.SPECTATOR) {
                stats.skipped();
                return;
            }
            List<Held> held = read(player);
            List<StoredEnchant> stored = new ArrayList<>();
            held.forEach(item -> stored.addAll(item.enchants()));
            if (!pipeline.answers(player, stored, BuiltInTriggers.INTERVAL)) {
                tickets.stop(id, ticket, IntervalStats.Ended.NOTHING_TO_RUN);
                return;
            }
            MotionCheck motion = ticket.motion().check(BukkitMotion.read(player));
            stats.checked();
            pipeline.fire(BuiltInTriggers.INTERVAL, player, held, activation -> activation.set(Keys.MOTION, motion));
        } catch (RuntimeException failure) {
            report(SOURCE, failure);
        } catch (Error error) {
            tickets.stop(id, ticket, IntervalStats.Ended.ERROR);
            throw error;
        }
    }

    /** The items of {@code player} that count in their slot; a slot that cannot be read is reported and left out. */
    private List<Held> read(Player player) {
        EntityEquipment worn = player.getEquipment();
        List<Held> held = new ArrayList<>();
        for (Slot slot : Slot.values()) {
            try {
                Held one = equipment.held(worn.getItem(EquipmentReader.bukkit(slot)), slot);
                if (one != null) {
                    held.add(one);
                }
            } catch (RuntimeException failure) {
                report(SOURCE + ", slot " + slot.id(), failure);
            }
        }
        return held;
    }

    private void report(String source, Throwable failure) {
        if (reported.add(source)) {
            errors.accept(source, failure);
        }
    }
}
