package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.SplittableRandom;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.hook.XpBars;
import so.alaz.glintwork.hook.XpMath;

class XpMoveTest {

    private static final XpBars.Bar EMPTY = new XpBars.Bar(0, 0);

    /** The bar of a player who holds {@code points}. */
    private static XpBars.Bar bar(long points) {
        XpMath.Split split = XpMath.split(points);
        return new XpBars.Bar(split.level(), split.progress());
    }

    private static long points(XpBars.Bar bar) {
        return XpMath.points(bar.level(), bar.progress());
    }

    @Test
    void pointsAreNeverMadeOrLost() {
        SplittableRandom random = new SplittableRandom(54);
        int moves = 0;
        for (int round = 0; round < 20_000; round++) {
            float filled = random.nextInt(4) == 0 ? 0 : (float) random.nextDouble();
            XpBars.Bar from = new XpBars.Bar(random.nextInt(101), filled);
            XpBars.Bar to = new XpBars.Bar(random.nextInt(101), (float) random.nextDouble());
            long asked = 1 + random.nextInt(1000);

            XpMove.Result result = XpMove.plan(from, to, asked);

            if (result instanceof XpMove.Moved moved) {
                moves++;
                assertThat(moved.points()).isEqualTo(Math.min(asked, points(from)));
                assertThat(points(moved.from())).isEqualTo(points(from) - moved.points());
                assertThat(points(moved.to())).isEqualTo(points(to) + moved.points());
            } else {
                assertThat(result).isEqualTo(new XpMove.Refused(XpMove.Reason.NO_POINTS));
                assertThat(points(from)).isZero();
            }
        }
        assertThat(moves).isGreaterThan(15_000);
    }

    @Test
    void aVictimWithFewerPointsGivesWhatItHas() {
        assertThat(XpMove.plan(bar(3), EMPTY, 9)).isEqualTo(new XpMove.Moved(3, EMPTY, bar(3)));
        assertThat(XpMove.plan(bar(9), bar(40), 9)).isEqualTo(new XpMove.Moved(9, EMPTY, bar(49)));
    }

    @Test
    void aVictimWithNoPointsIsRefusedAsNoPoints() {
        assertThat(XpMove.plan(EMPTY, new XpBars.Bar(5, 0.5f), 5))
            .isEqualTo(new XpMove.Refused(XpMove.Reason.NO_POINTS));
    }

    @Test
    void anAttackerAtTheMostPointsTakesOnlyWhatFits() {
        assertThat(XpMove.plan(new XpBars.Bar(10, 0), bar(XpMath.MAX_POINTS - 2), 9))
            .isEqualTo(new XpMove.Moved(2, bar(158), bar(XpMath.MAX_POINTS)));
    }

    @Test
    void anAttackerAtTheMostPointsIsRefusedAsFull() {
        XpMove.Result full = new XpMove.Refused(XpMove.Reason.FULL);

        assertThat(XpMove.plan(new XpBars.Bar(10, 0), bar(XpMath.MAX_POINTS), 9)).isEqualTo(full);
        assertThat(XpMove.plan(new XpBars.Bar(10, 0), new XpBars.Bar(XpMath.MAX_LEVEL, 1), 9)).isEqualTo(full);
    }

    @Test
    void aLevelAboveTheHighestIsRefusedAsTooHigh() {
        XpMove.Result high = new XpMove.Refused(XpMove.Reason.TOO_HIGH);
        XpBars.Bar above = new XpBars.Bar(XpMath.MAX_LEVEL + 1, 0);

        assertThat(XpMove.plan(above, EMPTY, 5)).isEqualTo(high);
        assertThat(XpMove.plan(new XpBars.Bar(10, 0), above, 5)).isEqualTo(high);
        assertThat(XpMove.plan(new XpBars.Bar(-1, 0), EMPTY, 5)).isEqualTo(high);
        assertThat(XpMove.plan(new XpBars.Bar(10, 0), new XpBars.Bar(-1, 0), 5)).isEqualTo(high);
        assertThat(XpMove.plan(new XpBars.Bar(XpMath.MAX_LEVEL, 0), EMPTY, 5)).isInstanceOf(XpMove.Moved.class);
        assertThatThrownBy(() -> XpMove.plan(new XpBars.Bar(10, 0), EMPTY, 0))
            .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void aMoveAcrossALevelWritesTheLevelsBelowAndAbove() {
        assertThat(XpMove.plan(new XpBars.Bar(10, 0), EMPTY, 9))
            .isEqualTo(new XpMove.Moved(9, new XpBars.Bar(9, 16f / 25), new XpBars.Bar(1, 2f / 9)));
    }
}
