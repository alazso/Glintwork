package so.alaz.glintwork.definition;

import java.util.Optional;
import java.util.Set;

/**
 * The names a definition file may refer to that other files define.
 *
 * <p>{@link #during} makes a vocabulary the one of the parse in progress on the calling thread, so that checks
 * outside the parser, such as the option types of engine types, read the same names.
 *
 * @param groups the ids of the item groups
 * @param blockGroups the ids of the block groups
 * @param categories the ids of the categories
 */
public record Vocabulary(Set<String> groups, Set<String> blockGroups, Set<String> categories) {

    private static final ThreadLocal<Vocabulary> PARSING = new ThreadLocal<>();

    /** Copies every set. */
    public Vocabulary {
        groups = Set.copyOf(groups);
        blockGroups = Set.copyOf(blockGroups);
        categories = Set.copyOf(categories);
    }

    /** The ids of the item groups and block groups of {@code groups}, and of {@code categories}. */
    public static Vocabulary of(ItemGroups groups, Categories categories) {
        return new Vocabulary(groups.ids(), groups.blockIds(), categories.ids());
    }

    /**
     * A task that may throw a checked exception.
     *
     * @param <T> what it gives
     * @param <E> what it throws
     */
    @FunctionalInterface
    public interface Task<T, E extends Exception> {

        /** Runs the task. */
        T run() throws E;
    }

    /**
     * Runs {@code task} with {@code names} as the vocabulary of the parse in progress on this thread. The one
     * before is in effect again when the task returns or throws.
     */
    public static <T, E extends Exception> T during(Vocabulary names, Task<T, E> task) throws E {
        Vocabulary before = PARSING.get();
        PARSING.set(names);
        try {
            return task.run();
        } finally {
            if (before == null) {
                PARSING.remove();
            } else {
                PARSING.set(before);
            }
        }
    }

    /** The vocabulary of the parse in progress on this thread, or empty outside a parse. */
    public static Optional<Vocabulary> parsing() {
        return Optional.ofNullable(PARSING.get());
    }
}
