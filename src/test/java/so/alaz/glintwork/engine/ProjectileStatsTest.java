package so.alaz.glintwork.engine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.SpectralArrow;
import org.bukkit.entity.Trident;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.ProjectileStats.WebDrop;
import so.alaz.glintwork.engine.ProjectileStats.WebRemoval;
import so.alaz.taffy.platform.DiagnosticReport;

class ProjectileStatsTest {

    private static final UUID LEAD = UUID.nameUUIDFromBytes("lead".getBytes(StandardCharsets.UTF_8));

    private static String line(String label, String value) {
        return new DiagnosticReport.Line(label, value).toString();
    }

    private static final String NO_FRIENDS = "0 reached by the trace, 0 by a hit, 0 reached again in the same shot,"
        + " 0 projectiles traced now, 0 not traced (at most 256), 0 shots of a player with no friends, 0 trace restarts"
        + " after a jump, 0 reached unchecked while the record of shots was full";

    private static String extras(String value) {
        return line("Extra arrows", value);
    }

    /** The line of {@code stats} labelled {@code label}, as the report prints it. */
    private static String lineOf(ProjectileStats stats, String label) {
        return stats.lines().stream().filter(each -> each.label().equals(label)).findFirst().orElseThrow()
            .toString();
    }


    /** The shot of {@link #LEAD} as its side arrow records it when {@code extra} holds, and as its lead otherwise. */
    private static Shot shot(boolean extra) {
        return new Shot(LEAD, extra ? UUID.randomUUID() : LEAD, extra, false, "minecraft:crossbow");
    }

    @Test
    void aFreshCountShowsTheTwelveLinesInTheirOrderAtZero() {
        ProjectileStats stats = new ProjectileStats();

        assertThat(stats.lines()).extracting(Object::toString).containsExactly(
            line("Shots", "0 shots, 0 projectiles: 0 arrows, 0 tridents; 0 extra: 0 from Multishot, 0 from"
                + " MultiArrow"),
            line("Not captured", "0 firework rockets, 0 mob shots while engine.mobs is off, 0 replaced or removed by"
                + " a plugin, 0 launches cancelled"),
            line("Hits far from the shooter", "0"),
            line("Landings", "0 first landings, 0 landings again that started nothing"),
            line("Turns", "0 taken, 0 refused as once, 0 given back"),
            extras("0 of 0 launched, 0 cancelled by a plugin, 0 refused on a trident, 0 passed through an entity, 0"
                + " block hits cancelled, 0 removed after landing"),
            line("Area damage", "0 runs, 0 of 0 entities damaged, 0 spared, 0 kept, 0 behind blocks, 0 refused by"
                + " protection, 0 dealt nothing"),
            line("Generated damage answered", "0"),
            line("Webs", "0 placed, 0 refused, 0 waiting now (no new web while 512 wait)"),
            line("Webs removed", "0 on time, 0 when their chunk loaded, 0 at shutdown, 0 already gone, 0 left for a"
                + " later load"),
            line("Web drops stopped", "0 broken by a player, 0 broken by a piston, a fluid, a wither or a command, 0"
                + " kept from a blast"),
            line("Friends", NO_FRIENDS));
    }

    @Test
    void theShotsCountLeadsSideArrowsTridentsAndTheLaunchedExtraArrows() {
        ProjectileStats stats = new ProjectileStats();
        AbstractArrow centre = mock(Arrow.class);
        AbstractArrow left = mock(Arrow.class);
        AbstractArrow right = mock(SpectralArrow.class);
        AbstractArrow trident = mock(Trident.class);
        AbstractArrow bow = mock(Arrow.class);

        stats.captured(centre, shot(false));
        stats.captured(left, shot(true));
        stats.captured(right, shot(true));
        stats.captured(trident, shot(false));
        stats.captured(bow, shot(false));
        stats.extras(3, 1);
        stats.extraOnTrident();

        assertThat(lineOf(stats, "Shots")).isEqualTo(line("Shots", "3 shots, 7 projectiles: 6 arrows, 1 tridents; 4"
            + " extra: 2 from Multishot, 2 from MultiArrow"));
        assertThat(ProjectileLines.value(stats, "Extra arrows")).startsWith("2 of 3 launched, 1 cancelled");
    }

