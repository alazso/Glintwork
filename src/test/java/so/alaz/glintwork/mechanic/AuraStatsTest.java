package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.DiagnosticReport;

class AuraStatsTest {

    private static String line(String label, String value) {
        return new DiagnosticReport.Line(label, value).toString();
    }

    @Test
    void aFreshCountShowsTheLinesAtZero() {
        assertThat(new AuraStats().lines()).extracting(Object::toString).containsExactly(
            line("Aura runs", "0 runs, 0 reached nobody"),
            line("Aura targets", "0 reached, 0 already affected, 0 stopped by protection, 0 refused, 0 spared by"
                + " permission or NPC"));
    }

    @Test
    void eachRunAddsUpInTheLines() {
        AuraStats stats = new AuraStats();

        stats.run(3, 1, 0, 0, 2);
        stats.run(0, 0, 2, 1, 0);
        stats.run(1, 4, 1, 0, 1);
        stats.run(0, 0, 0, 0, 0);

        assertThat(stats.lines()).extracting(Object::toString).containsExactly(
            line("Aura runs", "4 runs, 2 reached nobody"),
            line("Aura targets", "4 reached, 5 already affected, 3 stopped by protection, 1 refused, 3 spared by"
                + " permission or NPC"));
    }

    @Test
    void theCountsAreReadOnlyThroughTheLines() {
        assertThat(Arrays.stream(AuraStats.class.getDeclaredMethods())
            .filter(method -> Modifier.isPublic(method.getModifiers())).map(Method::getName))
            .containsExactly("lines");
    }
}
