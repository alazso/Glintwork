package so.alaz.glintwork.mechanic;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.bukkit.block.BlockFace;
import org.jetbrains.annotations.Nullable;

/**
 * Chooses the blocks the farming tools act on: the square of a radius around a block, in the horizontal plane
 * through that block whatever face was used, in the order of {@link BlockPlanner#area}. Every block of the block
 * group in the square counts, joined to the center or not, and a block not in the group is neither acted on nor
 * counted. Each position is read at most once; a position in a chunk that cannot be read is left and its chunk
 * counted. The same blocks always give the same result.
 */
public final class FarmPlanner {

    /** The block types a hoe turns into farmland. */
    static final Set<String> TILLABLE = Set.of("grass_block", "dirt", "dirt_path");

    private static final Set<String> AIR = Set.of("air", "cave_air", "void_air");
    private static final Predicate<String> TYPE_ONLY = type -> false;

    private FarmPlanner() {
    }

    /**
     * The grown crops of {@code set} around the mined crop {@code origin}, which is left out since the server breaks
     * it. A block of the set of a type that does not {@link Crops#ripens ripen} is left as
     * {@link Skip#NEVER_HARVESTED}, and any other block of the set that {@link Crops#grown} does not count as grown
     * as {@link Skip#NOT_GROWN}. Nothing around a crop is looked at: no block entity, sign, item frame or painting
     * rests on a crop.
     *
     * @param radius how many blocks the square reaches from the mined crop, 0 to {@link BlockPlanner#MAX_RADIUS}
     * @param limit the most blocks the plan holds
     * @return an unconnected plan of crops
     */
    public static Plan harvest(BlockView view, Pos origin, int radius, BlockSet set, int limit) {
        Reads reads = new Reads(view);
        List<Plan.Planned> blocks = new ArrayList<>();
        boolean capped = false;
        for (Pos pos : ring(origin, radius)) {
            BlockView.Cell cell = reads.cell(pos, TYPE_ONLY);
            if (!cell.read() || !set.takes(cell.type())) {
                continue;
            }
            if (!Crops.ripens(cell.type())) {
                reads.left(Skip.NEVER_HARVESTED);
                continue;
            }
            if (!Crops.grown(view.crop(pos))) {
                reads.left(Skip.NOT_GROWN);
                continue;
            }
            if (blocks.size() >= limit) {
                capped = true;
                break;
            }
            blocks.add(new Plan.Planned(pos, cell.type()));
        }
        return new Plan(blocks, reads.skipped, reads.unloaded.size(), reads.unowned.size(), capped, false, false,
            origin, false, true);
    }

    /**
     * The blocks of {@code set} around {@code origin} that a hoe would till, {@code origin} left out since the
     * server tills it. A block of the set is left when a hoe does not turn it into farmland
     * ({@link Skip#NOT_TILLABLE}), the place on top of it is not {@link #open} ({@link Skip#COVERED}), it holds a
     * block entity, a block entity lies on one of its six faces, an item frame or a painting hangs on it, or a block
     * hangs on one of its four sides ({@link Skip#ATTACHED}).
     *
     * @param radius how many blocks the square reaches from the used block, 0 to {@link BlockPlanner#MAX_RADIUS}
     */
    public static Field till(BlockView view, Pos origin, int radius, BlockSet set) {
        Reads reads = new Reads(view);
        List<Pos> targets = new ArrayList<>();
        for (Pos pos : ring(origin, radius)) {
            BlockView.Cell cell = reads.cell(pos, set::takes);
            if (!cell.read() || !set.takes(cell.type())) {
                continue;
            }
            Skip skip = untillable(reads, pos, cell);
            if (skip == null) {
                targets.add(pos);
            } else {
                reads.left(skip);
            }
        }
        return reads.field(targets);
    }

    /**
     * The places right above the blocks of {@code set} around {@code origin} and above {@code origin} itself, that
     * one first. A block of the set whose place above is not air is left as {@link Skip#COVERED}.
     *
     * @param radius how many blocks the square reaches from the used block, 0 to {@link BlockPlanner#MAX_RADIUS}
     */
    public static Field plant(BlockView view, Pos origin, int radius, BlockSet set) {
        Reads reads = new Reads(view);
        List<Pos> targets = new ArrayList<>();
        for (Pos pos : BlockPlanner.square(origin, BlockFace.UP, radius)) {
            BlockView.Cell cell = reads.cell(pos, TYPE_ONLY);
            if (!cell.read() || !set.takes(cell.type())) {
                continue;
            }
            Pos target = pos.offset(0, 1, 0);
            if (air(reads.cell(target, TYPE_ONLY).type())) {
                targets.add(target);
            } else {
                reads.left(Skip.COVERED);
            }
        }
        return reads.field(targets);
    }

    /** Whether a block of {@code type} is air of any kind. */
    static boolean air(String type) {
        return AIR.contains(type);
    }

    /**
     * Whether a hoe tills a block that has {@code above} right on top of it: that place is air, or it lies outside
     * the world, where the server reads void air.
     */
    static boolean open(BlockView.Cell above) {
        return above.access() == BlockView.Access.OUTSIDE || air(above.type());
    }

    /** The square around {@code origin} in the horizontal plane, {@code origin} left out. */
    private static List<Pos> ring(Pos origin, int radius) {
        List<Pos> square = BlockPlanner.square(origin, BlockFace.UP, radius);
        return square.subList(1, square.size());
    }

    /** Why the block of the group at {@code pos} is not tilled, or {@code null} when it is. */
    private static @Nullable Skip untillable(Reads reads, Pos pos, BlockView.Cell cell) {
        if (!TILLABLE.contains(cell.type())) {
            return Skip.NOT_TILLABLE;
        }
        if (!open(reads.cell(pos.offset(0, 1, 0), TYPE_ONLY))) {
            return Skip.COVERED;
        }
        if (cell.blockEntity()) {
            return Skip.BLOCK_ENTITY;
        }
        if (cell.supports()) {
            return Skip.SUPPORTS_BLOCK_ENTITY;
        }
        if (cell.hangs()) {
            return Skip.HOLDS_HANGING;
        }
        return reads.view.attached(pos) ? Skip.ATTACHED : null;
    }

    /** The reads of one plan, the chunks they could not read and the blocks it left. */
    private static final class Reads {

        private final BlockView view;
        private final Set<Long> unloaded = new HashSet<>();
        private final Set<Long> unowned = new HashSet<>();
        private final Map<Skip, Integer> skipped = new EnumMap<>(Skip.class);

        Reads(BlockView view) {
            this.view = view;
        }

        BlockView.Cell cell(Pos pos, Predicate<String> candidate) {
            BlockView.Cell cell = view.cell(pos, candidate);
            long chunk = ((long) pos.chunkX() << 32) ^ (pos.chunkZ() & 0xFFFFFFFFL);
            switch (cell.access()) {
                case UNLOADED -> unloaded.add(chunk);
                case UNOWNED -> unowned.add(chunk);
                default -> {
                }
            }
            return cell;
        }

        void left(Skip skip) {
            skipped.merge(skip, 1, Integer::sum);
        }

        Field field(List<Pos> targets) {
            return new Field(targets, skipped, unloaded.size(), unowned.size());
        }
    }
}
