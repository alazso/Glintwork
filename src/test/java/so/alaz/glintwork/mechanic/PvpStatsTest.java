package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.DiagnosticReport;

class PvpStatsTest {

    private static String line(String label, String value) {
        return new DiagnosticReport.Line(label, value).toString();
    }

    @Test
    void aFreshCountShowsTheLinesInTheirOrderAtZero() {
        assertThat(new PvpStats().lines()).extracting(Object::toString).containsExactly(
            line("Disarm", "0 pieces moved, 0 left on for want of a free slot, 0 hits with nothing to take, 0 hits"
                + " left alone"));
    }

    @Test
    void theCountsAreReadOnlyThroughTheLines() {
        assertThat(Arrays.stream(PvpStats.class.getDeclaredMethods())
            .filter(method -> Modifier.isPublic(method.getModifiers())).map(Method::getName))
            .containsExactly("lines");
    }

    @Test
    void eachCountOfDisarmAddsUpInItsLine() {
        PvpStats stats = new PvpStats();

        stats.moved();
        stats.moved();
        stats.moved();
        stats.leftOn();
        stats.leftOn();
        stats.nothingToTake();
        stats.disarmLeftAlone();
        stats.disarmLeftAlone();
        stats.disarmLeftAlone();
        stats.disarmLeftAlone();

        assertThat(stats.lines()).extracting(Object::toString).containsExactly(
            line("Disarm", "3 pieces moved, 2 left on for want of a free slot, 1 hits with nothing to take, 4 hits"
                + " left alone"));
    }
}
