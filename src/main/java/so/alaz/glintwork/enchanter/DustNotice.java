package so.alaz.glintwork.enchanter;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Refusal;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.Dust;
import so.alaz.glintwork.item.Roman;

/**
 * What a player is told about one try to use a dust on a book or to open a mystery dust.
 *
 * @param done whether one dust was taken, and the book changed or the new dust given
 * @param key the key of the message in the language file
 * @param tags the plain values the message names, by placeholder. None of them is markup
 * @param named the values the language file holds, by placeholder: each is the key of the text to show. A
 *     placeholder that is also in {@code tags} shows that plain value where the language file lacks the key
 */
public record DustNotice(boolean done, String key, Map<String, String> tags, Map<String, String> named) {

    /** The start of the key of the message for a dust that changed a book, followed by the id of its kind. */
    public static final String APPLIED = "dust.applied.";
    /** The start of the key of the message for an opened mystery dust, followed by the id of the new kind. */
    public static final String OPENED = "dust.opened.";
    /** The key of the message for a stack of mystery dust in an inventory with no room for the new dust. */
    public static final String NO_ROOM = "dust.no-room";

    /** Copies the maps. */
    public DustNotice {
        tags = Map.copyOf(tags);
        named = Map.copyOf(named);
    }

    /**
     * The notice for {@code result}, the end of the exchange in which {@code dust} turned the book {@code before}
     * into {@code after}.
     */
    public static DustNotice applied(ExchangeResult result, Dust dust, Book before, Book after) {
        if (!result.success()) {
            return refused(result);
        }
        boolean success = dust.kind() == Dust.Kind.SUCCESS;
        Map<String, String> tags = new LinkedHashMap<>();
        tags.put("enchantment", after.enchantment());
        tags.put("level", Roman.of(after.level()));
        tags.put("percent", Integer.toString(dust.percent()));
        tags.put("from", Integer.toString(success ? before.success() : before.destroy()));
        tags.put("to", Integer.toString(success ? after.success() : after.destroy()));
        return new DustNotice(true, APPLIED + dust.kind().id(), tags,
            Map.of("enchantment", "enchant." + after.enchantment() + ".name"));
    }

    /**
     * The notice for {@code result}, the end of the exchange that turned a mystery dust into {@code made}. An
     * inventory without room has the message {@link #NO_ROOM}.
     */
    public static DustNotice opened(ExchangeResult result, Dust made) {
        if (result.success()) {
            return new DustNotice(true, OPENED + made.kind().id(),
                Map.of("percent", Integer.toString(made.percent())), Map.of());
        }
        Refusal refusal = result.refusal();
        if (refusal != null && refusal.reason() == Refusal.Reason.CAPACITY) {
            return new DustNotice(false, NO_ROOM, Map.of(), Map.of());
        }
        return refused(result);
    }

    /**
     * The notice for a dust that is not used on the clicked item. Nothing was taken.
     *
     * @throws NullPointerException when the plan has no message
     */
    public static DustNotice refused(DustApply.Plan plan) {
        return new DustNotice(false, Objects.requireNonNull(plan.message(), "message"), plan.tags(), Map.of());
    }

    /** The notice with the message {@code key} for a dust that is not used. Nothing was taken. */
    public static DustNotice refused(String key) {
        return new DustNotice(false, key, Map.of(), Map.of());
    }

    /** The notice for a try that failed before anything was taken. */
    public static DustNotice error() {
        return new DustNotice(false, Refusal.Reason.ERROR.key(), Map.of(), Map.of());
    }

    private static DustNotice refused(ExchangeResult result) {
        Map<String, String> tags = new LinkedHashMap<>(result.tags());
        tags.putIfAbsent("reason", "");
        return new DustNotice(false, result.messageKey(), tags, Map.of());
    }
}
