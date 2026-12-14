package so.alaz.glintwork.definition;

import java.util.function.Supplier;
import java.util.logging.Logger;
import so.alaz.taffy.config.ConfigHolder;
import so.alaz.taffy.config.ConfigLoadException;

/**
 * Holds the {@link EnchantmentRegistry} in effect.
 *
 * <p>The first load puts every file that loads in effect and logs the errors of the others. A reload is all or
 * nothing: when any file has an error, the errors are logged and the snapshot in effect stays.
 *
 * <p>{@link #get()} may be called from any thread. A load blocks the calling thread on file reads, and reloads
 * never overlap.
 */
public final class DefinitionStore implements Supplier<EnchantmentRegistry> {

    private final DefinitionLoader loader;
    private final Logger logger;
    private final ConfigHolder<EnchantmentRegistry> holder;
    private volatile boolean started;

    private DefinitionStore(DefinitionLoader loader, Logger logger) throws ConfigLoadException {
        this.loader = loader;
        this.logger = logger;
        this.holder = ConfigHolder.load(this::read, logger::warning);
        this.started = true;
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
        return holder.get();
    }

    /**
     * Reads the folder again and puts the new snapshot in effect when no file has an error.
     *
     * @return {@code true} when the new snapshot is in effect
     */
    public boolean reload() {
        return holder.reload();
    }

    private EnchantmentRegistry read() throws ConfigLoadException {
        DefinitionLoader.Result result = loader.load();
        result.lines().forEach(logger::severe);
        int failed = result.failedFiles();
        if (failed > 0 && started) {
            throw new ConfigLoadException(failed + (failed == 1 ? " enchantment file has" : " enchantment files have")
                + " errors, listed above");
        }
        int size = result.registry().size();
        logger.info("Loaded " + size + (size == 1 ? " enchantment" : " enchantments")
            + (failed == 0 ? "." : "; " + failed + (failed == 1 ? " file has" : " files have")
            + " errors and " + (failed == 1 ? "was" : "were") + " not loaded."));
        return result.registry();
    }
}
