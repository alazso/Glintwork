package so.alaz.glintwork.enchanter;

import java.util.LinkedHashMap;
import java.util.Map;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.Roman;

/** Turns the end of a purchase into what the buyer is told. */
public final class ShopNotices {

    /** The key of the message for a purchase that went through. */
    public static final String BOUGHT = "shop.bought";
    /** The key of the message for a category that sells nothing now. */
    public static final String EMPTY = "shop.category-empty";
    /** The key of the message for a category that changed after its button was drawn. */
    public static final String CHANGED = "shop.category-changed";
    /** The start of the key of the display name of a currency, followed by its id. */
    public static final String CURRENCY = "exchange.currency.";

    private ShopNotices() {
    }

    /**
     * The notice for {@code result}, the end of the exchange that sold {@code book} of {@code category}. The
     * currency is always a named value, never a plain one.
     */
    public static ShopNotice of(ExchangeResult result, Category category, Book book) {
        Map<String, String> tags = new LinkedHashMap<>();
        Map<String, String> named = new LinkedHashMap<>();
        if (result.success()) {
            tags.put("enchantment", book.enchantment());
            tags.put("category", category.id());
            tags.put("level", Roman.of(book.level()));
            tags.put("success", Integer.toString(book.success()));
            tags.put("destroy", Integer.toString(book.destroy()));
            tags.put("amount", Integer.toString(category.cost()));
            named.put("enchantment", "enchant." + book.enchantment() + ".name");
            named.put("category", category.nameKey());
            named.put("currency", CURRENCY + category.currency());
            return new ShopNotice(true, BOUGHT, tags, named);
        }
        tags.putAll(result.tags());
        String currency = tags.remove("currency");
        if (currency != null) {
            named.put("currency", CURRENCY + currency);
        }
        tags.putIfAbsent("reason", "");
        return new ShopNotice(false, result.messageKey(), tags, named);
    }

    /** The notice for a category that has no enabled enchantment or is gone. Nothing was taken. */
    public static ShopNotice empty() {
        return new ShopNotice(false, EMPTY, Map.of(), Map.of());
    }

    /** The notice for a category that is no longer what its button showed. Nothing was taken. */
    public static ShopNotice changed() {
        return new ShopNotice(false, CHANGED, Map.of(), Map.of());
    }

    /** The notice for a purchase that failed before anything was taken. */
    public static ShopNotice error() {
        return new ShopNotice(false, Refusal.Reason.ERROR.key(), Map.of(), Map.of());
    }
}
