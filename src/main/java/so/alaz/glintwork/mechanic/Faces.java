package so.alaz.glintwork.mechanic;

import java.util.List;
import java.util.Set;
import org.bukkit.block.BlockFace;

/** The faces of a block a player digs and the planes they span. */
public final class Faces {

    /** The six faces of a block. */
    public static final Set<BlockFace> SIX = Set.of(BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH,
        BlockFace.EAST, BlockFace.WEST);

    private static final BlockFace[] FACING = {BlockFace.SOUTH, BlockFace.WEST, BlockFace.NORTH, BlockFace.EAST};

    private Faces() {
    }

    /**
     * The face a player with {@code pitch} and {@code yaw} looks at: the top when looking down more than 45
     * degrees, the bottom when looking up more than 45 degrees, otherwise the face opposite the direction the player
     * faces. Reads no block.
     */
    public static BlockFace looking(float pitch, float yaw) {
        if (pitch > 45) {
            return BlockFace.UP;
        }
        if (pitch < -45) {
            return BlockFace.DOWN;
        }
        return FACING[Math.floorMod(Math.round(yaw / 90f), 4)].getOppositeFace();
    }

    /**
     * The two unit steps that span the plane of {@code face}.
     *
     * @throws IllegalArgumentException when {@code face} is not one of the six faces
     */
    public static List<Pos> axes(BlockFace face) {
        return switch (face) {
            case UP, DOWN -> List.of(new Pos(1, 0, 0), new Pos(0, 0, 1));
            case NORTH, SOUTH -> List.of(new Pos(1, 0, 0), new Pos(0, 1, 0));
            case EAST, WEST -> List.of(new Pos(0, 0, 1), new Pos(0, 1, 0));
            default -> throw new IllegalArgumentException(face + " is not one of the six faces");
        };
    }

    /** The unit step into the block from {@code face}, the direction of digging. */
    public static Pos dig(BlockFace face) {
        BlockFace into = face.getOppositeFace();
        return new Pos(into.getModX(), into.getModY(), into.getModZ());
    }
}
