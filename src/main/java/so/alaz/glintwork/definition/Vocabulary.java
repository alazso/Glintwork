package so.alaz.glintwork.definition;

import java.util.Set;

/**
 * The names a definition file may refer to that other files define.
 *
 * @param groups the ids of the item groups
 * @param categories the ids of the categories
 */
public record Vocabulary(Set<String> groups, Set<String> categories) {

    /** Copies both sets. */
    public Vocabulary {
        groups = Set.copyOf(groups);
        categories = Set.copyOf(categories);
    }

    /** The ids of {@code groups} and {@code categories}. */
    public static Vocabulary of(ItemGroups groups, Categories categories) {
        return new Vocabulary(groups.ids(), categories.ids());
    }
}
