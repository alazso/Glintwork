package so.alaz.glintwork.mechanic.bukkit;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.block.data.Ageable;
import org.bukkit.block.data.Bisected;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.MultipleFacing;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Hanging;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.Painting;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.definition.ServerMaterials;
import so.alaz.glintwork.mechanic.BlockView;
import so.alaz.glintwork.mechanic.Crops;
import so.alaz.glintwork.mechanic.Faces;
import so.alaz.glintwork.mechanic.Pos;

/**
 * The blocks of one world, read on the thread of one activation. A chunk is read only when the calling thread owns
 * it and its blocks and entities are loaded; ownership is asked first, and no question loads a chunk. A block on
 * the edge of its chunk is read only when the chunk across that edge may be read too, since a break updates the
 * blocks around it. What it learns of chunks and block entities is kept until {@link #block} hands out a block for
 * a break. Item frames and paintings are read per chunk, once per view. A chunk is taken only with
 * {@code getChunkAt(x, z, false)}, which neither loads nor generates it.
 */
final class BukkitBlockView implements BlockView {

    private final World world;
    private final ItemStack tool;
    private final Map<Long, Access> chunks = new HashMap<>();
    private final Map<Pos, Boolean> entities = new HashMap<>();
    // Kept across breaks: a break neither hangs nor moves an item frame or a painting during the tick.
    private final Set<Long> scanned = new HashSet<>();
    private final Set<Pos> hung = new HashSet<>();

    /**
     * @param tool a copy of the tool that judges whether a block is harvested
     */
    BukkitBlockView(World world, ItemStack tool) {
        this.world = world;
        this.tool = tool;
    }

    @Override
    public Cell cell(Pos pos, Predicate<String> candidate) {
        if (pos.y() < world.getMinHeight() || pos.y() >= world.getMaxHeight()) {
            return Cell.unread(Access.OUTSIDE);
        }
        Access access = access(pos);
        if (access != Access.READ) {
            return Cell.unread(access);
        }
        Block block = at(pos);
        String type = ServerMaterials.id(block.getType());
        boolean passable = block.isPassable();
        if (!candidate.test(type)) {
            return Cell.plain(type, passable);
        }
        boolean supports = false;
        for (BlockFace face : Faces.SIX) {
            Pos next = pos.offset(face.getModX(), face.getModY(), face.getModZ());
            if (next.y() >= world.getMinHeight() && next.y() < world.getMaxHeight() && entity(next)) {
                supports = true;
                break;
            }
        }
        return new Cell(Access.READ, type, entity(pos), supports, block.getType().getHardness() < 0,
            block.isPreferredTool(tool), block.getBlockData() instanceof Leaves leaves && leaves.isPersistent(),
            hangs(pos), passable);
    }

    @Override
    public @Nullable Crops.Crop crop(Pos pos) {
        Block block = at(pos);
        if (!(block.getBlockData() instanceof Ageable ageable)) {
            return null;
        }
        return new Crops.Crop(ServerMaterials.id(block.getType()), ageable.getAge(), ageable.getMaximumAge(),
            ageable instanceof Bisected half && half.getHalf() == Bisected.Half.TOP);
    }

    @Override
    public boolean instant(Pos pos) {
        return at(pos).getType().getHardness() == 0;
    }

    @Override
    public boolean unbreakable(Pos pos) {
        return at(pos).getType().getHardness() < 0;
    }

    @Override
    public boolean harvests(Pos pos) {
        return at(pos).isPreferredTool(tool);
    }

