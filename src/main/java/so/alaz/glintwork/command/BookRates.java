package so.alaz.glintwork.command;

import java.util.Comparator;
import java.util.Optional;
import java.util.random.RandomGenerator;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.IntRange;
import so.alaz.glintwork.item.Book;

/** Draws the success and destroy percents of a new book. */
public final class BookRates {

    private BookRates() {
    }

    /**
     * A book of {@code definition} at {@code level}. A percent that is not given is drawn from the range of the
     * rarest category that offers the enchantment; an enchantment in no category gets 100 success and 0 destroy.
     *
     * @param success the success percent, or {@code null} to draw it
     * @param destroy the destroy percent, or {@code null} to draw it
     */
    public static Book draw(EnchantmentDefinition definition, int level, Categories categories,
                            Integer success, Integer destroy, RandomGenerator random) {
        Optional<Category> category = definition.categories().stream().map(categories::find)
            .flatMap(Optional::stream).max(Comparator.comparingInt(Category::rarity).thenComparing(Category::id));
        int drawnSuccess = success != null ? success
            : category.map(found -> within(found.success(), random)).orElse(100);
        int drawnDestroy = destroy != null ? destroy
            : category.map(found -> within(found.destroy(), random)).orElse(0);
        return new Book(definition.id(), level, clamp(drawnSuccess), clamp(drawnDestroy));
    }

    private static int within(IntRange range, RandomGenerator random) {
        return range.min() + random.nextInt(range.max() - range.min() + 1);
    }

    private static int clamp(int percent) {
        return Math.max(0, Math.min(100, percent));
    }
}
