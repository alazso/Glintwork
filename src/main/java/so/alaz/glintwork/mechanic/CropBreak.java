package so.alaz.glintwork.mechanic;

import java.util.List;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Options;

/**
 * The effect {@code crop_break}: when the holder breaks a grown crop, it breaks the grown crops of the block group in
 * the square around it, in the horizontal plane through it whatever face was hit, each as the player would break it.
 * A crop that is not grown starts nothing and is never broken, and {@link Crops} decides what is grown; a block of a
 * type that never {@link Crops#ripens ripens}, such as a melon or hay, starts nothing either. A mined upper half of
 * a crop two blocks tall stands for the lower half under it: the harvest starts when that lower half is grown, and
 * the square lies at its level. Without {@code max-blocks} it takes the whole square.
 */
public final class CropBreak extends BlockEffect {

    /** The id definition files use. */
    public static final String ID = "crop_break";

    private final Option<Integer> radius;

    private CropBreak(Names names, Context context, Option<Integer> radius) {
        super(ID, "Breaks the grown crops of the block group around a grown crop the player breaks, in the square at"
            + " its level.", names, context, maxBlocks(null), List.of(radius),
            " Crops of hardness 0 wear the tool by nothing either way.");
        this.radius = radius;
    }

    /** The effect with its options. */
    public static CropBreak create(Names names, Context context) {
        return new CropBreak(names, context, Option.optional("radius",
            OptionTypes.integer(0, BlockPlanner.MAX_RADIUS), 1, "How many blocks the square reaches from the mined"
                + " crop, from 0 to 3: 1 is 3 by 3. Every block of the group in the square counts, joined or not."));
    }

    @Override
    protected int limit(Options options, int level) {
        if (options.find(maxBlocks).isPresent()) {
            return super.limit(options, level);
        }
        int side = 2 * options.get(radius) + 1;
        return side * side - 1;
    }

    @Override
    protected @Nullable Plan plan(Input input) {
        BlockView view = input.view();
        if (!view.cell(input.origin(), type -> false).read()) {
            input.activation().note("A chunk next to the mined crop " + input.mined()
                + " is not loaded or belongs to another region, so nothing more broke.");
            return null;
        }
        Pos origin = input.origin();
        Crops.Crop crop = view.crop(origin);
        if (crop != null && crop.upper()) {
            Pos below = origin.offset(0, -1, 0);
            if (!grownLowerHalf(view, below, crop.type())) {
                input.activation().note("The mined crop " + input.mined()
                    + " is the upper half of a plant that is not grown, so nothing more broke.");
                return null;
            }
            origin = below;
        } else if (!Crops.ripens(input.mined())) {
            input.activation().note("The mined block " + input.mined() + " is never harvested, so nothing more broke.");
            return null;
        } else if (!Crops.grown(crop)) {
            input.activation().note("The mined crop " + input.mined() + " is not grown, so nothing more broke.");
            return null;
        }
        return FarmPlanner.harvest(view, origin, input.options().get(radius), input.set(),
            limit(input.options(), input.activation().level()));
    }

    /** Whether {@code pos} holds a grown lower half of a crop of {@code type}. */
    private static boolean grownLowerHalf(BlockView view, Pos pos, String type) {
        BlockView.Cell cell = view.cell(pos, candidate -> false);
        return cell.read() && cell.type().equals(type) && Crops.grown(view.crop(pos));
    }
}
