package so.alaz.glintwork.info;

import org.jspecify.annotations.Nullable;

/**
 * What the info menu shows: the item groups, the enchantments of one group, or those a search found.
 *
 * @param group the group whose enchantments are shown, or {@code null}
 * @param query the text searched for, or {@code null}; ignored while {@code group} is set
 * @param page the index of the page, counted from 0
 */
public record InfoView(@Nullable String group, @Nullable String query, int page) {

    /** The list of the item groups, on its first page. */
    public static InfoView groups() {
        return new InfoView(null, null, 0);
    }

    /** The enchantments of {@code group}, on the first page. */
    public static InfoView group(String group) {
        return new InfoView(group, null, 0);
    }

    /** The enchantments {@code query} finds, on the first page. */
    public static InfoView search(String query) {
        return new InfoView(null, query, 0);
    }

    /** Whether the view lists the item groups. */
    public boolean listsGroups() {
        return group == null && query == null;
    }

    /** The same view on the page {@code index}. */
    public InfoView atPage(int index) {
        return new InfoView(group, query, index);
    }
}
