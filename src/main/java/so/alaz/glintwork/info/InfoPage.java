package so.alaz.glintwork.info;

import java.util.List;

/**
 * One page of a list.
 *
 * @param entries the entries of the page
 * @param page the number of the page, counted from 1
 * @param pages the number of pages, 1 or more
 * @param total the number of entries of every page together
 * @param <T> the type of an entry
 */
public record InfoPage<T>(List<T> entries, int page, int pages, int total) {

    /** Copies the list. */
    public InfoPage {
        entries = List.copyOf(entries);
    }

    /**
     * The page {@code requested} of {@code all}, with {@code size} entries to a page. A request below 1 gives the
     * first page and one past the last gives the last. An empty list has one empty page.
     *
     * @param requested the number of the page, counted from 1
     * @throws IllegalArgumentException when {@code size} is below 1
     */
    public static <T> InfoPage<T> of(List<T> all, int size, int requested) {
        if (size < 1) {
            throw new IllegalArgumentException("a page holds " + size + " entries, which is below 1");
        }
        int pages = Math.max(1, (all.size() + size - 1) / size);
        int page = Math.clamp(requested, 1, pages);
        int from = (page - 1) * size;
        return new InfoPage<>(all.subList(from, Math.min(all.size(), from + size)), page, pages, all.size());
    }

    /** Whether a page follows this one. */
    public boolean hasNext() {
        return page < pages;
    }
}
