package so.alaz.glintwork.mechanic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.bukkit.block.BlockFace;
import org.jetbrains.annotations.Nullable;

/**
 * Chooses the blocks one break takes beyond the mined block, in three shapes: the area around it, the vein connected
 * to it and the tree above it. The mined block is never planned. Every position is read at most once, a plan reads
 * at most {@link #MAX_READS} positions, and a flood stays within {@link #REACH} blocks of the mined block on x and
 * z. The same blocks always give the same plan.
 */
public final class BlockPlanner {

    /** The most positions one plan reads. */
    public static final int MAX_READS = 4096;
    /** How far a flood goes from the mined block on x or on z. */
    public static final int REACH = 16;
    /** The widest area radius. */
    public static final int MAX_RADIUS = 3;
    /** The deepest area. */
    public static final int MAX_DEPTH = 16;

    private BlockPlanner() {
    }

    /**
     * The blocks around {@code origin} in the plane of {@code face}, layer by layer in the direction of digging:
     * each layer from the nearest ring outward. A position that does not hold a block of {@code set} is passed over.
     *
     * @param radius how many blocks the square reaches from its center, 0 to {@link #MAX_RADIUS}
     * @param depth how many layers, the layer of the mined block included, 1 to {@link #MAX_DEPTH}
     * @param limit the most blocks the plan holds
     */
    public static Plan area(BlockView view, Pos origin, BlockFace face, int radius, int depth, BlockSet set,
                            int limit) {
        Search search = new Search(view, origin, set::takes, limit);
        List<Pos> axes = Faces.axes(face);
        Pos u = axes.get(0);
        Pos v = axes.get(1);
        Pos d = Faces.dig(face);
        List<int[]> square = new ArrayList<>();
        for (int a = -radius; a <= radius; a++) {
            for (int b = -radius; b <= radius; b++) {
                square.add(new int[] {a, b});
            }
        }
        square.sort(Comparator.<int[]>comparingInt(cell -> Math.max(Math.abs(cell[0]), Math.abs(cell[1])))
            .thenComparingInt(cell -> Math.abs(cell[0]) + Math.abs(cell[1]))
            .thenComparingInt(cell -> -cell[1])
            .thenComparingInt(cell -> cell[0]));
        for (int layer = 0; layer < depth && !search.done; layer++) {
            for (int[] cell : square) {
                Pos pos = origin.offset(layer * d.x() + cell[0] * u.x() + cell[1] * v.x(),
                    layer * d.y() + cell[0] * u.y() + cell[1] * v.y(),
                    layer * d.z() + cell[0] * u.z() + cell[1] * v.z());
                BlockView.Cell read = search.read(pos);
                if (read != null && set.takes(read.type())) {
                    search.offer(pos, read);
                }
                if (search.done) {
                    break;
                }
            }
        }
        return search.plan(false);
    }

    /**
     * The blocks connected to {@code origin} through faces, edges and corners, nearest first, at most
     * {@code depth} steps away. A block that is left is not walked through.
     *
     * @param mined the type of the mined block
     * @param sameType whether only blocks of the type of the mined block are taken
     * @param limit the most blocks the plan holds
     */
    public static Plan vein(BlockView view, Pos origin, String mined, int depth, BlockSet set, boolean sameType,
                            int limit) {
        Predicate<String> candidate = type -> set.takes(type) && (!sameType || type.equals(mined));
        Search search = new Search(view, origin, candidate, limit);
        Deque<Step> queue = new ArrayDeque<>();
        queue.add(new Step(origin, 0));
        while (!queue.isEmpty() && !search.done) {
            Step step = queue.poll();
            if (step.steps() >= depth) {
                continue;
            }
            for (Pos pos : neighbours(step.pos())) {
                if (pos.horizontal(origin) > REACH) {
                    continue;
                }
                BlockView.Cell read = search.read(pos);
                if (read != null && candidate.test(read.type()) && search.offer(pos, read)) {
                    queue.add(new Step(pos, step.steps() + 1));
                }
                if (search.done) {
                    break;
                }
            }
        }
        return search.plan(false);
    }

