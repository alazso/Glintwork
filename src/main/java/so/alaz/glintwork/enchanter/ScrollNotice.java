package so.alaz.glintwork.enchanter;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.Roman;
import so.alaz.glintwork.item.Scroll;

/**
 * What a player is told about one try to use a scroll on an item.
 *
 * @param done whether one scroll was taken and the item changed
 * @param key the key of the message in the language file
 * @param tags the plain values the message names, by placeholder. None of them is markup
 * @param named the values the language file holds, by placeholder: each is the key of the text to show. A
 *     placeholder that is also in {@code tags} shows that plain value where the language file lacks the key
 */
public record ScrollNotice(boolean done, String key, Map<String, String> tags, Map<String, String> named) {

    /** The start of the key of the message for a scroll that changed an item, followed by the id of the scroll. */
    public static final String APPLIED = "scroll.applied.";
    /** The key of the message for a transmog scroll that took the count suffix off an item without enchantments. */
    public static final String TRANSMOG_CLEARED = "scroll.applied.transmog-cleared";
    /** The key of the message for a black scroll whose book has no room in the inventory. */
    public static final String NO_ROOM = "scroll.no-room";
    /** The key of the message for a black scroll that gave its book while books have no percents. */
    public static final String BLACK_NO_CHANCES = "scroll.applied.black-no-chances";
    /** The key of the message for an item that could not be changed when the scroll was to be used. */
    public static final String UNCHANGED = "scroll.refused.unchanged";
    /** The key of the message for a scroll that was not used because the player has an exchange in flight. */
    public static final String BUSY = "scroll.busy";

    /** Copies the maps. */
    public ScrollNotice {
        tags = Map.copyOf(tags);
        named = Map.copyOf(named);
    }

    /**
     * The notice for {@code result}, the end of the exchange that carried out {@code plan}. A black scroll whose
     * book did not fit has the message {@link #NO_ROOM}. The message of a black scroll names the enchantment of
     * the book, its level and its two percents, and the message of a transmog scroll the number of enchantments.
     * A transmog scroll on an item without enchantments has the message {@link #TRANSMOG_CLEARED}.
     */
    public static ScrollNotice applied(ExchangeResult result, ScrollApply.Plan plan) {
        if (!result.success()) {
            Refusal refusal = result.refusal();
            if (refusal != null && refusal.reason() == Refusal.Reason.CAPACITY && plan.book() != null) {
                return new ScrollNotice(false, NO_ROOM, Map.of(), Map.of());
            }
            Map<String, String> tags = new LinkedHashMap<>(result.tags());
            tags.putIfAbsent("reason", "");
            return new ScrollNotice(false, result.messageKey(), tags, Map.of());
        }
        String key = APPLIED + plan.scroll().id();
        Book book = plan.book();
        if (book != null) {
            return new ScrollNotice(true, key, Map.of("enchantment", book.enchantment(),
                "level", Roman.of(book.level()), "success", Integer.toString(book.success()),
                "destroy", Integer.toString(book.destroy())),
                Map.of("enchantment", "enchant." + book.enchantment() + ".name"));
        }
        ItemState next = plan.next();
        int count = next == null ? 0 : next.enchants().size();
        if (plan.scroll() == Scroll.TRANSMOG && count == 0) {
            return new ScrollNotice(true, TRANSMOG_CLEARED, Map.of(), Map.of());
        }
        return new ScrollNotice(true, key, Map.of("count", Integer.toString(count)), Map.of());
    }

    /**
     * {@link #applied(ExchangeResult, ScrollApply.Plan)} while {@code chances} holds. Otherwise the message of a
     * black scroll that went through is {@link #BLACK_NO_CHANCES}, which names no percent.
     *
     * @param chances whether books have percents
     */
    public static ScrollNotice applied(ExchangeResult result, ScrollApply.Plan plan, boolean chances) {
        Book book = plan.book();
        if (chances || !result.success() || book == null) {
            return applied(result, plan);
        }
        return new ScrollNotice(true, BLACK_NO_CHANCES, Map.of("enchantment", book.enchantment(),
            "level", Roman.of(book.level())), Map.of("enchantment", "enchant." + book.enchantment() + ".name"));
    }

    /**
     * The notice for a scroll that is not used on the clicked item. Nothing was taken.
     *
     * @throws NullPointerException when the plan has no message
     */
    public static ScrollNotice refused(ScrollApply.Plan plan) {
        return new ScrollNotice(false, Objects.requireNonNull(plan.message(), "message"), Map.of(), Map.of());
    }

    /** The notice for an item that could not be changed when the scroll was to be used. Nothing was taken. */
    public static ScrollNotice unchanged() {
        return new ScrollNotice(false, UNCHANGED, Map.of(), Map.of());
    }

    /** The notice for a scroll that was not used because the player has an exchange in flight. Nothing was taken. */
    public static ScrollNotice busy() {
        return new ScrollNotice(false, BUSY, Map.of(), Map.of());
    }

    /** The notice for a try that failed before anything was taken. */
    public static ScrollNotice error() {
        return new ScrollNotice(false, Refusal.Reason.ERROR.key(), Map.of(), Map.of());
    }
}
