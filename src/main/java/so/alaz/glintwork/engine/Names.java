package so.alaz.glintwork.engine;

import java.util.Collection;
import java.util.function.Supplier;

/**
 * The names option values are checked against when a file is read.
 *
 * @param potions the ids of the potion effect types
 * @param entityTypes the ids of the entity types
 * @param sounds the ids of the sounds
 * @param particles the ids of the particles that need no extra data
 * @param causes the damage causes in lower case
 * @param groups the ids of the item groups
 * @param blockGroups the ids of the block groups
 */
public record Names(
    Supplier<? extends Collection<String>> potions,
    Supplier<? extends Collection<String>> entityTypes,
    Supplier<? extends Collection<String>> sounds,
    Supplier<? extends Collection<String>> particles,
    Supplier<? extends Collection<String>> causes,
    Supplier<? extends Collection<String>> groups,
    Supplier<? extends Collection<String>> blockGroups) {
}
