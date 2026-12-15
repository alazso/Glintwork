package so.alaz.glintwork.enchanter;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.Roman;

/**
 * What a player is told about one try to use a scrambler on a book.
 *
 * @param done whether one scrambler was taken and the book has new rates
 * @param key the key of the message in the language file
 * @param tags the plain values the message names, by placeholder. None of them is markup
 * @param named the values the language file holds, by placeholder: each is the key of the text to show. A
 *     placeholder that is also in {@code tags} shows that plain value where the language file lacks the key
 * @param plan the plan the exchange carried out when {@code done}, else {@code null}
 */
public record ScramblerNotice(boolean done, String key, Map<String, String> tags, Map<String, String> named,
                              ScramblerApply.@Nullable Plan plan) {

    /** The key of the message for a scrambler that gave a book new rates. */
    public static final String APPLIED = "scrambler.applied";
    /** The key of the message for a scrambler that was not used because the player has an exchange in flight. */
    public static final String BUSY = "scrambler.busy";

    /** Copies the maps. */
    public ScramblerNotice {
        tags = Map.copyOf(tags);
        named = Map.copyOf(named);
    }

    /**
     * The notice for {@code result}, the end of the exchange that carried out {@code plan}. The message of a
     * scrambler that was used names the enchantment of the book, its level, and its two percents before and after.
     *
     * @throws NullPointerException when the exchange went through and the plan has no book before or after
     */
    public static ScramblerNotice applied(ExchangeResult result, ScramblerApply.Plan plan) {
        if (!result.success()) {
            Map<String, String> tags = new LinkedHashMap<>(result.tags());
            tags.putIfAbsent("reason", "");
            return new ScramblerNotice(false, result.messageKey(), tags, Map.of(), null);
        }
        Book before = Objects.requireNonNull(plan.before(), "before");
        Book next = Objects.requireNonNull(plan.next(), "next");
        Map<String, String> tags = new LinkedHashMap<>();
        tags.put("enchantment", next.enchantment());
        tags.put("level", Roman.of(next.level()));
        tags.put("old_success", Integer.toString(before.success()));
        tags.put("old_destroy", Integer.toString(before.destroy()));
        tags.put("success", Integer.toString(next.success()));
        tags.put("destroy", Integer.toString(next.destroy()));
        return new ScramblerNotice(true, APPLIED, tags,
            Map.of("enchantment", "enchant." + next.enchantment() + ".name"), plan);
    }

    /**
     * The notice for a scrambler that is not used on the clicked item. Nothing was taken.
     *
     * @throws NullPointerException when the plan has no message
     */
    public static ScramblerNotice refused(ScramblerApply.Plan plan) {
        return new ScramblerNotice(false, Objects.requireNonNull(plan.message(), "message"), Map.of(), Map.of(), null);
    }

    /** The notice for a scrambler that was not used because the player has an exchange in flight. */
    public static ScramblerNotice busy() {
        return new ScramblerNotice(false, BUSY, Map.of(), Map.of(), null);
    }

    /** The notice for a try that failed before anything was taken. */
    public static ScramblerNotice error() {
        return new ScramblerNotice(false, Refusal.Reason.ERROR.key(), Map.of(), Map.of(), null);
    }
}
