package so.alaz.glintwork.definition;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.TreeMap;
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
 * left out. Each load also says what it made of each file, as {@link DefinitionFile}s.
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
     * @param files one entry for each file of the folder and for each definition of the earlier snapshot whose
     *     file is gone, in the order of the file names without regard to case
     */
    public record Result(EnchantmentRegistry registry, List<ConfigProblem> problems, Set<String> summaries,
                         int failedFiles, Set<String> kept, List<DefinitionFile> files) {

        /** Copies {@code problems}, {@code summaries}, {@code kept} and {@code files}. */
        public Result {
            problems = List.copyOf(problems);
            summaries = Set.copyOf(summaries);
            kept = Set.copyOf(kept);
            files = List.copyOf(files);
        }

        /**
         * One line for each error and warning, starting with the name of its file, with {@code warning: } before
         * the message of a warning. A file that failed without a detailed error, such as one that is not valid YAML,
         * gives its one summary line.
         */
        public List<String> lines() {
            return ProblemLines.select(problems, summaries, null, "");
        }

        /** One line for each problem of {@code severity}, as {@link #lines()} gives it but without a label. */
        public List<String> lines(ConfigProblem.Severity severity) {
            return ProblemLines.select(problems, summaries, severity, "");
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
     * {@code previous} holds. A file that no longer exists gives nothing. When two files give the same id, as
     * {@code viper.yml} and {@code viper.YML} can on a case-sensitive file system, the last of them read that loads
     * is in effect, and each other one that loads is an error.
     *
     * @param previous the snapshot that definitions of files with an error are taken from
     * @throws ConfigLoadException when the folder cannot be listed
     */
    public Result load(EnchantmentRegistry previous) throws ConfigLoadException {
        Map<String, String> parsed = new LinkedHashMap<>();
        Map<String, String> sources = new HashMap<>();
        YamlFolder.Report<EnchantmentDefinition> report = folder.loadReport((id, fileName, yaml) -> {
            YamlFolder.Parsed<EnchantmentDefinition> definition = parser.parse(id, fileName, yaml);
            parsed.put(fileName, id);
            sources.put(id, fileName);
            return definition;
        });
        Map<String, EnchantmentDefinition> loaded = new LinkedHashMap<>(report.entries());
        List<ConfigProblem> problems = new ArrayList<>(report.problems());
        int failed = report.errors().size();
        String rename = "remove one of the two files, or rename this one";
        for (Map.Entry<String, String> file : parsed.entrySet()) {
            String inEffect = sources.get(file.getValue());
            if (!file.getKey().equals(inEffect)) {
                problems.add(new ConfigProblem(file.getKey(), null, ConfigProblem.Severity.ERROR, inEffect
                    + " gives the same id and is read after this file, so this file is not in effect; " + rename
                    + ".", rename));
                failed++;
            }
        }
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
                problems.add(new ConfigProblem(sources.getOrDefault(id, id + SUFFIX), "conflicts",
                    ConfigProblem.Severity.WARNING,
                    "conflicts lists " + other + ", which is not an enchantment that loaded, so the conflict does"
                        + " not apply; " + fix + ".", fix));
            }
        }
        Set<String> summaries = Set.copyOf(report.errors());
        return new Result(EnchantmentRegistry.of(loaded.values()), problems, summaries, failed, keptIds,
            files(loaded, keptIds, previous, sources, problems, summaries));
    }

    /**
     * What the load made of each file: those that loaded, with their warnings, those with an error, kept or left
     * out, and the definitions of {@code previous} whose file is gone.
     *
     * @param sources the name of the file each definition read from the folder comes from
     */
    private static List<DefinitionFile> files(Map<String, EnchantmentDefinition> loaded, Set<String> keptIds,
                                              EnchantmentRegistry previous, Map<String, String> sources,
                                              List<ConfigProblem> problems, Set<String> summaries) {
        Map<String, List<ConfigProblem>> byFile = new LinkedHashMap<>();
        Set<String> failed = new TreeSet<>();
        for (ConfigProblem problem : problems) {
            if (problem.file() == null) {
                continue;
            }
            byFile.computeIfAbsent(problem.file(), name -> new ArrayList<>()).add(problem);
            if (problem.severity() == ConfigProblem.Severity.ERROR) {
                failed.add(problem.file());
            }
        }
        Map<String, DefinitionFile> files =
            new TreeMap<>(String.CASE_INSENSITIVE_ORDER.thenComparing(Comparator.naturalOrder()));
        for (EnchantmentDefinition definition : loaded.values()) {
            String id = definition.id();
            if (keptIds.contains(id)) {
                continue;
            }
            String file = sources.getOrDefault(id, id + SUFFIX);
            DefinitionFile.State state = definition.enabled() ? DefinitionFile.State.ACTIVE
                : DefinitionFile.State.SWITCHED_OFF;
            files.put(file, new DefinitionFile(file, state, definition, shown(byFile.get(file), summaries)));
        }
        for (String file : failed) {
            String id = id(file);
            EnchantmentDefinition kept = id != null && keptIds.contains(id) ? loaded.get(id) : null;
            files.putIfAbsent(file, new DefinitionFile(file, kept == null ? DefinitionFile.State.LEFT_OUT
                : DefinitionFile.State.KEPT, kept, shown(byFile.get(file), summaries)));
        }
        for (EnchantmentDefinition gone : previous.all()) {
            if (!loaded.containsKey(gone.id())) {
                String file = gone.id() + SUFFIX;
                files.putIfAbsent(file, new DefinitionFile(file, DefinitionFile.State.REMOVED, gone, List.of()));
            }
        }
        return List.copyOf(files.values());
    }

    /**
     * The problems of one file as {@code /glintwork validate} shows them: the summary record of a file that failed
     * without a detailed error, and no summary record of a file with detailed errors.
     *
     * @param problems the problems of the file, or {@code null} for none
     */
    private static List<DefinitionFile.Problem> shown(@Nullable List<ConfigProblem> problems, Set<String> summaries) {
        if (problems == null) {
            return List.of();
        }
        boolean detailed = problems.stream().anyMatch(problem -> !summary(problem, summaries));
        List<DefinitionFile.Problem> shown = new ArrayList<>();
        for (ConfigProblem problem : problems) {
            if (!summary(problem, summaries)) {
                shown.add(new DefinitionFile.Problem(problem.severity(), problem.message()));
            } else if (!detailed) {
                String prefix = problem.file() + ": ";
                String message = problem.message();
                shown.add(new DefinitionFile.Problem(problem.severity(),
                    message.startsWith(prefix) ? message.substring(prefix.length()) : message));
            }
        }
        return shown;
    }

    private static boolean summary(ConfigProblem problem, Set<String> summaries) {
        return problem.path() == null && summaries.contains(problem.message());
    }

    /** The id a file name gives, or {@code null} when the name does not end in {@code .yml}. */
    private static @Nullable String id(@Nullable String file) {
        int length = file == null ? 0 : file.length() - SUFFIX.length();
        return length > 0 && file.regionMatches(true, length, SUFFIX, 0, SUFFIX.length())
            ? file.substring(0, length) : null;
    }
}
