package so.alaz.glintwork.engine;

import java.time.Duration;
import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Compares each check of the {@code interval} trigger of one player with the check before, for the {@code moving}
 * condition. It keeps the sample of the last check and when the view last turned; the first check counts as a turn.
 *
 * <p>A view that turns by {@link #TURN} degrees of yaw or pitch or more between two checks counts as a turn, the yaw
 * the short way round. A check that moved more than {@link #TELEPORT} blocks, and the first check in a world, count
 * no turn.
 *
 * <p>Not safe for concurrent use: the task of its player calls it, one check at a time.
 */
public final class MotionTracker {

    /** The most blocks between two checks that count as moving; more counts as a teleport. */
    public static final double TELEPORT = 64;
    /** The least change of the yaw or the pitch, in degrees, that counts as a turn of the view. */
    static final float TURN = 0.5f;

    /**
     * What a check reads of the player.
     *
     * @param world the id of the world the player is in
     * @param vehicle the type id of the entity the player rides, such as {@code minecart}, or {@code null}
     * @param pressing whether the player presses a movement key or jump, sprints, glides or swims
     * @param nanos when it was read, from a clock that never goes back, in nanoseconds
     */
    public record Sample(UUID world, double x, double y, double z, float yaw, float pitch, @Nullable String vehicle,
                         boolean pressing, long nanos) {

        /** Checks the world. */
        public Sample {
            Objects.requireNonNull(world, "world");
        }
    }

    private @Nullable Sample last;
    private long turned;

    /** Compares {@code now} with the sample of the check before, then keeps {@code now} for the next check. */
    public MotionCheck check(Sample now) {
        Sample before = last;
        last = now;
        if (before == null) {
            turned = now.nanos();
        }
        if (before == null || !before.world().equals(now.world())) {
            return new MotionCheck(true, false, 0, now.vehicle(), now.pressing(), since(now));
        }
        double distance = Math.sqrt(square(now.x() - before.x()) + square(now.y() - before.y())
            + square(now.z() - before.z()));
        boolean teleport = distance > TELEPORT;
        boolean turn = !teleport && (Math.abs(wrapped(now.yaw() - before.yaw())) >= TURN
            || Math.abs(now.pitch() - before.pitch()) >= TURN);
        if (turn) {
            turned = now.nanos();
        }
        return new MotionCheck(false, teleport, distance, now.vehicle(), now.pressing() || turn, since(now));
    }

    private Duration since(Sample now) {
        return Duration.ofNanos(Math.max(0, now.nanos() - turned));
    }

    private static double square(double value) {
        return value * value;
    }

    /** {@code degrees} brought into the range -180 to 180. */
    private static float wrapped(float degrees) {
        float angle = degrees % 360;
        if (angle >= 180) {
            return angle - 360;
        }
        return angle < -180 ? angle + 360 : angle;
    }
}
