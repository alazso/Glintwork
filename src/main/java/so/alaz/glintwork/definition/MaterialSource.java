package so.alaz.glintwork.definition;

import java.util.Optional;
import java.util.Set;

/**
 * The item types and item tags of the running server, by their ids in lower case without a namespace, such as
 * {@code diamond_sword} and {@code swords}.
 */
public interface MaterialSource {

    /** The id of every item type. */
    Set<String> items();

    /** The item types in the item tag {@code name}, or empty when the server has no such tag. */
    Optional<Set<String>> tag(String name);
}
