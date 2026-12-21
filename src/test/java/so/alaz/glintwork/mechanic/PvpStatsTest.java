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

    private static final String DISARM_AT_ZERO = line("Disarm", "0 pieces moved, 0 left on for want of a free slot,"
        + " 0 hits with nothing to take, 0 hits left alone");
    private static final String SHUFFLE_AT_ZERO = line("Hotbar shuffle", "0 hotbars shuffled, 0 empty, 0 hits"
        + " left alone");
    private static final String WEAR_AT_ZERO = line("Armor wear", "0 pieces worn, 0 broke, 0 spared by Unbreaking or"
        + " a plugin, 0 hits with nothing to wear, 0 hits left alone");
    private static final String STEAL_AT_ZERO = line("XP steal", "0 points moved in 0 steals, 0 hits on victims"
        + " without points, 0 hits left alone");

    @Test
    void aFreshCountShowsTheLinesInTheirOrderAtZero() {
        assertThat(new PvpStats().lines()).extracting(Object::toString).containsExactly(DISARM_AT_ZERO,
            SHUFFLE_AT_ZERO, WEAR_AT_ZERO, STEAL_AT_ZERO);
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
                + " left alone"), SHUFFLE_AT_ZERO, WEAR_AT_ZERO, STEAL_AT_ZERO);
    }

    @Test
    void eachCountOfHotbarShuffleAddsUpInItsLine() {
        PvpStats stats = new PvpStats();

        stats.shuffled();
        stats.shuffled();
        stats.emptyHotbar();
        stats.shuffleLeftAlone();
        stats.shuffleLeftAlone();
        stats.shuffleLeftAlone();

        assertThat(stats.lines()).extracting(Object::toString).containsExactly(DISARM_AT_ZERO,
            line("Hotbar shuffle", "2 hotbars shuffled, 1 empty, 3 hits left alone"), WEAR_AT_ZERO, STEAL_AT_ZERO);
    }

    @Test
    void eachCountOfArmorWearAddsUpInItsLine() {
        PvpStats stats = new PvpStats();

        stats.worn();
        stats.worn();
        stats.worn();
        stats.worn();
        stats.worn();
        stats.broke();
        stats.spared();
        stats.spared();
        stats.nothingToWear();
        stats.nothingToWear();
        stats.nothingToWear();
        stats.wearLeftAlone();
        stats.wearLeftAlone();
        stats.wearLeftAlone();
        stats.wearLeftAlone();

        assertThat(stats.lines()).extracting(Object::toString).containsExactly(DISARM_AT_ZERO, SHUFFLE_AT_ZERO,
            line("Armor wear", "5 pieces worn, 1 broke, 2 spared by Unbreaking or a plugin, 3 hits with nothing to"
                + " wear, 4 hits left alone"), STEAL_AT_ZERO);
    }

    @Test
    void eachCountOfXpStealAddsUpInItsLine() {
        PvpStats stats = new PvpStats();

        stats.stolen(5);
        stats.stolen(9);
        stats.stolen(3);
        stats.noPoints();
        stats.noPoints();
        stats.stealLeftAlone();
        stats.stealLeftAlone();
        stats.stealLeftAlone();
        stats.stealLeftAlone();

        assertThat(stats.lines()).extracting(Object::toString).containsExactly(DISARM_AT_ZERO, SHUFFLE_AT_ZERO,
            WEAR_AT_ZERO, line("XP steal", "17 points moved in 3 steals, 2 hits on victims without points, 4 hits"
                + " left alone"));
    }
}
