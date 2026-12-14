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
 * the folder is one enchantment. A file with an error is left out and the others load. A file that lists a
 * conflict with an enchantment that did not load is left out too. {@link #load(EnchantmentRegistry)} puts the
 * definition an earlier snapshot holds in the place of a file that is left out.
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
     * @param problems every error, in the order of the file names, with the errors that span files last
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
         * One line for each error, starting with the name of its file. A file that failed without a detailed
         * error, such as one that is not valid YAML, gives its one summary line.
         */
        public List<String> lines() {
            Set<String> detailed = new TreeSet<>();
            for (ConfigProblem problem : problems) {
                if (problem.file() != null && !summary(problem)) {
                    detailed.add(problem.file());
                }
            }
            List<String> lines = new ArrayList<>();
            for (ConfigProblem problem : problems) {
                if (!summary(problem)) {
                    lines.add(problem.file() == null ? problem.message() : problem.file() + ": " + problem.message());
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
     * {@code previous} holds, unless that definition lists a conflict with an enchantment that is not in the
     * result. A file that no longer exists gives nothing.
     *
     * @param previous the snapshot that definitions of files with an error are taken from
     * @throws ConfigLoadException when the folder cannot be listed
     */
    public Result load(EnchantmentRegistry previous) throws ConfigLoadException {
        YamlFolder.Report<EnchantmentDefinition> report = folder.loadReport(parser::parse);
        Map<String, EnchantmentDefinition> loaded = new LinkedHashMap<>(report.entries());
        List<ConfigProblem> problems = new ArrayList<>(report.problems());
        int failed = report.errors().size();
        Set<String> kept = new TreeSet<>();
        for (ConfigProblem problem : report.problems()) {
            String id = id(problem.file());
            if (id != null && !loaded.containsKey(id)) {
                previous.find(id).ifPresent(definition -> {
                    loaded.put(id, definition);
                    kept.add(id);
                });
            }
        }

        boolean removed = true;
        while (removed) {
            removed = false;
            for (EnchantmentDefinition definition : List.copyOf(loaded.values())) {
                String id = definition.id();
                List<String> missing = definition.conflicts().stream()
                    .filter(other -> !loaded.containsKey(other))
                    .sorted()
                    .toList();
                if (missing.isEmpty()) {
                    continue;
                }
                loaded.remove(id);
                removed = true;
                // The file of a kept definition has its own error lines, and its text need not list the conflict.
                if (kept.remove(id)) {
                    continue;
                }
                String fix = "use the id of an enchantment that loads, or remove it";
                for (String other : missing) {
                    problems.add(new ConfigProblem(id + ".yml", "conflicts", ConfigProblem.Severity.ERROR,
                        "conflicts lists " + other + ", which is not an enchantment that loaded; " + fix + ".", fix));
                }
                failed++;
                previous.find(id).ifPresent(before -> {
                    loaded.put(id, before);
                    kept.add(id);
                });
            }
        }
        return new Result(EnchantmentRegistry.of(loaded.values()), problems, Set.copyOf(report.errors()), failed,
            kept);
    }

    /** The id a file name gives, or {@code null} when the name does not end in {@code .yml}. */
    private static @Nullable String id(@Nullable String file) {
        int length = file == null ? 0 : file.length() - SUFFIX.length();
        return length > 0 && file.regionMatches(true, length, SUFFIX, 0, SUFFIX.length())
            ? file.substring(0, length) : null;
    }
}
