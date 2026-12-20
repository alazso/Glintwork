package so.alaz.glintwork.mechanic;

import org.bukkit.util.Vector;

/**
 * The fan of the extra arrows of {@code multi_arrow}: the angles they fly at beside the arrow, and the axis they turn
 * about. The angles alternate sides, the first on the positive side, and widen by the spread every second arrow.
 */
final class Fan {

    /** The angle in degrees of the side arrows of a crossbow with Multishot. */
    static final double MULTISHOT = 10;

    /** The squared length below which a cross product counts as zero, its two vectors as parallel. */
    private static final double PARALLEL = 1e-12;
    private static final Vector UP = new Vector(0, 1, 0);

    private Fan() {
    }

    /**
     * The angles in degrees of {@code count} extra arrows: {@code offset + spread} and its negative, then
     * {@code offset + 2 * spread} and its negative, and so on.
     *
     * @param count how many extra arrows
     * @param spread the angle between neighbouring arrows on one side
     * @param offset the angle the fan starts beyond on each side, 0 to start beside the arrow
     */
    static double[] angles(int count, double spread, double offset) {
        double[] angles = new double[count];
        for (int index = 0; index < count; index++) {
            double size = offset + spread * (index / 2 + 1);
            angles[index] = index % 2 == 0 ? size : -size;
        }
        return angles;
    }

    /**
     * The axis that is up from the flight of an arrow with {@code velocity}, normalized: the cross product of its
     * right-hand side and its velocity. The right-hand side is the velocity crossed with +Y, or {@code facing} crossed
     * with +Y for a flight straight up or down. +Y when neither gives a side, such as for an arrow at rest.
     *
     * @param velocity the velocity of the arrow
     * @param facing the direction the shooter faces
     */
    static Vector up(Vector velocity, Vector facing) {
        Vector right = velocity.getCrossProduct(UP);
        if (right.lengthSquared() < PARALLEL) {
            right = facing.getCrossProduct(UP);
        }
        Vector up = right.getCrossProduct(velocity);
        return up.lengthSquared() < PARALLEL ? UP.clone() : up.normalize();
    }

    /** {@code velocity} turned by {@code degrees} about {@code up}, as a new vector of the same length. */
    static Vector turn(Vector velocity, Vector up, double degrees) {
        return velocity.clone().rotateAroundAxis(up, Math.toRadians(degrees));
    }
}
