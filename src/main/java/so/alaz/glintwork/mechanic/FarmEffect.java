package so.alaz.glintwork.mechanic;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.Execution;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Protection;

/**
 * An effect that acts when the holder uses a tool on a block: it acts only under {@code block_use}, never on a use
 * an enchantment caused, only for a player with the tool in the main hand, only while that tool still carries the
 * enchantment at the level of the activation, and only when the used block is in its block group. The block groups
 * are resolved at each use, so a reload is seen at the next one.
 */
public abstract class FarmEffect implements Effect {

    /** The sentence for a tool that left the main hand, changed or broke. */
    static final String TOOL_GONE = "It stopped because the enchanted tool left the main hand, changed or broke.";
    /** The sentence for a run the player's mining limit stopped. */
    static final String LIMIT = "The player's mining limit for this moment ran out, so the rest was left.";

    private final String id;
    private final String description;
    private final OptionSchema schema;
    /** What the effect works with. */
    protected final Context context;
    /** The block group that is acted on. */
    protected final Option<String> blocks;
    /** The block groups that are never acted on. */
    protected final Option<List<String>> exclude;

    /**
     * What every farming effect works with.
     *
     * @param protection changes each block
     * @param tools reads blocks and the tool in the main hand
     * @param farm reads and changes the player's items
     * @param groups gives the block groups in effect
     * @param limit the allowance of each player across activations
     * @param stats counts the runs
     */
    public record Context(Protection protection, MiningServer tools, FarmServer farm, Supplier<ItemGroups> groups,
                          MiningLimit limit, FarmStats stats) {

        /** Checks that every part is set. */
        public Context {
            Objects.requireNonNull(protection, "protection");
            Objects.requireNonNull(tools, "tools");
            Objects.requireNonNull(farm, "farm");
            Objects.requireNonNull(groups, "groups");
            Objects.requireNonNull(limit, "limit");
            Objects.requireNonNull(stats, "stats");
        }
    }

    /**
     * A use that passed the common checks.
     *
     * @param activation the activation
     * @param player the player who used the tool
     * @param block the used block
     * @param origin the position of the used block
     * @param type the id of the type of the used block
     * @param face the face of the used block that was clicked, {@code null} when the trigger gave none
     * @param set the blocks that are acted on
     * @param groups the groups in effect
     * @param options the options of the use
     * @param view the view of the world of the used block
     * @param hand the tool in the main hand
     */
    protected record Click(Activation activation, Player player, Block block, Pos origin, String type,
                           @Nullable BlockFace face, BlockSet set, ItemGroups groups, Options options, BlockView view,
                           Hand hand) {
    }

    /**
     * @param id the id definition files use
     * @param description one sentence for the generated reference
     * @param names the names option values are checked against
     * @param context what the effect works with
     * @param extra the options of this effect beside the common ones
     */
    protected FarmEffect(String id, String description, Names names, Context context, List<Option<?>> extra) {
        this.id = id;
        this.description = description;
        this.context = context;
        this.blocks = Option.required("blocks", OptionTypes.choice("a block group", names.blockGroups()),
            "The block group it acts on. The used block must be in it.");
        this.exclude = Option.optional("exclude", OptionTypes.choices("a block group", names.blockGroups()),
            List.of(), "Block groups that are never acted on, even when blocks holds them.");
        List<Option<?>> all = new ArrayList<>(List.of(blocks, exclude));
        all.addAll(extra);
        this.schema = new OptionSchema(all);
    }

    /** The option {@code radius}: from 0 to {@link BlockPlanner#MAX_RADIUS}, 1 by default. */
    static Option<Integer> radius() {
        return Option.optional("radius", OptionTypes.integer(0, BlockPlanner.MAX_RADIUS), 1, "How many blocks the"
            + " square reaches from the used block, from 0 to 3: 1 is 3 by 3. Every block of the group in the square"
            + " counts, joined or not.");
    }

    @Override
    public final String id() {
        return id;
    }

    @Override
    public final String description() {
        return description;
    }

    @Override
    public final OptionSchema options() {
        return schema;
    }

    @Override
    public final Set<String> triggers() {
        return Set.of(BuiltInTriggers.BLOCK_USE);
    }

    @Override
    public final boolean onGenerated() {
        return false;
    }

