package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import so.alaz.glintwork.hook.XpMath.Split;

class XpMathTest {

    @ParameterizedTest
    @CsvSource({"0,7,0", "1,9,7", "2,11,16", "14,35,280", "15,37,315", "16,42,352", "17,47,394", "29,107,1288",
        "30,112,1395", "31,121,1507", "32,130,1628", "33,139,1758", "100,742,30970", "1000,8842,4339720",
        "21863,196609,2147407943"})
    void needAndTotalHoldAtTheBoundaries(int level, int need, long total) {
        assertThat(XpMath.need(level)).isEqualTo(need);
        assertThat(XpMath.total(level)).isEqualTo(total);
        assertThat(XpMath.split(total)).isEqualTo(new Split(level, 0));
        assertThat(XpMath.split(total + 1)).isEqualTo(new Split(level, 1));
        if (level > 0) {
            assertThat(XpMath.split(total - 1)).isEqualTo(new Split(level - 1, XpMath.need(level - 1) - 1));
        }
    }

    @Test
    void totalEqualsTheRunningSumOfNeed() {
        long sum = 0;
        for (int level = 0; level <= XpMath.MAX_LEVEL; level++) {
            assertThat(XpMath.total(level)).as("level %d", level).isEqualTo(sum);
            assertThat(XpMath.split(sum)).as("level %d", level).isEqualTo(new Split(level, 0));
            sum += XpMath.need(level);
        }
        assertThat(sum - 1).isEqualTo(XpMath.MAX_POINTS);
    }

    @ParameterizedTest
    @CsvSource({"0,0,0", "6,0,6", "7,1,0", "314,14,34", "351,15,36", "352,16,0", "353,16,1", "393,16,41",
        "1394,29,106", "1506,30,111", "1507,31,0", "1508,31,1", "1627,31,120", "30969,99,732", "297845,275,0",
        "4339719,999,8832", "2147483647,21863,75704", "2147604551,21863,196608"})
    void splitInvertsTotalAroundEveryBoundary(long points, int level, int into) {
        assertThat(XpMath.split(points)).isEqualTo(new Split(level, into));
        assertThat(XpMath.total(level) + into).isEqualTo(points);
    }

    @Test
    void pointsOutsideTheRangeAreRejected() {
        assertThatIllegalArgumentException().isThrownBy(() -> XpMath.split(-1));
        assertThatIllegalArgumentException().isThrownBy(() -> XpMath.split(XpMath.MAX_POINTS + 1));
        assertThatIllegalArgumentException().isThrownBy(() -> XpMath.need(-1));
        assertThatIllegalArgumentException().isThrownBy(() -> XpMath.total(XpMath.MAX_LEVEL + 1));
        assertThatIllegalArgumentException().isThrownBy(() -> XpMath.points(XpMath.MAX_LEVEL + 1, 0f));
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 8, 15, 30, 31, 1000, 21863})
    void theProgressFloatRoundTripsEveryPoint(int level) {
        for (int into = 0; into < XpMath.need(level); into++) {
            float progress = new Split(level, into).progress();
            assertThat(progress).isLessThan(1.0f);
            assertThat(XpMath.points(level, progress)).as("level %d point %d", level, into)
                .isEqualTo(XpMath.total(level) + into);
        }
    }

    @Test
    void aFullBarCountsEveryPointOfTheLevel() {
        assertThat(XpMath.points(274, 1.0f)).isEqualTo(297845);
        assertThat(XpMath.points(0, 0f)).isZero();
    }
}
