package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.DiagnosticReport;

class IntervalStatsTest {

    private static String line(String label, String value) {
        return new DiagnosticReport.Line(label, value).toString();
    }

    @Test
    void aFreshCountShowsTheLinesInTheirOrderAtZero() {
        assertThat(new IntervalStats().lines(() -> 0)).extracting(Object::toString).containsExactly(
            line("Interval tasks", "0 running, 0 started"),
            line("Interval tasks ended", "0 nothing to run, 0 left or died, 0 standby, 0 found stopped, 0 errors"),
            line("Interval checks", "0 run, 0 skipped dead or spectating"));
    }

    @Test
    void eachCountAddsUpInItsLine() {
        IntervalStats stats = new IntervalStats();

        stats.started();
        stats.started();
        stats.started();
        stats.ended(IntervalStats.Ended.NOTHING_TO_RUN);
        stats.ended(IntervalStats.Ended.LEFT_OR_DIED);
        stats.ended(IntervalStats.Ended.LEFT_OR_DIED);
        stats.ended(IntervalStats.Ended.STANDBY);
        stats.ended(IntervalStats.Ended.STANDBY);
        stats.ended(IntervalStats.Ended.STANDBY);
        stats.ended(IntervalStats.Ended.FOUND_STOPPED);
        stats.ended(IntervalStats.Ended.FOUND_STOPPED);
        stats.ended(IntervalStats.Ended.FOUND_STOPPED);
        stats.ended(IntervalStats.Ended.FOUND_STOPPED);
        for (int error = 0; error < 5; error++) {
            stats.ended(IntervalStats.Ended.ERROR);
        }
        for (int run = 0; run < 7; run++) {
            stats.checked();
        }
        stats.skipped();
        stats.skipped();

        assertThat(stats.lines(() -> 2)).extracting(Object::toString).containsExactly(
            line("Interval tasks", "2 running, 3 started"),
            line("Interval tasks ended", "1 nothing to run, 2 left or died, 3 standby, 4 found stopped, 5 errors"),
            line("Interval checks", "7 run, 2 skipped dead or spectating"));
    }

    @Test
    void theCountsAreReadOnlyThroughTheLines() {
        assertThat(Arrays.stream(IntervalStats.class.getDeclaredMethods())
            .filter(method -> Modifier.isPublic(method.getModifiers())).map(Method::getName))
            .containsExactlyInAnyOrder("lines", "checked", "skipped");
    }
}
