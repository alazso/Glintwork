package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import org.junit.jupiter.api.Test;
import so.alaz.taffy.platform.ImportReport;

class CeReportTextTest {

    private static final Instant TIME = Instant.parse("2026-12-22T15:30:00Z");
    private static final String BY_HAND = "config.yml of CrazyEnchantments: Settings.InvName is not imported. Set"
        + " gui.shop.title in the lang file by hand.";
    private static final String NONE = "config.yml of CrazyEnchantments: Settings.Prefix is not imported. Glintwork"
        + " has no prefix.";
    private static final String UNREAD = "CrazyEnchantments 2.9.0 does not read these keys of config.yml:"
        + " Settings.EXP-Bug.";
    private static final CeItemSample SAMPLE = new CeItemSample(12, 12, 5, 31, 7);

    private static CeSection section(String file, boolean present, ImportReport.Builder lines) {
        return new CeSection(file, present, lines.build(),
            file.equals(CeKitCooldowns.FILE) ? CeKitCooldowns.NONE : CeSection.NOTHING);
    }

    private static CeReport small() {
        return new CeReport(List.of(
            section("config.yml", true, ImportReport.builder().read(400)
                .imported("categories.yml: common cost 20 xp_levels to 35 xp_levels").skipped(BY_HAND).skipped(NONE)
                .warning(UNREAD)),
            section("Enchantments.yml", true, ImportReport.builder().read(12).imported("viper: max-level 3 to 7")),
            section("Tinker.yml", false, ImportReport.builder()),
            section("HeadMap.yml", true, ImportReport.builder()),
            section("Data.yml", true, ImportReport.builder())));
    }

    private static CeReport unchanged() {
        return new CeReport(List.of(section("config.yml", true, ImportReport.builder().read(3).skipped(NONE))));
    }

    private static String text(boolean dryRun, CeReport report, CeItemSample sample) {
        return CeReportText.file(new CeReportText.Head(dryRun, TIME, ZoneOffset.UTC, "0.3.0"), report, sample);
    }

    private static String body(String text) {
        return text.substring(text.indexOf("== "), text.indexOf("== Next =="));
    }

    @Test
    void thePreviewFileOfASmallReportReadsAsWritten() {
        assertThat(text(true, small(), SAMPLE)).isEqualTo("""
            Glintwork import report
            Source: CrazyEnchantments
            Run: preview, nothing was written
            Time: 2026-12-22 15:30:00 +00:00
            Glintwork: 0.3.0
            Totals: 412 read, 2 to change, 2 not imported, 1 notes

            == config.yml ==
            Imported:
              + categories.yml: common cost 20 xp_levels to 35 xp_levels
            Set by hand:
              - %s
            Not imported:
              - %s
            Notes:
              ! %s

            == Enchantments.yml ==
            Imported:
              + viper: max-level 3 to 7

            == Tinker.yml ==
            Not found.

            == HeadMap.yml ==
            Nothing to report.

            == Data.yml ==
            It holds no kit cooldowns.

            == Items ==
            Players online: 12
            Players counted: 12
            Players with CrazyEnchantments items: 5
            Enchanted items: 31
            Stacks of books, dust, scrolls and other tokens: 7
            %s
            Glintwork reads an item in the CrazyEnchantments format when it is next used.
            The import changes no item.

            == Next ==
            %s
            """.formatted(BY_HAND, NONE, UNREAD, "Counted in inventories, armor and off hands. Items in chests, ender"
            + " chests and on players who are offline are not counted.", "Run /glintwork import crazyenchantments"
            + " apply to make these changes. Each changed file is copied to backups/import first."));
    }

    @Test
    void theApplyFileDiffersFromThePreviewOnlyInItsHeadAndItsLastSection() {
        String preview = text(true, small(), SAMPLE);
        String apply = text(false, small(), SAMPLE);

        assertThat(body(apply)).isEqualTo(body(preview));
        assertThat(apply).startsWith("Glintwork import report\nSource: CrazyEnchantments\nRun: apply\n"
            + "Time: 2026-12-22 15:30:00 +00:00\nGlintwork: 0.3.0\n"
            + "Totals: 412 read, 2 changed, 2 not imported, 1 notes\n\n== config.yml ==\n");
        assertThat(apply).endsWith("\n== Next ==\nRun /glintwork reload to put the changed files in effect.\n");
        assertThat(preview).contains("Run: preview, nothing was written\n");
    }

    @Test
    void theTimeIsGivenInTheZoneOfTheServerWithItsOffset() {
        String text = CeReportText.file(new CeReportText.Head(true, Instant.parse("2026-12-23T05:26:32Z"),
            ZoneId.of("America/Los_Angeles"), "0.3.0"), small(), SAMPLE);

        assertThat(text).contains("\nTime: 2026-12-22 21:26:32 -08:00\n");
    }

