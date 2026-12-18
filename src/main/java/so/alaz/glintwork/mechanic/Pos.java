package so.alaz.glintwork.mechanic;

import java.util.ArrayList;
import java.util.List;

/**
 * The position of a block in one world.
 *
 * @param x the x coordinate
 * @param y the y coordinate
 * @param z the z coordinate
 */
public record Pos(int x, int y, int z) {

    /** The position {@code dx}, {@code dy} and {@code dz} away. */
    public Pos offset(int dx, int dy, int dz) {
        return new Pos(x + dx, y + dy, z + dz);
    }

    /** The x coordinate of the chunk. */
    public int chunkX() {
        return x >> 4;
    }

    /** The z coordinate of the chunk. */
    public int chunkZ() {
        return z >> 4;
    }

    /** The greater of the distances to {@code other} on x and on z. */
    public int horizontal(Pos other) {
        return Math.max(Math.abs(x - other.x), Math.abs(z - other.z));
    }

    /** The 26 positions around this one, by y, then x, then z, each from -1 to 1. */
    public List<Pos> around() {
        List<Pos> around = new ArrayList<>(26);
        for (int dy = -1; dy <= 1; dy++) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    if (dx != 0 || dy != 0 || dz != 0) {
                        around.add(offset(dx, dy, dz));
                    }
                }
            }
        }
        return around;
    }
}
