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

    /** The groups and categories of a fresh install. */
    public static Vocabulary defaults() {
        return new Vocabulary(
            Set.of("helmet", "boots", "armor", "bow", "crossbow", "sword", "axe", "hoe", "pickaxe", "tool",
                "damaged_items", "trident", "mace", "spear", "shield", "elytra", "fishing_rod"),
            Set.of("common", "rare", "legendary", "mythical"));
    }
}
