package so.alaz.glintwork.gui;

/**
 * What the preview of a kit shows.
 *
 * @param kit the id of the kit
 * @param page the index of the page of the list, counting from 0
 */
public record KitPreviewView(String kit, int page) {

    /** The same view on the page {@code index}. */
    public KitPreviewView atPage(int index) {
        return new KitPreviewView(kit, index);
    }
}
