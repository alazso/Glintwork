package so.alaz.glintwork.enchanter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.Roman;

/**
 * What a player is told about one try to combine two items at the blacksmith.
 *
 * @param done whether the first item changed and the second was used up
 * @param reset whether the selection that was confirmed no longer matches the inventory, so that the menu forgets
 *     it while it still shows that selection
 * @param key the key of the message in the language file
 * @param tags the plain values the message names, by placeholder. None of them is markup
 * @param named the values the language file holds, by placeholder: each is the key of the text to show. A
 *     placeholder that is also in {@code tags} shows that plain value where the language file lacks the key
 * @param selection the selection that was confirmed, or {@code null} when the notice is about none
 */
public record BlacksmithNotice(boolean done, boolean reset, String key, Map<String, String> tags,
                               Map<String, String> named, @Nullable BlacksmithSelection<?> selection) {

    /** The key of the message for two books that made one of the next level. */
    public static final String BOOK = "blacksmith.done.book";
    /** The key of the message for two items that combined. */
    public static final String ITEM = "blacksmith.done.item";
    /** The end of the key of the message of a combination that cost nothing, after {@link #BOOK} or {@link #ITEM}. */
    public static final String FREE = "-free";
    /**
     * The end of the key of the message of two books that were combined while books have no percents, after
     * {@link #BOOK} and after {@link #FREE} where the combination cost nothing.
     */
    public static final String NO_CHANCES = "-no-chances";
    /** The key of the message for a selected item that moved or changed before the confirm. */
    public static final String MOVED = "blacksmith.moved";
    /** The key of the message for a result that is no longer the one the menu showed. */
    public static final String CHANGED = "blacksmith.changed";
    /** The key of the message for a confirm with fewer than two items selected. */
    public static final String SELECT = "blacksmith.select";
    /** The key of the message for a confirm while another exchange of the player runs. */
    public static final String BUSY = "blacksmith.busy";
    /** The key of the message for a confirm by a player without the permission of the blacksmith. */
    public static final String DENIED = "blacksmith.denied";
    /** The key of the message for a combination a plugin on the server cancelled. */
    public static final String CANCELLED = "blacksmith.cancelled";
    /** The start of the key of the display name of a currency, followed by its id. */
    public static final String CURRENCY = ShopNotices.CURRENCY;

    /** Copies the maps. */
    public BlacksmithNotice {
        tags = Map.copyOf(tags);
        named = Map.copyOf(named);
    }

    private BlacksmithNotice(boolean done, boolean reset, String key, Map<String, String> tags,
                             Map<String, String> named) {
        this(done, reset, key, tags, named, null);
    }

    /** This notice about {@code confirmed}, the selection that was confirmed. */
    public BlacksmithNotice about(BlacksmithSelection<?> confirmed) {
        return new BlacksmithNotice(done, reset, key, tags, named, Objects.requireNonNull(confirmed, "confirmed"));
    }

    /**
     * The selection an open blacksmith holds after this notice: none when the notice resets the selection and
     * {@code open} is still the one that was confirmed, else {@code open}.
     */
    public <I> BlacksmithSelection<I> next(BlacksmithSelection<I> open) {
        return reset && open.equals(selection) ? BlacksmithSelection.empty() : open;
    }

    /**
     * The notice for {@code result}, the end of the exchange that carried out {@code plan}. The message of a
     * combination that went through names the price, unless it cost nothing, and for two books the enchantment,
     * the new level and the rates.
     */
    public static BlacksmithNotice of(ExchangeResult result, BlacksmithPlan plan) {
        Map<String, String> tags = new LinkedHashMap<>();
        Map<String, String> named = new LinkedHashMap<>();
        if (!result.success()) {
            tags.putAll(result.tags());
            String currency = tags.remove("currency");
            if (currency != null) {
                named.put("currency", CURRENCY + currency);
            }
            tags.putIfAbsent("reason", "");
            Refusal refusal = result.refusal();
            boolean stale = refusal != null && refusal.reason() == Refusal.Reason.SLOTS;
            return new BlacksmithNotice(false, stale, result.messageKey(), tags, named);
        }
        tags.put("amount", Long.toString(plan.total()));
        tags.put("changes", Integer.toString(plan.changes().size()));
        named.put("currency", CURRENCY + plan.currency());
        String free = plan.total() == 0 ? FREE : "";
        Book book = plan.book();
        if (book == null) {
            return new BlacksmithNotice(true, true, ITEM + free, tags, named);
        }
        tags.put("enchantment", book.enchantment());
        tags.put("level", Roman.of(book.level()));
        tags.put("success", Integer.toString(book.success()));
        tags.put("destroy", Integer.toString(book.destroy()));
        named.put("enchantment", "enchant." + book.enchantment() + ".name");
        return new BlacksmithNotice(true, true, BOOK + free, tags, named);
    }

    /**
     * {@link #of(ExchangeResult, BlacksmithPlan)} while {@code chances} holds. Otherwise the message of two books
     * that were combined has {@link #NO_CHANCES} after its key, and the notice holds no percent.
     *
     * @param chances whether books have percents
     */
    public static BlacksmithNotice of(ExchangeResult result, BlacksmithPlan plan, boolean chances) {
        BlacksmithNotice notice = of(result, plan);
        if (chances || !result.success() || plan.book() == null) {
            return notice;
        }
        Map<String, String> tags = new LinkedHashMap<>(notice.tags());
        tags.keySet().removeAll(List.of("success", "destroy"));
        return new BlacksmithNotice(true, notice.reset(), notice.key() + NO_CHANCES, tags, notice.named(),
            notice.selection());
    }

    /**
     * The notice for two items that do not combine. Nothing was taken.
     *
     * @throws NullPointerException when the plan has no message
     */
    public static BlacksmithNotice refused(BlacksmithPlan plan) {
        Map<String, String> tags = new LinkedHashMap<>(plan.details());
        Map<String, String> named = new LinkedHashMap<>();
        String enchantment = tags.get("enchantment");
        if (enchantment != null) {
            named.put("enchantment", "enchant." + enchantment + ".name");
        }
        return new BlacksmithNotice(false, false, Objects.requireNonNull(plan.message(), "message"), tags, named);
    }

    /** The notice for a selected item that moved or changed. Nothing was taken. */
    public static BlacksmithNotice moved() {
        return new BlacksmithNotice(false, true, MOVED, Map.of(), Map.of());
    }

    /** The notice for a result that changed after the menu showed it. Nothing was taken. */
    public static BlacksmithNotice changed() {
        return new BlacksmithNotice(false, false, CHANGED, Map.of(), Map.of());
    }

    /** The notice for a confirm with fewer than two items selected. Nothing was taken. */
    public static BlacksmithNotice select() {
        return new BlacksmithNotice(false, false, SELECT, Map.of(), Map.of());
    }

    /** The notice for a confirm while another exchange of the player runs. Nothing was taken. */
    public static BlacksmithNotice busy() {
        return new BlacksmithNotice(false, false, BUSY, Map.of(), Map.of());
    }

    /** The notice for a confirm by a player without the permission of the blacksmith. Nothing was taken. */
    public static BlacksmithNotice denied() {
        return new BlacksmithNotice(false, false, DENIED, Map.of(), Map.of());
    }

    /** The notice for a combination a plugin on the server cancelled. Nothing was taken. */
    public static BlacksmithNotice cancelled() {
        return new BlacksmithNotice(false, false, CANCELLED, Map.of(), Map.of());
    }

    /** The notice for a try that failed before anything was taken. */
    public static BlacksmithNotice error() {
        return new BlacksmithNotice(false, false, Refusal.Reason.ERROR.key(), Map.of(), Map.of());
    }
}
