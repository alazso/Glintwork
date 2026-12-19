package so.alaz.glintwork.mechanic;

import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.bukkit.entity.Player;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.Protection;

/**
 * Breaks the blocks of a plan through {@link Protection#breakBlock}, in plan order, so that each block fires the
 * server's own break and drop events, drops what the tool in the main hand drops and wears that tool. Runs on the
 * thread of the activation.
 *
 * <p>Before each block the tool is read again: the run stops when it is gone, moved to another slot, changed in
 * anything but its damage, or no longer carries the enchantment at the level of the activation, and, with
 * {@link Wear#PER_BLOCK}, before a block that could break it. A block of hardness 0, such as wheat, wears no tool,
 * so it never stops the run.
 * A block that changed since it was planned, or now holds a block entity or holds up a block entity, an item frame
 * or a painting, is passed over. In a plan of crops, a crop that changed since it was planned or is no longer grown
 * is passed over, and nothing around it is looked at. Each block takes one block from the budget of the activation
 * and one from the player's {@link MiningLimit}; a block that does not break gives both back. In a connected plan a
 * block breaks only next to the mined block or a block this run broke, so the run stops at a block that did not
 * break and passes over what lies beyond it. A block the protection check refuses is passed over; a break another
 * plugin cancelled ends the run.
 */
public final class MultiBreak {

    private MultiBreak() {
    }

    /** Why a run ended before the end of its plan. */
    public enum Stop {
        /** It broke or passed over every block of the plan. */
        NONE,
        /** The budget of the activation ran out. */
        BUDGET,
        /** The player's mining limit for the moment ran out. */
        PLAYER_LIMIT,
        /** The next block could have broken the tool. */
        TOOL_WORN,
        /** The tool left the main hand or its slot, changed, broke, or lost the enchantment. */
        TOOL_GONE,
        /** A plugin cancelled the break of a block. */
        CANCELLED
    }

    /**
     * What a run did.
     *
     * @param planned the blocks of the plan
     * @param broken the blocks that broke
     * @param denied the blocks the protection check refused before any event
     * @param firstDenial the reason of the first refusal, empty when there was none
     * @param cancelled the blocks whose break a plugin cancelled
     * @param changed the blocks that changed after they were planned and were passed over
     * @param unreached the blocks of a connected plan passed over because none of their neighbours broke
     * @param stop why the run ended
     */
    public record Result(int planned, int broken, int denied, String firstDenial, int cancelled, int changed,
                         int unreached, Stop stop) {
    }

    /**
     * Breaks the blocks of {@code plan} as {@code player}.
     *
     * @param view the view the plan was made with
     * @param hand reads the tool before each block
     * @param level the level of the activation
     * @param budget the budget of the activation
     * @param limit the player's allowance across activations
     * @param wear how the blocks wear the tool
     */
    public static Result run(Player player, Plan plan, BlockView view, Hand hand, int level, Protection protection,
                             Budget budget, MiningLimit limit, Wear wear) {
        UUID id = player.getUniqueId();
        int broken = 0;
        int denied = 0;
        String firstDenial = "";
        int cancelled = 0;
        int changed = 0;
        int unreached = 0;
        Stop stop = Stop.NONE;
        Set<Pos> reached = new HashSet<>();
        reached.add(plan.origin());
        for (Plan.Planned planned : plan.blocks()) {
            if (plan.connected() && planned.pos().around().stream().noneMatch(reached::contains)) {
                unreached++;
                continue;
            }
            Hand.State now = hand.read();
            if (!now.present() || !now.same() || now.level() < level) {
                stop = Stop.TOOL_GONE;
                break;
            }
            if (!unchanged(view, plan.crops(), planned)) {
                changed++;
                continue;
            }
            if (wear == Wear.PER_BLOCK && !now.unbreakable() && now.perBlock() > 0
                && now.remaining() <= now.perBlock() && !view.instant(planned.pos())) {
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
            Protection.Decision decision = wear == Wear.ONCE
                ? Spared.during(id, () -> protection.breakBlock(player, view.block(planned.pos())))
                : protection.breakBlock(player, view.block(planned.pos()));
            if (decision.allowed()) {
                broken++;
                reached.add(planned.pos());
                continue;
            }
            budget.returnBlock();
            limit.giveBack(id);
            if (decision.reason().equals(Protection.BREAK_CANCELLED)) {
                cancelled++;
                stop = Stop.CANCELLED;
                break;
            }
            if (denied == 0) {
                firstDenial = decision.reason();
            }
            denied++;
        }
        return new Result(plan.blocks().size(), broken, denied, firstDenial, cancelled, changed, unreached, stop);
    }

    /**
     * Whether {@code planned} is as it was planned: of its type and, for a crop, grown; for any other block, holding
     * no block entity and holding up no block entity, item frame or painting.
     */
    private static boolean unchanged(BlockView view, boolean crops, Plan.Planned planned) {
        if (crops) {
            BlockView.Cell cell = view.cell(planned.pos(), type -> false);
            return cell.read() && cell.type().equals(planned.type()) && Crops.grown(view.crop(planned.pos()));
        }
        BlockView.Cell cell = view.cell(planned.pos(), type -> type.equals(planned.type()));
        return cell.read() && cell.type().equals(planned.type()) && !cell.blockEntity() && !cell.supports()
            && !cell.hangs();
    }
}
