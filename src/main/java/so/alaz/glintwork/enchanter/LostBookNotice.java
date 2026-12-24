package so.alaz.glintwork.enchanter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.Roman;

/**
 * What a player is told about one try to open a lost book.
 *
 * @param opened whether the lost book was taken and the drawn book given
 * @param key the key of the message in the language file
 * @param tags the plain values the message names, by placeholder. None of them is markup
 * @param named the values the language file holds, by placeholder: each is the key of the text to show. A
 *     placeholder that is also in {@code tags} shows that plain value where the language file lacks the key
 */
public record LostBookNotice(boolean opened, String key, Map<String, String> tags, Map<String, String> named) {

    /** The key of the message for a lost book that was opened. */
    public static final String OPENED = "lost-book.opened";
    /** The key of the message for a lost book of a category that is not in effect. */
    public static final String UNKNOWN = "lost-book.unknown-category";
    /** The key of the message for a lost book that was opened while books have no percents. */
    public static final String OPENED_NO_CHANCES = "lost-book.opened-no-chances";
    /** The key of the message for a lost book of a category with no enabled enchantment. */
    public static final String EMPTY = "lost-book.category-empty";
    /** The key of the message for a stack of lost books in an inventory with no room for the drawn book. */
    public static final String NO_ROOM = "lost-book.no-room";

    /** Copies the maps. */
    public LostBookNotice {
        tags = Map.copyOf(tags);
        named = Map.copyOf(named);
    }

    /**
     * The notice for {@code result}, the end of the exchange that turned a lost book of {@code category} into
     * {@code book}. An inventory without room has the message {@link #NO_ROOM}.
     */
    public static LostBookNotice of(ExchangeResult result, Category category, Book book) {
        Map<String, String> tags = new LinkedHashMap<>();
        if (result.success()) {
            tags.put("enchantment", book.enchantment());
            tags.put("category", category.id());
            tags.put("level", Roman.of(book.level()));
            tags.put("success", Integer.toString(book.success()));
            tags.put("destroy", Integer.toString(book.destroy()));
            return new LostBookNotice(true, OPENED, tags,
                Map.of("enchantment", "enchant." + book.enchantment() + ".name", "category", category.nameKey()));
        }
        Refusal refusal = result.refusal();
        if (refusal != null && refusal.reason() == Refusal.Reason.CAPACITY) {
            return new LostBookNotice(false, NO_ROOM, Map.of(), Map.of());
        }
        tags.putAll(result.tags());
        tags.putIfAbsent("reason", "");
        return new LostBookNotice(false, result.messageKey(), tags, Map.of());
    }

    /**
     * {@link #of(ExchangeResult, Category, Book)} while {@code chances} holds. Otherwise the message of a lost
     * book that was opened is {@link #OPENED_NO_CHANCES}, and the notice holds no percent.
     *
     * @param chances whether books have percents
     */
    public static LostBookNotice of(ExchangeResult result, Category category, Book book, boolean chances) {
        LostBookNotice notice = of(result, category, book);
        if (chances || !result.success()) {
            return notice;
        }
        Map<String, String> tags = new LinkedHashMap<>(notice.tags());
        tags.keySet().removeAll(List.of("success", "destroy"));
        return new LostBookNotice(true, OPENED_NO_CHANCES, tags, notice.named());
    }

    /** The notice for a lost book whose category {@code id} is not in effect. Nothing was taken. */
    public static LostBookNotice unknown(String id) {
        return new LostBookNotice(false, UNKNOWN, Map.of("category", id), Map.of());
    }

    /** The notice for a lost book of {@code category}, which has no enabled enchantment. Nothing was taken. */
    public static LostBookNotice empty(Category category) {
        return new LostBookNotice(false, EMPTY, Map.of("category", category.id()),
            Map.of("category", category.nameKey()));
    }

    /** The notice for a try that failed before anything was taken. */
    public static LostBookNotice error() {
        return new LostBookNotice(false, Refusal.Reason.ERROR.key(), Map.of(), Map.of());
    }
}
