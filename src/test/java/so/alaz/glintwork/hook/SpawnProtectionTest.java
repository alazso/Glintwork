package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

class SpawnProtectionTest {

    @ParameterizedTest(name = "radius {0}, no ops {1}, op {2}, respawn world {3}, at {4} {5}: {6}")
    @CsvSource({
        "16, false, false, true, 0, 0, true",
        "16, false, false, true, 16, -16, true",
        "16, false, false, true, -16, 3, true",
        "16, false, false, true, 17, 0, false",
        "16, false, false, true, 0, -17, false",
        "0, false, false, true, 0, 0, false",
        "16, true, false, true, 0, 0, false",
        "16, false, true, true, 0, 0, false",
        "16, false, false, false, 0, 0, false",
    })
    void spawnProtectionCoversASquareForPlayersWhoAreNotOperators(int radius, boolean noOps, boolean op,
                                                                    boolean respawnWorld, int dx, int dz,
                                                                    boolean covered) {
        assertThat(SpawnProtection.covers(radius, noOps, op, respawnWorld, dx, dz)).isEqualTo(covered);
    }
}
