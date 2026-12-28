package so.alaz.glintwork.mechanic;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.function.Supplier;
import org.bukkit.block.Block;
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
import so.alaz.glintwork.engine.Scaled;

/**
 * An effect that breaks more blocks when the holder mines one: it plans the blocks from the mined one, then breaks
 * them through {@link MultiBreak}. It acts only under {@code block_mined}, never on a break an enchantment caused,
 * and only for a player with the tool in the main hand. The block groups are resolved at each break, so a reload is
 * seen at the next one. A plan with blocks breaks none of them when the {@link MassBreakGate} of its {@link Context}
 * refuses it, and the effect then reports {@link Activation#unchanged(String)}. Each run adds its summary to the
 * explain trace and to the {@link BlockStats} of its {@link Context}.
 */
public abstract class BlockEffect implements Effect {

    private final String id;
    private final String description;
    private final OptionSchema schema;
    private final Context context;

    /** The block group that is broken. */
    protected final Option<String> blocks;
    /** The block groups that are never broken. */
    protected final Option<List<String>> exclude;
    /** The most blocks one break takes, the mined block included. */
    protected final Option<Scaled> maxBlocks;
    /** How the extra blocks wear the tool. */
    protected final Option<String> durability;

    /**
     * What every block effect works with.
     *
     * @param protection breaks each block
     * @param server reads blocks and the tool
     * @param groups gives the block groups in effect
     * @param limit the allowance of each player across activations
     * @param stats counts the runs
     * @param gate asked before a plan with blocks breaks any of them
     */
    public record Context(Protection protection, MiningServer server, Supplier<ItemGroups> groups, MiningLimit limit,
                          BlockStats stats, MassBreakGate gate) {

        /** A context whose gate lets every plan break. */
        public Context(Protection protection, MiningServer server, Supplier<ItemGroups> groups, MiningLimit limit,
                       BlockStats stats) {
            this(protection, server, groups, limit, stats, MassBreakGate.OPEN);
        }

        /** Checks that every part is set. */
        public Context {
            Objects.requireNonNull(protection, "protection");
            Objects.requireNonNull(server, "server");
            Objects.requireNonNull(groups, "groups");
            Objects.requireNonNull(limit, "limit");
            Objects.requireNonNull(stats, "stats");
            Objects.requireNonNull(gate, "gate");
        }
    }

    /**
     * What a plan starts from.
     *
     * @param activation the activation
     * @param player the player who mined the block
     * @param origin the mined block
     * @param mined the id of the type of the mined block
     * @param set the blocks that are broken
     * @param groups the groups in effect
     * @param options the options of the use
     * @param view the view the plan reads
     */
    protected record Input(Activation activation, Player player, Pos origin, String mined, BlockSet set,
                           ItemGroups groups, Options options, BlockView view) {
    }

    /**
     * @param id the id definition files use
     * @param description one sentence for the generated reference
     * @param names the names option values are checked against
     * @param context what the effect works with
     * @param maxBlocks the option {@code max-blocks} of this effect
     * @param extra the options of this effect beside the common ones
     */
    protected BlockEffect(String id, String description, Names names, Context context, Option<Scaled> maxBlocks,
                          List<Option<?>> extra) {
        this(id, description, names, context, maxBlocks, extra, "");
    }

    /**
     * @param id the id definition files use
     * @param description one sentence for the generated reference
     * @param names the names option values are checked against
     * @param context what the effect works with
     * @param maxBlocks the option {@code max-blocks} of this effect
     * @param extra the options of this effect beside the common ones
     * @param wear the text added to the end of the description of the option {@code durability}, starting with a
     *     space, or an empty string
     */
    protected BlockEffect(String id, String description, Names names, Context context, Option<Scaled> maxBlocks,
                          List<Option<?>> extra, String wear) {
        this.id = id;
        this.description = description;
        this.context = context;
        this.blocks = Option.required("blocks", OptionTypes.choice("a block group", names.blockGroups()),
            "The block group that is broken. The mined block must be in it.");
        this.exclude = Option.optional("exclude", OptionTypes.choices("a block group", names.blockGroups()),
            List.of(), "Block groups that are never broken, even when blocks holds them.");
        this.maxBlocks = maxBlocks;
        this.durability = Option.optional("durability", OptionTypes.choice("a durability rule", Wear::ids),
            Wear.PER_BLOCK.id(), "per_block: each block wears the tool. once: only the mined block does." + wear);
        List<Option<?>> all = new ArrayList<>(List.of(blocks, exclude));
        all.addAll(extra);
        all.add(maxBlocks);
        all.add(durability);
        this.schema = new OptionSchema(all);
    }

    /** The option {@code max-blocks}: from 1 to 256, the mined block included. */
    protected static Option<Scaled> maxBlocks(@Nullable Scaled fallback) {
        String text = "The most blocks one break takes, the mined block included.";
        return fallback == null ? Option.absent("max-blocks", OptionTypes.scaled(1, 256), text)
            : Option.optional("max-blocks", OptionTypes.scaled(1, 256), fallback, text);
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
        return Set.of(BuiltInTriggers.BLOCK_MINED);
    }

    @Override
    public final boolean onGenerated() {
        return false;
    }

    /** The plan of this effect, or {@code null} after a note when it cannot plan. */
    protected abstract @Nullable Plan plan(Input input);

    /** The most extra blocks a plan holds at {@code level}: {@code max-blocks} less the mined block. */
    protected int limit(Options options, int level) {
        return Math.max(0, (int) options.get(maxBlocks).at(level) - 1);
    }

