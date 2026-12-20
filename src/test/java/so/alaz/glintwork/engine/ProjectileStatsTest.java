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

    private static String extras(String value) {
        return line("Extra arrows", value);
    }

    @Test
    void aFreshCountShowsTheExtraArrowAndAreaLinesAtZero() {
        assertThat(new ProjectileStats().lines()).extracting(Object::toString).containsExactly(
            extras("0 of 0 launched, 0 cancelled by a plugin, 0 refused on a trident, 0 passed through an entity, 0"
                + " block hits cancelled, 0 removed after landing"),
            line("Area damage", "0 runs, 0 of 0 entities damaged, 0 spared, 0 kept, 0 behind blocks, 0 refused by"
                + " protection, 0 dealt nothing"));
    }

    @Test
    void theExtraArrowsAddUp() {
        ProjectileStats stats = new ProjectileStats();

        stats.extras(3, 1);
        stats.extras(2, 0);
        stats.extraOnTrident();
        stats.extraPassed(true);
        stats.extraPassed(true);
        stats.extraPassed(false);
        stats.extraRemoved();

        assertThat(stats.lines().getFirst()).hasToString(extras("4 of 5 launched, 1 cancelled by a plugin, 1 refused"
            + " on a trident, 2 passed through an entity, 1 block hits cancelled, 1 removed after landing"));
        assertThat(stats.lines().getLast().value()).startsWith("0 runs");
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

        assertThat(stats.lines().getLast()).hasToString(
            line("Area damage", "4 runs, 2 of 5 entities damaged, 5 spared, 3 kept, 3 behind blocks, 1 refused by"
                + " protection, 2 dealt nothing"));
    }
}
