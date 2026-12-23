package so.alaz.glintwork.command;

import java.util.concurrent.CompletableFuture;
import so.alaz.taffy.platform.Importer;

/** Runs an import for the import command. */
@FunctionalInterface
public interface ImportRunner {

    /**
     * Runs {@code importer} and gives what the sender is shown.
     *
     * @param dryRun whether no file of the plugin is changed
     */
    CompletableFuture<ImportOutcome> run(Importer importer, boolean dryRun);
}
