package so.alaz.glintwork.enchanter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Predicate;
import java.util.random.RandomGenerator;
import so.alaz.glintwork.config.AcquisitionSettings;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;

/**
 * Draws what a vanilla source gives. Every draw is a bounded {@link RandomGenerator#nextInt(int)}, in the order each
 * method names. Safe on any thread with a random that is.
 */
public final class AcquisitionDraw {

    private AcquisitionDraw() {
    }

    /**
     * Whether a roll at a chance of {@code hundredths} in {@link AcquisitionSettings#WHOLE} passes. 0 or less never
     * passes and {@link AcquisitionSettings#WHOLE} or more always passes, and neither draws. Any other chance draws
     * {@code nextInt(WHOLE)} once and passes when the draw is under {@code hundredths}.
     */
    public static boolean passes(int hundredths, RandomGenerator random) {
        if (hundredths <= 0) {
            return false;
        }
        return hundredths >= AcquisitionSettings.WHOLE || random.nextInt(AcquisitionSettings.WHOLE) < hundredths;
    }

    /**
     * Whether a category id can be given: {@code categories} holds it and {@link ShopDraw#pool} of
     * {@code enchantments} for it is not empty. The caller passes both from one view: the catalog in effect, or the
     * files on disk for validate.
     */
    public static Predicate<String> offers(Set<String> categories, EnchantmentRegistry enchantments) {
        return id -> categories.contains(id) && !ShopDraw.pool(enchantments, id).isEmpty();
    }

    /**
     * The category a roll gives: among the ids of {@code weights} with a weight above 0 that {@code offers} accepts,
     * each by its share of the sum of their weights. Draws {@code nextInt(sum)} once and walks the ids in the order
     * of {@code weights}. Empty, and nothing drawn, when no id is left.
     */
    public static Optional<String> category(Map<String, Integer> weights, Predicate<String> offers,
                                            RandomGenerator random) {
        Map<String, Integer> left = new LinkedHashMap<>();
        long sum = 0;
        for (Map.Entry<String, Integer> weight : weights.entrySet()) {
            if (weight.getValue() > 0 && offers.test(weight.getKey())) {
                left.put(weight.getKey(), weight.getValue());
                sum += weight.getValue();
            }
        }
        if (left.isEmpty()) {
            return Optional.empty();
        }
        int draw = random.nextInt(Math.toIntExact(sum));
        for (Map.Entry<String, Integer> weight : left.entrySet()) {
            draw -= weight.getValue();
            if (draw < 0) {
                return Optional.of(weight.getKey());
            }
        }
        throw new IllegalStateException("the draw is not under the sum of the weights");
    }

    /**
     * What a passed roll gives for {@code gives} {@code BOOK} or {@code LOST_BOOK}: the category from
     * {@link #category}, then for a {@code BOOK} the book {@link ShopDraw#draw(Category, List, RandomGenerator,
     * boolean)} draws (enchantment, level, success, destroy). A {@code LOST_BOOK} draws nothing more. Empty when no
     * category is left.
     *
     * @param chances whether books have percents
     * @throws IllegalArgumentException for {@code gives} {@code ENCHANTMENT}, which needs the item: see
     *     {@link #forItem}
     */
    public static Optional<Gift> draw(Map<String, Integer> weights, AcquisitionSettings.Gives gives,
                                      Categories categories, EnchantmentRegistry enchantments, boolean chances,
                                      RandomGenerator random) {
        if (gives == AcquisitionSettings.Gives.ENCHANTMENT) {
            throw new IllegalArgumentException("an enchantment is drawn for an item");
        }
        Optional<String> id = category(weights, offers(categories.ids(), enchantments), random);
        if (id.isEmpty()) {
            return Optional.empty();
        }
        if (gives == AcquisitionSettings.Gives.LOST_BOOK) {
            return Optional.of(new Gift(Gift.Kind.LOST_BOOK, id.get(), null));
        }
        return Optional.of(book(categories.find(id.get()).orElseThrow(), enchantments, chances, random));
    }

    /**
     * What a passed roll gives for {@code gives} {@code ENCHANTMENT}: the category from {@link #category}, then
     * among the enchantments of its pool that {@code fits} accepts, one with a level by
     * {@link ShopDraw#draw(Category, List, RandomGenerator, boolean)} without percents (enchantment, level). When
     * {@code fits} accepts none, a {@code BOOK} of the category as {@link #draw} makes it, so each category comes as
     * often for every item. Empty when no category is left.
     *
     * @param fits whether an enchantment id may go on the item as a new enchantment at level 1; it refuses every id
     *     the item holds, at any level
     * @param chances whether books have percents
     */
    public static Optional<Gift> forItem(Map<String, Integer> weights, Categories categories,
                                         EnchantmentRegistry enchantments, Predicate<String> fits, boolean chances,
                                         RandomGenerator random) {
        Optional<String> id = category(weights, offers(categories.ids(), enchantments), random);
        if (id.isEmpty()) {
            return Optional.empty();
        }
        Category category = categories.find(id.get()).orElseThrow();
        List<EnchantmentDefinition> eligible = ShopDraw.pool(enchantments, id.get()).stream()
            .filter(definition -> fits.test(definition.id())).toList();
        if (eligible.isEmpty()) {
            return Optional.of(book(category, enchantments, chances, random));
        }
        return Optional.of(new Gift(Gift.Kind.ENCHANTMENT, id.get(),
            ShopDraw.draw(category, eligible, random, false)));
    }

    /**
     * A {@code BOOK} of {@code category}, as {@link #draw} makes it, for a write the item refused.
     *
     * @param chances whether books have percents
     * @throws IllegalArgumentException when the category has no enabled enchantment
     */
    public static Gift book(Category category, EnchantmentRegistry enchantments, boolean chances,
                            RandomGenerator random) {
        return new Gift(Gift.Kind.BOOK, category.id(),
            ShopDraw.draw(category, ShopDraw.pool(enchantments, category.id()), random, chances));
    }
}
