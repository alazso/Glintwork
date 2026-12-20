package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.util.Arrays;
import org.bukkit.util.Vector;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class FanTest {

    private static final Vector SOUTH = new Vector(0, 0, 1);

    /** The angle in degrees between {@code a} and {@code b}. */
    private static double degrees(Vector a, Vector b) {
        return Math.toDegrees(a.angle(b));
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "1 | 10",
        "2 | 10, -10",
        "3 | 10, -10, 20",
        "4 | 10, -10, 20, -20",
        "5 | 10, -10, 20, -20, 30",
    })
    void theExtraArrowsAlternateSidesAndWidenEverySecondArrow(int count, String expected) {
        double[] wanted = Arrays.stream(expected.split(", ")).mapToDouble(Double::parseDouble).toArray();

        assertThat(Fan.angles(count, 10, 0)).containsExactly(wanted);
    }

    @Test
    void theMultishotOffsetStartsTheFanBeyondTheSideArrows() {
        double[] angles = Fan.angles(5, 10, Fan.MULTISHOT);

        assertThat(angles).containsExactly(20, -20, 30, -30, 40);
        for (double angle : angles) {
            assertThat(Math.abs(angle)).isGreaterThan(1);
            assertThat(Math.abs(Math.abs(angle) - Fan.MULTISHOT)).isGreaterThan(1);
        }
    }

    @Test
    void aSpreadOfZeroGivesTheOffsetOnly() {
        assertThat(Fan.angles(4, 0, Fan.MULTISHOT)).containsExactly(10, -10, 10, -10);
        assertThat(Fan.angles(0, 10, 0)).isEmpty();
    }

    @Test
    void theFanIsSymmetric() {
        double[] angles = Fan.angles(16, 7.5, Fan.MULTISHOT);

        for (int index = 0; index < angles.length; index += 2) {
            assertThat(angles[index + 1]).isEqualTo(-angles[index]);
        }
        assertThat(Arrays.stream(angles).sum()).isZero();
    }

    @Test
    void theUpAxisOfALevelShotIsPlusY() {
        assertThat(Fan.up(new Vector(0, 0, 3), SOUTH)).isEqualTo(new Vector(0, 1, 0));
        assertThat(Fan.up(new Vector(2, 0, -2), SOUTH)).isEqualTo(new Vector(0, 1, 0));
    }

    @Test
    void theUpAxisIsAtRightAnglesToTheFlightAndHasLengthOne() {
        Vector velocity = new Vector(1.2, 0.8, -2.5);
        Vector up = Fan.up(velocity, SOUTH);

        assertThat(up.length()).isCloseTo(1, within(1e-9));
        assertThat(up.dot(velocity)).isCloseTo(0, within(1e-9));
        assertThat(up.getY()).isPositive();
    }

    @Test
    void aShotStraightUpTakesItsRightHandSideFromTheFacing() {
        Vector up = Fan.up(new Vector(0, 3, 0), SOUTH);

        assertThat(up.getX()).isCloseTo(0, within(1e-9));
        assertThat(up.getY()).isCloseTo(0, within(1e-9));
        assertThat(up.getZ()).isCloseTo(-1, within(1e-9));
        Vector turned = Fan.turn(new Vector(0, 3, 0), up, 10);
        assertThat(turned.getZ()).isCloseTo(0, within(1e-9));
        assertThat(Math.abs(turned.getX())).isGreaterThan(0.1);
        assertThat(Fan.up(new Vector(0, -3, 0), new Vector(1, 0, 0))).isEqualTo(new Vector(1, 0, 0));
    }

    @Test
    void anArrowAtRestTurnsAboutPlusY() {
        assertThat(Fan.up(new Vector(), SOUTH)).isEqualTo(new Vector(0, 1, 0));
        assertThat(Fan.up(new Vector(0, 2, 0), new Vector())).isEqualTo(new Vector(0, 1, 0));
    }

    @Test
    void theTurnKeepsTheLengthAndTurnsByTheAngle() {
        Vector velocity = new Vector(1.2, 0.8, -2.5);
        Vector up = Fan.up(velocity, SOUTH);

        for (double angle : Fan.angles(16, 10, Fan.MULTISHOT)) {
            Vector turned = Fan.turn(velocity, up, angle);
            assertThat(turned.length()).isCloseTo(velocity.length(), within(1e-9));
            assertThat(degrees(turned, velocity)).isCloseTo(Math.abs(angle), within(1e-3));
            assertThat(turned.dot(up)).isCloseTo(0, within(1e-9));
        }
        assertThat(velocity).isEqualTo(new Vector(1.2, 0.8, -2.5));
    }

    @Test
    void aLevelFanStaysLevelAndOppositeAnglesMirrorEachOther() {
        Vector velocity = new Vector(0, 0, 3);
        Vector up = Fan.up(velocity, SOUTH);

        Vector left = Fan.turn(velocity, up, 20);
        Vector right = Fan.turn(velocity, up, -20);

        assertThat(left.getY()).isCloseTo(0, within(1e-9));
        assertThat(left.getX()).isCloseTo(-right.getX(), within(1e-9));
        assertThat(left.getZ()).isCloseTo(right.getZ(), within(1e-9));
        assertThat(left.getX()).isCloseTo(3 * Math.sin(Math.toRadians(20)), within(1e-9));
    }
}
