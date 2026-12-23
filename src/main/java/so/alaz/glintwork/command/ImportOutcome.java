package so.alaz.glintwork.command;

import java.util.List;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.ImportReport;

/**
 * What an import gives the sender of the import command.
 *
 * @param report the report of the run
 * @param notes lines shown after the report that count nothing
 * @param file the report file as the sender is told it, or null when none was written
 * @param problem why no report file was written, or null
 * @param open whether a line of the report names something to fix before the import can write a value
 */
public record ImportOutcome(ImportReport report, List<String> notes, @Nullable String file,
                            @Nullable String problem, boolean open) {

    public ImportOutcome {
        notes = List.copyOf(notes);
    }
}
