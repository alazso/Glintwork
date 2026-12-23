package so.alaz.glintwork.definition;

import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.function.Consumer;
import java.util.function.Function;
import so.alaz.glintwork.engine.Suggest;
import so.alaz.taffy.config.ConfigLoadException;
import so.alaz.taffy.config.ConfigProblem;
import so.alaz.taffy.config.ConfigReader;

/** The checks every strictly read file shares: no key the format lacks, and no warning that is not an error. */
public final class Strict {

    private Strict() {
    }

    /**
     * Reports each key of {@code reader} that no call read as an error, unless it lies beneath a key that already
     * has one.
     *
     * @param known the key names the format has, for the suggested fix
     */
    public static void rejectUnreadKeys(ConfigReader reader, Collection<String> known) {
        rejectUnreadKeys(reader, group -> known);
    }

    /**
     * Reports each key of {@code reader} that no call read as an error, unless it lies beneath a key that already
     * has one.
     *
     * @param known gives the key names the format has in one group of keys, for the suggested fix; it is asked
     *     with the path of the group the unread key stands in, which is empty for a key at the top of the file
     */
    public static void rejectUnreadKeys(ConfigReader reader, Function<String, Collection<String>> known) {
        List<String> failed = reader.problems().stream().map(ConfigProblem::path).filter(Objects::nonNull)
            .map(path -> path + ".").toList();
        for (String unread : reader.unreadKeys()) {
            if (failed.stream().anyMatch(unread::startsWith)) {
                continue;
            }
            int dot = unread.lastIndexOf('.');
            String closest = Suggest.closest(unread.substring(dot + 1),
                known.apply(dot < 0 ? "" : unread.substring(0, dot)));
            reader.error(unread, "is not a key this file has",
                closest == null ? "remove it" : "rename it to " + closest + ", or remove it");
        }
    }

    /**
     * Throws when {@code reader} holds a warning or an error.
     *
     * @throws ConfigLoadException with every line joined by a space and every problem as an error
     */
    public static void requireClean(ConfigReader reader) throws ConfigLoadException {
        List<ConfigProblem> problems = reader.problems().stream()
            .map(problem -> new ConfigProblem(problem.file(), problem.path(), ConfigProblem.Severity.ERROR,
                problem.message(), problem.fix()))
            .toList();
        if (!problems.isEmpty()) {
            throw ConfigLoadException.withProblems(
                String.join(" ", problems.stream().map(ConfigProblem::message).toList()), problems);
        }
    }

    /**
     * Passes one line for each problem of {@code failure} to {@code sink}, each starting with {@code fileName},
     * or the message of the failure when it holds no problem.
     */
    static void lines(ConfigLoadException failure, String fileName, Consumer<String> sink) {
        if (failure.problems().isEmpty()) {
            String message = failure.getMessage();
            sink.accept(message.contains(fileName) ? message : fileName + ": " + message);
            return;
        }
        failure.problems().forEach(problem -> sink.accept(fileName + ": " + problem.message()));
    }
}
