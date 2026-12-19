package so.alaz.glintwork.mechanic;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Protection;

/**
 * The effect {@code seed_plant}: when the holder uses the tool on a block of the block group, it plants the free
 * place on top of that block and of each block of the group in the square around it, in the horizontal plane
 * through it whatever face was used, each through the place event of the server. The seeds come from the off hand,
 * then from the hotbar from left to right, the selected slot left out; only plain stacks whose block is in the block
 * group {@code crops} and is a crop {@link Crops#plantable} allows are used. Each place takes the first seed that
 * survives there. One item is taken for each block that stood, from the slot that planted it, and only when that
 * slot holds exactly what it held before the place event; creative mode takes none.
 */
public final class SeedPlant extends FarmEffect {

    /** The id definition files use. */
    public static final String ID = "seed_plant";

    private final Option<String> crops;
    private final Option<Integer> radius;

    /**
     * The seeds one run took.
     *
     * @param offHand the items taken from the off hand
     * @param hotbar the items taken from the hotbar
     * @param creative the blocks planted in creative mode, which took nothing
     * @param untaken the blocks planted while a plugin changed the seed stack, which took nothing
     */
    public record Seeds(int offHand, int hotbar, int creative, int untaken) {
    }

    private SeedPlant(Names names, Context context, Option<String> crops, Option<Integer> radius) {
        super(ID, "Plants seeds from the off hand, then the hotbar, on the block the holder uses the tool on and on"
            + " the blocks of the block group around it, in the square at its level.", names, context,
            List.of(crops, radius));
        this.crops = crops;
        this.radius = radius;
    }

    /** The effect with its options. */
    public static SeedPlant create(Names names, Context context) {
        return new SeedPlant(names, context, Option.required("crops", OptionTypes.choice("a block group",
            names.blockGroups()), "The block group of the crops it plants. An item is used when the block it places"
            + " is in it and is a crop Planter can plant."), radius());
    }

    @Override
    protected String nothing() {
        return "nothing was planted";
    }

    @Override
    protected void run(Click click) {
        Activation activation = click.activation();
        if (click.face() == BlockFace.DOWN) {
            activation.note("The block was used from below, so nothing was planted.");
            return;
        }
        String group = click.options().get(crops);
        BlockSet seeds = set(activation, click.groups(), group, List.of());
        if (seeds == null) {
            return;
        }
        if (sources(click, seeds).isEmpty()) {
            activation.note("No plain seed of a crop in " + group + " is in the off hand or the hotbar, so nothing"
                + " was planted.");
            return;
        }
        Field field = FarmPlanner.plant(click.view(), click.origin(), click.options().get(radius), click.set());
        boolean creative = context.farm().creative(click.player());
        Plant plant = new Plant(click, seeds, creative);
        MultiChange.Result result = MultiChange.run(click.player(), field.targets(), click.hand(),
            activation.level(), creative, activation.budget(), context.limit(), plant);
        Seeds taken = new Seeds(plant.offHand, plant.hotbar, plant.creative, plant.untaken);
        notes(field, result, taken).forEach(activation::note);
        if (plant.first != null) {
            context.farm().plantSound(click.block(), plant.first);
            context.farm().refresh(click.player());
        }
        context.stats().planted(field, result, taken);
    }

    /**
     * The stacks that may plant, in the order they are used: the off hand, then the hotbar from left to right
     * without the selected slot, each only when it places a crop of {@code seeds} that {@link Crops#plantable}
     * allows.
     */
    private List<FarmServer.Source> sources(Click click, BlockSet seeds) {
        List<FarmServer.Source> sources = new ArrayList<>();
        add(sources, context.farm().source(click.player(), FarmServer.OFF_HAND), seeds);
        int selected = context.farm().selected(click.player());
        for (int slot = 0; slot < FarmServer.HOTBAR; slot++) {
            if (slot != selected) {
                add(sources, context.farm().source(click.player(), slot), seeds);
            }
        }
        return sources;
    }

    private static void add(List<FarmServer.Source> sources, FarmServer.@Nullable Source source, BlockSet seeds) {
        if (source != null && seeds.takes(source.crop()) && Crops.plantable(source.crop())) {
            sources.add(source);
        }
    }

