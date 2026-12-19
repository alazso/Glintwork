package so.alaz.glintwork.mechanic;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.EnumMap;
import java.util.HashMap;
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
        Pos d = Faces.dig(face);
        for (int layer = 0; layer < depth && !search.done; layer++) {
            for (Pos pos : square(origin.offset(layer * d.x(), layer * d.y(), layer * d.z()), face, radius)) {
                BlockView.Cell read = search.read(pos);
                if (read != null && set.takes(read.type())) {
                    search.offer(pos, read);
                }
                if (search.done) {
                    break;
                }
            }
        }
        return search.plan(false, false);
    }

    /**
     * The positions of the square of {@code radius} around {@code center} in the plane of {@code face}, center
     * first, then ring by ring outward; within a ring by the sum of the two distances, then from the high end of the
     * second axis of {@link Faces#axes} to the low end, then from the low end of the first to the high end.
     */
    static List<Pos> square(Pos center, BlockFace face, int radius) {
        List<Pos> axes = Faces.axes(face);
        Pos u = axes.get(0);
        Pos v = axes.get(1);
        List<int[]> cells = new ArrayList<>();
        for (int a = -radius; a <= radius; a++) {
            for (int b = -radius; b <= radius; b++) {
                cells.add(new int[] {a, b});
            }
        }
        cells.sort(Comparator.<int[]>comparingInt(cell -> Math.max(Math.abs(cell[0]), Math.abs(cell[1])))
            .thenComparingInt(cell -> Math.abs(cell[0]) + Math.abs(cell[1]))
            .thenComparingInt(cell -> -cell[1])
            .thenComparingInt(cell -> cell[0]));
        List<Pos> square = new ArrayList<>(cells.size());
        for (int[] cell : cells) {
            square.add(center.offset(cell[0] * u.x() + cell[1] * v.x(), cell[0] * u.y() + cell[1] * v.y(),
                cell[0] * u.z() + cell[1] * v.z()));
        }
        return square;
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
            for (Pos pos : step.pos().around()) {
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
        return search.plan(true, false);
    }

    /**
     * The logs connected to {@code origin} through faces, edges and corners, never below it, nearest first, walking
     * only logs that {@code sameType} allows. Blocks of {@code through} are never taken. With {@code through}, a
     * walked log higher than {@code origin} carries a crown when one of the nine places right above it holds a
     * block of {@code through} that a player did not place, none of them holds a log, each of them was read, and
     * the place right on top of it holds such a block or one without collision. When no walked log carries a
     * crown, the plan is empty, since the logs are taken for a build. With {@code through}, a log at the level of
     * {@code origin} is walked only when a log lies right on top of it. When the plan reaches {@code limit} before a
     * crown is found, the walk goes on over logs, neither taking them nor counting them as left, until it finds
     * one.
     *
     * @param mined the type of the mined log
     * @param logs the logs; those walked are taken, and one of any type counts as a log right above a crown and on
     *     top of a log at the level of {@code origin}
     * @param sameType whether only logs of the type of the mined log are walked
     * @param through the blocks that show a tree, or {@code null} to take connected logs without evidence
     * @param limit the most blocks the plan holds
     */
    public static Plan tree(BlockView view, Pos origin, String mined, BlockSet logs, boolean sameType,
                            @Nullable BlockSet through, int limit) {
        Predicate<String> walked = type -> logs.takes(type) && (!sameType || type.equals(mined));
        Search search = new Search(view, origin,
            type -> walked.test(type) || (through != null && through.takes(type)), Integer.MAX_VALUE);
        Walk walk = new Walk(search, through != null, limit);
        Map<Pos, Top> tops = new HashMap<>();
        walk.queue.add(origin);
        walking:
        while (!walk.queue.isEmpty() && !search.done) {
            Pos at = walk.queue.poll();
            List<Map.Entry<Pos, BlockView.Cell>> level = new ArrayList<>();
            for (Pos pos : at.around()) {
                if (pos.y() < origin.y() || pos.horizontal(origin) > REACH) {
                    continue;
                }
                BlockView.Cell read = search.read(pos);
                if (search.done) {
                    break walking;
                }
                if (read == null) {
                    continue;
                }
                if (through != null) {
                    tops.put(pos, top(read, logs.takes(read.type()), through));
                }
                if (!walked.test(read.type())) {
                    continue;
                }
                if (through != null && pos.y() == origin.y()) {
                    level.add(Map.entry(pos, read));
                } else if (walk.log(pos, read)) {
                    break walking;
                }
            }
            for (Map.Entry<Pos, BlockView.Cell> entry : level) {
                if (tops.get(entry.getKey().offset(0, 1, 0)) == Top.LOG && walk.log(entry.getKey(), entry.getValue())) {
                    break walking;
                }
            }
            if (through != null && !walk.canopy && at.y() > origin.y() && crowned(at, tops)) {
                walk.canopy = true;
                if (walk.full) {
                    search.capped = true;
                    break walking;
                }
            }
        }
        boolean noCanopy = through != null && !walk.canopy;
        if (noCanopy) {
            search.blocks.clear();
            search.capped = false;
        }
        return search.plan(true, noCanopy);
    }

    /** What {@code read} holds for the crown and level rules. */
    private static Top top(BlockView.Cell read, boolean log, BlockSet through) {
        if (log) {
            return Top.LOG;
        }
        if (through.takes(read.type()) && !read.placed()) {
            return Top.CANOPY;
        }
        return read.passable() ? Top.OPEN : Top.SHUT;
    }

    /**
     * Whether {@code at} carries a crown: each of the nine places right above it was read, none holds a log, one
     * holds a natural block of the canopy, and the place right on top of it holds one or nothing with collision.
     */
    private static boolean crowned(Pos at, Map<Pos, Top> tops) {
        Top centre = tops.get(at.offset(0, 1, 0));
        if (centre != Top.CANOPY && centre != Top.OPEN) {
            return false;
        }
        boolean canopy = false;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                Top top = tops.get(at.offset(dx, 1, dz));
                if (top == null || top == Top.LOG) {
                    return false;
                }
                canopy |= top == Top.CANOPY;
            }
        }
        return canopy;
    }

    private record Step(Pos pos, int steps) {
    }

    /** What a read place holds, for the crown and level rules. */
    private enum Top {
        /** A log of the block group, of any type. */
        LOG,
        /** A block of the canopy that a player did not place. */
        CANOPY,
        /** Any other block without collision. */
        OPEN,
        /** Any other block with collision. */
        SHUT
    }

    /** The walk of a tree over its logs. */
    private static final class Walk {

        private final Search search;
        private final boolean evidence;
        private final int limit;
        private final Deque<Pos> queue = new ArrayDeque<>();
        private boolean canopy;
        private boolean full;

        /**
         * @param evidence whether the logs are taken only under a crown
         * @param limit the most blocks the plan holds
         */
        Walk(Search search, boolean evidence, int limit) {
            this.search = search;
            this.evidence = evidence;
            this.limit = limit;
        }

        /** Takes the log at {@code pos} into the plan or walks past it; whether the walk ends. */
        boolean log(Pos pos, BlockView.Cell read) {
            Skip skip = Search.skip(read);
            if (skip != null) {
                if (!full) {
                    search.left(skip);
                }
                return false;
            }
            if (full) {
                queue.add(pos);
                return false;
            }
            if (search.blocks.size() >= limit) {
                full = true;
                if (!evidence || canopy) {
                    search.capped = true;
                    return true;
                }
                queue.add(pos);
                return false;
            }
            search.blocks.add(new Plan.Planned(pos, read.type()));
            queue.add(pos);
            return false;
        }
    }

    /** The reads and the result of one plan. */
    private static final class Search {

        private final BlockView view;
        private final Pos origin;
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
            this.origin = origin;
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
            if (cell.hangs()) {
                return Skip.HOLDS_HANGING;
            }
            if (cell.unbreakable()) {
                return Skip.UNBREAKABLE;
            }
            return cell.harvestable() ? null : Skip.WRONG_TOOL;
        }

        Plan plan(boolean connected, boolean noCanopy) {
            return new Plan(blocks, skipped, unloaded.size(), unowned.size(), capped, searchLimit, noCanopy, origin,
                connected, false);
        }
    }
}
