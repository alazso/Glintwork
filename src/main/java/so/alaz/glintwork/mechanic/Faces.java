package so.alaz.glintwork.mechanic;

import java.util.List;
import java.util.Set;
import org.bukkit.block.BlockFace;
import org.jetbrains.annotations.Nullable;

/** The faces of a block a player digs, the planes they span and the blocks that hang on them. */
public final class Faces {

    /** The six faces of a block. */
    public static final Set<BlockFace> SIX = Set.of(BlockFace.UP, BlockFace.DOWN, BlockFace.NORTH, BlockFace.SOUTH,
        BlockFace.EAST, BlockFace.WEST);
    /** The four sides of a block. */
    public static final List<BlockFace> SIDES = List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH,
        BlockFace.WEST);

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

    /**
     * Whether the block on the {@code side} face of a block hangs on that block: it lets light through, and it
     * either faces along {@code side}, as a wall torch, a ladder, a lever, a button or a wall sign on that face
     * does, or grows on its face toward the block, as a vine or glow lichen does. Reads no block.
     *
     * @param side the face of the block the neighbour lies on
     * @param occluding whether the neighbour blocks light as a full block does
     * @param facing the direction a directional neighbour faces, or {@code null} for any other
     * @param toward whether a neighbour that grows on several faces has the face toward the block
     */
    public static boolean attached(BlockFace side, boolean occluding, @Nullable BlockFace facing, boolean toward) {
        return !occluding && (side == facing || toward);
    }
}
