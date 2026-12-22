package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.mechanic.Allies.Removal;
import so.alaz.glintwork.mechanic.AllyStats.Miss;
import so.alaz.taffy.platform.DiagnosticReport;

class AllyStatsTest {

    private static String line(String label, String value) {
        return new DiagnosticReport.Line(label, value).toString();
    }

    private static final String SUMMONED_AT_ZERO = line("Allies summoned", "wolf 0, iron golem 0, zombie 0,"
        + " silverfish 0, endermite 0, bee 0");
    private static final String MISSED_AT_ZERO = line("Allies not summoned", "player cap 0, chunk cap 0, peaceful 0,"
        + " no room 0, protection 0, cancelled 0");
    private static final String REMOVED_AT_ZERO = line("Allies removed", "lifetime 0, quit 0, death 0,"
        + " world change 0, game mode 0, stung 0, standby 0, reload 0, disable 0, owner gone 0, killed 0, other 0");
    private static final String REFUSED_AT_ZERO = line("Ally targets refused", "0");
    private static final String STOPPED_AT_ZERO = line("Ally hits stopped", "0");
    private static final String SPARED_AT_ZERO = line("Hits on allies stopped", "0");
    private static final String STRAYS_AT_ZERO = line("Stray allies removed", "0");

    @Test
    void aFreshCountShowsTheLinesInTheirOrderAtZero() {
        assertThat(new AllyStats().lines()).extracting(Object::toString).containsExactly(SUMMONED_AT_ZERO,
            MISSED_AT_ZERO, REMOVED_AT_ZERO, REFUSED_AT_ZERO, STOPPED_AT_ZERO, SPARED_AT_ZERO, STRAYS_AT_ZERO);
    }

    @Test
    void theAlliesSummonedAddUpByKind() {
        AllyStats stats = new AllyStats();

        stats.summoned(AllyProfile.WOLF, 5);
        stats.summoned(AllyProfile.WOLF, 2);
        stats.summoned(AllyProfile.IRON_GOLEM, 3);
        stats.summoned(AllyProfile.ZOMBIE, 4);
        stats.summoned(AllyProfile.SILVERFISH, 6);
        stats.summoned(AllyProfile.ENDERMITE, 1);
        stats.summoned(AllyProfile.BEE, 8);
        stats.summoned(AllyProfile.BEE, 0);

        assertThat(stats.lines()).extracting(Object::toString).containsExactly(
            line("Allies summoned", "wolf 7, iron golem 3, zombie 4, silverfish 6, endermite 1, bee 8"),
            MISSED_AT_ZERO, REMOVED_AT_ZERO, REFUSED_AT_ZERO, STOPPED_AT_ZERO, SPARED_AT_ZERO, STRAYS_AT_ZERO);
    }

    @Test
    void theAlliesNotSummonedAddUpByReason() {
        AllyStats stats = new AllyStats();

        stats.missed(Miss.PLAYER_CAP, 4);
        stats.missed(Miss.PLAYER_CAP, 1);
        stats.missed(Miss.CHUNK_CAP, 2);
        stats.missed(Miss.PEACEFUL, 6);
        stats.missed(Miss.NO_ROOM, 3);
        stats.missed(Miss.PROTECTION, 7);
        stats.missed(Miss.CANCELLED, 1);

        assertThat(stats.lines()).extracting(Object::toString).containsExactly(SUMMONED_AT_ZERO,
            line("Allies not summoned", "player cap 5, chunk cap 2, peaceful 6, no room 3, protection 7,"
                + " cancelled 1"),
            REMOVED_AT_ZERO, REFUSED_AT_ZERO, STOPPED_AT_ZERO, SPARED_AT_ZERO, STRAYS_AT_ZERO);
    }

    @Test
    void theAlliesRemovedAddUpByReason() {
        AllyStats stats = new AllyStats();

        Removal[] reasons = Removal.values();
        for (int reason = 0; reason < reasons.length; reason++) {
            for (int ally = 0; ally <= reason; ally++) {
                stats.removed(reasons[reason]);
            }
        }

        assertThat(stats.lines()).extracting(Object::toString).containsExactly(SUMMONED_AT_ZERO, MISSED_AT_ZERO,
            line("Allies removed", "lifetime 1, quit 2, death 3, world change 4, game mode 5, stung 6, standby 7,"
                + " reload 8, disable 9, owner gone 10, killed 11, other 12"),
            REFUSED_AT_ZERO, STOPPED_AT_ZERO, SPARED_AT_ZERO, STRAYS_AT_ZERO);
    }

    @Test
    void theGuardsAndTheStraysEachAddUpInTheirOwnLine() {
        AllyStats stats = new AllyStats();

        stats.refused();
        stats.stopped();
        stats.stopped();
        stats.spared();
        stats.spared();
        stats.spared();
        stats.stray();
        stats.stray();
        stats.stray();
        stats.stray();

        assertThat(stats.lines()).extracting(Object::toString).containsExactly(SUMMONED_AT_ZERO, MISSED_AT_ZERO,
            REMOVED_AT_ZERO, line("Ally targets refused", "1"), line("Ally hits stopped", "2"),
            line("Hits on allies stopped", "3"), line("Stray allies removed", "4"));
    }

    @Test
    void theCountsAreReadOnlyThroughTheLines() {
        assertThat(Arrays.stream(AllyStats.class.getDeclaredMethods())
            .filter(method -> Modifier.isPublic(method.getModifiers()) && method.getReturnType() != void.class)
            .map(Method::getName)).containsExactly("lines");
    }
}
