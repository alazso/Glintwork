package so.alaz.glintwork.mechanic;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.bukkit.block.BlockFace;
import org.jetbrains.annotations.Nullable;

/**
 * The block at a spot and the blocks on its six faces, as {@link WebRules} reads them.
 *
 * @param here the block at the spot
 * @param around the block on each face of {@link #FACES}
 */
public record WebView(Cell here, Map<BlockFace, Cell> around) {

    /** The six faces of the spot, in the order the rules read them. */
    public static final List<BlockFace> FACES = List.of(BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH,
        BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST);
    /** The four sides of the spot, in the order the rules read them. */
    public static final List<BlockFace> SIDES = FACES.subList(2, 6);

    /**
     * One block.
     *
     * @param read whether its chunk is loaded and the calling thread owns it; nothing else is read otherwise
     * @param type the id of its type, such as {@code short_grass}; {@code void_air} outside the build height
     * @param layers the layers of snow it holds, 0 for any other block
     * @param facing the face an observer looks at, {@code null} for a block that faces nowhere
     */
    public record Cell(boolean read, String type, int layers, @Nullable BlockFace facing) {

        /** A block in a chunk that is not loaded or that another thread owns. */
        public static final Cell UNREAD = new Cell(false, "", 0, null);

        /** Checks that the type is set. */
        public Cell {
            Objects.requireNonNull(type, "type");
        }

        /** A read block of {@code type} that holds no snow and faces nowhere. */
        public static Cell of(String type) {
            return new Cell(true, type, 0, null);
        }
    }

    /** Checks that every face of {@link #FACES} has a block, and copies them. */
    public WebView {
        Objects.requireNonNull(here, "here");
        around = Map.copyOf(around);
        for (BlockFace face : FACES) {
            Objects.requireNonNull(around.get(face), face.name());
        }
    }

    /** The block on {@code face}, one of {@link #FACES}. */
    public Cell at(BlockFace face) {
        return around.get(face);
    }
}