    @Test
    void theShotsLeftUncapturedAddUp() {
        ProjectileStats stats = new ProjectileStats();

        stats.firework();
        stats.firework();
        stats.mobShot();
        stats.unlaunched(false);
        stats.unlaunched(true);
        stats.unlaunched(true);
        stats.unlaunched(true);

        assertThat(lineOf(stats, "Not captured")).isEqualTo(line("Not captured", "2 firework rockets, 1 mob shots"
            + " while engine.mobs is off, 1 replaced or removed by a plugin, 3 launches cancelled"));
        assertThat(ProjectileLines.value(stats, "Shots")).startsWith("0 shots, 0 projectiles");
    }

    @Test
    void theHitsFarFromTheShooterAndTheLandingsAddUp() {
        ProjectileStats stats = new ProjectileStats();

        stats.farFromShooter();
        stats.farFromShooter();
        stats.landed();
        stats.landed();
        stats.landed();
        stats.landedAgain();

        assertThat(lineOf(stats, "Hits far from the shooter")).isEqualTo(line("Hits far from the shooter", "2"));
        assertThat(lineOf(stats, "Landings")).isEqualTo(line("Landings", "3 first landings, 1 landings again that"
            + " started nothing"));
    }

    @Test
    void theTurnsAndTheGeneratedDamageAnsweredAddUp() {
        ProjectileStats stats = new ProjectileStats();

        for (int turn = 0; turn < 4; turn++) {
            stats.turnTaken();
        }
        stats.turnRefused();
        stats.turnRefused();
        stats.turnGivenBack();
        stats.generatedAnswered();
        stats.generatedAnswered();
        stats.generatedAnswered();

        assertThat(lineOf(stats, "Turns")).isEqualTo(line("Turns", "4 taken, 2 refused as once, 1 given back"));
        assertThat(lineOf(stats, "Generated damage answered")).isEqualTo(line("Generated damage answered", "3"));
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

        assertThat(lineOf(stats, "Extra arrows")).isEqualTo(extras("4 of 5 launched, 1 cancelled by a plugin, 1"
            + " refused on a trident, 2 passed through an entity, 1 block hits cancelled, 1 removed after landing"));
        assertThat(ProjectileLines.value(stats, "Area damage")).startsWith("0 runs");
    }

    @Test
    void theCountsAreReadOnlyThroughTheLines() {
        assertThat(Arrays.stream(ProjectileStats.class.getMethods())
            .filter(method -> method.getDeclaringClass() == ProjectileStats.class)
            .filter(method -> method.getReturnType() != void.class)).extracting(Method::getName)
            .containsExactly("lines");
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
            + " no friends, 3 trace restarts after a jump, 1 reached unchecked while the record of shots was full"));
    }

    @Test
    void theRunsOfAreaDamageAddUp() {
        ProjectileStats stats = new ProjectileStats();
        LivingEntity zombie = Fakes.living("zombie");
        LivingEntity husk = Fakes.living("husk");
        LivingEntity sam = Fakes.player("Sam");

        stats.area(new Nearby.Reach(List.of(zombie, husk, sam), 2, 1, 3, false), true, 1, 1);
        stats.area(new Nearby.Reach(List.of(), 1, 0, 0, false), false, 0, 0);
        stats.area(Nearby.Reach.NONE, false, 0, 0);
        stats.area(new Nearby.Reach(List.of(zombie), 0, 4, 0, false), false, 0, 1);

        assertThat(lineOf(stats, "Area damage")).isEqualTo(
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
        assertThat(lineOf(stats, "Webs")).isEqualTo(
            line("Webs", "2 placed, 1 refused, 7 waiting now (no new web while 512 wait)"));

        waiting[0] = 3;
        assertThat(stats.lines()).extracting(Object::toString).containsSequence(
            line("Webs", "2 placed, 1 refused, 3 waiting now (no new web while 512 wait)"),
            line("Webs removed", "1 on time, 2 when their chunk loaded, 3 at shutdown, 4 already gone, 5 left for a"
                + " later load"),
            line("Web drops stopped", "1 broken by a player, 0 broken by a piston, a fluid, a wither or a command, 2"
                + " kept from a blast"));
    }
}
