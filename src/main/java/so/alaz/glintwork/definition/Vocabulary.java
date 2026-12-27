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
 * @param entityGroups the ids of the entity groups
 */
public record Vocabulary(Set<String> groups, Set<String> blockGroups, Set<String> categories,
                         Set<String> entityGroups) {

    private static final ThreadLocal<Vocabulary> PARSING = new ThreadLocal<>();

    /** Copies every set. */
    public Vocabulary {
        groups = Set.copyOf(groups);
        blockGroups = Set.copyOf(blockGroups);
        categories = Set.copyOf(categories);
        entityGroups = Set.copyOf(entityGroups);
    }

    /** A vocabulary with no entity groups. */
    public Vocabulary(Set<String> groups, Set<String> blockGroups, Set<String> categories) {
        this(groups, blockGroups, categories, Set.of());
    }

    /** The ids of the item, block and entity groups of {@code groups}, and of {@code categories}. */
    public static Vocabulary of(ItemGroups groups, Categories categories) {
        return new Vocabulary(groups.ids(), groups.blockIds(), categories.ids(), groups.entityIds());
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
