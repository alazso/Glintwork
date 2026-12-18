package so.alaz.glintwork.drop;

import java.util.Set;
import java.util.random.RandomGenerator;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.DropBox;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Scaled;
import so.alaz.glintwork.engine.Types;

/**
 * Registers the drop and XP effects. They change the event of their trigger, so they run when it fires. The drop
 * effects only write requests into the {@link DropBox} of the activation; the trigger smelts and adds bonus items
 * after every enchantment ran, and moves the drops into the inventory once the drop stands.
 */
public final class DropEffects {

    /** The id of the effect that smelts the drops. */
    public static final String SMELT = "smelt_drops";
    /** The id of the effect that moves the drops into the inventory. */
    public static final String PICKUP = "pickup_drops";
    /** The id of the effect that adds XP to a break. */
    public static final String XP = "block_xp";

    private DropEffects() {
    }

    /**
     * Registers {@code smelt_drops}, {@code pickup_drops} and {@code block_xp} in {@code types}.
     *
     * @param random rolls the bonus items
     * @param stats counts the XP refused
     * @param pending holds the XP added until the break stands
     * @param xp reads and changes the XP of a break
     */
    public static void register(EngineTypes types, RandomGenerator random, DropStats stats, PendingXp pending,
                                BreakXp xp) {
        Option<Scaled> bonus = Option.optional("bonus", OptionTypes.scaled(0, 64), Scaled.constant(0),
            "The most bonus items of the result one block adds, rolled from 0, only when a drop smelts.");
        types.effects().register(Types.eventEffect(SMELT, "Smelts the drops of the block as a furnace would, with"
                + " optional bonus items of the result. Works only with the tool in the main hand.",
            OptionSchema.of(bonus), Set.of(BuiltInTriggers.BLOCK_DROP), (activation, options) -> {
                if (activation.slot().orElse(null) != Slot.MAIN_HAND) {
                    activation.note(SMELT + " works only with the tool in the main hand.");
                    return;
                }
                DropBox box = box(activation, "There are no block drops to smelt.");
                if (box == null) {
                    return;
                }
                if (box.silkTouch()) {
                    box.left(DropBox.Left.SILK_TOUCH);
                    activation.note("The tool has Silk Touch, so the drops are not smelted.");
                    return;
                }
                int most = (int) Math.floor(options.get(bonus).at(activation.level()));
                int rolled = most <= 0 ? 0 : random.nextInt(most + 1);
                box.smelt(rolled);
                if (most > 0) {
                    activation.note("Rolled " + rolled + " of up to " + most
                        + " bonus items, added only when a drop smelts.");
                }
            }));

        types.effects().register(Types.eventEffect(PICKUP, "Moves the drops of the block into the inventory once no"
                + " plugin cancelled the drop. What does not fit stays at the block.", OptionSchema.NONE,
            Set.of(BuiltInTriggers.BLOCK_DROP), (activation, options) -> {
                DropBox box = box(activation, "There are no block drops to pick up.");
                if (box == null) {
                    return;
                }
                if (!box.owned()) {
                    box.left(DropBox.Left.OTHER_THREAD);
                    activation.note("The player is handled by another region thread, so the drops stay at the"
                        + " block.");
                    return;
                }
                if (!box.present()) {
                    box.left(DropBox.Left.PLAYER_GONE);
                    activation.note("The player left or died during the break, so the drops stay at the block.");
                    return;
                }
                box.pickup();
            }));

        Option<Scaled> amount = Option.required("amount", OptionTypes.scaled(1, 1000),
            "The XP added to the block's own XP.");
        types.effects().register(Types.eventEffect(XP, "Adds XP to a broken block, on top of what it drops. Works only"
                + " with the tool in the main hand.", OptionSchema.of(amount), Set.of(BuiltInTriggers.BLOCK_BREAK),
            (activation, options) -> {
                if (!(activation.actor() instanceof Player player)
                    || activation.slot().orElse(null) != Slot.MAIN_HAND) {
                    activation.note(XP + " works only with the tool in the main hand.");
                    return;
                }
                Event event = activation.get(Keys.EVENT).orElse(null);
                if (event == null) {
                    refuse(activation, stats, BreakXp.Refusal.NOT_A_BREAK);
                    return;
                }
                BreakXp.Refusal refusal = xp.refusal(event, player);
                if (refusal != null) {
                    refuse(activation, stats, refusal);
                    return;
                }
                int added = (int) Math.round(options.get(amount).at(activation.level()));
                int base = xp.add(event, added);
                pending.hold(event, added);
                activation.note("Added " + added + " XP to the " + base + " the block drops.");
            }));
    }

    private static void refuse(Activation activation, DropStats stats, BreakXp.Refusal refusal) {
        stats.noXp(refusal);
        activation.note(switch (refusal) {
            case NOT_A_BREAK -> "The trigger carries no block XP.";
            case CREATIVE -> "Blocks broken in creative mode drop no XP, so none is added.";
            case WRONG_TOOL -> "The tool cannot harvest this block, so no XP is added.";
            case SILK_TOUCH -> "The tool has Silk Touch, so no XP is added.";
        });
    }

    /**
     * The box of {@code activation}, or {@code null} after a note when it has none or the block held items, which
     * are then left as they are.
     */
    private static @Nullable DropBox box(Activation activation, String none) {
        DropBox box = activation.get(Keys.DROP_BOX).orElse(null);
        if (box == null) {
            activation.note(none);
            return null;
        }
        if (box.heldItems()) {
            box.left(DropBox.Left.HELD_ITEMS);
            activation.note("The block held items, so its drops are left as they are.");
            return null;
        }
        return box;
    }
}
