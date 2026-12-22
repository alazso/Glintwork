package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import java.time.Duration;
import java.util.UUID;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class MotionTrackerTest {

    private static final UUID OVERWORLD = new UUID(0, 1);
    private static final UUID NETHER = new UUID(0, 2);
    private static final Duration MINUTE = Duration.ofMinutes(1);

    private final MotionTracker tracker = new MotionTracker();
    private long seconds = 100;
    private UUID world = OVERWORLD;
    private double height = 64;
    private float pitch;
    private @Nullable String vehicle;

    /** The check a second after the one before, with the player at {@code x} looking at {@code yaw}. */
    private MotionCheck at(double x, float yaw, boolean pressing) {
        MotionCheck check = tracker.check(new MotionTracker.Sample(world, x, height, -x / 2, yaw, pitch, vehicle,
            pressing, Duration.ofSeconds(seconds).toNanos()));
        seconds++;
        return check;
    }

    private static boolean moving(MotionCheck check) {
        return check.moving(1, MINUTE);
    }

    private static @Nullable String why(MotionCheck check) {
        return check.why(1, MINUTE);
    }

    @Test
    void walkingAndLookingAroundIsMoving() {
        MotionCheck first = at(0, 0, true);
        MotionCheck walked = at(4, 15, true);
        MotionCheck looked = at(4, 40, false);
        MotionCheck pressed = at(8, 40, true);

        assertThat(moving(first)).isFalse();
        assertThat(walked).isEqualTo(new MotionCheck(false, false, Math.sqrt(20), null, true, Duration.ZERO));
        assertThat(moving(walked)).isTrue();
        assertThat(why(walked)).isNull();
        assertThat(moving(looked)).isFalse();
        assertThat(looked.steered()).isTrue();
        assertThat(why(looked)).isEqualTo("The wearer moved 0 blocks since the last check, less than 1.");
        assertThat(pressed.sinceTurn()).isEqualTo(Duration.ofSeconds(1));
        assertThat(moving(pressed)).isTrue();
    }

    @Test
    void theFirstCheckIsNotMovingAndCountsAsATurn() {
        MotionCheck first = at(0, 0, true);

        assertThat(first).isEqualTo(new MotionCheck(true, false, 0, null, true, Duration.ZERO));
        assertThat(why(first)).isEqualTo("This is the first check since the task started or the world changed.");
        for (int second = 1; second < 60; second++) {
            at(second * 3, 0, true);
        }
        MotionCheck minute = at(180, 0, true);
        assertThat(minute.sinceTurn()).isEqualTo(MINUTE);
        assertThat(moving(minute)).isTrue();
    }

    @Test
    void standingStillIsNotMoving() {
        at(0, 0, false);

        MotionCheck still = at(0, 0, false);
        MotionCheck againstAWall = at(0.37, 0, true);

        assertThat(moving(still)).isFalse();
        assertThat(why(still)).isEqualTo("The wearer moved 0 blocks since the last check, less than 1.");
        assertThat(moving(againstAWall)).isFalse();
        assertThat(why(againstAWall)).isEqualTo("The wearer moved 0.41 blocks since the last check, less than 1.");
        assertThat(againstAWall.moving(0.4, MINUTE)).isTrue();
    }

    @Test
    void climbingCounts() {
        at(0, 0, true);
        height = 66;

        MotionCheck climbed = at(0, 0, true);

        assertThat(climbed.distance()).isEqualTo(2);
        assertThat(moving(climbed)).isTrue();
    }

    @Test
    void aWaterStreamWithoutInputIsNotMoving() {
        at(0, 90, false);

        MotionCheck carried = at(3, 90, false);
        MotionCheck still = at(6, 90, false);

        assertThat(carried.steered()).isFalse();
        assertThat(moving(carried)).isFalse();
        assertThat(why(carried)).isEqualTo("The wearer was carried without steering: no movement key, jump, sprint,"
            + " glide, swim or turn of the view.");
        assertThat(moving(still)).isFalse();
    }

    @Test
    void ridingAMinecartIsNotMoving() {
        vehicle = "minecart";
        at(0, 0, true);

        MotionCheck ridden = at(5, 30, true);

        assertThat(ridden.vehicle()).isEqualTo("minecart");
        assertThat(moving(ridden)).isFalse();
        assertThat(why(ridden)).isEqualTo("The wearer rides a minecart, which does not count as moving.");

        vehicle = "oak_boat";
        assertThat(why(at(10, 60, true))).isEqualTo("The wearer rides an oak boat, which does not count as moving.");
        vehicle = null;
        assertThat(moving(at(20, 120, true))).isTrue();
    }

    @Test
    void aMoveOfMoreThanSixtyFourBlocksIsATeleport() {
        at(0, 0, false);

        MotionCheck under = at(57.2, 10, false);
        MotionCheck teleported = at(200, 90, true);
        MotionCheck after = at(200, 90, true);

        assertThat(under.distance()).isBetween(63.9, 64.0);
        assertThat(under.teleport()).isFalse();
        assertThat(moving(under)).isTrue();
        assertThat(teleported.teleport()).isTrue();
        assertThat(moving(teleported)).isFalse();
        assertThat(why(teleported)).isEqualTo("The wearer moved more than 64 blocks, which counts as a teleport.");
        assertThat(teleported.steered()).isTrue();
        assertThat(after.sinceTurn()).as("the view a teleport sets is no turn").isEqualTo(Duration.ofSeconds(2));
    }

    @Test
    void aWorldChangeStartsOver() {
        at(0, 0, true);
        assertThat(moving(at(3, 10, true))).isTrue();

        world = NETHER;
        MotionCheck arrived = at(3, 50, false);
        MotionCheck walked = at(6, 50, true);

        assertThat(arrived.first()).isTrue();
        assertThat(arrived.distance()).isZero();
        assertThat(why(arrived)).isEqualTo("This is the first check since the task started or the world changed.");
        assertThat(arrived.sinceTurn()).as("a change of world is no turn").isEqualTo(Duration.ofSeconds(1));
        assertThat(walked.first()).isFalse();
        assertThat(moving(walked)).isTrue();
    }

    @Test
    void aKeyHeldWithoutTurningForAMinuteIsNotMoving() {
        at(0, 45, true);
        for (int second = 1; second < 60; second++) {
            assertThat(moving(at(second * 2, 45, true))).isTrue();
        }
        MotionCheck lastSecond = at(120, 45, true);
        MotionCheck held = at(122, 45, true);

        assertThat(moving(lastSecond)).isTrue();
        assertThat(held.sinceTurn()).isEqualTo(Duration.ofSeconds(61));
        assertThat(moving(held)).isFalse();
        assertThat(why(held)).isEqualTo("The wearer has not turned the view for more than 1m.");
        assertThat(held.moving(1, Duration.ofMinutes(2))).isTrue();

        MotionCheck turned = at(124, 46, true);
        assertThat(turned.sinceTurn()).isZero();
        assertThat(moving(turned)).isTrue();
    }

    @Test
    void aTurnAcrossMinus180CountsOnce() {
        at(0, 179.9f, false);

        MotionCheck across = at(3, -179.9f, false);
        MotionCheck back = at(6, 179f, false);
        MotionCheck around = at(9, 539.1f, false);
        MotionCheck wound = at(12, -170f, false);

        assertThat(across.steered()).as("0.2 degrees the short way").isFalse();
        assertThat(back.steered()).as("1.1 degrees the short way").isTrue();
        assertThat(around.steered()).as("a whole turn more is the same view").isFalse();
        assertThat(wound.steered()).isTrue();
        assertThat(wound.sinceTurn()).isZero();
        assertThat(moving(back)).isTrue();
    }

    @Test
    void aTurnOfThePitchCountsAsSteering() {
        at(0, 0, false);
        pitch = 0.4f;
        MotionCheck nod = at(2, 0, false);
        pitch = 1;
        MotionCheck look = at(4, 0, false);

        assertThat(nod.steered()).isFalse();
        assertThat(look.steered()).isTrue();
        assertThat(look.sinceTurn()).isZero();
    }

    @Test
    void aKeyPressedWithoutATurnSteers() {
        at(0, 0, true);

        MotionCheck pressed = at(5.6, 0, true);

        assertThat(pressed.steered()).isTrue();
        assertThat(pressed.sinceTurn()).isEqualTo(Duration.ofSeconds(1));
        assertThat(moving(pressed)).isTrue();
    }

    @Test
    void eachReasonHasItsNoteAndTheFirstThatFailsIsGiven() {
        Duration twoMinutes = Duration.ofMinutes(2);

        assertThat(new MotionCheck(true, true, 100, "horse", false, twoMinutes).why(1, MINUTE))
            .startsWith("This is the first check");
        assertThat(new MotionCheck(false, true, 100, "horse", false, twoMinutes).why(1, MINUTE))
            .contains("teleport");
        assertThat(new MotionCheck(false, false, 0, "horse", false, twoMinutes).why(1, MINUTE))
            .isEqualTo("The wearer rides a horse, which does not count as moving.");
        assertThat(new MotionCheck(false, false, 0.999, null, false, twoMinutes).why(1, MINUTE))
            .isEqualTo("The wearer moved 0.99 blocks since the last check, less than 1.");
        assertThat(new MotionCheck(false, false, 1.5, null, false, twoMinutes).why(1.5, MINUTE))
            .startsWith("The wearer was carried");
        assertThat(new MotionCheck(false, false, 1.5, null, true, twoMinutes).why(1.5, Duration.ofSeconds(90)))
            .isEqualTo("The wearer has not turned the view for more than 90s.");
        assertThat(new MotionCheck(false, false, 1.5, null, true, twoMinutes).why(1.5, twoMinutes)).isNull();
        assertThatNullPointerException().isThrownBy(() -> new MotionCheck(false, false, 0, null, true, null));
        assertThatNullPointerException().isThrownBy(() -> new MotionTracker.Sample(null, 0, 0, 0, 0, 0, null, true, 0));
    }
}