    /** The sentences the explain command shows for one run, in order, each only when it says something. */
    private static List<String> notes(Field field, MultiChange.Result result, Seeds seeds) {
        List<String> notes = new ArrayList<>();
        if (result.planned() > 0) {
            notes.add(ID + " planted " + result.done() + " of " + result.planned()
                + (result.planned() == 1 ? " block." : " blocks."));
        }
        int taken = seeds.offHand() + seeds.hotbar();
        if (taken > 0) {
            notes.add("It took " + taken + (taken == 1 ? " seed: " : " seeds: ") + seeds.offHand()
                + " from the off hand and " + seeds.hotbar() + " from the hotbar.");
        }
        if (seeds.creative() > 0) {
            notes.add("The player is in creative mode, so no seed was taken.");
        }
        outcome(notes, result);
        List<String> parts = new ArrayList<>();
        part(parts, field.skipped(Skip.COVERED), "with something on top");
        part(parts, result.passed(), "where no held seed can grow");
        left(notes, parts);
        chunks(notes, field);
        switch (result.stop()) {
            case NO_SEED -> notes.add("It ran out of seeds, so " + result.unreached()
                + (result.unreached() == 1 ? " block was left." : " blocks were left."));
            case SEEDS_CHANGED -> notes.add("A plugin changed the seed stack while a block was planted, so 1 block"
                + " was planted without taking a seed and the rest was left.");
            case PLAYER_LIMIT -> notes.add(LIMIT);
            case TOOL_GONE -> notes.add(TOOL_GONE);
            default -> {
            }
        }
        return notes;
    }

    /**
     * What one target becomes.
     *
     * @param target the free place that is planted
     * @param source the stack that plants it
     * @param before what the slot of {@code source} held right before the place
     */
    private record Planting(Pos target, FarmServer.Source source, FarmServer.Snapshot before) {
    }

    /** Plants one place of a run and takes its seed. */
    private final class Plant implements MultiChange.Step<Planting> {

        private final Click click;
        private final BlockSet seeds;
        private final boolean inCreative;
        private int offHand;
        private int hotbar;
        private int creative;
        private int untaken;
        private @Nullable BlockData first;

        Plant(Click click, BlockSet seeds, boolean inCreative) {
            this.click = click;
            this.seeds = seeds;
            this.inCreative = inCreative;
        }

        @Override
        public MultiChange.Next<Planting> next(Pos target) {
            BlockView view = click.view();
            Pos below = target.offset(0, -1, 0);
            BlockView.Cell soil = view.cell(below, type -> false);
            BlockView.Cell place = view.cell(target, type -> false);
            if (!soil.read() || !click.set().takes(soil.type()) || !place.read() || !FarmPlanner.air(place.type())) {
                return MultiChange.Next.changedSince();
            }
            List<FarmServer.Source> sources = sources(click, seeds);
            if (sources.isEmpty()) {
                return MultiChange.Next.end(MultiChange.Stop.NO_SEED);
            }
            Block block = view.block(target);
            for (FarmServer.Source source : sources) {
                if (context.farm().survives(block, source.data())) {
                    return MultiChange.Next.of(new Planting(target, source,
                        context.farm().snapshot(click.player(), source)));
                }
            }
            return MultiChange.Next.pass();
        }

        @Override
        public int wear() {
            return 0;
        }

        @Override
        public Protection.Decision change(Planting planting) {
            BlockView view = click.view();
            Block against = view.block(planting.target().offset(0, -1, 0));
            Block block = view.block(planting.target());
            FarmServer.Source source = planting.source();
            return context.protection().placeBlock(click.player(), block, source.data(),
                new Protection.Use(source.item(), source.hand(), against));
        }

        @Override
        public MultiChange.Stop after(Planting planting, Hand.State now) {
            if (first == null) {
                first = planting.source().data();
            }
            if (inCreative) {
                creative++;
                return MultiChange.Stop.NONE;
            }
            if (!context.farm().take(click.player(), planting.source(), planting.before())) {
                untaken++;
                return MultiChange.Stop.SEEDS_CHANGED;
            }
            if (planting.source().offHand()) {
                offHand++;
            } else {
                hotbar++;
            }
            return MultiChange.Stop.NONE;
        }
    }
}
