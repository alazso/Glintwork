package so.alaz.glintwork.command;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.command.ImportChat.Line;
import so.alaz.taffy.platform.ImportReport;

class ImportChatTest {

    private static final String FILE = "imports/crazyenchantments-20261222-153000-preview.txt";

    private static ImportReport report(int imported, int skipped, int warnings) {
        ImportReport.Builder report = ImportReport.builder().read(40);
        for (int line = 1; line <= imported; line++) {
            report.imported("imported " + line);
        }
        for (int line = 1; line <= skipped; line++) {
            report.skipped("skipped " + line);
        }
        for (int line = 1; line <= warnings; line++) {
            report.warning("warning " + line);
        }
        return report.build();
    }

    private static List<String> keys(List<Line> lines) {
        return lines.stream().map(Line::key).toList();
    }

    @Test
    void aShortReportShowsEveryLineThenTheFileThenWhatToRun() {
        ImportOutcome outcome = new ImportOutcome(report(2, 1, 1), List.of(), FILE, null, false);

        List<Line> preview = ImportChat.lines(outcome, "CrazyEnchantments", "crazyenchantments", true);
        List<Line> apply = ImportChat.lines(outcome, "CrazyEnchantments", "crazyenchantments", false);

        assertThat(preview).containsExactly(
            new Line("command.import.preview", Map.of("source", "CrazyEnchantments", "read", "40", "imported", "2",
                "skipped", "1", "warnings", "1")),
            new Line("command.import.imported", Map.of("line", "imported 1")),
            new Line("command.import.imported", Map.of("line", "imported 2")),
            new Line("command.import.skipped", Map.of("line", "skipped 1")),
            new Line("command.import.warning", Map.of("line", "warning 1")),
            new Line("command.import.file", Map.of("file", FILE)),
            new Line("command.import.apply", Map.of("source", "crazyenchantments")));
        assertThat(keys(apply)).startsWith("command.import.done").endsWith("command.import.file",
            "command.import.reload");
        assertThat(apply.getLast().details()).isEqualTo(Map.of("source", "crazyenchantments"));
    }

    @Test
    void moreThanTwelveLinesOfAKindAreCutWithACountOfTheRest() {
        List<Line> cut = ImportChat.lines(new ImportOutcome(report(13, 12, 30), List.of(), FILE, null, false), "CE",
            "ce", true);

        assertThat(keys(cut)).filteredOn("command.import.imported"::equals).hasSize(12);
        assertThat(keys(cut)).filteredOn("command.import.skipped"::equals).hasSize(12);
        assertThat(keys(cut)).filteredOn("command.import.warning"::equals).hasSize(12);
        assertThat(cut).filteredOn(line -> line.key().equals("command.import.more")).extracting(Line::details)
            .containsExactly(Map.of("count", "1"), Map.of("count", "18"));
        assertThat(cut.get(12)).isEqualTo(new Line("command.import.imported", Map.of("line", "imported 12")));
        assertThat(cut.get(13)).isEqualTo(new Line("command.import.more", Map.of("count", "1")));
        assertThat(cut.get(14)).isEqualTo(new Line("command.import.skipped", Map.of("line", "skipped 1")));
        assertThat(cut.get(26)).isEqualTo(new Line("command.import.warning", Map.of("line", "warning 1")));
        assertThat(cut.get(38)).isEqualTo(new Line("command.import.more", Map.of("count", "18")));
        assertThat(cut.getFirst().details()).containsEntry("imported", "13").containsEntry("warnings", "30");
        assertThat(ImportChat.CAP).isEqualTo(12);
    }

    @Test
    void aReportWithoutAChangeSaysThereIsNothingToChange() {
        ImportOutcome outcome = new ImportOutcome(report(0, 2, 0), List.of(), FILE, null, false);

        for (boolean dryRun : new boolean[] {true, false}) {
            List<Line> lines = ImportChat.lines(outcome, "CrazyEnchantments", "crazyenchantments", dryRun);

            assertThat(lines.getLast()).isEqualTo(new Line("command.import.nothing", Map.of()));
            assertThat(keys(lines)).doesNotContain("command.import.apply", "command.import.reload");
        }
    }

    @Test
    void aFileThatWasNotWrittenShowsTheReason() {
        List<Line> lines = ImportChat.lines(new ImportOutcome(report(1, 0, 0), List.of(), null, "no room", false), "CE",
            "ce", false);

        assertThat(lines).contains(new Line("command.import.file-failed", Map.of("reason", "no room")));
        assertThat(keys(lines)).doesNotContain("command.import.file").endsWith("command.import.file-failed",
            "command.import.reload");
    }

