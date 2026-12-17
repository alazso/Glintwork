package so.alaz.glintwork.gui;

/**
 * What the page of items for sale shows.
 *
 * @param group the shop button whose items the page lists, one of {@link ShopKind#PAGES}
 * @param page the index of the page of the list, counting from 0
 */
public record ShopItemsView(String group, int page) {

    /** The same view on the page {@code index}. */
    public ShopItemsView atPage(int index) {
        return new ShopItemsView(group, index);
    }
}
