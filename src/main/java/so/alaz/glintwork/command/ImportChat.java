package so.alaz.glintwork.command;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import so.alaz.glintwork.ce.CeAliasSwitch;
import so.alaz.taffy.platform.ImportReport;

/** The chat lines of an import, as message keys with their placeholders. */
final class ImportChat {

    /** The most lines of one kind that chat shows when a report file holds every line. */
    static final int CAP = 12;

    private ImportChat() {
    }

    /**
     * One message.
     *
     * @param key the key of the message
     * @param details the placeholders of the message
     */
    record Line(String key, Map<String, String> details) {
    }

    /**
     * The messages of an import in the order they are sent. Every line is shown when no report file was written.
     * An apply that changed nothing a reload puts in effect does not name the reload. An apply that turned
     * {@code import.ce-aliases} on names the restart.
     *
     * @param name the display name of the source
     * @param source the id the sender typed
     * @param dryRun whether nothing was changed
     */
    static List<Line> lines(ImportOutcome outcome, String name, String source, boolean dryRun) {
        ImportReport report = outcome.report();
        List<Line> lines = new ArrayList<>();
        lines.add(new Line(dryRun ? "command.import.preview" : "command.import.done", Map.of("source", name,
            "read", Integer.toString(report.read()), "imported", Integer.toString(report.importedCount()),
            "skipped", Integer.toString(report.skippedCount()),
            "warnings", Integer.toString(report.warnings().size()))));
        int cap = outcome.file() == null ? Integer.MAX_VALUE : CAP;
        capped("command.import.imported", report.imported(), cap, lines);
        capped("command.import.skipped", report.skipped(), cap, lines);
        capped("command.import.warning", report.warnings(), cap, lines);
        outcome.notes().forEach(note -> lines.add(new Line("command.import.note", Map.of("line", note))));
        if (outcome.file() != null) {
            lines.add(new Line("command.import.file", Map.of("file", outcome.file())));
        }
        if (outcome.problem() != null) {
            lines.add(new Line("command.import.file-failed", Map.of("reason", outcome.problem())));
        }
        if (report.importedCount() > 0) {
            if (dryRun) {
                lines.add(new Line("command.import.apply", Map.of("source", source)));
            } else {
                if (CeAliasSwitch.reloads(report)) {
                    lines.add(new Line("command.import.reload", Map.of("source", source)));
                }
                if (CeAliasSwitch.restarts(report)) {
                    lines.add(new Line("command.import.restart", Map.of()));
                }
            }
        } else {
            lines.add(new Line(outcome.open() ? "command.import.open" : "command.import.nothing", Map.of()));
        }
        return lines;
    }

    private static void capped(String key, List<String> held, int cap, List<Line> lines) {
        held.stream().limit(cap).forEach(line -> lines.add(new Line(key, Map.of("line", line))));
        if (held.size() > cap) {
            lines.add(new Line("command.import.more", Map.of("count", Integer.toString(held.size() - cap))));
        }
    }
}