    @Test
    void anImportWithoutAFileShowsNoFileLine() {
        List<Line> lines = ImportChat.lines(new ImportOutcome(report(1, 0, 0), List.of(), null, null, false), "Other",
            "other", true);

        assertThat(keys(lines)).containsExactly("command.import.preview", "command.import.imported",
            "command.import.apply");
    }

    @Test
    void theNotesFollowTheLinesOfTheReport() {
        List<Line> lines = ImportChat.lines(new ImportOutcome(report(1, 1, 1), List.of("first note", "second note"),
            FILE, null, false), "CE", "ce", true);

        assertThat(keys(lines)).containsExactly("command.import.preview", "command.import.imported",
            "command.import.skipped", "command.import.warning", "command.import.note", "command.import.note",
            "command.import.file", "command.import.apply");
        assertThat(lines.get(4).details()).isEqualTo(Map.of("line", "first note"));
        assertThat(lines.get(5).details()).isEqualTo(Map.of("line", "second note"));
    }

    @Test
    void aReportWithoutAChangeThatNamesSomethingToFixDoesNotSayTheFilesHoldEverything() {
        ImportOutcome outcome = new ImportOutcome(report(0, 2, 0), List.of(), FILE, null, true);

        for (boolean dryRun : new boolean[] {true, false}) {
            List<Line> lines = ImportChat.lines(outcome, "CrazyEnchantments", "crazyenchantments", dryRun);

            assertThat(lines.getLast()).isEqualTo(new Line("command.import.open", Map.of()));
            assertThat(keys(lines)).doesNotContain("command.import.nothing");
        }
        assertThat(keys(ImportChat.lines(new ImportOutcome(report(1, 2, 0), List.of(), FILE, null, true), "CE", "ce",
            true))).endsWith("command.import.apply").doesNotContain("command.import.open");
    }

    @Test
    void everyLineIsShownWhenNoReportFileWasWritten() {
        for (String problem : new String[] {"no room", null}) {
            List<Line> lines = ImportChat.lines(new ImportOutcome(report(13, 30, 14), List.of(), null, problem, false),
                "CE", "ce", false);

            assertThat(keys(lines)).doesNotContain("command.import.more");
            assertThat(keys(lines)).filteredOn("command.import.imported"::equals).hasSize(13);
            assertThat(keys(lines)).filteredOn("command.import.skipped"::equals).hasSize(30);
            assertThat(keys(lines)).filteredOn("command.import.warning"::equals).hasSize(14);
            assertThat(lines).contains(new Line("command.import.skipped", Map.of("line", "skipped 30")));
        }
    }

    @Test
    void anApplyThatOnlyTurnedTheAliasesOnNamesTheRestartAndNoReload() {
        ImportReport report = ImportReport.builder().imported("config.yml: import.ce-aliases false to true").build();
        ImportOutcome outcome = new ImportOutcome(report, List.of(), FILE, null, false);

        assertThat(keys(ImportChat.lines(outcome, "CrazyEnchantments", "crazyenchantments", false)))
            .containsExactly("command.import.done", "command.import.imported", "command.import.file",
                "command.import.restart");
        assertThat(ImportChat.lines(outcome, "CrazyEnchantments", "crazyenchantments", false).getLast().details())
            .isEmpty();
        assertThat(keys(ImportChat.lines(outcome, "CrazyEnchantments", "crazyenchantments", true)))
            .endsWith("command.import.file", "command.import.apply").doesNotContain("command.import.restart");
    }

    @Test
    void anApplyThatChangedFilesAndTurnedTheAliasesOnNamesTheReloadAndTheRestart() {
        ImportReport report = ImportReport.builder().imported("categories.yml: common cost 20 xp_levels to 35"
            + " xp_levels").imported("config.yml: import.ce-aliases false to true").build();
        ImportOutcome outcome = new ImportOutcome(report, List.of(), FILE, null, false);

        assertThat(keys(ImportChat.lines(outcome, "CrazyEnchantments", "crazyenchantments", false)))
            .endsWith("command.import.file", "command.import.reload", "command.import.restart");
        assertThat(keys(ImportChat.lines(outcome, "CrazyEnchantments", "crazyenchantments", true)))
            .endsWith("command.import.file", "command.import.apply");
    }
}
