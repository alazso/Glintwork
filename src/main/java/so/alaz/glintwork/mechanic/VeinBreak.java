package so.alaz.glintwork.mechanic;

import java.util.List;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Scaled;

/**
 * The effect {@code vein_break}: breaks the blocks of the block group connected to the mined block through faces,
 * edges and corners, nearest first.
 */
public final class VeinBreak extends BlockEffect {

    /** The id definition files use. */
    public static final String ID = "vein_break";
    /** The value of {@code match} that takes any block of the group. */
    public static final String MATCH_GROUP = "group";
    /** The value of {@code match} that takes only blocks of the type of the mined block. */
    public static final String MATCH_TYPE = "type";

    private final Option<Scaled> depth;
    private final Option<String> match;

    private VeinBreak(Names names, Context context, Option<Scaled> depth, Option<String> match) {
        super(ID, "Breaks the blocks of the block group connected to the mined block, nearest first.", names,
            context, maxBlocks(new Scaled(8, 8, 1, 48)), List.of(depth, match));
        this.depth = depth;
        this.match = match;
    }

    /** The effect with its options. */
    public static VeinBreak create(Names names, Context context) {
        return new VeinBreak(names, context,
            Option.optional("depth", OptionTypes.scaled(1, BlockPlanner.MAX_DEPTH),
                new Scaled(1, 1, 1, BlockPlanner.MAX_DEPTH), "How many steps from the mined block it reaches."),
            Option.optional("match", OptionTypes.choice("a vein rule", () -> List.of(MATCH_GROUP, MATCH_TYPE)),
                MATCH_GROUP, "group: any block of the block group. type: only blocks of the type of the mined block."));
    }

    @Override
    protected @Nullable Plan plan(Input input) {
        int level = input.activation().level();
        return BlockPlanner.vein(input.view(), input.origin(), input.mined(),
            (int) input.options().get(depth).at(level), input.set(),
            input.options().get(match).equals(MATCH_TYPE), limit(input.options(), level));
    }
}