    @Test
    void aSectionWithoutALineSaysWhetherTheFileIsThere() {
        String text = text(true, small(), SAMPLE);

        assertThat(text).contains("== Tinker.yml ==\nNot found.\n\n")
            .contains("== HeadMap.yml ==\nNothing to report.\n\n")
            .contains("== Data.yml ==\nIt holds no kit cooldowns.\n\n");
        assertThat(text(true, new CeReport(List.of(section("Data.yml", false, ImportReport.builder()))), SAMPLE))
            .contains("== Data.yml ==\nNot found.\n\n");
    }

    @Test
    void aHeadingWithoutALineIsLeftOut() {
        String text = text(true, new CeReport(List.of(section("Enchantment-Types.yml", true, ImportReport.builder()
            .skipped("lang has two files for the language pt_br, so no name or description is imported. Remove one,"
                + " then import again.").warning(CeConfigFixture.UNSOLD).warning("a note")))), SAMPLE);

        assertThat(text).contains("== Enchantment-Types.yml ==\nSet by hand:\n  - " + CeConfigFixture.UNSOLD
            + "\nFix, then import again:\n  - lang has two files for the language pt_br, so no name or description is"
            + " imported. Remove one, then import again.\nNotes:\n  ! a note\n\n== Items ==");
        assertThat(text).doesNotContain("Imported:").doesNotContain("Not imported:");
    }

    @Test
    void aLineOfSeveralLinesKeepsItsOtherLinesBehindTheFirst() {
        String text = text(true, new CeReport(List.of(section("GKitz.yml", true, ImportReport.builder()
            .warning("GKitz.yml of CrazyEnchantments has errors, so no kit is imported: while parsing\r\n in line"
                + " 1")))), SAMPLE);

        assertThat(text).contains("Notes:\n  ! GKitz.yml of CrazyEnchantments has errors, so no kit is imported: while"
            + " parsing\n     in line 1\n\n== Items ==");
    }

    @Test
    void aReportThatChangesNothingSaysSoInItsHead() {
        String preview = text(true, unchanged(), SAMPLE);
        String apply = text(false, unchanged(), SAMPLE);

        assertThat(preview).contains("Totals: 3 read, 0 to change, 1 not imported, 0 notes\n"
            + "An apply would change no file of Glintwork.\n\n== config.yml ==\n");
        assertThat(apply).contains("Totals: 3 read, 0 changed, 1 not imported, 0 notes\n"
            + "No file of Glintwork was changed.\n\n== config.yml ==\n");
        assertThat(preview).endsWith("\n== Next ==\nNothing to do.\n");
        assertThat(apply).endsWith("\n== Next ==\nNothing to do.\n");
        assertThat(text(true, small(), SAMPLE)).doesNotContain("would change no file");
        assertThat(text(false, small(), SAMPLE)).doesNotContain("No file of Glintwork was changed.");
    }

    @Test
    void theItemsSectionSaysWhatWasCounted() {
        String reads = "Glintwork reads an item in the CrazyEnchantments format when it is next used.\n"
            + "The import changes no item.\n\n== Next ==";

        assertThat(text(true, unchanged(), CeItemSample.UNKNOWN))
            .contains("== Items ==\nThe items of the players online could not be counted.\n\n== Next ==");
        assertThat(text(true, unchanged(), new CeItemSample(0, 0, 0, 0, 0)))
            .contains("== Items ==\nNo player was online, so no item was counted.\n" + reads);
        assertThat(text(true, unchanged(), SAMPLE)).contains("== Items ==\nPlayers online: 12\nPlayers counted: 12\n"
            + "Players with CrazyEnchantments items: 5\nEnchanted items: 31\n"
            + "Stacks of books, dust, scrolls and other tokens: 7\nCounted in inventories, armor and off hands.")
            .contains("are not counted.\n" + reads);
        assertThat(text(true, unchanged(), new CeItemSample(12, 10, 4, 20, 3)))
            .contains("Players online: 12\nPlayers counted: 10\nPlayers with CrazyEnchantments items: 4\n");
    }

    @Test
    void theTextHasLineFeedsOnlyAndNoDash() {
        for (String text : List.of(text(true, small(), SAMPLE), text(false, small(), SAMPLE),
            text(false, unchanged(), CeItemSample.UNKNOWN), text(true, unchanged(), new CeItemSample(0, 0, 0, 0, 0)))) {
            assertThat(text).doesNotContain("\r").doesNotContain("\t").doesNotContain("\u2013")
                .doesNotContain("\u2014").endsWith("\n").doesNotEndWith("\n\n");
        }
    }

