package so.alaz.glintwork.mechanic.bukkit;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.TileState;
import org.bukkit.block.data.type.Leaves;
import org.bukkit.inventory.ItemStack;
import so.alaz.glintwork.definition.ServerMaterials;
import so.alaz.glintwork.mechanic.BlockView;
import so.alaz.glintwork.mechanic.Faces;
import so.alaz.glintwork.mechanic.Pos;

/**
 * The blocks of one world, read on the thread of one activation. A chunk is read only when the calling thread owns
 * it and it is loaded; ownership is asked first, and neither question loads a chunk. A block on the edge of its
 * chunk is read only when the chunk across that edge may be read too, since a break updates the blocks around it.
 * What it learns of chunks and block entities is kept until {@link #block} hands out a block for a break.
 */
final class BukkitBlockView implements BlockView {

    private final World world;
    private final ItemStack tool;
    private final Map<Long, Access> chunks = new HashMap<>();
    private final Map<Pos, Boolean> entities = new HashMap<>();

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
            passable);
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
            return world.isChunkLoaded(cx, cz) ? Access.READ : Access.UNLOADED;
        });
    }

    private boolean entity(Pos pos) {
        return entities.computeIfAbsent(pos, read -> at(read).getState(false) instanceof TileState);
    }
}
