package so.alaz.glintwork.definition;

import java.util.Optional;
import java.util.Set;

/**
 * The item types, block types, entity types and their tags of the running server, by their ids in lower case
 * without a namespace, such as {@code diamond_sword}, {@code stone}, {@code blaze}, {@code swords}, {@code logs} and
 * {@code skeletons}.
 */
public interface MaterialSource {

    /** The id of every item type. */
    Set<String> items();

    /** The item types in the item tag {@code name}, or empty when the server has no such tag. */
    Optional<Set<String>> tag(String name);

    /** The id of every block type other than air. */
    Set<String> blocks();

    /** The block types in the block tag {@code name}, or empty when the server has no such tag. */
    Optional<Set<String>> blockTag(String name);

    /** The id of every entity type, living or not, such as blaze or arrow. */
    Set<String> entities();

    /** The entity types in the entity type tag {@code name}, or empty when the server has no such tag. */
    Optional<Set<String>> entityTag(String name);
}
