package so.alaz.glintwork.enchanter;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;
import java.util.logging.Logger;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.platform.DiagnosticReport;

/**
 * Holds the kits in effect.
 *
 * <p>Every load is per file: the errors of a file are logged with its name and do not stop the other files from
 * taking effect. A file with an error gives no kit, at the first load and at a reload alike: a kit whose file has
 * an error at a reload is withdrawn until the file is fixed, and never keeps what it had. A kit whose file is gone
 * is removed. No load throws.
 *
 * <p>{@link #get()} may be called from any thread. A load blocks the calling thread on file reads, and reloads
 * never overlap.
 */
public final class KitStore implements Supplier<Map<String, Kit>> {

    private final KitLoader loader;
    private final Logger logger;
    private volatile Map<String, Kit> kits = Map.of();
    private volatile List<String> withdrawn = List.of();

    private KitStore(KitLoader loader, Logger logger) {
        this.loader = loader;
        this.logger = logger;
    }

    /**
     * Runs the first load. When the folder cannot be listed, the store starts without a kit and the logger is told.
     *
     * @param loader reads the folder, now and on every {@link #reload()}
     * @param logger receives the error lines and one summary line for each load
     */
    public static KitStore load(KitLoader loader, Logger logger) {
        KitStore store = new KitStore(loader, logger);
        try {
            store.kits = store.logged(loader.load()).kits();
        } catch (ConfigLoadException failure) {
            logger.severe("The kits could not be read, so there is none until a reload reads them: "
                + failure.getMessage());
        }
        return store;
    }

    /** The kits in effect, by id and sorted by id, switched-off ones included. Unmodifiable. */
    @Override
    public Map<String, Kit> get() {
        return kits;
    }

    /** The kit {@code id} in effect, switched off or not. */
    public Optional<Kit> find(String id) {
        return Optional.ofNullable(kits.get(id));
    }

    /** The kits in effect that are switched on, in the order of the kit menu. */
    public List<Kit> shown() {
        return kits.values().stream().filter(Kit::enabled).sorted(Kit.MENU_ORDER).toList();
    }

    /**
     * Reads the folder again and puts the new snapshot in effect. When the folder cannot be listed, the snapshot
     * in effect stays.
     *
     * @return {@code true} when no file has an error, so every file is in effect as it now reads
     */
    public synchronized boolean reload() {
        List<String> lost = new ArrayList<>();
        try {
            Map<String, Kit> before = kits;
            KitLoader.Result result = logged(loader.load());
            for (String id : before.keySet()) {
                if (result.kits().containsKey(id)) {
                    continue;
                }
                if (result.failed().contains(id)) {
                    logger.warning("The kit " + id + " is withdrawn until " + KitLoader.FOLDER + "/" + id
                        + ".yml is fixed.");
                    lost.add(id);
                } else {
                    logger.info("The kit " + id + " is removed, because its file is gone.");
                }
            }
            kits = result.kits();
            withdrawn = List.copyOf(lost);
            return result.failed().isEmpty();
        } catch (ConfigLoadException failure) {
            withdrawn = List.of();
            logger.warning("The kits in effect stay, because the reload failed: " + failure.getMessage());
            return false;
        }
    }

    /**
     * The ids of the kits the last {@link #reload()} withdrew, sorted: those in effect before it whose file had an
     * error. Empty before the first reload.
     */
    public List<String> withdrawn() {
        return withdrawn;
    }

    /**
     * Reads the folder as a {@link #reload()} would that finds {@code policy} in effect, and puts nothing in effect.
     *
     * @param policy the enchantment policy the items are checked against, such as the one over the enchantment
     *     files as they now read
     * @return one line for each error and each warning of a kit file, starting with {@code kits/} and the name of
     *     its file, with {@code warning: } before the message of a warning; holds no error line when a reload
     *     would succeed
     */
    public List<String> validate(Eligibility policy) {
        try {
            return loader.load(policy).lines();
        } catch (ConfigLoadException failure) {
            return List.of(String.valueOf(failure.getMessage()));
        }
    }

    /** The kit files a load reads, sorted by name. */
    public List<Path> files() {
        return loader.files();
    }

    /** The lines of the diagnostics about the kits in effect. */
    public List<DiagnosticReport.Line> diagnostics() {
        Map<String, Kit> held = kits;
        List<DiagnosticReport.Line> lines = new ArrayList<>();
        lines.add(new DiagnosticReport.Line("Kits loaded", Integer.toString(held.size())));
        lines.add(new DiagnosticReport.Line("Kits switched off",
            Long.toString(held.values().stream().filter(kit -> !kit.enabled()).count())));
        lines.add(new DiagnosticReport.Line("Kits whose bypass-policy sets a rule aside",
            Long.toString(held.values().stream().filter(kit -> !kit.setAside().isEmpty()).count())));
        return lines;
    }

    private KitLoader.Result logged(KitLoader.Result result) {
        result.lines(ConfigProblem.Severity.ERROR).forEach(logger::severe);
        result.lines(ConfigProblem.Severity.WARNING).forEach(logger::warning);
        result.kits().values().stream().filter(kit -> !kit.setAside().isEmpty()).forEach(kit -> logger.info("Kit "
            + kit.id() + ": bypass-policy sets aside " + String.join(", ", kit.setAside()) + "."));
        int size = result.kits().size();
        int failed = result.failed().size();
        logger.info("Loaded " + size + (size == 1 ? " kit" : " kits") + (failed == 0 ? "" : "; " + failed
            + (failed == 1 ? " file has errors and gives no kit" : " files have errors and give no kit")) + ".");
        return result;
    }
}