    /** The end of a sentence that says the use changed nothing, such as {@code nothing grew}. */
    protected abstract String nothing();

    /** Acts for a use that passed the common checks. */
    protected abstract void run(Click click);

    @Override
    public final void apply(Activation activation, Options options) {
        Execution.Frame frame = Execution.current();
        if (frame != null && frame.depth() > 0) {
            activation.note(id + " does not run on a use an enchantment caused.");
            return;
        }
        if (!(activation.actor() instanceof Player player) || activation.slot().orElse(null) != Slot.MAIN_HAND) {
            activation.note(id + " works only with the tool in the main hand.");
            return;
        }
        Block block = activation.get(Keys.BLOCK).orElse(null);
        if (block == null) {
            return;
        }
        Hand hand = context.tools().hand(player, activation.enchantment());
        Hand.State now = hand.read();
        if (!now.present() || !now.same() || now.level() < activation.level()) {
            activation.note(TOOL_GONE);
            return;
        }
        ItemGroups groups = context.groups().get();
        String group = options.get(blocks);
        BlockSet set = set(activation, groups, group, options.get(exclude));
        if (set == null) {
            return;
        }
        String type = context.tools().type(block);
        if (!set.takes(type)) {
            activation.note("The clicked block " + type + (set.members().contains(type) ? " is excluded"
                : " is not in the block group " + group) + ", so " + nothing() + ".");
            return;
        }
        run(new Click(activation, player, block, new Pos(block.getX(), block.getY(), block.getZ()), type,
            activation.get(Keys.FACE).orElse(null), set, groups, options, context.tools().view(player, block),
            hand));
    }

    /**
     * The blocks of the block group {@code group} less those of the groups {@code excluded}, or {@code null} after
     * a note when one of them no longer exists.
     */
    static @Nullable BlockSet set(Activation activation, ItemGroups groups, String group, List<String> excluded) {
        List<String> named = new ArrayList<>(List.of(group));
        named.addAll(excluded);
        for (String name : named) {
            if (!groups.blockIds().contains(name)) {
                activation.note("The block group " + name + " no longer exists, so nothing changed.");
                return null;
            }
        }
        Set<String> out = new HashSet<>();
        excluded.forEach(name -> out.addAll(groups.blocks(name)));
        return new BlockSet(groups.blocks(group), out);
    }

    /**
     * Adds the sentences every run of changes shares, in order: refusals, a cancelled place event and targets that
     * changed before their turn.
     */
    static void outcome(List<String> notes, MultiChange.Result result) {
        if (result.denied() > 0) {
            notes.add("Protection stopped " + result.denied() + " of them; the first: " + result.firstDenial() + ".");
        }
        if (result.cancelled() > 0) {
            notes.add("The place event of one of them was cancelled (" + Protection.PLACE_CANCELLED
                + "), so the rest was left.");
        }
        if (result.changed() > 0) {
            notes.add(result.changed() + (result.changed() == 1 ? " changed before its turn and was left."
                : " changed before their turn and were left."));
        }
    }

    /** Adds the sentence on the chunks a field could not read, when there were any. */
    static void chunks(List<String> notes, Field field) {
        List<String> chunks = new ArrayList<>();
        if (field.unloadedChunks() > 0) {
            chunks.add(field.unloadedChunks() + (field.unloadedChunks() == 1 ? " chunk was" : " chunks were")
                + " not loaded");
        }
        if (field.unownedChunks() > 0) {
            chunks.add(field.unownedChunks() + (field.unownedChunks() == 1 ? " chunk belongs" : " chunks belong")
                + " to another region");
        }
        if (!chunks.isEmpty()) {
            notes.add(String.join(" and ", chunks) + ", so the blocks there were left.");
        }
    }

    /** Adds {@code count} and {@code text} to {@code parts} when {@code count} is above 0. */
    static void part(List<String> parts, int count, String text) {
        if (count > 0) {
            parts.add(count + " " + text);
        }
    }

    /** Adds the sentence that lists {@code parts}, when there are any. */
    static void left(List<String> notes, List<String> parts) {
        if (!parts.isEmpty()) {
            notes.add("Left as they are: " + String.join(", ", parts) + ".");
        }
    }
}