    /**
     * The blocks of the block group {@code group} less those of the groups {@code excluded}, or {@code null} after
     * a note when one of them no longer exists.
     */
    protected static @Nullable BlockSet set(Activation activation, ItemGroups groups, String group,
                                            List<String> excluded) {
        List<String> named = new ArrayList<>(List.of(group));
        named.addAll(excluded);
        for (String name : named) {
            if (!groups.blockIds().contains(name)) {
                activation.note("The block group " + name + " no longer exists, so nothing more broke.");
                return null;
            }
        }
        Set<String> out = new HashSet<>();
        excluded.forEach(name -> out.addAll(groups.blocks(name)));
        return new BlockSet(groups.blocks(group), out);
    }

    @Override
    public final void apply(Activation activation, Options options) {
        Execution.Frame frame = Execution.current();
        if (frame != null && frame.depth() > 0) {
            activation.note(id + " does not run on a break an enchantment caused.");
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
        ItemGroups groups = context.groups().get();
        String group = options.get(blocks);
        BlockSet set = set(activation, groups, group, options.get(exclude));
        if (set == null) {
            return;
        }
        String mined = context.server().type(block);
        if (!set.takes(mined)) {
            activation.note("The mined block " + mined + (set.members().contains(mined) ? " is excluded"
                : " is not in the block group " + group) + ", so nothing more broke.");
            return;
        }
        Pos origin = new Pos(block.getX(), block.getY(), block.getZ());
        BlockView view = context.server().view(player, block);
        Plan plan = plan(new Input(activation, player, origin, mined, set, groups, options, view));
        if (plan == null) {
            return;
        }
        if (!plan.blocks().isEmpty() && !context.gate().allows(player, block, activation, id, plan)) {
            activation.unchanged("A plugin stopped the extra blocks of " + id + ".");
            return;
        }
        Wear wear = Wear.find(options.get(durability)).orElse(Wear.PER_BLOCK);
        MultiBreak.Result result = MultiBreak.run(player, plan, view,
            context.server().hand(player, activation.enchantment()), activation.level(), context.protection(),
            activation.budget(), context.limit(), wear);
        notes(plan, result, limit(options, activation.level()) + 1).forEach(activation::note);
        context.stats().record(plan, result);
    }

    /** The sentences the explain command shows for one run, in order, each only when it says something. */
    List<String> notes(Plan plan, MultiBreak.Result result, int maxBlocks) {
        List<String> notes = new ArrayList<>();
        if (result.planned() > 0) {
            notes.add(id + " broke " + result.broken() + " of " + result.planned()
                + (result.planned() == 1 ? " more block." : " more blocks."));
        }
        if (result.denied() > 0) {
            notes.add("Protection stopped " + result.denied() + " of them; the first: " + result.firstDenial() + ".");
        }
        if (result.cancelled() > 0) {
            notes.add("The break of one of them was refused (" + Protection.BREAK_CANCELLED
                + "), so the rest was left.");
        }
        if (result.changed() > 0) {
            notes.add(result.changed() + (result.changed() == 1 ? " changed before its turn and was left."
                : " changed before their turn and were left."));
        }
        if (result.unreached() > 0) {
            notes.add(result.unreached() + (result.unreached() == 1
                ? " lay beyond a block that did not break and was left."
                : " lay beyond a block that did not break and were left."));
        }
        List<String> left = new ArrayList<>();
        part(left, plan.skipped(Skip.BLOCK_ENTITY), "holding a block entity");
        part(left, plan.skipped(Skip.SUPPORTS_BLOCK_ENTITY), "next to a block entity");
        part(left, plan.skipped(Skip.HOLDS_HANGING), "holding up an item frame or painting");
        part(left, plan.skipped(Skip.UNBREAKABLE), "that cannot be broken");
        part(left, plan.skipped(Skip.WRONG_TOOL), "the tool cannot harvest");
        part(left, plan.skipped(Skip.NOT_GROWN), "not grown");
        part(left, plan.skipped(Skip.NEVER_HARVESTED), "never harvested");
        if (!left.isEmpty()) {
            notes.add("Left in place: " + String.join(", ", left) + ".");
        }
        List<String> chunks = new ArrayList<>();
        if (plan.unloadedChunks() > 0) {
            chunks.add(plan.unloadedChunks() + (plan.unloadedChunks() == 1 ? " chunk was" : " chunks were")
                + " not loaded");
        }
        if (plan.unownedChunks() > 0) {
            chunks.add(plan.unownedChunks() + (plan.unownedChunks() == 1 ? " chunk belongs" : " chunks belong")
                + " to another region");
        }
        if (!chunks.isEmpty()) {
            notes.add(String.join(" and ", chunks) + ", so the blocks there were left.");
        }
        if (plan.capped()) {
            notes.add("The plan reached max-blocks, " + maxBlocks + ".");
        }
        if (plan.searchLimit()) {
            notes.add("The search stopped after " + BlockPlanner.MAX_READS + " blocks read.");
        }
        switch (result.stop()) {
            case PLAYER_LIMIT -> notes.add("The player's mining limit for this moment ran out, so the rest was left.");
            case TOOL_WORN -> notes.add("It stopped so the tool keeps the durability to break the mined block.");
            case TOOL_GONE -> notes.add("It stopped because the enchanted tool left the main hand, changed or broke.");
            default -> {
            }
        }
        if (plan.noCanopy()) {
            notes.add(plan.searchLimit()
                ? "No log above the mined one with a natural canopy on top of it was found before the search stopped,"
                    + " so only the mined log broke."
                : "No log above the mined one has a natural canopy on top of it, so the logs are taken for a build"
                    + " and only the mined log broke.");
        }
        return notes;
    }

    private static void part(List<String> parts, int count, String text) {
        if (count > 0) {
            parts.add(count + " " + text);
        }
    }
}
