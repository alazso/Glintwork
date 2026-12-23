package so.alaz.glintwork.definition;

import java.util.Collection;
import java.util.Optional;
import java.util.TreeSet;

/** The category of the enchantments of the plugin jar that CrazyEnchantments does not have. */
public final class Originals {

    /** The id of the category. */
    public static final String CATEGORY = "glintwork";

    private Originals() {
    }

    /**
     * The line that tells an owner how to sell the originals that arrived, or empty when none arrived or the shop
     * sells their category.
     *
     * @param arrived the ids of the originals whose file was written into the data folder and not yet announced
     * @param sold whether the shop has a button for {@link #CATEGORY}
     */
    public static Optional<String> hint(Collection<String> arrived, boolean sold) {
        if (arrived.isEmpty() || sold) {
            return Optional.empty();
        }
        return Optional.of("New enchantments arrived in the category " + CATEGORY + ": "
            + String.join(", ", new TreeSet<>(arrived)) + ". They are enabled and work on items that hold them, and"
            + " the shop does not sell them. To sell them, add " + CATEGORY + " with a slot and a material under"
            + " categories in menus/shop.yml, such as slot: 31 and material: WRITTEN_BOOK, and run /glintwork"
            + " reload. Until categories.yml has a category " + CATEGORY + ", its price and ranges are those of the"
            + " plugin.");
    }
}
