package so.alaz.glintwork.enchanter;

import java.util.Map;

/**
 * What a buyer is told about one purchase.
 *
 * @param bought whether the price was taken and the book given
 * @param key the key of the message in the language file
 * @param tags the plain values the message names, by placeholder. None of them is markup
 * @param named the values the language file holds, by placeholder: each is the key of the text to show. A
 *     placeholder that is also in {@code tags} shows that plain value where the language file lacks the key
 */
public record ShopNotice(boolean bought, String key, Map<String, String> tags, Map<String, String> named) {

    /** Copies the maps. */
    public ShopNotice {
        tags = Map.copyOf(tags);
        named = Map.copyOf(named);
    }
}
