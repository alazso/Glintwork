package so.alaz.glintwork.mechanic;

import java.util.List;
import java.util.Optional;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Scaled;

/**
 * The effect {@code tree_break}: breaks the logs connected to the mined log, never below it. With {@code through},
 * it does so only when a log above the mined one carries a crown of that group, and at the level of the mined log it
 * takes only logs that another log stands on, so a build of logs loses only the mined one. With {@code match: type}
 * it walks and takes only logs of the type of the mined log.
 */
public final class TreeBreak extends BlockEffect {

    /** The id definition files use. */
    public static final String ID = "tree_break";

    private final Option<String> through;
    private final Option<String> match;

    private TreeBreak(Names names, Context context, Option<String> through, Option<String> match) {
        super(ID, "Breaks the logs of the block group connected to the mined log, never below it.", names, context,
            maxBlocks(new Scaled(5, 5, 1, 25)), List.of(through, match));
        this.through = through;
        this.match = match;
    }

    /** The effect with its options. */
    public static TreeBreak create(Names names, Context context) {
        return new TreeBreak(names, context, Option.absent("through",
            OptionTypes.choice("a block group", names.blockGroups()),
            "The block group whose natural blocks right above a log show a tree, such as tree_leaves. It is never"
                + " broken or walked across."),
            Option.optional("match", OptionTypes.choice("a tree rule",
                () -> List.of(VeinBreak.MATCH_GROUP, VeinBreak.MATCH_TYPE)), VeinBreak.MATCH_GROUP,
                "group: any log of the block group. type: only logs of the type of the mined log."));
    }

    @Override
    protected @Nullable Plan plan(Input input) {
        Optional<String> canopy = input.options().find(through);
        BlockSet evidence = null;
        if (canopy.isPresent()) {
            evidence = set(input.activation(), input.groups(), canopy.get(), List.of());
            if (evidence == null) {
                return null;
            }
        }
        return BlockPlanner.tree(input.view(), input.origin(), input.mined(), input.set(),
            input.options().get(match).equals(VeinBreak.MATCH_TYPE), evidence,
            limit(input.options(), input.activation().level()));
    }
}
