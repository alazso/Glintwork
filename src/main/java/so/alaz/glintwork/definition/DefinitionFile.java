package so.alaz.glintwork.definition;

import java.util.List;
import java.util.Objects;
import org.jetbrains.annotations.Nullable;
import so.alaz.taffy.config.ConfigProblem;

/**
 * What one load made of one definition file.
 *
 * @param file the name of the file; for a removed definition, its id with {@code .yml}
 * @param state what the load did with the file
 * @param definition the definition in effect for the file, the earlier one for {@link State#KEPT}, the one
 *     dropped for {@link State#REMOVED}, or {@code null} for {@link State#LEFT_OUT}
 * @param problems the errors and warnings of the file, in the order the load gave them
 */
public record DefinitionFile(String file, State state, @Nullable EnchantmentDefinition definition,
                             List<Problem> problems) {

    /** What a load did with a file. */
    public enum State {
        /** The file loaded and its enchantment is switched on. */
        ACTIVE,
        /** The file loaded and says {@code enabled: false}. */
        SWITCHED_OFF,
        /** The file has an error, and the definition the load before read from it stays in effect. */
        KEPT,
        /** The file has an error and nothing of it is in effect. */
        LEFT_OUT,
        /** The file is gone, and the definition the load before read from it was dropped. */
        REMOVED
    }

    /**
     * One error or warning of a file.
     *
     * @param severity whether it keeps the file from loading
     * @param text the line {@code /glintwork validate} shows for it, without the file name and colon that start
     *     the line of a detailed problem
     */
    public record Problem(ConfigProblem.Severity severity, String text) {

        /** Checks that both parts are present. */
        public Problem {
            Objects.requireNonNull(severity, "severity");
            Objects.requireNonNull(text, "text");
        }
    }

    /** Copies {@code problems}, and checks that a definition is present for every state but {@link State#LEFT_OUT}. */
    public DefinitionFile {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(state, "state");
        problems = List.copyOf(problems);
        if ((definition == null) != (state == State.LEFT_OUT)) {
            throw new IllegalArgumentException(state + " needs " + (definition == null ? "a" : "no") + " definition");
        }
    }

    /** Whether the file has an error or a warning. */
    public boolean troubled() {
        return !problems.isEmpty();
    }

    /** How many of its problems are of {@code severity}. */
    public long count(ConfigProblem.Severity severity) {
        return problems.stream().filter(problem -> problem.severity() == severity).count();
    }
}
