package so.alaz.glintwork.item;

import java.util.ArrayList;
import java.util.List;
import java.util.function.UnaryOperator;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.serializer.plain.PlainTextComponentSerializer;
import org.jetbrains.annotations.Nullable;

/**
 * Places the lines Glintwork writes among the lore of an item, and finds them again by a marker kept in the
 * item's data. Lines of other plugins keep their order.
 */
public final class LoreBlock {

    private LoreBlock() {
    }

    /**
     * Where the lines Glintwork wrote sit in the lore of an item.
     *
     * @param index the index of the first line
     * @param count the number of lines, 1 or more
     * @param hash a hash of the plain text of the lines
     */
    public record Marker(int index, int count, int hash) {

        /** The marker as the three numbers stored on the item. */
        public int[] toArray() {
            return new int[] {index, count, hash};
        }

        /** The marker stored as {@code stored}, or {@code null} when it is not three numbers of that meaning. */
        public static @Nullable Marker of(int @Nullable [] stored) {
            return stored == null || stored.length != 3 || stored[0] < 0 || stored[1] < 1 ? null
                : new Marker(stored[0], stored[1], stored[2]);
        }
    }

    /**
     * The lore of an item after a placement.
     *
     * @param lore every line
     * @param marker where the lines of Glintwork are, or {@code null} when it wrote none
     */
    public record Placed(List<Component> lore, @Nullable Marker marker) {
    }

    /**
     * Replaces the lines an earlier call wrote with {@code lines}.
     *
     * <p>The earlier lines are the ones at the place of {@code marker} when their text still has its hash, or
     * else the first run of that many lines with that hash. When neither exists, nothing is removed and
     * {@code lines} are added at the top or the bottom.
     *
     * @param existing the lore of the item
     * @param marker the marker of the earlier call, or {@code null} when there was none
     * @param lines the lines to show, empty to show none
     * @param top where lines go when no earlier ones are found
     */
    public static Placed place(List<Component> existing, @Nullable Marker marker, List<Component> lines, boolean top) {
        List<Component> lore = new ArrayList<>(existing);
        int start = find(lore, marker);
        if (start >= 0) {
            lore.subList(start, start + marker.count()).clear();
        } else {
            start = top ? 0 : lore.size();
        }
        lore.addAll(start, lines);
        return new Placed(List.copyOf(lore), lines.isEmpty() ? null : new Marker(start, lines.size(), hash(lines)));
    }

    /**
     * Whether {@link #place} finds the lines {@code marker} stands for in {@code existing}: at the place of the
     * marker or anywhere else, with their hash.
     */
    public static boolean found(List<Component> existing, Marker marker) {
        return find(existing, marker) >= 0;
    }

    /**
     * {@code existing} with the lines before and after the lines {@code marker} stands for each replaced by what
     * {@code change} makes of them, and those lines kept as they are. The lines are found as {@link #place}
     * finds them. When they are not found, {@code change} gets every line.
     *
     * @param change gets a run of lines and gives the lines to keep in its place
     */
    public static List<Component> outside(List<Component> existing, @Nullable Marker marker,
                                          UnaryOperator<List<Component>> change) {
        int start = find(existing, marker);
        if (start < 0) {
            return List.copyOf(change.apply(List.copyOf(existing)));
        }
        int end = start + marker.count();
        List<Component> lore = new ArrayList<>(change.apply(List.copyOf(existing.subList(0, start))));
        lore.addAll(existing.subList(start, end));
        lore.addAll(change.apply(List.copyOf(existing.subList(end, existing.size()))));
        return List.copyOf(lore);
    }

    private static int find(List<Component> lore, @Nullable Marker marker) {
        if (marker == null || marker.count() > lore.size()) {
            return -1;
        }
        if (matches(lore, marker.index(), marker)) {
            return marker.index();
        }
        for (int start = 0; start + marker.count() <= lore.size(); start++) {
            if (matches(lore, start, marker)) {
                return start;
            }
        }
        return -1;
    }

    private static boolean matches(List<Component> lore, int start, Marker marker) {
        return start + marker.count() <= lore.size()
            && hash(lore.subList(start, start + marker.count())) == marker.hash();
    }

    static int hash(List<Component> lines) {
        StringBuilder text = new StringBuilder();
        for (Component line : lines) {
            text.append(PlainTextComponentSerializer.plainText().serialize(line)).append('\n');
        }
        return text.toString().hashCode();
    }
}
