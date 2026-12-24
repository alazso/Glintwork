package so.alaz.glintwork.enchanter;

import java.util.List;
import java.util.random.RandomGenerator;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.IntRange;
import so.alaz.glintwork.item.Book;

/** Draws the book a purchase of a category gives. */
public final class ShopDraw {

    private ShopDraw() {
    }

    /** The enabled enchantments {@code category} offers, in the order of their ids. */
    public static List<EnchantmentDefinition> pool(EnchantmentRegistry enchantments, String category) {
        return enchantments.all().stream()
            .filter(definition -> definition.enabled() && definition.categories().contains(category)).toList();
    }

    /**
     * A book of one enchantment of {@code pool}, each as likely as the others. The level is drawn from the levels of
     * {@code category} and the two percents from its ranges, every number of a range as likely as the others. The
     * draws are made in this order: enchantment, level, success, destroy.
     *
     * @throws IllegalArgumentException when the pool is empty
     */
    public static Book draw(Category category, List<EnchantmentDefinition> pool, RandomGenerator random) {
        if (pool.isEmpty()) {
            throw new IllegalArgumentException("the category " + category.id() + " has no enchantment to draw");
        }
        EnchantmentDefinition definition = pool.get(random.nextInt(pool.size()));
        int level = level(category, definition.maxLevel(), random);
        return new Book(definition.id(), level, within(category.success(), random),
            within(category.destroy(), random));
    }

    /**
     * {@link #draw(Category, List, RandomGenerator)} while {@code chances} holds. Otherwise the book has 100
     * success and 0 destroy, and only the enchantment and the level are drawn.
     *
     * @param chances whether books have percents
     * @throws IllegalArgumentException when the pool is empty
     */
    public static Book draw(Category category, List<EnchantmentDefinition> pool, RandomGenerator random,
                            boolean chances) {
        if (chances) {
            return draw(category, pool, random);
        }
        if (pool.isEmpty()) {
            throw new IllegalArgumentException("the category " + category.id() + " has no enchantment to draw");
        }
        EnchantmentDefinition definition = pool.get(random.nextInt(pool.size()));
        return Book.sure(definition.id(), level(category, definition.maxLevel(), random));
    }

    /**
     * A level from the least level of {@code category} to the lower of its greatest level and {@code maxLevel}, or
     * {@code maxLevel} when that is under the least level of the category.
     */
    static int level(Category category, int maxLevel, RandomGenerator random) {
        IntRange levels = category.levels();
        if (maxLevel < levels.min()) {
            return maxLevel;
        }
        return within(new IntRange(levels.min(), Math.min(levels.max(), maxLevel)), random);
    }

    private static int within(IntRange range, RandomGenerator random) {
        return range.min() + random.nextInt(range.max() - range.min() + 1);
    }
}
