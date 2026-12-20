package so.alaz.glintwork.engine;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.OptionalDouble;
import java.util.UUID;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/**
 * The geometry of the trace that finds the friends a projectile passes: the straight parts of its path that one step
 * of the trace follows, the chunks a part touches and the boxes a part crosses. It reads no world, so it runs on any
 * thread.
 */
public final class FriendPath {

    /** The longest part a step follows, in blocks: no vanilla arrow or trident moves further in one tick. */
    public static final double LONGEST = 10;
    /** How much a box grows for a projectile, in blocks, as vanilla grows an entity's box for an arrow. */
    public static final double GROWTH = 0.3;
    /** How much the box of a part grows to look for the entities it may cross, in blocks. */
    public static final double SEARCH = 1;
    /** The most projectiles traced at once. */
    public static final int MOST_TRACES = 256;

    private static final double NO_LENGTH = 1.0E-9;

    private FriendPath() {
    }

    /**
     * Where a projectile was.
     *
     * @param world the id of its world
     * @param position its position, copied
     */
    public record Place(UUID world, Vector position) {

        /** Copies the position. */
        public Place {
            Objects.requireNonNull(world, "world");
            position = position.clone();
        }

        @Override
        public Vector position() {
            return position.clone();
        }
    }

    /**
     * One straight part of a projectile's path, in one world.
     *
     * @param from where it starts, copied
     * @param to where it ends, copied
     */
    public record Segment(Vector from, Vector to) {

        /** Copies both ends. */
        public Segment {
            from = from.clone();
            to = to.clone();
        }

        @Override
        public Vector from() {
            return from.clone();
        }

        @Override
        public Vector to() {
            return to.clone();
        }

        /** Its length, in blocks. */
        public double length() {
            return from.distance(to);
        }

        /** The unit vector from its start to its end, or the zero vector when it has no length. */
        public Vector direction() {
            double length = length();
            return length < NO_LENGTH ? new Vector() : to.clone().subtract(from).multiply(1 / length);
        }

        /** The box that holds the whole part, grown by {@code grow} on every side. */
        public BoundingBox box(double grow) {
            return BoundingBox.of(from, to).expand(grow);
        }

        /** The part from its start up to {@code length} blocks along it, or itself when it is no longer. */
        public Segment cut(double length) {
            if (length >= length()) {
                return this;
            }
            return new Segment(from, from.clone().add(direction().multiply(Math.max(0, length))));
        }
    }

    /**
     * What one step of the trace follows.
     *
     * @param restart whether the projectile jumped since the last step, to another world or further than
     *     {@link #LONGEST}, so the step follows nothing and starts over from where the projectile is
     * @param parts the parts to follow, in order, none longer than {@link #LONGEST} and none of no length
     */
    public record Plan(boolean restart, List<Segment> parts) {

        /** Copies the list. */
        public Plan {
            parts = List.copyOf(parts);
        }
    }

    /**
     * A chunk, by its coordinates.
     *
     * @param x the chunk x, the block x divided by 16 and rounded down
     * @param z the chunk z
     */
    public record Chunk(int x, int z) {
    }

    /**
     * Something with a box that a part may cross.
     *
     * @param owner what the box belongs to
     * @param box its box as it is, before any growth
     * @param <T> the type of the owner
     */
    public record Box<T>(T owner, BoundingBox box) {
    }

    /**
     * What a step follows: the move from {@code last} to {@code now}, then the next move along {@code velocity}, each
     * at most {@link #LONGEST} long. A step restarts instead when the projectile is in another world than at
     * {@code last} or moved further than {@link #LONGEST}, as through a portal or an end gateway.
     *
     * @param last where the projectile was at the last step, or at its launch
     * @param now where the projectile is
     * @param velocity its velocity, in blocks per tick
     */
    public static Plan plan(Place last, Place now, Vector velocity) {
        Vector here = now.position();
        if (!last.world().equals(now.world()) || last.position().distance(here) > LONGEST) {
            return new Plan(true, List.of());
        }
        List<Segment> parts = new ArrayList<>();
        Segment moved = new Segment(last.position(), here);
        if (moved.length() >= NO_LENGTH) {
            parts.add(moved);
        }
        double speed = velocity.length();
        if (speed >= NO_LENGTH) {
            parts.add(new Segment(here, here.clone().add(velocity.clone().multiply(Math.min(speed, LONGEST) / speed))));
        }
        return new Plan(false, parts);
    }

    /** Every chunk the box of {@code part} grown by {@link #SEARCH} touches, by x and then z. */
    public static List<Chunk> chunks(Segment part) {
        BoundingBox box = part.box(SEARCH);
        int minX = chunk(box.getMinX());
        int maxX = chunk(box.getMaxX());
        int minZ = chunk(box.getMinZ());
        int maxZ = chunk(box.getMaxZ());
        List<Chunk> chunks = new ArrayList<>();
        for (int x = minX; x <= maxX; x++) {
            for (int z = minZ; z <= maxZ; z++) {
                chunks.add(new Chunk(x, z));
            }
        }
        return chunks;
    }

    private static int chunk(double block) {
        return Math.floorDiv((int) Math.floor(block), 16);
    }

    /**
     * The owners of {@code boxes} whose box grown by {@link #GROWTH} {@code part} crosses, nearest first along the
     * part. A part that starts inside a box crosses it; a part of no length crosses nothing.
     *
     * @param <T> the type of the owners
     */
    public static <T> List<T> crossed(Segment part, Collection<Box<T>> boxes) {
        if (part.length() < NO_LENGTH) {
            return List.of();
        }
        record Entry<T>(T owner, double at) {
        }
        List<Entry<T>> entries = new ArrayList<>();
        for (Box<T> box : boxes) {
            OptionalDouble at = entry(part, box.box().clone().expand(GROWTH));
            if (at.isPresent()) {
                entries.add(new Entry<>(box.owner(), at.getAsDouble()));
            }
        }
        entries.sort(Comparator.comparingDouble(Entry::at));
        return entries.stream().map(Entry::owner).toList();
    }

    /**
     * How far along {@code part} it enters {@code box}, in blocks: 0 when it starts inside, empty when it misses.
     */
    static OptionalDouble entry(Segment part, BoundingBox box) {
        double[] start = {part.from.getX(), part.from.getY(), part.from.getZ()};
        double[] delta = {part.to.getX() - start[0], part.to.getY() - start[1], part.to.getZ() - start[2]};
        double[] min = {box.getMinX(), box.getMinY(), box.getMinZ()};
        double[] max = {box.getMaxX(), box.getMaxY(), box.getMaxZ()};
        double enter = 0;
        double leave = 1;
        for (int axis = 0; axis < 3; axis++) {
            if (Math.abs(delta[axis]) < NO_LENGTH) {
                if (start[axis] < min[axis] || start[axis] > max[axis]) {
                    return OptionalDouble.empty();
                }
                continue;
            }
            double near = (min[axis] - start[axis]) / delta[axis];
            double far = (max[axis] - start[axis]) / delta[axis];
            enter = Math.max(enter, Math.min(near, far));
            leave = Math.min(leave, Math.max(near, far));
            if (enter > leave) {
                return OptionalDouble.empty();
            }
        }
        return OptionalDouble.of(enter * part.length());
    }
}