    /**
     * The logs connected to {@code origin} through faces, edges and corners, never below it, nearest first. Only
     * logs are walked; a block of {@code through} that a player did not place is the evidence of a tree and is
     * never taken. When {@code through} is set and no such block touches the logs walked, the plan is empty, since
     * the logs are taken for a build. When the plan reaches {@code limit} before the evidence is met, the walk goes
     * on over logs, neither taking them nor counting them as left, until it is met.
     *
     * @param logs the blocks that are taken
     * @param through the blocks that show a tree, or {@code null} to take connected logs without evidence
     * @param limit the most blocks the plan holds
     */
    public static Plan tree(BlockView view, Pos origin, BlockSet logs, @Nullable BlockSet through, int limit) {
        Search search = new Search(view, origin,
            type -> logs.takes(type) || (through != null && through.takes(type)), Integer.MAX_VALUE);
        boolean canopy = false;
        boolean full = false;
        Deque<Pos> queue = new ArrayDeque<>();
        queue.add(origin);
        walk:
        while (!queue.isEmpty() && !search.done) {
            Pos at = queue.poll();
            for (Pos pos : neighbours(at)) {
                if (pos.y() < origin.y() || pos.horizontal(origin) > REACH) {
                    continue;
                }
                BlockView.Cell read = search.read(pos);
                if (search.done) {
                    break walk;
                }
                if (read == null) {
                    continue;
                }
                if (logs.takes(read.type())) {
                    Skip skip = Search.skip(read);
                    if (skip != null) {
                        if (!full) {
                            search.left(skip);
                        }
                    } else if (full) {
                        queue.add(pos);
                    } else if (search.blocks.size() >= limit) {
                        full = true;
                        if (through == null || canopy) {
                            search.capped = true;
                            break walk;
                        }
                        queue.add(pos);
                    } else {
                        search.blocks.add(new Plan.Planned(pos, read.type()));
                        queue.add(pos);
                    }
                } else if (through != null && through.takes(read.type()) && !read.placed()) {
                    canopy = true;
                    if (full) {
                        search.capped = true;
                        break walk;
                    }
                }
            }
        }
        boolean noCanopy = through != null && !canopy;
        if (noCanopy) {
            search.blocks.clear();
            search.capped = false;
        }
        return search.plan(noCanopy);
    }

    private record Step(Pos pos, int steps) {
    }

    /** The 26 positions around {@code pos}, by y, then x, then z, each from -1 to 1. */
    private static List<Pos> neighbours(Pos pos) {
        List<Pos> around = new ArrayList<>(26);
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dy != 0 || dz != 0) {
                        around.add(pos.offset(dx, dy, dz));
                    }
                }
            }
        }
        return around;
    }

    /** The reads and the result of one plan. */
    private static final class Search {

        private final BlockView view;
        private final Predicate<String> candidate;
        private final int limit;
        private final Set<Pos> visited = new HashSet<>();
        private final List<Plan.Planned> blocks = new ArrayList<>();
        private final Map<Skip, Integer> skipped = new EnumMap<>(Skip.class);
        private final Set<Long> unloaded = new HashSet<>();
        private final Set<Long> unowned = new HashSet<>();
        private int reads;
        private boolean capped;
        private boolean searchLimit;
        private boolean done;

        Search(BlockView view, Pos origin, Predicate<String> candidate, int limit) {
            this.view = view;
            this.candidate = candidate;
            this.limit = limit;
            visited.add(origin);
        }

        /**
         * The cell at {@code pos}, or {@code null} when it was read before, cannot be read, or the read limit is
         * reached, which ends the plan.
         */
        @Nullable BlockView.Cell read(Pos pos) {
            if (visited.contains(pos)) {
                return null;
            }
            if (reads >= MAX_READS) {
                searchLimit = true;
                done = true;
                return null;
            }
            visited.add(pos);
            reads++;
            BlockView.Cell cell = view.cell(pos, candidate);
            long chunk = ((long) pos.chunkX() << 32) ^ (pos.chunkZ() & 0xFFFFFFFFL);
            switch (cell.access()) {
                case UNLOADED -> unloaded.add(chunk);
                case UNOWNED -> unowned.add(chunk);
                default -> {
                }
            }
            return cell.read() ? cell : null;
        }

        /**
         * Takes the candidate {@code cell} at {@code pos} into the plan, or counts why it is left. Reaching the
         * limit ends the plan.
         *
         * @return whether it was taken
         */
        boolean offer(Pos pos, BlockView.Cell cell) {
            Skip skip = skip(cell);
            if (skip != null) {
                left(skip);
                return false;
            }
            if (blocks.size() >= limit) {
                capped = true;
                done = true;
                return false;
            }
            blocks.add(new Plan.Planned(pos, cell.type()));
            return true;
        }

        void left(Skip skip) {
            skipped.merge(skip, 1, Integer::sum);
        }

        static @Nullable Skip skip(BlockView.Cell cell) {
            if (cell.blockEntity()) {
                return Skip.BLOCK_ENTITY;
            }
            if (cell.supports()) {
                return Skip.SUPPORTS_BLOCK_ENTITY;
            }
            if (cell.unbreakable()) {
                return Skip.UNBREAKABLE;
            }
            return cell.harvestable() ? null : Skip.WRONG_TOOL;
        }

        Plan plan(boolean noCanopy) {
            return new Plan(blocks, skipped, unloaded.size(), unowned.size(), capped, searchLimit, noCanopy);
        }
    }
}
