package so.alaz.glintwork.mechanic;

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
}
