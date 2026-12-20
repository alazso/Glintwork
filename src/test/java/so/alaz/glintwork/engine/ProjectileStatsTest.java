package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.DiagnosticReport;

class ProjectileStatsTest {

    private static String line(String label, String value) {
        return new DiagnosticReport.Line(label, value).toString();
    }

    @Test
    void aFreshCountShowsTheAreaLineAtZero() {
        assertThat(new ProjectileStats().lines()).extracting(Object::toString).containsExactly(
            line("Area damage", "0 runs, 0 of 0 entities damaged, 0 spared, 0 kept, 0 behind blocks, 0 refused by"
                + " protection, 0 dealt nothing"));
    }

    @Test
    void theRunsOfAreaDamageAddUp() {
        ProjectileStats stats = new ProjectileStats();
        LivingEntity zombie = Fakes.living("zombie");
        LivingEntity husk = Fakes.living("husk");
        LivingEntity sam = Fakes.player("Sam");

        stats.area(new Nearby.Reach(List.of(zombie, husk, sam), 2, 1, 3), true, 1, 1);
        stats.area(new Nearby.Reach(List.of(), 1, 0, 0), false, 0, 0);
        stats.area(Nearby.Reach.NONE, false, 0, 0);
        stats.area(new Nearby.Reach(List.of(zombie), 0, 4, 0), false, 0, 1);

        assertThat(stats.lines()).extracting(Object::toString).containsExactly(
            line("Area damage", "4 runs, 2 of 5 entities damaged, 5 spared, 3 kept, 3 behind blocks, 1 refused by"
                + " protection, 2 dealt nothing"));
    }
}
