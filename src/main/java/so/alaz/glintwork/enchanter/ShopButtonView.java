package so.alaz.glintwork.enchanter;

import java.util.LinkedHashMap;
import java.util.Map;
import so.alaz.glintwork.definition.Category;

/**
 * What the button of a category shows.
 *
 * @param available whether the category sells a book now
 * @param tags the plain values the text names, by placeholder
 * @param named the values the language file holds, by placeholder: each is the key of the text to show. A
 *     placeholder that is also in {@code tags} shows that plain value where the language file lacks the key
 */
public record ShopButtonView(boolean available, Map<String, String> tags, Map<String, String> named) {

    /** Copies the maps. */
    public ShopButtonView {
        tags = Map.copyOf(tags);
        named = Map.copyOf(named);
    }

    /**
     * The view of {@code category}: its cost, its currency and its ranges.
     *
     * @param enabled how many enabled enchantments the category offers
     */
    public static ShopButtonView of(Category category, int enabled) {
        Map<String, String> tags = new LinkedHashMap<>();
        tags.put("category", category.id());
        tags.put("cost", Integer.toString(category.cost()));
        tags.put("success_min", Integer.toString(category.success().min()));
        tags.put("success_max", Integer.toString(category.success().max()));
        tags.put("destroy_min", Integer.toString(category.destroy().min()));
        tags.put("destroy_max", Integer.toString(category.destroy().max()));
        tags.put("level_min", Integer.toString(category.levels().min()));
        tags.put("level_max", Integer.toString(category.levels().max()));
        return new ShopButtonView(enabled > 0, tags,
            Map.of("category", category.nameKey(), "currency", ShopNotices.CURRENCY + category.currency()));
    }

    /**
     * The view of the item of {@code offer}: its cost, its currency, its percent and the category of a lost book.
     *
     * @param available whether a click buys the item
     */
    public static ShopButtonView of(ShopOffer offer, boolean available) {
        Map<String, String> tags = new LinkedHashMap<>();
        tags.put("cost", Integer.toString(offer.price().cost()));
        tags.put("percent", Integer.toString(offer.percent()));
        tags.put("category", offer.category());
        Map<String, String> named = new LinkedHashMap<>();
        named.put("currency", ShopNotices.CURRENCY + offer.price().currency());
        if (!offer.category().isEmpty()) {
            named.put("category", Category.nameKey(offer.category()));
        }
        return new ShopButtonView(available, tags, named);
    }
}
