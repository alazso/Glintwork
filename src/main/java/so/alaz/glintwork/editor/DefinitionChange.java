package so.alaz.glintwork.editor;

import java.util.LinkedHashSet;
import java.util.List;
import org.jetbrains.annotations.Nullable;

/**
 * The values to set in a definition file. A {@code null} part leaves its key as the file holds it.
 *
 * @param maxLevel the max-level, from 1 to 255
 * @param groups the item groups, in the order to write them; at least one
 * @param categories the categories, in the order to write them
 */
public record DefinitionChange(@Nullable Integer maxLevel, @Nullable List<String> groups,
                               @Nullable List<String> categories) {

    /** Copies the lists without repeats and checks the max-level and that the groups name one at least. */
    public DefinitionChange {
        if (maxLevel != null && (maxLevel < 1 || maxLevel > 255)) {
            throw new IllegalArgumentException("max-level " + maxLevel + " is not from 1 to 255");
        }
        groups = groups == null ? null : List.copyOf(new LinkedHashSet<>(groups));
        categories = categories == null ? null : List.copyOf(new LinkedHashSet<>(categories));
        if (groups != null && groups.isEmpty()) {
            throw new IllegalArgumentException("an enchantment needs at least one item group");
        }
    }

    /** Whether the change sets no key. */
    public boolean empty() {
        return maxLevel == null && groups == null && categories == null;
    }
}
