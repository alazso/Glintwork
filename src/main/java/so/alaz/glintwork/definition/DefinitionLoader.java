package so.alaz.glintwork.definition;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import java.util.logging.Logger;
import org.jetbrains.annotations.Nullable;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.ConfigUpgrade;
import so.alaz.taffy.config.YamlFolder;

/**
 * Reads the folder of definition files into one {@link EnchantmentRegistry}. Each {@code .yml} file directly in
 * the folder is one enchantment. A file with an error is left out and the others load. A conflict with an
 * enchantment that did not load is a warning and is taken out of the definition, which still loads.
 * {@link #load(EnchantmentRegistry)} puts the definition an earlier snapshot holds in the place of a file that is
 * left out.
 *
 * <p>A load blocks the calling thread on file reads. A file of an older layout version is upgraded and saved
 * during a load, as {@link YamlFolder} describes.
 */
public final class DefinitionLoader {

    private static final String SUFFIX = ".yml";

    private final YamlFolder folder;
    private final DefinitionParser parser;

    /**
     * @param folder the folder of definition files, which need not exist
     * @param parser parses each file
     * @param logger receives a line for each file that was upgraded to the current layout version
     */
    public DefinitionLoader(Path folder, DefinitionParser parser, Logger logger) {
        this.folder = new YamlFolder(folder, logger, DefinitionParser.VERSION_KEY, DefinitionParser.VERSION,
            ConfigUpgrade.none(), false);
        this.parser = Objects.requireNonNull(parser, "parser");
    }

    /**
     * What one load gave.
     *
     * @param registry the enchantments that loaded, and those of {@code kept}
     * @param problems every error and warning, in the order of the file names, with those that span files last
     * @param summaries the one line the folder gave for each file it could not read; a record of
     *     {@code problems} without a path whose message is one of them is the summary record of its file
     * @param failedFiles how many files have an error
     * @param kept the ids of the files with an error whose definition in {@code registry} comes from the
     *     earlier snapshot
     */
    public record Result(EnchantmentRegistry registry, List<ConfigProblem> problems, Set<String> summaries,
                         int failedFiles, Set<String> kept) {

        /** Copies {@code problems}, {@code summaries} and {@code kept}. */
        public Result {
            problems = List.copyOf(problems);
            summaries = Set.copyOf(summaries);
            kept = Set.copyOf(kept);
        }

        /**
         * One line for each error and warning, starting with the name of its file, with {@code warning: } before
         * the message of a warning. A file that failed without a detailed error, such as one that is not valid YAML,
         * gives its one summary line.
         */
        public List<String> lines() {
            return select(null);
        }

        /** One line for each problem of {@code severity}, as {@link #lines()} gives it but without a label. */
        public List<String> lines(ConfigProblem.Severity severity) {
            return select(severity);
        }

        /**
         * The lines of the problems of {@code severity}, or of every problem with warnings labelled when it is
         * {@code null}.
         */
        private List<String> select(@Nullable ConfigProblem.Severity severity) {
            Set<String> detailed = new TreeSet<>();
            for (ConfigProblem problem : problems) {
                if (problem.file() != null && !summary(problem)) {
                    detailed.add(problem.file());
                }
            }
            List<String> lines = new ArrayList<>();
            for (ConfigProblem problem : problems) {
                if (severity != null && problem.severity() != severity) {
                    continue;
                }
                if (!summary(problem)) {
                    String message = severity == null && problem.severity() == ConfigProblem.Severity.WARNING
                        ? "warning: " + problem.message() : problem.message();
                    lines.add(problem.file() == null ? message : problem.file() + ": " + message);
                } else if (!detailed.contains(problem.file())) {
                    lines.add(problem.message());
                }
            }
            return lines;
        }

        private boolean summary(ConfigProblem problem) {
            return problem.path() == null && problem.file() != null && summaries.contains(problem.message());
        }
    }

    /**
     * Reads every file of the folder.
     *
     * @throws ConfigLoadException when the folder cannot be listed
     */
    public Result load() throws ConfigLoadException {
        return load(EnchantmentRegistry.EMPTY);
    }

    /**
     * Reads every file of the folder. A file with an error whose id is in {@code previous} gives the definition
     * {@code previous} holds. A file that no longer exists gives nothing.
     *
     * @param previous the snapshot that definitions of files with an error are taken from
     * @throws ConfigLoadException when the folder cannot be listed
     */
    public Result load(EnchantmentRegistry previous) throws ConfigLoadException {
        YamlFolder.Report<EnchantmentDefinition> report = folder.loadReport(parser::parse);
        Map<String, EnchantmentDefinition> loaded = new LinkedHashMap<>(report.entries());
        List<ConfigProblem> problems = new ArrayList<>(report.problems());
        int failed = report.errors().size();
        Set<String> keptIds = new TreeSet<>();
        for (ConfigProblem problem : report.problems()) {
            String id = id(problem.file());
            if (id != null && !loaded.containsKey(id)) {
                previous.find(id).ifPresent(definition -> {
                    loaded.put(id, definition);
                    keptIds.add(id);
                });
            }
        }

        String fix = "use the id of an enchantment that loads, or remove it";
        for (EnchantmentDefinition definition : List.copyOf(loaded.values())) {
            String id = definition.id();
            List<String> missing = definition.conflicts().stream()
                .filter(other -> !loaded.containsKey(other))
                .sorted()
                .toList();
            if (missing.isEmpty()) {
                continue;
            }
            Set<String> kept = new TreeSet<>(definition.conflicts());
            missing.forEach(kept::remove);
            loaded.put(id, new EnchantmentDefinition(id, definition.enabled(), definition.maxLevel(),
                definition.groups(), definition.slots(), definition.categories(), kept, definition.triggers(),
                definition.passives(), definition.mechanicUse()));
            if (keptIds.contains(id)) {
                continue;
            }
            for (String other : missing) {
                problems.add(new ConfigProblem(id + ".yml", "conflicts", ConfigProblem.Severity.WARNING,
                    "conflicts lists " + other + ", which is not an enchantment that loaded, so the conflict does"
                        + " not apply; " + fix + ".", fix));
            }
        }
        return new Result(EnchantmentRegistry.of(loaded.values()), problems, Set.copyOf(report.errors()), failed,
            keptIds);
    }

    /** The id a file name gives, or {@code null} when the name does not end in {@code .yml}. */
    private static @Nullable String id(@Nullable String file) {
        int length = file == null ? 0 : file.length() - SUFFIX.length();
        return length > 0 && file.regionMatches(true, length, SUFFIX, 0, SUFFIX.length())
            ? file.substring(0, length) : null;
    }
}
