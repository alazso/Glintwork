package so.alaz.glintwork.definition;

import java.util.function.Supplier;
import java.util.logging.Logger;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;

/**
 * Holds the {@link EnchantmentRegistry} in effect, and what the load that put it in effect made of each file.
 *
 * <p>Every load is per file: the errors of a file are logged with its name and do not stop the other files from
 * taking effect. The first load leaves a file with an error out. A reload keeps the definition in effect for a
 * file that has an error, as {@link DefinitionLoader#load(EnchantmentRegistry)} describes, and leaves out a file
 * with an error that had no definition in effect. An enchantment whose file is gone is dropped.
 *
 * <p>{@link #get()} and {@link #last()} may be called from any thread, and {@link #last()} gives the snapshot and
 * the files of the same load. A load blocks the calling thread on file reads, and reloads never overlap.
 */
public final class DefinitionStore implements Supplier<EnchantmentRegistry> {

    private final DefinitionLoader loader;
    private final Logger logger;
    private volatile DefinitionLoader.Result last;

    private DefinitionStore(DefinitionLoader loader, Logger logger) throws ConfigLoadException {
        this.loader = loader;
        this.logger = logger;
        this.last = logged(loader.load());
    }

    /**
     * Runs the first load.
     *
     * @param loader reads the folder, now and on every {@link #reload()}
     * @param logger receives the error lines and one summary line for each load
     * @throws ConfigLoadException when the folder cannot be listed
     */
    public static DefinitionStore load(DefinitionLoader loader, Logger logger) throws ConfigLoadException {
        return new DefinitionStore(loader, logger);
    }

    /** The snapshot in effect. */
    @Override
    public EnchantmentRegistry get() {
        return last.registry();
    }

    /** The load that put the snapshot in effect: the snapshot, its problems and what it made of each file. */
    public DefinitionLoader.Result last() {
        return last;
    }

    /**
     * Reads the folder again and puts the new snapshot in effect. When the folder cannot be listed, the snapshot
     * in effect stays.
     *
     * @return {@code true} when no file has an error, so every file is in effect as it now reads
     */
    public synchronized boolean reload() {
        try {
            DefinitionLoader.Result result = logged(loader.load(last.registry()));
            last = result;
            return result.failedFiles() == 0;
        } catch (ConfigLoadException failure) {
            logger.warning("The enchantments in effect stay, because the reload failed: " + failure.getMessage());
            return false;
        }
    }

    private DefinitionLoader.Result logged(DefinitionLoader.Result result) {
        result.lines(ConfigProblem.Severity.ERROR).forEach(logger::severe);
        result.lines(ConfigProblem.Severity.WARNING).forEach(logger::warning);
        int failed = result.failedFiles();
        int kept = result.kept().size();
        int left = failed - kept;
        int size = result.registry().size();
        String errors = "";
        if (failed > 0) {
            errors = "; " + failed + (failed == 1 ? " file has" : " files have") + " errors";
            if (kept == 0) {
                errors += " and " + (failed == 1 ? "was" : "were") + " not loaded";
            } else if (left == 0) {
                errors += " and " + (failed == 1 ? "keeps" : "keep") + " what was in effect before";
            } else {
                errors += ": " + kept + (kept == 1 ? " keeps" : " keep") + " what was in effect before, " + left
                    + (left == 1 ? " was" : " were") + " not loaded";
            }
        }
        logger.info("Loaded " + size + (size == 1 ? " enchantment" : " enchantments") + errors + ".");
        return result;
    }
}
