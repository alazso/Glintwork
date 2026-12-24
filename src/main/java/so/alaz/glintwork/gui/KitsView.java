package so.alaz.glintwork.gui;

/**
 * What the list of kits shows.
 *
 * @param page the index of the page of the list, counting from 0
 * @param previewing whether a left click on a kit shows its preview rather than claiming it
 */
public record KitsView(int page, boolean previewing) {

    /** The first page, where a left click claims. */
    public static KitsView first() {
        return new KitsView(0, false);
    }

    /** The same view on the page {@code index}. */
    public KitsView atPage(int index) {
        return new KitsView(index, previewing);
    }

    /** The same page with the other meaning of a left click. */
    public KitsView toggled() {
        return new KitsView(page, !previewing);
    }
}
