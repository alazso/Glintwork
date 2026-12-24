package so.alaz.glintwork.enchanter;

import java.util.LinkedHashMap;
import java.util.List;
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
    /** The key of the message for a book that was bought while books have no percents. */
    public static final String BOUGHT_NO_CHANCES = "shop.bought-no-chances";
    /** The start of the key of the display name of a currency, followed by its id. */
    public static final String CURRENCY = "exchange.currency.";
    /** The start of the key of the message for an item that was bought, followed by the id of the item. */
    public static final String BOUGHT_ITEM = BOUGHT + "-item.";
    /** The key of the message for an item whose price changed after its button was drawn. */
    public static final String ITEM_CHANGED = "shop.item-changed";
    /** The key of the message for an item the shop no longer sells. */
    public static final String ITEM_UNAVAILABLE = "shop.item-unavailable";
    /** The key of the message for a lost book of a category without an enabled enchantment. */
    public static final String LOST_BOOK_EMPTY = "shop.lost-book-empty";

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
        return failure(result);
    }

    /**
     * {@link #of(ExchangeResult, Category, Book)} while {@code chances} holds. Otherwise the message of a book
     * that was bought is {@link #BOUGHT_NO_CHANCES}, and the notice holds no percent.
     *
     * @param chances whether books have percents
     */
    public static ShopNotice of(ExchangeResult result, Category category, Book book, boolean chances) {
        ShopNotice notice = of(result, category, book);
        if (chances || !result.success()) {
            return notice;
        }
        Map<String, String> tags = new LinkedHashMap<>(notice.tags());
        tags.keySet().removeAll(List.of("success", "destroy"));
        return new ShopNotice(true, BOUGHT_NO_CHANCES, tags, notice.named());
    }

    /**
     * The notice for {@code result}, the end of the exchange that sold the item of {@code offer}. The currency is
     * always a named value, and so is the category of a lost book.
     */
    public static ShopNotice item(ExchangeResult result, ShopOffer offer) {
        if (!result.success()) {
            return failure(result);
        }
        Map<String, String> tags = new LinkedHashMap<>();
        Map<String, String> named = new LinkedHashMap<>();
        tags.put("amount", Integer.toString(offer.price().cost()));
        tags.put("percent", Integer.toString(offer.percent()));
        tags.put("category", offer.category());
        named.put("currency", CURRENCY + offer.price().currency());
        if (!offer.category().isEmpty()) {
            named.put("category", Category.nameKey(offer.category()));
        }
        return new ShopNotice(true, BOUGHT_ITEM + offer.item().id(), tags, named);
    }

    private static ShopNotice failure(ExchangeResult result) {
        Map<String, String> tags = new LinkedHashMap<>(result.tags());
        Map<String, String> named = new LinkedHashMap<>();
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

    /** The notice for an item whose price or percent is no longer what its button showed. Nothing was taken. */
    public static ShopNotice itemChanged() {
        return new ShopNotice(false, ITEM_CHANGED, Map.of(), Map.of());
    }

    /** The notice for an item the shop no longer sells. Nothing was taken. */
    public static ShopNotice itemUnavailable() {
        return new ShopNotice(false, ITEM_UNAVAILABLE, Map.of(), Map.of());
    }

    /** The notice for a lost book of a category that has no enabled enchantment now. Nothing was taken. */
    public static ShopNotice lostBookEmpty() {
        return new ShopNotice(false, LOST_BOOK_EMPTY, Map.of(), Map.of());
    }

    /** The notice for a purchase that failed before anything was taken. */
    public static ShopNotice error() {
        return new ShopNotice(false, Refusal.Reason.ERROR.key(), Map.of(), Map.of());
    }
}
