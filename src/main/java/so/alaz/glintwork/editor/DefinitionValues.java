package so.alaz.glintwork.editor;

import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jetbrains.annotations.Nullable;

/**
 * What one definition file holds for the keys the editor sets.
 *
 * @param file the name of the file
 * @param revision the revision of the bytes these values come from
 * @param maxLevel the max-level, or {@code null} when the file holds no whole number from 1 to 255 there
 * @param groups the entries of {@code groups} as texts, in the order of the file, without repeats; empty when the
 *     key is absent
 * @param categories the entries of {@code categories} as texts, in the order of the file, without repeats; empty
 *     when the key is absent
 * @param fixed the keys written in a form the editor does not change
 * @param chances one entry for each element of {@code triggers}, in its order; empty when the key is absent or no
 *     list
 */
public record DefinitionValues(String file, String revision, @Nullable Integer maxLevel, List<String> groups,
                               List<String> categories, Set<DefinitionKey> fixed, List<TriggerChance> chances) {

    /** Copies the lists and the set. */
    public DefinitionValues {
        Objects.requireNonNull(file, "file");
        Objects.requireNonNull(revision, "revision");
        groups = List.copyOf(groups);
        categories = List.copyOf(categories);
        fixed = Set.copyOf(fixed);
        chances = List.copyOf(chances);
    }

    /** The same values with the entries of {@code triggers} given by {@code entries}. */
    public DefinitionValues withChances(List<TriggerChance> entries) {
        return new DefinitionValues(file, revision, maxLevel, groups, categories, fixed, entries);
    }

    /** The entries of {@code key}, which is {@link DefinitionKey#GROUPS} or {@link DefinitionKey#CATEGORIES}. */
    public List<String> entries(DefinitionKey key) {
        return switch (key) {
            case GROUPS -> groups;
            case CATEGORIES -> categories;
            case MAX_LEVEL, CHANCE -> throw new IllegalArgumentException(key.key() + " holds no ids");
        };
    }
}
