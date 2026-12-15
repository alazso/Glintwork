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
}
