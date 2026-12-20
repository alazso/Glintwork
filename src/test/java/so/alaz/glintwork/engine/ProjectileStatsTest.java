package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.bukkit.entity.LivingEntity;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.ProjectileStats.WebDrop;
import so.alaz.glintwork.engine.ProjectileStats.WebRemoval;
import so.alaz.taffy.platform.DiagnosticReport;

class ProjectileStatsTest {

    private static String line(String label, String value) {
        return new DiagnosticReport.Line(label, value).toString();
    }

    private static final String NO_FRIENDS = "0 reached by the trace, 0 by a hit, 0 reached again in the same shot,"
        + " 0 projectiles traced now, 0 not traced (at most 256), 0 shots of a player with no friends, 0 trace restarts"
        + " after a jump";

    private static String extras(String value) {
        return line("Extra arrows", value);
    }

    @Test
    void aFreshCountShowsEveryLineAtZero() {
        ProjectileStats stats = new ProjectileStats();

        assertThat(stats.lines()).extracting(Object::toString).containsExactly(
            extras("0 of 0 launched, 0 cancelled by a plugin, 0 refused on a trident, 0 passed through an entity, 0"
                + " block hits cancelled, 0 removed after landing"),
            line("Area damage", "0 runs, 0 of 0 entities damaged, 0 spared, 0 kept, 0 behind blocks, 0 refused by"
                + " protection, 0 dealt nothing"),
            line("Webs", "0 placed, 0 refused, 0 waiting now (at most 512 new)"),
            line("Webs removed", "0 on time, 0 when their chunk loaded, 0 at shutdown, 0 already gone, 0 left for a"
                + " later load"),
            line("Web drops stopped", "0 broken by a player, 0 broken by a piston or a fluid, 0 kept from a blast"),
            line("Friends", NO_FRIENDS));
        assertThat(stats.friendsUnchecked()).isZero();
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
        assertThat(stats.lines().get(1).value()).startsWith("0 runs");
    }

    @Test
    void theFriendsReachedAndTheTracesAddUp() {
        ProjectileStats stats = new ProjectileStats();

        stats.friendReached(true);
        stats.friendReached(true);
        stats.friendReached(false);
        stats.friendReachedAgain();
        for (int trace = 0; trace < 4; trace++) {
            stats.traceStarted();
        }
        stats.traceEnded();
        stats.untraced();
        stats.untraced();
        stats.friendless();
        stats.traceRestarted();
        stats.traceRestarted();
        stats.traceRestarted();
        stats.friendUnchecked();

        assertThat(stats.lines().getLast()).hasToString(line("Friends", "2 reached by the trace, 1 by a hit, 1 reached"
            + " again in the same shot, 3 projectiles traced now, 2 not traced (at most 256), 1 shots of a player with"
            + " no friends, 3 trace restarts after a jump"));
        assertThat(stats.friendsUnchecked()).isOne();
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

        assertThat(stats.lines().get(1).toString()).isEqualTo(
            line("Area damage", "4 runs, 2 of 5 entities damaged, 5 spared, 3 kept, 3 behind blocks, 1 refused by"
                + " protection, 2 dealt nothing"));
    }

    @Test
    void theWebsAddUpAndTheWaitingOnesAreReadAtEachReport() {
        ProjectileStats stats = new ProjectileStats();
        int[] waiting = {7};
        stats.websWaiting(() -> waiting[0]);
        stats.webPlaced();
        stats.webPlaced();
        stats.webRefused();
        int count = 1;
        for (WebRemoval how : WebRemoval.values()) {
            for (int time = 0; time < count; time++) {
                stats.webRemoved(how);
            }
            count++;
        }
        stats.webDropStopped(WebDrop.PLAYER);
        stats.webDropStopped(WebDrop.BLAST);
        stats.webDropStopped(WebDrop.BLAST);
        assertThat(stats.lines().get(2).toString()).isEqualTo(
            line("Webs", "2 placed, 1 refused, 7 waiting now (at most 512 new)"));

        waiting[0] = 3;
        assertThat(stats.lines()).extracting(Object::toString).containsSequence(
            line("Webs", "2 placed, 1 refused, 3 waiting now (at most 512 new)"),
            line("Webs removed", "1 on time, 2 when their chunk loaded, 3 at shutdown, 4 already gone, 5 left for a"
                + " later load"),
            line("Web drops stopped", "1 broken by a player, 0 broken by a piston or a fluid, 2 kept from a blast"));
    }
}
