package so.alaz.glintwork.mechanic;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Protection;

/**
 * The effect {@code soil_till}: when the holder tills a block with a hoe, it tills the blocks of the block group in
 * the square around it, in the horizontal plane through it whatever face was used, each through the place event the
 * server fires for a till. It runs only when the server's hoe tills the used block right after: the tool is a hoe,
 * the used block is grass, dirt or a dirt path whose place on top is air or above the world, it was not used from
 * below, and the server's shield rule does not stop the hoe. Nothing starts when the {@link BlockView} cannot read
 * the place on top of the used block. The server tills the used block itself. Each block left as farmland is dry.
 */
public final class SoilTill extends FarmEffect {

    /** The id definition files use. */
    public static final String ID = "soil_till";

    private final Option<Integer> radius;
    private final Option<String> durability;

    private SoilTill(Names names, Context context, Option<Integer> radius, Option<String> durability) {
        super(ID, "Tills the blocks of the block group around a block the holder tills with a hoe, in the square at"
            + " its level.", names, context, List.of(radius, durability));
        this.radius = radius;
        this.durability = durability;
    }

    /** The effect with its options. */
    public static SoilTill create(Names names, Context context) {
        return new SoilTill(names, context, radius(), Option.optional("durability",
            OptionTypes.choice("a durability rule", Wear::ids), Wear.PER_BLOCK.id(),
            "per_block: each block tilled takes 1 durability. once: only the clicked block does."));
    }

    @Override
    protected String nothing() {
        return "nothing more was tilled";
    }

    @Override
    protected void run(Click click) {
        Activation activation = click.activation();
        if (context.farm().hoe(click.player()) == null) {
            activation.note(ID + " works only with a hoe, which tills the used block itself, so nothing more was"
                + " tilled.");
            return;
        }
        if (!FarmPlanner.TILLABLE.contains(click.type())) {
            activation.note("The clicked block " + click.type() + " does not turn into farmland under a hoe, so"
                + " nothing more was tilled.");
            return;
        }
        if (click.face() == BlockFace.DOWN) {
            activation.note("The block was used from below, and a hoe tills only from above or a side, so nothing"
                + " more was tilled.");
            return;
        }
        BlockView.Cell above = click.view().cell(click.origin().offset(0, 1, 0), type -> false);
        if (!above.read() && above.access() != BlockView.Access.OUTSIDE) {
            activation.note("A chunk next to the clicked block " + click.type() + " is not loaded or belongs to"
                + " another region, so nothing more was tilled.");
            return;
        }
        if (!FarmPlanner.open(above)) {
            activation.note("The clicked block has a block on top, so a hoe does not till it and nothing more was"
                + " tilled.");
            return;
        }
        if (context.farm().shieldStopsTilling(click.player())) {
            activation.note("The off hand holds a blocking item and the player is not sneaking, so the hoe does not"
                + " till and nothing more was tilled.");
            return;
        }
        Field field = FarmPlanner.till(click.view(), click.origin(), click.options().get(radius), click.set());
        boolean creative = context.farm().creative(click.player());
        int wear = Wear.find(click.options().get(durability)).orElse(Wear.PER_BLOCK) == Wear.PER_BLOCK ? 1 : 0;
        MultiChange.Result result = MultiChange.run(click.player(), field.targets(), click.hand(),
            activation.level(), creative, activation.budget(), context.limit(),
            new Till(click, creative, wear));
        notes(field, result).forEach(activation::note);
        context.stats().tilled(field, result);
    }

    /** The sentences the explain command shows for one run, in order, each only when it says something. */
    private static List<String> notes(Field field, MultiChange.Result result) {
        List<String> notes = new ArrayList<>();
        if (result.planned() > 0) {
            notes.add(ID + " tilled " + result.done() + " of " + result.planned()
                + (result.planned() == 1 ? " more block." : " more blocks."));
        }
        outcome(notes, result);
        List<String> parts = new ArrayList<>();
        part(parts, field.skipped(Skip.COVERED), "with something on top");
        part(parts, field.skipped(Skip.BLOCK_ENTITY), "holding a block entity");
        part(parts, field.skipped(Skip.SUPPORTS_BLOCK_ENTITY), "next to a block entity");
        part(parts, field.skipped(Skip.HOLDS_HANGING), "holding up an item frame or painting");
        part(parts, field.skipped(Skip.ATTACHED), "with something hanging on a side");
        part(parts, field.skipped(Skip.NOT_TILLABLE), "a hoe does not turn into farmland");
        left(notes, parts);
        chunks(notes, field);
        switch (result.stop()) {
            case PLAYER_LIMIT -> notes.add(LIMIT);
            case TOOL_WORN -> notes.add("It stopped so the hoe keeps the durability to till the clicked block.");
            case TOOL_GONE -> notes.add(TOOL_GONE);
            default -> {
            }
        }
        return notes;
    }

    /**
     * What one target becomes.
     *
     * @param target the block that is tilled
     * @param hoe a copy of one of the hoe in the main hand, read at the turn of the target, as the place event
     *     carries it
     */
    private record Tilling(Pos target, ItemStack hoe) {
    }

    /** Tills one block of a run through the place event of a hoe used on it. */
    private final class Till implements MultiChange.Step<Tilling> {

        private final Click click;
        private final boolean creative;
        private final int wear;

        Till(Click click, boolean creative, int wear) {
            this.click = click;
            this.creative = creative;
            this.wear = wear;
        }

        @Override
        public MultiChange.Next<Tilling> next(Pos target) {
            BlockView view = click.view();
            BlockView.Cell cell = view.cell(target, type -> false);
            if (!cell.read() || !click.set().takes(cell.type()) || !FarmPlanner.TILLABLE.contains(cell.type())
                || !FarmPlanner.open(view.cell(target.offset(0, 1, 0), type -> false))) {
                return MultiChange.Next.changedSince();
            }
            ItemStack hoe = context.farm().hoe(click.player());
            if (hoe == null) {
                return MultiChange.Next.end(MultiChange.Stop.TOOL_GONE);
            }
            return MultiChange.Next.of(new Tilling(target, hoe));
        }

        @Override
        public int wear() {
            return wear;
        }

        @Override
        public Protection.Decision change(Tilling tilling) {
            Block block = click.view().block(tilling.target());
            return context.protection().modifyBlock(click.player(), block, context.farm().farmland(),
                Protection.Change.ITEM_USE, new Protection.Use(tilling.hoe(), EquipmentSlot.HAND, block));
        }

        @Override
        public MultiChange.Stop after(Tilling tilling, Hand.State now) {
            if (!now.present() || !now.same() || now.level() < click.activation().level()) {
                return MultiChange.Stop.TOOL_GONE;
            }
            if (wear == 0 || creative || now.unbreakable()) {
                return MultiChange.Stop.NONE;
            }
            if (now.remaining() <= wear) {
                return MultiChange.Stop.TOOL_WORN;
            }
            context.farm().wear(click.player(), wear);
            return MultiChange.Stop.NONE;
        }
    }
}
