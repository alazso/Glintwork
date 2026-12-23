package so.alaz.glintwork.ce;

import java.util.List;
import so.alaz.taffy.platform.ImportReport;

/**
 * The report of one run of the import, file by file in the order the files are imported.
 *
 * @param sections one section for each file of CrazyEnchantments
 */
public record CeReport(List<CeSection> sections) {

    public CeReport {
        sections = List.copyOf(sections);
    }

    /**
     * Whether a line names something to fix before the import can write a value: a file with errors, a file that
     * could not be read or written, or a value that another import writes.
     */
    public boolean open() {
        return sections.stream().map(CeSection::lines).anyMatch(lines ->
            lines.skipped().stream().anyMatch(CeLineKind::open)
                || lines.warnings().stream().anyMatch(CeLineKind::open));
    }

    /** The lines of every section as one report, in the order of the sections. */
    public ImportReport flat() {
        ImportReport.Builder report = ImportReport.builder();
        for (CeSection section : sections) {
            ImportReport lines = section.lines();
            report.read(lines.read());
            lines.imported().forEach(report::imported);
            report.imported(lines.importedCount() - lines.imported().size());
            lines.skipped().forEach(report::skipped);
            report.skipped(lines.skippedCount() - lines.skipped().size());
            lines.warnings().forEach(report::warning);
        }
        return report.build();
    }
}
