package so.alaz.glintwork.enchanter;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.AcquisitionSource;
import so.alaz.taffy.platform.DiagnosticReport;

class AcquisitionStatsTest {

    @Test
    void theLinesCountRollsGiftsSkipsAndEmptyDrawsPerSource() {
        AcquisitionStats stats = new AcquisitionStats();

        assertThat(stats.lines()).containsExactly(
            new DiagnosticReport.Line("Enchanting table", "0 rolls, 0 given: 0 enchantments, 0 books, 0 lost books"),
            new DiagnosticReport.Line("Not rolled", "0 without the permission, 0 in a world left out"),
            new DiagnosticReport.Line("Nothing to give", "0 passed rolls"));

        AcquisitionSource table = AcquisitionSource.ENCHANTING_TABLE;
        for (int roll = 0; roll < 7; roll++) {
            stats.rolled(table);
        }
        stats.given(table, Gift.Kind.ENCHANTMENT);
        stats.given(table, Gift.Kind.ENCHANTMENT);
        stats.given(table, Gift.Kind.BOOK);
        stats.given(table, Gift.Kind.LOST_BOOK);
        stats.skipped(table, AcquisitionStats.Skip.PERMISSION);
        stats.skipped(table, AcquisitionStats.Skip.WORLD);
        stats.skipped(table, AcquisitionStats.Skip.WORLD);
        stats.empty(table);

        assertThat(stats.lines()).containsExactly(
            new DiagnosticReport.Line("Enchanting table", "7 rolls, 4 given: 2 enchantments, 1 books, 1 lost books"),
            new DiagnosticReport.Line("Not rolled", "1 without the permission, 2 in a world left out"),
            new DiagnosticReport.Line("Nothing to give", "1 passed rolls"));
    }
}
