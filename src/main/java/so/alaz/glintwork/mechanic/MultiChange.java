package so.alaz.glintwork.mechanic;

import java.util.List;
import java.util.Objects;
import java.util.UUID;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.Protection;

/**
 * Changes the targets of a farming tool one by one, in order, each through {@link Protection}, so that each fires
 * the server's own event. Runs on the thread of the activation.
 *
 * <p>Before each target the tool is read again: the run stops when it is gone, moved to another slot, changed in
 * anything but its damage, or no longer carries the enchantment at the level of the activation. The target is read
 * again too, and one that changed since it was planned is passed over. A change that wears the tool stops the run
 * before a target that could leave the tool with no durability, except in creative mode or for an unbreakable tool.
 * Each target takes one block from the budget of the activation and one from the player's {@link MiningLimit}. A
 * target the protection check refuses, whose place event comes out unbuildable, or whose event a plugin cancels
 * gives both back; a target whose event stood keeps both, whatever block the event's listeners left. A target the
 * protection check refuses, or whose place event comes out unbuildable, is passed over; a place or a growth another
 * plugin cancelled ends the run.
 */
public final class MultiChange {

    private MultiChange() {
    }

    /** Why a run ended before the end of its targets. */
    public enum Stop {
        /** It changed or passed over every target. */
        NONE,
        /** The budget of the activation ran out. */
        BUDGET,
        /** The player's mining limit for the moment ran out. */
        PLAYER_LIMIT,
        /** The next change could have left the tool with no durability. */
        TOOL_WORN,
        /** The tool left the main hand or its slot, changed, broke, or lost the enchantment. */
        TOOL_GONE,
        /** A plugin cancelled the event of a change. */
        CANCELLED,
        /** No seed was left to plant. */
        NO_SEED,
        /** A plugin changed the seed stack during a place. */
        SEEDS_CHANGED
    }

    /**
     * What a run did.
     *
     * @param planned the targets
     * @param done the targets whose change stood
     * @param denied the targets the protection check refused, or whose place event came out unbuildable
     * @param firstDenial the reason of the first refusal, empty when there was none
     * @param cancelled the targets whose event a plugin cancelled
     * @param changed the targets that changed after they were planned and were passed over
     * @param passed the targets the step passed over for a reason of its own
     * @param stop why the run ended
     */
    public record Result(int planned, int done, int denied, String firstDenial, int cancelled, int changed,
                         int passed, Stop stop) {

        /** The targets the run did not reach because it stopped. */
        public int unreached() {
            return planned - done - denied - cancelled - changed - passed;
        }
    }

    /**
     * What a target is at its turn.
     *
     * @param change what it becomes, set only to change it
     * @param changed whether it changed since it was planned and is passed over
     * @param stop why the run ends at it, {@link Stop#NONE} to go on
     * @param <T> what one target becomes
     */
    public record Next<T>(@Nullable T change, boolean changed, Stop stop) {

        /** {@code change} is made. */
        public static <T> Next<T> of(T change) {
            return new Next<>(Objects.requireNonNull(change, "change"), false, Stop.NONE);
        }

        /** The target changed since it was planned and is passed over. */
        public static <T> Next<T> changedSince() {
            return new Next<>(null, true, Stop.NONE);
        }

        /** The step passes the target over for a reason of its own. */
        public static <T> Next<T> pass() {
            return new Next<>(null, false, Stop.NONE);
        }

        /** The run ends at the target, for {@code stop}. */
        public static <T> Next<T> end(Stop stop) {
            return new Next<>(null, false, stop);
        }
    }

    /**
     * One kind of change.
     *
     * @param <T> what one target becomes
     */
    public interface Step<T> {

        /** Reads {@code target} again at its turn. */
        Next<T> next(Pos target);

        /** The durability one change takes from the tool; 0 for none. */
        int wear();

        /** Makes {@code change} through the protection check. */
        Protection.Decision change(T change);

        /**
         * Finishes {@code change} once it stood.
         *
         * @param now the tool, read again after the server's event
         * @return why the run stops, {@link Stop#NONE} to go on
         */
        Stop after(T change, Hand.State now);
    }

    /**
     * Changes {@code targets} as {@code player}.
     *
     * @param hand reads the tool before each target
     * @param level the level of the activation
     * @param creative whether the player is in creative mode, where no change wears the tool
     * @param budget the budget of the activation
     * @param limit the player's allowance across activations
     */
    public static <T> Result run(Player player, List<Pos> targets, Hand hand, int level, boolean creative,
                                 Budget budget, MiningLimit limit, Step<T> step) {
        UUID id = player.getUniqueId();
        int done = 0;
        int denied = 0;
        String firstDenial = "";
        int cancelled = 0;
        int changed = 0;
        int passed = 0;
        Stop stop = Stop.NONE;
        for (Pos target : targets) {
            Hand.State now = hand.read();
            if (!now.present() || !now.same() || now.level() < level) {
                stop = Stop.TOOL_GONE;
                break;
            }
            Next<T> next = step.next(target);
            if (next.stop() != Stop.NONE) {
                stop = next.stop();
                break;
            }
            T change = next.change();
            if (change == null) {
                if (next.changed()) {
                    changed++;
                } else {
                    passed++;
                }
                continue;
            }
            int wear = step.wear();
            if (wear > 0 && !creative && !now.unbreakable() && now.remaining() <= wear) {
                stop = Stop.TOOL_WORN;
                break;
            }
            if (!budget.takeBlock()) {
                stop = Stop.BUDGET;
                break;
            }
            if (!limit.take(id)) {
                budget.returnBlock();
                stop = Stop.PLAYER_LIMIT;
                break;
            }
            Protection.Decision decision = step.change(change);
            if (!decision.allowed()) {
                budget.returnBlock();
                limit.giveBack(id);
                if (cancelled(decision.reason())) {
                    cancelled++;
                    stop = Stop.CANCELLED;
                    break;
                }
                if (denied == 0) {
                    firstDenial = decision.reason();
                }
                denied++;
                continue;
            }
            done++;
            stop = step.after(change, hand.read());
            if (stop != Stop.NONE) {
                break;
            }
        }
        return new Result(targets.size(), done, denied, firstDenial, cancelled, changed, passed, stop);
    }

    /** Whether {@code reason} says a plugin cancelled the event of a place or a growth. */
    private static boolean cancelled(String reason) {
        return reason.equals(Protection.PLACE_CANCELLED) || reason.equals(Protection.GROWTH_CANCELLED);
    }
}
