package so.alaz.glintwork.mechanic;

import java.util.function.Predicate;
import org.bukkit.block.Block;
import org.jetbrains.annotations.Nullable;

/**
 * The blocks of one world as the planner reads them. A view never loads a chunk and never reads a position the
 * calling thread does not own. It belongs to the thread of one activation.
 */
public interface BlockView {

    /** Whether a position may be read. */
    enum Access {
        /** The calling thread owns it and its chunk is loaded. */
        READ,
        /** Its chunk, or a chunk across an edge it touches, is not loaded. */
        UNLOADED,
        /** Another region thread owns its chunk, or a chunk across an edge it touches. */
        UNOWNED,
        /** It lies below or above the world. */
        OUTSIDE
    }

    /**
     * What is at a position.
     *
     * @param access whether it could be read
     * @param type the id of the block type, empty unless {@code access} is {@link Access#READ}
     * @param blockEntity whether the block holds a block entity; read only for a candidate
     * @param supports whether a block on one of its six faces holds a block entity; read only for a candidate
     * @param unbreakable whether the block type has a hardness below 0; read only for a candidate
     * @param harvestable whether the tool the view was made with harvests it; read only for a candidate
     * @param placed whether the block is leaves a player placed; read only for a candidate
     * @param hangs whether an item frame or a painting that would drop without it hangs on it; read only for a
     *     candidate
     * @param passable whether the block has no collision; read for every read position
     */
    record Cell(Access access, String type, boolean blockEntity, boolean supports, boolean unbreakable,
                boolean harvestable, boolean placed, boolean hangs, boolean passable) {

        /** A position that could not be read for {@code access}. */
        public static Cell unread(Access access) {
            return new Cell(access, "", false, false, false, false, false, false, false);
        }

        /** A read block of {@code type} whose details other than {@code passable} were not read. */
        public static Cell plain(String type, boolean passable) {
            return new Cell(Access.READ, type, false, false, false, false, false, false, passable);
        }

        /** Whether the position was read. */
        public boolean read() {
            return access == Access.READ;
        }
    }

    /** What is at {@code pos}, reading the details only when {@code candidate} accepts the type. */
    Cell cell(Pos pos, Predicate<String> candidate);

    /**
     * The block at {@code pos} as a crop, from its age, or {@code null} when its block data holds no age. Call it
     * only after {@link #cell} answered READ for it.
     */
    @Nullable Crops.Crop crop(Pos pos);

    /**
     * Whether the block at {@code pos} breaks at once, its hardness 0, so that breaking it wears no tool. Call it
     * only after {@link #cell} answered READ for it.
     */
    boolean instant(Pos pos);

    /**
     * Whether the block at {@code pos} cannot be broken, its hardness below 0, such as bedrock. Reads that block
     * alone. Call it only after {@link #cell} answered READ for it.
     */
    boolean unbreakable(Pos pos);

    /**
     * Whether the block at {@code pos} needs no particular tool for its drops, or the tool the view was made with is
     * one that gets them, as {@link Block#isPreferredTool} decides. Reads that block alone. Call it only after
     * {@link #cell} answered READ for it.
     */
    boolean harvests(Pos pos);

    /**
     * Whether a block hangs on one of the four sides of the block at {@code pos}, as {@link Faces#attached} decides,
     * or a side lies in a chunk that cannot be read. Call it only after {@link #cell} answered READ for it.
     */
    boolean attached(Pos pos);

    /**
     * The block at {@code pos}, for a break. Call it only after {@link #cell} answered READ for it on this tick. Every
     * {@link #cell} after this call reads the world as it is then, the break of this block included.
     */
    Block block(Pos pos);
}
