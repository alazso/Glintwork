package so.alaz.glintwork.ce;

import java.time.Instant;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import so.alaz.glintwork.ServerTime;
import so.alaz.taffy.platform.ImportReport;

/** Writes the text of the report file of an import. */
final class CeReportText {

    static final String NOT_FOUND = "Not found.";
    static final String NO_CHANGE_PREVIEW = "An apply would change no file of Glintwork.";
    static final String NO_CHANGE_APPLY = "No file of Glintwork was changed.";

    static final String RESTART = "Restart the server without CrazyEnchantments to put " + CeAliasSwitch.KEY
        + " in effect.";

    static final String OPEN = "Fix what the lines above name, then run the import again.";

    private CeReportText() {
    }

    /**
     * What the first lines of the file say about the run.
     *
     * @param dryRun whether nothing was written
     * @param time when the import ran
     * @param zone the time zone the file gives the time in
     * @param version the version of Glintwork
     */
    record Head(boolean dryRun, Instant time, ZoneId zone, String version) {
    }

    /** The text of the report file: LF line ends, a line feed at the end. */
    static String file(Head head, CeReport report, CeItemSample sample) {
        ImportReport flat = report.flat();
        boolean changes = flat.importedCount() > 0;
        List<String> lines = new ArrayList<>();
        lines.add("Glintwork import report");
        lines.add("Source: CrazyEnchantments");
        lines.add("Run: " + (head.dryRun() ? "preview, nothing was written" : "apply"));
        lines.add("Time: " + ServerTime.text(head.time(), head.zone()));
        lines.add("Glintwork: " + head.version());
        lines.add("Totals: " + flat.read() + " read, " + flat.importedCount()
            + (head.dryRun() ? " to change, " : " changed, ") + flat.skippedCount() + " not imported, "
            + flat.warnings().size() + " notes");
        if (!changes) {
            lines.add(head.dryRun() ? NO_CHANGE_PREVIEW : NO_CHANGE_APPLY);
        }
        for (CeSection section : report.sections()) {
            lines.add("");
            lines.add("== " + section.file() + " ==");
            section(section, lines);
        }
        lines.add("");
        lines.add("== Items ==");
        items(sample, lines);
        lines.add("");
        lines.add("== Next ==");
        if (!changes) {
            lines.add(report.open() ? OPEN : "Nothing to do.");
        } else if (head.dryRun()) {
            lines.add("Run /glintwork import " + CeImporter.ID + " apply to make these changes. Each changed file is"
                + " copied to " + CeImporter.BACKUPS + " first.");
        } else {
            if (CeAliasSwitch.reloads(flat)) {
                lines.add("Run /glintwork reload to put the changed files in effect.");
            }
            if (CeAliasSwitch.restarts(flat)) {
                lines.add(RESTART);
            }
            if (!CeAliasSwitch.reloads(flat) && !CeAliasSwitch.restarts(flat)) {
                lines.add(report.open() ? OPEN : "Nothing to do.");
            }
        }
        return String.join("\n", lines) + "\n";
    }

    private static void section(CeSection section, List<String> lines) {
        Map<CeLineKind, List<String>> kinds = new EnumMap<>(CeLineKind.class);
        ImportReport report = section.lines();
        report.imported().forEach(line -> kinds.computeIfAbsent(CeLineKind.IMPORTED, kind -> new ArrayList<>())
            .add(line));
        report.skipped().forEach(line -> kinds.computeIfAbsent(CeLineKind.of(true, line), kind -> new ArrayList<>())
            .add(line));
        report.warnings().forEach(line -> kinds.computeIfAbsent(CeLineKind.of(false, line),
            kind -> new ArrayList<>()).add(line));
        if (kinds.isEmpty()) {
            lines.add(section.present() ? section.nothing() : NOT_FOUND);
            return;
        }
        kinds.forEach((kind, held) -> {
            lines.add(kind.heading());
            held.forEach(line -> lines.add("  " + kind.mark() + " " + indented(line)));
        });
    }

    /** {@code line} without blank lines, each line after the first indented by four spaces. */
    private static String indented(String line) {
        return line.lines().map(String::stripTrailing).filter(part -> !part.isEmpty())
            .collect(Collectors.joining("\n    "));
    }

    private static void items(CeItemSample sample, List<String> lines) {
        if (sample.online() < 0) {
            lines.add(CeItemSample.NOT_COUNTED);
            return;
        }
        if (sample.online() == 0) {
            lines.add("No player was online, so no item was counted.");
        } else {
            lines.add("Players online: " + sample.online());
            lines.add("Players counted: " + sample.counted());
            lines.add("Players with CrazyEnchantments items: " + sample.holders());
            lines.add("Enchanted items: " + sample.enchanted());
            lines.add("Stacks of books, dust, scrolls and other tokens: " + sample.tokens());
            lines.add("Counted in inventories, armor and off hands. Items in chests, ender chests and on players who"
                + " are offline are not counted.");
        }
        lines.add("Glintwork reads an item in the CrazyEnchantments format when it is next used.");
        lines.add("The import changes no item.");
    }
}
