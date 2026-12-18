package so.alaz.glintwork.mechanic;

import java.util.List;
import org.bukkit.Location;
import org.bukkit.block.BlockFace;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Scaled;

/**
 * The effect {@code area_break}: breaks the blocks of a square around the mined block in the plane of the face the
 * player dug, layer by layer into the block. Without {@code max-blocks} it takes the whole box.
 */
public final class AreaBreak extends BlockEffect {

    /** The id definition files use. */
    public static final String ID = "area_break";

    private final Option<Integer> radius;
    private final Option<Scaled> depth;

    private AreaBreak(Names names, Context context, Option<Integer> radius, Option<Scaled> depth) {
        super(ID, "Breaks the blocks of the block group around the mined block, in the plane of the face the player"
            + " dug and deeper into the block.", names, context, maxBlocks(null), List.of(radius, depth));
        this.radius = radius;
        this.depth = depth;
    }

    /** The effect with its options. */
    public static AreaBreak create(Names names, Context context) {
        return new AreaBreak(names, context,
            Option.optional("radius", OptionTypes.integer(0, BlockPlanner.MAX_RADIUS), 1,
                "How many blocks the square reaches from the mined block: 1 is 3 by 3."),
            Option.optional("depth", OptionTypes.scaled(1, BlockPlanner.MAX_DEPTH),
                new Scaled(1, 1, 1, BlockPlanner.MAX_DEPTH),
                "How many layers deep it breaks, the layer of the mined block included."));
    }

    @Override
    protected int limit(Options options, int level) {
        if (options.find(maxBlocks).isPresent()) {
            return super.limit(options, level);
        }
        int side = 2 * options.get(radius) + 1;
        return side * side * layers(options, level) - 1;
    }

    private int layers(Options options, int level) {
        return (int) options.get(depth).at(level);
    }

    @Override
    protected @Nullable Plan plan(Input input) {
        BlockFace face = input.activation().get(Keys.FACE).orElseGet(() -> {
            Location eyes = input.player().getLocation();
            return Faces.looking(eyes.getPitch(), eyes.getYaw());
        });
        int level = input.activation().level();
        return BlockPlanner.area(input.view(), input.origin(), face, input.options().get(radius),
            layers(input.options(), level), input.set(), limit(input.options(), level));
    }
}
