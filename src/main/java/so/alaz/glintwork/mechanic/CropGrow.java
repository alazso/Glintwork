package so.alaz.glintwork.mechanic;

import java.util.List;
import java.util.OptionalInt;
import java.util.UUID;
import org.bukkit.block.Block;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Scaled;

/**
 * The effect {@code crop_grow}: when the holder uses the tool on a crop of the block group, it grows that crop by
 * {@code stages}, never past the last stage {@link Crops} allows, through the server's grow and fertilize events as
 * bone meal fires them. A use that grew the crop takes {@code cost} durability from the tool once; a use on a crop
 * that has no later stage takes nothing, and a tool with no more than {@code cost} durability left grows nothing,
 * so its own charge never breaks the tool. The age the crop has after the events decides whether it grew. A use on a
 * sweet berry bush past stage 1 by a player who is not sneaking grows nothing and takes nothing, because the server
 * picks the bush right after the click from the stage it had at the click.
 */
public final class CropGrow extends FarmEffect {

    /** The id definition files use. */
    public static final String ID = "crop_grow";

    private static final String BUSH = "sweet_berry_bush";

    private final Option<Scaled> stages;
    private final Option<Integer> cost;

    /**
     * What one use did to the clicked crop.
     *
     * @param stages the stages the crop grew
     * @param ripe whether the crop was fully grown, so nothing was tried
     * @param denied whether the protection check refused the growth
     * @param cancelled whether a plugin cancelled the grow or the fertilize event
     * @param unread whether the {@link BlockView} could not read the crop, so its chunk was passed over and nothing
     *     was tried
     * @param stop why it stopped before the growth, {@link MultiChange.Stop#NONE} when it did not
     */
    public record Growth(int stages, boolean ripe, boolean denied, boolean cancelled, boolean unread,
                         MultiChange.Stop stop) {

        /** What one use did to a crop the {@link BlockView} could read. */
        public Growth(int stages, boolean ripe, boolean denied, boolean cancelled, MultiChange.Stop stop) {
            this(stages, ripe, denied, cancelled, false, stop);
        }
    }

    private CropGrow(Names names, Context context, Option<Scaled> stages, Option<Integer> cost) {
        super(ID, "Grows the crop the holder uses the tool on by some stages, for some durability.", names, context,
            List.of(stages, cost));
        this.stages = stages;
        this.cost = cost;
    }

    /** The effect with its options. */
    public static CropGrow create(Names names, Context context) {
        return new CropGrow(names, context, Option.optional("stages", OptionTypes.scaled(1, 7), Scaled.constant(3),
            "How many stages one success grows the crop, never past its last stage."),
            Option.optional("cost", OptionTypes.integer(0, 64), 1, "The durability one use that grows the crop takes"
                + " from the tool, before Unbreaking. 0 takes none."));
    }

    @Override
    protected String nothing() {
        return "nothing grew";
    }

    @Override
    protected void run(Click click) {
        Activation activation = click.activation();
        BlockView view = click.view();
        if (!view.cell(click.origin(), type -> false).read()) {
            activation.note("A chunk next to the clicked crop " + click.type() + " is not loaded or belongs to another"
                + " region, so nothing grew.");
            context.stats().grew(new Growth(0, false, false, false, true, MultiChange.Stop.NONE));
            return;
        }
        Crops.Crop crop = view.crop(click.origin());
        OptionalInt next = crop == null ? OptionalInt.empty()
            : Crops.next(crop, (int) click.options().get(stages).at(activation.level()));
        if (crop == null || next.isEmpty()) {
            boolean ripe = Crops.grown(crop);
            activation.note(ripe ? "The crop " + click.type() + " is fully grown, so nothing grew and the tool took no"
                + " damage." : "The crop " + click.type() + " has no later stage " + ID + " grows, so nothing grew.");
            context.stats().grew(new Growth(0, ripe, false, false, MultiChange.Stop.NONE));
            return;
        }
        if (picked(click, crop)) {
            activation.note("The click picks the berries of the crop " + crop.type() + " at stage " + crop.age()
                + ", so nothing grew and the tool took no damage; a click while sneaking can grow it.");
            context.stats().grew(new Growth(0, false, false, false, MultiChange.Stop.NONE));
            return;
        }
        context.stats().grew(grow(click, crop, next.getAsInt()));
    }

    /**
     * Whether the server picks {@code crop} right after this click: a sweet berry bush past stage 1, clicked with the
     * tool in the main hand by a player who is not sneaking.
     */
    private boolean picked(Click click, Crops.Crop crop) {
        return crop.type().equals(BUSH) && crop.age() > 1 && !click.player().isSneaking();
    }

    /**
     * Grows {@code crop} to {@code age} and charges the tool when it grew. A use that did not grow the crop leaves the
     * budget of the activation and the player's {@link MiningLimit} as they were.
     */
    private Growth grow(Click click, Crops.Crop crop, int age) {
        Activation activation = click.activation();
        int charge = click.options().get(cost);
        boolean free = context.farm().creative(click.player()) || charge == 0;
        Hand.State now = click.hand().read();
        if (!free && !now.unbreakable() && now.remaining() <= charge) {
            activation.note("The tool has " + now.remaining() + " durability left, not more than the cost " + charge
                + ", so nothing grew.");
            return new Growth(0, false, false, false, MultiChange.Stop.TOOL_WORN);
        }
        UUID id = click.player().getUniqueId();
        if (!activation.budget().takeBlock()) {
            return new Growth(0, false, false, false, MultiChange.Stop.BUDGET);
        }
        if (!context.limit().take(id)) {
            activation.budget().returnBlock();
            activation.note(LIMIT);
            return new Growth(0, false, false, false, MultiChange.Stop.PLAYER_LIMIT);
        }
        Block block = click.block();
        Protection.Decision decision = context.protection().modifyBlock(click.player(), block,
            context.farm().grown(block, age), Protection.Change.GROWTH);
        if (!decision.allowed()) {
            activation.budget().returnBlock();
            context.limit().giveBack(id);
            activation.note("Protection stopped it: " + decision.reason() + ".");
            boolean cancelled = decision.reason().equals(Protection.GROWTH_CANCELLED);
            return new Growth(0, false, !cancelled, cancelled,
                cancelled ? MultiChange.Stop.CANCELLED : MultiChange.Stop.NONE);
        }
        int after = context.farm().age(block, crop.type());
        int grown = Math.max(0, after - crop.age());
        if (grown == 0) {
            activation.budget().returnBlock();
            context.limit().giveBack(id);
            activation.note("A plugin left the crop " + crop.type() + " at stage " + (after < 0 ? crop.age() : after)
                + ", so the tool took no damage.");
            return new Growth(0, false, false, false, MultiChange.Stop.NONE);
        }
        activation.note(ID + " grew " + crop.type() + " from stage " + crop.age() + " to " + after + ".");
        Hand.State then = click.hand().read();
        if (!then.present() || !then.same() || then.level() < activation.level()) {
            activation.note("The crop grew, but the enchanted tool left the main hand or changed, so it took no"
                + " damage.");
        } else if (!free && !then.unbreakable() && then.remaining() <= charge) {
            activation.note("The crop grew, but the tool had no more than the cost left after the growth, so it took"
                + " no damage.");
        } else if (!free && !then.unbreakable()) {
            context.farm().wear(click.player(), charge);
        }
        context.farm().growEffect(block);
        return new Growth(grown, false, false, false, MultiChange.Stop.NONE);
    }
}
