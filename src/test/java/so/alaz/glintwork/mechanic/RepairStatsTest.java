package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.DiagnosticReport;

class RepairStatsTest {

    private static String line(String label, String value) {
        return new DiagnosticReport.Line(label, value).toString();
    }

    @Test
    void aFreshCountShowsTheLineAtZero() {
        assertThat(new RepairStats().lines()).extracting(Object::toString)
            .containsExactly(line("Repairs", "0 items, 0 points, 0 skipped"));
    }

    @Test
    void eachCountAddsUpInTheLine() {
        RepairStats stats = new RepairStats();

        stats.repaired(4);
        stats.repaired(1);
        stats.repaired(2);
        stats.skipped();
        stats.skipped();

        assertThat(stats.lines()).extracting(Object::toString)
            .containsExactly(line("Repairs", "3 items, 7 points, 2 skipped"));
    }

    @Test
    void theCountsAreReadOnlyThroughTheLines() {
        assertThat(Arrays.stream(RepairStats.class.getDeclaredMethods())
            .filter(method -> Modifier.isPublic(method.getModifiers())).map(Method::getName))
            .containsExactly("lines");
    }
}
