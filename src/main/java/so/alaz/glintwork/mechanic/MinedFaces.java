package so.alaz.glintwork.mechanic;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.block.BlockFace;

/** The block and face each player last started to dig. Safe to use from any thread. */
public final class MinedFaces {

    private final Map<UUID, Entry> digs = new ConcurrentHashMap<>();

    private record Entry(UUID world, int x, int y, int z, BlockFace face) {

        boolean at(UUID world, int x, int y, int z) {
            return this.world.equals(world) && this.x == x && this.y == y && this.z == z;
        }
    }

    /**
     * Records that {@code player} started to dig the block at the position from {@code face}. Only the six faces of
     * a block are recorded.
     */
    public void record(UUID player, UUID world, int x, int y, int z, BlockFace face) {
        if (Faces.SIX.contains(face)) {
            digs.put(player, new Entry(world, x, y, z, face));
        }
    }

    /**
     * The face {@code player} was digging the block at the position from, removed with its record, or empty when
     * the player's record is of another block.
     */
    public Optional<BlockFace> take(UUID player, UUID world, int x, int y, int z) {
        Entry entry = digs.get(player);
        if (entry == null || !entry.at(world, x, y, z) || !digs.remove(player, entry)) {
            return Optional.empty();
        }
        return Optional.of(entry.face());
    }

    /** Drops the record of {@code player} when it is of the block at the position. */
    public void forget(UUID player, UUID world, int x, int y, int z) {
        Entry entry = digs.get(player);
        if (entry != null && entry.at(world, x, y, z)) {
            digs.remove(player, entry);
        }
    }

    /** Drops the record of {@code player}. */
    public void forget(UUID player) {
        digs.remove(player);
    }

    /** The number of players with a record kept. */
    public int tracked() {
        return digs.size();
    }
}
