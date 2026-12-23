package so.alaz.glintwork.definition;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.TreeSet;
import org.jetbrains.annotations.Nullable;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.YamlFolder;

/** The lines a load of a folder of files shows for its problems, as {@link YamlFolder.Report} gives them. */
public final class ProblemLines {

    private ProblemLines() {
    }

    /**
     * One line for each problem of {@code severity}, or for every problem with {@code warning: } before the message
     * of a warning when {@code severity} is {@code null}. A line starts with {@code prefix} and the name of its
     * file. A file that failed without a detailed error, such as one that is not valid YAML, gives its one summary
     * line, and a file with detailed errors gives no summary line. In a summary line {@code prefix} stands before
     * the first place the line names its file, or at the start of a line that does not name it.
     *
     * @param problems the problems of the load, in the order they are shown
     * @param summaries the one line the folder gave for each file it could not read; a record of {@code problems}
     *     without a path whose message is one of them is the summary record of its file
     * @param prefix what stands before each file name, such as {@code kits/}, or an empty text
     */
    public static List<String> select(List<ConfigProblem> problems, Set<String> summaries,
                                      ConfigProblem.@Nullable Severity severity, String prefix) {
        Set<String> detailed = new TreeSet<>();
        for (ConfigProblem problem : problems) {
            if (problem.file() != null && !summary(problem, summaries)) {
                detailed.add(problem.file());
            }
        }
        List<String> lines = new ArrayList<>();
        for (ConfigProblem problem : problems) {
            if (severity != null && problem.severity() != severity) {
                continue;
            }
            if (!summary(problem, summaries)) {
                String message = severity == null && problem.severity() == ConfigProblem.Severity.WARNING
                    ? "warning: " + problem.message() : problem.message();
                lines.add(problem.file() == null ? message : prefix + problem.file() + ": " + message);
            } else if (!detailed.contains(problem.file())) {
                String message = problem.message();
                int named = Math.max(0, message.indexOf(Objects.requireNonNull(problem.file())));
                lines.add(message.substring(0, named) + prefix + message.substring(named));
            }
        }
        return lines;
    }

    private static boolean summary(ConfigProblem problem, Set<String> summaries) {
        return problem.path() == null && problem.file() != null && summaries.contains(problem.message());
    }
}
