package so.alaz.glintwork.gui;

import java.util.List;
import java.util.stream.IntStream;

/** Spreads a few entries across a row of list slots so that they sit in its middle. */
public final class ShopItemSpread {

    private ShopItemSpread() {
    }

    /**
     * The places in a row of {@code width} slots, counted from 0, of {@code count} entries in order. Entries that
     * fit with a free slot between each two sit that way, centred: 3 in 7 slots are on 1, 3 and 5. More sit side
     * by side, centred, with the extra slot on the right where the row cannot be split evenly. More entries than
     * slots take the places 0 to {@code count - 1}, so a list of pages shows them in order.
     *
     * @throws IllegalArgumentException when {@code count} is negative or {@code width} is below 1
     */
    public static List<Integer> positions(int count, int width) {
        if (count < 0 || width < 1) {
            throw new IllegalArgumentException("a row of " + width + " slots cannot hold " + count + " entries");
        }
        if (count >= width) {
            return IntStream.range(0, count).boxed().toList();
        }
        if (2 * count - 1 <= width) {
            int start = (width - (2 * count - 1)) / 2;
            return IntStream.range(0, count).map(index -> start + 2 * index).boxed().toList();
        }
        int start = (width - count) / 2;
        return IntStream.range(0, count).map(index -> start + index).boxed().toList();
    }
}
