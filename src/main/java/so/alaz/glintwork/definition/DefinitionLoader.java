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
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.ConfigUpgrade;
import so.alaz.taffy.config.YamlFolder;

/**
 * Reads the folder of definition files into one {@link EnchantmentRegistry}. Each {@code .yml} file directly in
 * the folder is one enchantment. A file with an error is left out and the others load. A file that lists a
 * conflict with an enchantment that did not load is left out too.
 *
 * <p>A load blocks the calling thread on file reads. A file of an older layout version is upgraded and saved
 * during a load, as {@link YamlFolder} describes.
 */
public final class DefinitionLoader {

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
     * @param registry the enchantments that loaded
     * @param problems every error, in the order of the file names, with the errors that span files last
     * @param failedFiles how many files were left out
     */
    public record Result(EnchantmentRegistry registry, List<ConfigProblem> problems, int failedFiles) {

        /** Copies {@code problems}. */
        public Result {
            problems = List.copyOf(problems);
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

        private static boolean summary(ConfigProblem problem) {
            return problem.path() == null && problem.file() != null && problem.message().contains(problem.file());
        }
    }

    /**
     * Reads every file of the folder.
     *
     * @throws ConfigLoadException when the folder cannot be listed
     */
    public Result load() throws ConfigLoadException {
        YamlFolder.Report<EnchantmentDefinition> report = folder.loadReport(parser::parse);
        Map<String, EnchantmentDefinition> loaded = new LinkedHashMap<>(report.entries());
        List<ConfigProblem> problems = new ArrayList<>(report.problems());
        int failed = report.errors().size();

        boolean removed = true;
        while (removed) {
            removed = false;
            for (EnchantmentDefinition definition : List.copyOf(loaded.values())) {
                List<String> missing = definition.conflicts().stream()
                    .filter(other -> !loaded.containsKey(other))
                    .sorted()
                    .toList();
                if (missing.isEmpty()) {
                    continue;
                }
                String fix = "use the id of an enchantment that loads, or remove it";
                for (String other : missing) {
                    problems.add(new ConfigProblem(definition.id() + ".yml", "conflicts",
                        ConfigProblem.Severity.ERROR,
                        "conflicts lists " + other + ", which is not an enchantment that loaded; " + fix + ".", fix));
                }
                loaded.remove(definition.id());
                failed++;
                removed = true;
            }
        }
        return new Result(EnchantmentRegistry.of(loaded.values()), problems, failed);
    }
}
