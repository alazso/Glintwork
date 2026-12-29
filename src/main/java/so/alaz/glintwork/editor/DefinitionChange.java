package so.alaz.glintwork.editor;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.SortedMap;
import java.util.TreeMap;
import org.jetbrains.annotations.Nullable;

/**
 * The values to set in a definition file. A {@code null} part leaves its key as the file holds it.
 *
 * @param maxLevel the max-level, from 1 to 255
 * @param groups the item groups, in the order to write them; at least one
 * @param categories the categories, in the order to write them
 * @param chances the chance to set on each entry of {@code triggers}, by the index of the entry; empty leaves every
 *     chance as the file holds it
 */
public record DefinitionChange(@Nullable Integer maxLevel, @Nullable List<String> groups,
                               @Nullable List<String> categories, SortedMap<Integer, DefinitionChance> chances) {

    /**
     * Copies the lists without repeats and the chances, and checks the max-level, that the groups name one at least,
     * and that each chance has an index from 0.
     */
    public DefinitionChange {
        if (maxLevel != null && (maxLevel < 1 || maxLevel > 255)) {
            throw new IllegalArgumentException("max-level " + maxLevel + " is not from 1 to 255");
        }
        groups = groups == null ? null : List.copyOf(new LinkedHashSet<>(groups));
        categories = categories == null ? null : List.copyOf(new LinkedHashSet<>(categories));
        if (groups != null && groups.isEmpty()) {
            throw new IllegalArgumentException("an enchantment needs at least one item group");
        }
        TreeMap<Integer, DefinitionChance> copy = new TreeMap<>();
        chances.forEach((index, chance) -> {
            if (index < 0) {
                throw new IllegalArgumentException("trigger entry " + index + " is not from 0");
            }
            copy.put(index, Objects.requireNonNull(chance, "chance"));
        });
        chances = Collections.unmodifiableSortedMap(copy);
    }

    /** A change that sets no chance. */
    public DefinitionChange(@Nullable Integer maxLevel, @Nullable List<String> groups,
                            @Nullable List<String> categories) {
        this(maxLevel, groups, categories, new TreeMap<>());
    }

    /** Whether the change sets no key. */
    public boolean empty() {
        return maxLevel == null && groups == null && categories == null && chances.isEmpty();
    }
}
