package so.alaz.glintwork.mechanic;

import java.util.Set;
import org.bukkit.block.Block;
import org.bukkit.entity.Player;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.DigBox;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Options;

/**
 * The effect {@value #ID}: asks, through the {@link DigBox} of {@code block_damage}, that the first hit of a player on
 * a block of the block group break the block at once. The server then breaks it as it breaks any block that breaks at
 * the first hit: through its own break event, which protection plugins may cancel, with the drops and the wear of the
 * tool of that break. It reads the hit block alone, through a {@link BlockView}, and breaks, drops and wears nothing
 * itself, so it takes nothing from the budget of the activation or the mining limit. It acts only for a player with
 * the tool in the main hand, and leaves a hit as the server decided it when the block cannot be read on the thread of
 * the hit, cannot be broken, needs another tool for its drops, or breaks at the first hit already. The block group is
 * resolved at each hit, so a reload is seen at the next one.
 */
public final class InstaBreak implements Effect {

    /** The id definition files use. */
    public static final String ID = "insta_break";

    /** The end of the note of a hit left as the server decided it. */
    private static final String AS_USUAL = ", so the hit digs as usual.";

    private final BlockEffect.Context context;
    private final Option<String> blocks;
    private final OptionSchema schema;

    private InstaBreak(Names names, BlockEffect.Context context) {
        this.context = context;
        this.blocks = Option.required("blocks", OptionTypes.choice("a block group", names.blockGroups()),
            "The block group whose blocks break at the first hit. The block hit must be in it.");
        this.schema = OptionSchema.of(blocks);
    }

    /** The effect with its options. */
    static InstaBreak create(Names names, BlockEffect.Context context) {
        return new InstaBreak(names, context);
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String description() {
        return "Makes the first hit of the holder on a block of the block group break it at once, through the server's"
            + " own break event, so protection plugins decide and the block drops and wears the tool as a vanilla"
            + " break. Works only with the tool in the main hand.";
    }

    @Override
    public OptionSchema options() {
        return schema;
    }

    @Override
    public Set<String> triggers() {
        return Set.of(BuiltInTriggers.BLOCK_DAMAGE);
    }

    @Override
    public boolean onGenerated() {
        return false;
    }

    @Override
    public Stage stage() {
        return Stage.EVENT;
    }

    @Override
    public void apply(Activation activation, Options options) {
        if (!(activation.actor() instanceof Player player) || activation.slot().orElse(null) != Slot.MAIN_HAND) {
            activation.unchanged(ID + " works only with the tool in the main hand.");
            return;
        }
        DigBox dig = activation.get(Keys.DIG).orElse(null);
        Block block = activation.get(Keys.BLOCK).orElse(null);
        if (dig == null || block == null) {
            activation.unchanged("There is no hit on a block to break at once.");
            return;
        }
        ItemGroups groups = context.groups().get();
        String group = options.get(blocks);
        if (!groups.blockIds().contains(group)) {
            activation.unchanged("The block group " + group + " no longer exists" + AS_USUAL);
            return;
        }
        Pos pos = new Pos(block.getX(), block.getY(), block.getZ());
        BlockView view = context.server().view(player, block);
        BlockView.Cell cell = view.cell(pos, type -> false);
        if (!cell.read()) {
            activation.unchanged("The hit block cannot be read on this thread" + AS_USUAL);
            return;
        }
        String type = cell.type();
        if (!groups.holdsBlock(group, type)) {
            activation.unchanged(type + " is not in the block group " + group + AS_USUAL);
            return;
        }
        if (dig.instant()) {
            activation.unchanged(type + " breaks at the first hit already.");
            return;
        }
        if (view.unbreakable(pos)) {
            activation.unchanged(type + " cannot be broken" + AS_USUAL);
            return;
        }
        if (!view.harvests(pos)) {
            activation.unchanged("The tool cannot harvest " + type + AS_USUAL);
            return;
        }
        dig.breakNow();
        activation.note(type + " breaks at the first hit, if the server's break event lets it.");
    }
}
