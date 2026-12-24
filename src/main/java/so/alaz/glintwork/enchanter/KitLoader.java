package so.alaz.glintwork.enchanter;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.function.Function;
import java.util.logging.Logger;
import java.util.stream.Stream;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.definition.ProblemLines;
import so.alaz.glintwork.definition.ShippedFolder;
import so.alaz.glintwork.item.Eligibility;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.ConfigUpgrade;
import so.alaz.taffy.config.YamlFolder;

/**
 * Reads the folder of kit files. Each {@code .yml} file directly in the folder is one kit. A file with an error
 * gives no kit and the others load.
 *
 * <p>A load blocks the calling thread on file reads. A file of an older layout version, or without one, is
 * upgraded and saved during a load, as {@link YamlFolder} describes.
 */
public final class KitLoader {

    /** The name of the folder of kit files in the data folder and in the plugin jar. */
    public static final String FOLDER = "kits";

    /** The file in the data folder that lists the kit files the server received. */
    public static final String RECEIVED = "received-kits.txt";

    private static final ShippedFolder SHIPPED = new ShippedFolder(FOLDER + "/", RECEIVED, List.of(
        "# The kit files this server received, from the jar or from an import. Each is written once, so a file you",
        "# delete stays deleted. Remove a line to get that file back at the next start or the next import."));
    private static final String PREFIX = FOLDER + "/";
    private static final String SUFFIX = ".yml";

    private final Path folder;
    private final YamlFolder files;
    private final KitParser parser;

    /**
     * @param folder the folder of kit files, which need not exist
     * @param parser parses each file
     * @param logger receives a line for each file that was upgraded to the current layout version
     */
    public KitLoader(Path folder, KitParser parser, Logger logger) {
        this.folder = Objects.requireNonNull(folder, "folder");
        this.files = new YamlFolder(folder, logger, KitParser.VERSION_KEY, KitParser.VERSION, ConfigUpgrade.none(),
            false);
        this.parser = Objects.requireNonNull(parser, "parser");
    }

    /**
     * What one load gave.
     *
     * @param kits the kits that loaded, by id and sorted by id
     * @param problems every error and warning, in the order of the file names
     * @param summaries the one line the folder gave for each file it could not read; a record of
     *     {@code problems} without a path whose message is one of them is the summary record of its file
     * @param failed the ids of the files with an error, sorted
     */
    public record Result(Map<String, Kit> kits, List<ConfigProblem> problems, Set<String> summaries,
                         Set<String> failed) {

        /** Copies every collection. */
        public Result {
            kits = Collections.unmodifiableMap(new TreeMap<>(kits));
            problems = List.copyOf(problems);
            summaries = Set.copyOf(summaries);
            failed = Collections.unmodifiableSet(new TreeSet<>(failed));
        }

        /**
         * One line for each error and warning, starting with {@code kits/} and the name of its file, with
         * {@code warning: } before the message of a warning. A file that failed without a detailed error, such as
         * one that is not valid YAML, gives its one summary line.
         */
        public List<String> lines() {
            return ProblemLines.select(problems, summaries, null, PREFIX);
        }

        /** One line for each problem of {@code severity}, as {@link #lines()} gives it but without a label. */
        public List<String> lines(ConfigProblem.Severity severity) {
            return ProblemLines.select(problems, summaries, severity, PREFIX);
        }
    }

    /**
     * Creates the {@code kits} folder of {@code dataFolder} and writes each kit file of the plugin jar into it once,
     * as {@link ShippedFolder} describes, with {@link #RECEIVED} as the record. A failure is a warning for the
     * logger and stops nothing.
     *
     * @param shipped opens a file inside the plugin jar by name, or gives {@code null} when the jar has none
     * @param logger receives one line when a file was written
     * @return the {@code kits} folder
     */
    public static Path writeShipped(Path dataFolder, Function<String, @Nullable InputStream> shipped, Logger logger) {
        Path folder = dataFolder.resolve(FOLDER);
        try {
            Files.createDirectories(folder);
            int written = SHIPPED.write(dataFolder, folder, shipped).size();
            if (written > 0) {
                logger.info("Wrote " + written + " default kit " + (written == 1 ? "file." : "files."));
            }
        } catch (IOException failure) {
            logger.warning("The default kit files could not be written: " + failure.getClass().getSimpleName() + " "
                + failure.getMessage());
        }
        return folder;
    }

    /**
     * The names of the kit files {@link #RECEIVED} in {@code dataFolder} lists, such as {@code hero.yml}.
     *
     * @throws IOException when the record file cannot be read
     */
    public static Set<String> received(Path dataFolder) throws IOException {
        return SHIPPED.received(dataFolder);
    }

    /**
     * Adds the kit files {@code names}, such as {@code hero.yml}, to {@link #RECEIVED} in {@code dataFolder}, so that
     * none of them is written again once deleted, with a copy of the record as it was in {@code backups}, as
     * {@link ShippedFolder#record} describes.
     *
     * @param keep the number of copies of the record kept in {@code backups}, 1 to 1000
     * @throws IOException when the record file cannot be read, copied or written
     */
    public static void record(Path dataFolder, Collection<String> names, Path backups, int keep) throws IOException {
        SHIPPED.record(dataFolder, names, backups, keep);
    }

    /**
     * Reads every file of the folder.
     *
     * @throws ConfigLoadException when the folder cannot be listed
     */
    public Result load() throws ConfigLoadException {
        return load(parser);
    }

    /**
     * Reads every file of the folder as {@link #load()} does, with the items checked against {@code policy} in the
     * place of the enchantment policy of the parser.
     *
     * @throws ConfigLoadException when the folder cannot be listed
     */
    public Result load(Eligibility policy) throws ConfigLoadException {
        return load(parser.with(policy));
    }

    private Result load(KitParser parser) throws ConfigLoadException {
        YamlFolder.Report<Kit> report = files.loadReport(parser::parse);
        Set<String> failed = new TreeSet<>();
        for (ConfigProblem problem : report.problems()) {
            String file = problem.file();
            if (problem.severity() == ConfigProblem.Severity.ERROR && file != null) {
                failed.add(file.toLowerCase(Locale.ROOT).endsWith(SUFFIX)
                    ? file.substring(0, file.length() - SUFFIX.length()) : file);
            }
        }
        return new Result(report.entries(), report.problems(), Set.copyOf(report.errors()), failed);
    }

    /** The files of the folder a load reads, sorted by name. None when the folder cannot be listed. */
    public List<Path> files() {
        if (!Files.isDirectory(folder)) {
            return List.of();
        }
        try (Stream<Path> listed = Files.list(folder)) {
            return listed.filter(file -> {
                String name = file.getFileName().toString();
                return !name.startsWith(".") && name.toLowerCase(Locale.ROOT).endsWith(SUFFIX)
                    && Files.isRegularFile(file);
            }).sorted().toList();
        } catch (IOException unreadable) {
            return List.of();
        }
    }
}
