package so.alaz.glintwork.info;

import org.jspecify.annotations.Nullable;

/**
 * What the info menu shows: the item groups, the enchantments of one group, those a search found, or what goes on
 * the item in the main hand.
 *
 * @param group the group whose enchantments are shown, or {@code null}
 * @param query the text searched for, or {@code null}; ignored while {@code group} is set
 * @param page the index of the page, counted from 0
 * @param onHand whether the view lists the enchantments of the item in the main hand; then {@code group} and
 *     {@code query} are {@code null}
 * @param only the one part of the item in the main hand shown, or {@code null} for every part; {@code null} unless
 *     {@code onHand}
 * @throws IllegalArgumentException if {@code onHand} comes with a group or a query, or {@code only} without
 *     {@code onHand}
 */
public record InfoView(@Nullable String group, @Nullable String query, int page, boolean onHand,
                       @Nullable HeldPart only) {

    public InfoView {
        if (onHand && (group != null || query != null)) {
            throw new IllegalArgumentException("the view of the held item lists no group and no search");
        }
        if (only != null && !onHand) {
            throw new IllegalArgumentException("only the view of the held item shows one part");
        }
    }

    /**
     * A view that is not on the item in the main hand.
     *
     * @param group the group whose enchantments are shown, or {@code null}
     * @param query the text searched for, or {@code null}; ignored while {@code group} is set
     * @param page the index of the page, counted from 0
     */
    public InfoView(@Nullable String group, @Nullable String query, int page) {
        this(group, query, page, false, null);
    }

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

    /** Every part of the enchantments of the item in the main hand, on the first page. */
    public static InfoView held() {
        return new InfoView(null, null, 0, true, null);
    }

    /** Whether the view lists the item groups. */
    public boolean listsGroups() {
        return group == null && query == null && !onHand;
    }

    /** The same view on the page {@code index}. */
    public InfoView atPage(int index) {
        return new InfoView(group, query, index, onHand, only);
    }

    /**
     * The view of the item in the main hand on its first page, showing only {@code part}, or every part when
     * {@code part} is the one shown alone already.
     *
     * @throws IllegalArgumentException if this view is not on the item in the main hand
     */
    public InfoView toggled(HeldPart part) {
        return new InfoView(null, null, 0, onHand, part == only ? null : part);
    }
}
