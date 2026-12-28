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
            new DiagnosticReport.Line("Chests", "0 rolls, 0 given: 0 books, 0 lost books"),
            new DiagnosticReport.Line("Fishing", "0 rolls, 0 given: 0 books, 0 lost books"),
            new DiagnosticReport.Line("Librarian trades", "0 rolls, 0 given: 0 books, 0 lost books"),
            new DiagnosticReport.Line("Not rolled", "0 without the permission, 0 in a world left out, 0 idle anglers,"
                + " 0 containers without a free slot, 0 containers that rolled before"),
            new DiagnosticReport.Line("Nothing to give", "0 passed rolls"),
            new DiagnosticReport.Line("Stopped by a plugin", "0 enchantments"));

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
        AcquisitionSource loot = AcquisitionSource.LOOT;
        AcquisitionSource fishing = AcquisitionSource.FISHING;
        stats.rolled(loot);
        stats.rolled(loot);
        stats.given(loot, Gift.Kind.LOST_BOOK);
        stats.skipped(loot, AcquisitionStats.Skip.NO_ROOM);
        stats.skipped(loot, AcquisitionStats.Skip.REFILLED);
        stats.skipped(loot, AcquisitionStats.Skip.REFILLED);
        stats.skipped(loot, AcquisitionStats.Skip.REFILLED);
        stats.skipped(loot, AcquisitionStats.Skip.PERMISSION);
        stats.empty(loot);
        for (int roll = 0; roll < 5; roll++) {
            stats.rolled(fishing);
        }
        stats.given(fishing, Gift.Kind.BOOK);
        stats.skipped(fishing, AcquisitionStats.Skip.IDLE);
        stats.skipped(fishing, AcquisitionStats.Skip.IDLE);
        stats.skipped(fishing, AcquisitionStats.Skip.WORLD);
        AcquisitionSource trades = AcquisitionSource.TRADES;
        for (int roll = 0; roll < 12; roll++) {
            stats.rolled(trades);
        }
        stats.given(trades, Gift.Kind.LOST_BOOK);
        stats.given(trades, Gift.Kind.BOOK);
        stats.skipped(trades, AcquisitionStats.Skip.WORLD);

        assertThat(stats.lines()).containsExactly(
            new DiagnosticReport.Line("Enchanting table", "7 rolls, 4 given: 2 enchantments, 1 books, 1 lost books"),
            new DiagnosticReport.Line("Chests", "2 rolls, 1 given: 0 books, 1 lost books"),
            new DiagnosticReport.Line("Fishing", "5 rolls, 1 given: 1 books, 0 lost books"),
            new DiagnosticReport.Line("Librarian trades", "12 rolls, 2 given: 1 books, 1 lost books"),
            new DiagnosticReport.Line("Not rolled", "2 without the permission, 4 in a world left out, 2 idle anglers,"
                + " 1 containers without a free slot, 3 containers that rolled before"),
            new DiagnosticReport.Line("Nothing to give", "2 passed rolls"),
            new DiagnosticReport.Line("Stopped by a plugin", "0 enchantments"));
    }

    @Test
    void stoppedEnchantmentsAreCountedOnTheirOwnLine() {
        AcquisitionStats stats = new AcquisitionStats();
        AcquisitionSource table = AcquisitionSource.ENCHANTING_TABLE;
        stats.rolled(table);
        stats.rolled(table);
        stats.stopped(table);
        stats.stopped(table);
        stats.stopped(AcquisitionSource.LOOT);

        assertThat(stats.lines()).last()
            .isEqualTo(new DiagnosticReport.Line("Stopped by a plugin", "3 enchantments"));
        assertThat(stats.lines()).first().isEqualTo(new DiagnosticReport.Line("Enchanting table",
            "2 rolls, 0 given: 0 enchantments, 0 books, 0 lost books"));
    }
}