    @Test
    void aReportThatChangesNothingBecauseOfAnErrorSaysWhatToDoNext() {
        String broken = "Viper: enchantments/viper.yml has errors. Fix it, then import again.";
        CeReport waiting = new CeReport(List.of(section("Enchantments.yml", true,
            ImportReport.builder().read(1).skipped(broken))));
        CeReport unread = new CeReport(List.of(section("Enchantments.yml", true, ImportReport.builder()
            .warning("Enchantments.yml of CrazyEnchantments has errors, so no enchantment is imported: while"
                + " parsing"))));

        for (boolean dryRun : new boolean[] {true, false}) {
            assertThat(text(dryRun, waiting, SAMPLE)).contains("Fix, then import again:\n  - " + broken + "\n")
                .endsWith("\n== Next ==\nFix what the lines above name, then run the import again.\n")
                .doesNotContain("Nothing to do.");
            assertThat(text(dryRun, unread, SAMPLE))
                .endsWith("\n== Next ==\nFix what the lines above name, then run the import again.\n");
        }
        assertThat(waiting.open()).isTrue();
        assertThat(unchanged().open()).isFalse();
        assertThat(small().open()).isFalse();
    }

    @Test
    void aLineThatEndsInALineFeedOrHoldsABlankLineLeavesNoLineOfSpaces() {
        String text = text(true, new CeReport(List.of(section("Enchantments.yml", true, ImportReport.builder()
            .warning("Enchantments.yml of CrazyEnchantments has errors, so no enchantment is imported: while parsing\n"
                + " in line 1 \n\n    ^\n")))), SAMPLE);

        assertThat(text)
            .contains("no enchantment is imported: while parsing\n     in line 1\n        ^\n\n== Items ==");
        assertThat(text.lines()).noneMatch(line -> !line.isEmpty() && line.isBlank())
            .noneMatch(line -> line.endsWith(" "));
    }

    @Test
    void anApplyThatOnlyTurnedTheAliasesOnNamesTheRestart() {
        CeReport report = new CeReport(List.of(section("config.yml", true, ImportReport.builder()
            .imported("config.yml: import.ce-aliases false to true"))));

        assertThat(text(false, report, SAMPLE)).endsWith("\n== Next ==\nRestart the server without CrazyEnchantments"
            + " to put import.ce-aliases in effect.\n");
        assertThat(text(true, report, SAMPLE)).contains("\n== Next ==\nRun /glintwork import crazyenchantments apply");
    }

    @Test
    void anApplyThatOnlyImportedKitCooldownsNamesNoReload() {
        String line = "2 running kit cooldowns of 1 player are imported with their end times.";
        CeReport report = new CeReport(List.of(section("Data.yml", true, ImportReport.builder().read(2)
            .imported(line).imported(1))));
        CeReport withKits = new CeReport(List.of(section("GKitz.yml", true, ImportReport.builder()
            .imported("Kit Scout is imported as kits/scout.yml: 1 item, 0 preview items, 0 commands, cooldown 1h.")),
            section("Data.yml", true, ImportReport.builder().read(2).imported(line).imported(1))));

        assertThat(text(false, report, SAMPLE)).contains("Totals: 2 read, 2 changed, 0 not imported, 0 notes\n\n")
            .contains("== Data.yml ==\nImported:\n  + " + line + "\n\n").endsWith("\n== Next ==\nNothing to do.\n");
        assertThat(text(false, withKits, SAMPLE)).endsWith("\n== Next ==\nRun /glintwork reload to put the changed"
            + " files in effect.\n");
        assertThat(text(true, report, SAMPLE)).contains("\n== Next ==\nRun /glintwork import crazyenchantments apply");
    }

    @Test
    void anApplyThatOnlyImportedKitCooldownsBesideALineToFixAsksForTheFix() {
        String line = "1 running kit cooldown of 1 player is imported with its end time.";
        CeReport report = new CeReport(List.of(
            section("Tinker.yml", true, ImportReport.builder().warning("Tinker.yml of CrazyEnchantments has errors,"
                + " so no tinkerer amount is imported: while parsing")),
            section("Data.yml", true, ImportReport.builder().read(1).imported(line))));

        assertThat(text(false, report, SAMPLE)).contains("== Data.yml ==\nImported:\n  + " + line + "\n\n")
            .endsWith("\n== Next ==\nFix what the lines above name, then run the import again.\n");
    }

    @Test
    void anApplyThatChangedFilesAndTurnedTheAliasesOnNamesTheReloadAndTheRestart() {
        CeReport report = new CeReport(List.of(section("config.yml", true, ImportReport.builder()
            .imported("categories.yml: common cost 20 xp_levels to 35 xp_levels")
            .imported("config.yml: import.ce-aliases false to true"))));

        assertThat(text(false, report, SAMPLE)).endsWith("\n== Next ==\nRun /glintwork reload to put the changed files"
            + " in effect.\nRestart the server without CrazyEnchantments to put import.ce-aliases in effect.\n");
        assertThat(text(true, report, SAMPLE)).endsWith("\n== Next ==\nRun /glintwork import crazyenchantments apply"
            + " to make these changes. Each changed file is copied to backups/import first.\n");
    }
}