    @Override
    public boolean attached(Pos pos) {
        for (BlockFace side : Faces.SIDES) {
            Pos next = pos.offset(side.getModX(), 0, side.getModZ());
            if (chunk(next.chunkX(), next.chunkZ()) != Access.READ) {
                return true;
            }
            BlockData data = at(next).getBlockData();
            @Nullable BlockFace facing = data instanceof Directional directional ? directional.getFacing() : null;
            boolean toward = data instanceof MultipleFacing multiple && multiple.hasFace(side.getOppositeFace());
            if (Faces.attached(side, data.isOccluding(), facing, toward)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public Block block(Pos pos) {
        entities.clear();
        chunks.clear();
        return at(pos);
    }

    private Block at(Pos pos) {
        return world.getBlockAt(pos.x(), pos.y(), pos.z());
    }

    /** The access of the chunk of {@code pos} and of each chunk across an edge it lies on. */
    private Access access(Pos pos) {
        int cx = pos.chunkX();
        int cz = pos.chunkZ();
        Access access = chunk(cx, cz);
        int dx = edge(pos.x());
        int dz = edge(pos.z());
        if (access == Access.READ && dx != 0) {
            access = chunk(cx + dx, cz);
        }
        if (access == Access.READ && dz != 0) {
            access = chunk(cx, cz + dz);
        }
        return access;
    }

    /** -1 on the low edge of a chunk, 1 on the high edge, 0 inside. */
    private static int edge(int coordinate) {
        int inner = coordinate & 15;
        return inner == 0 ? -1 : inner == 15 ? 1 : 0;
    }

    private Access chunk(int cx, int cz) {
        return chunks.computeIfAbsent(((long) cx << 32) ^ (cz & 0xFFFFFFFFL), key -> {
            if (!Bukkit.isOwnedByCurrentRegion(world, cx, cz)) {
                return Access.UNOWNED;
            }
            // An item frame in a chunk whose entities are not loaded cannot be seen.
            return world.isChunkLoaded(cx, cz) && world.getChunkAt(cx, cz, false).isEntitiesLoaded() ? Access.READ
                : Access.UNLOADED;
        });
    }

    /** Whether an item frame or a painting that drops without it hangs on the block at {@code pos}. */
    private boolean hangs(Pos pos) {
        // The entity of the largest painting, 4 by 4, lies within 2 blocks of each block that holds it up.
        for (int cx = (pos.x() - 2) >> 4; cx <= (pos.x() + 2) >> 4; cx++) {
            for (int cz = (pos.z() - 2) >> 4; cz <= (pos.z() + 2) >> 4; cz++) {
                scan(cx, cz);
            }
        }
        return hung.contains(pos);
    }

    /** Adds, once, the blocks that hold up the item frames and paintings of a chunk this thread may read. */
    private void scan(int cx, int cz) {
        if (!scanned.add(((long) cx << 32) ^ (cz & 0xFFFFFFFFL)) || chunk(cx, cz) != Access.READ) {
            return;
        }
        for (Entity entity : world.getChunkAt(cx, cz, false).getEntities()) {
            if (entity instanceof Painting || entity instanceof ItemFrame frame && !frame.isFixed()) {
                hung.addAll(supports(entity.getBoundingBox(), ((Hanging) entity).getAttachedFace()));
            }
        }
    }

    /**
     * The blocks the server checks for the support of an item frame or a painting: those within its bounding box
     * moved half a block toward the block it hangs on and shrunk by 1.0E-7 on each side.
     *
     * @param box the bounding box of the item frame or painting; it is not changed
     * @param attached the face toward the block it hangs on
     */
    static Set<Pos> supports(BoundingBox box, BlockFace attached) {
        BoundingBox support = box.clone()
            .shift(attached.getModX() * 0.5, attached.getModY() * 0.5, attached.getModZ() * 0.5).expand(-1.0E-7);
        Set<Pos> blocks = new HashSet<>();
        for (int x = (int) Math.floor(support.getMinX()); x <= (int) Math.floor(support.getMaxX()); x++) {
            for (int y = (int) Math.floor(support.getMinY()); y <= (int) Math.floor(support.getMaxY()); y++) {
                for (int z = (int) Math.floor(support.getMinZ()); z <= (int) Math.floor(support.getMaxZ()); z++) {
                    blocks.add(new Pos(x, y, z));
                }
            }
        }
        return blocks;
    }

    private boolean entity(Pos pos) {
        return entities.computeIfAbsent(pos, read -> at(read).getState(false) instanceof TileState);
    }
}
