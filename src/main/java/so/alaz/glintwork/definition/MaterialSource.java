package so.alaz.glintwork.definition;

import java.util.Optional;
import java.util.Set;

/**
 * The item types, block types, item tags and block tags of the running server, by their ids in lower case without
 * a namespace, such as {@code diamond_sword}, {@code stone}, {@code swords} and {@code logs}.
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
}
