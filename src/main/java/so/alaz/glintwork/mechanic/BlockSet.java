package so.alaz.glintwork.mechanic;

import java.util.Set;

/**
 * The block types a use breaks.
 *
 * @param members the types of the block group
 * @param excluded the types that are never broken
 */
public record BlockSet(Set<String> members, Set<String> excluded) {

    /** Copies both sets. */
    public BlockSet {
        members = Set.copyOf(members);
        excluded = Set.copyOf(excluded);
    }

    /** Whether a block of the type {@code type} is broken. */
    public boolean takes(String type) {
        return members.contains(type) && !excluded.contains(type);
    }
}
