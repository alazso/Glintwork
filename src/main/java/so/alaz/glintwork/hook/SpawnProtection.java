package so.alaz.glintwork.hook;

/** The spawn protection of a dedicated server, which stops players who are not operators near the respawn point. */
public final class SpawnProtection {

    private SpawnProtection() {
    }

    /**
     * Whether spawn protection covers a block for a player. It applies only in the respawn world, only while the
     * server has operators, never to an operator, and only with a radius above 0, over a square around the respawn
     * point.
     *
     * @param radius the spawn protection radius of the server
     * @param noOps whether the server has no operators
     * @param op whether the player is an operator
     * @param respawnWorld whether the block is in the respawn world
     * @param dx the distance of the block from the respawn point along x, in blocks
     * @param dz the distance of the block from the respawn point along z, in blocks
     */
    public static boolean covers(int radius, boolean noOps, boolean op, boolean respawnWorld, int dx, int dz) {
        return respawnWorld && !noOps && !op && radius > 0 && Math.max(Math.abs(dx), Math.abs(dz)) <= radius;
    }
}
