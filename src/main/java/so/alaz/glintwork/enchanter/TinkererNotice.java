package so.alaz.glintwork.enchanter;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import so.alaz.glintwork.config.TinkererFile;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Refusal;

/**
 * What a player is told about one sale to the tinkerer or one bottle of experience that was drunk.
 *
 * @param done whether the items changed hands and the payout was made
 * @param key the key of the message in the language file
 * @param tags the plain values the message names, by placeholder. None of them is markup
 * @param named the values the language file holds, by placeholder: each is the key of the text to show. A
 *     placeholder that is also in {@code tags} shows that plain value where the language file lacks the key
 * @param lines the lines sent after the message, one for each part of the payout of a sale
 */
public record TinkererNotice(boolean done, String key, Map<String, String> tags, Map<String, String> named,
                             List<TinkererPayout.Line> lines) {

    /** The key of the message for a sale that went through. */
    public static final String SOLD = "tinkerer.sold";
    /** The key of the message for a confirm without a picked item. */
    public static final String EMPTY = "tinkerer.empty";
    /** The key of the message for a selection priced by rates that are no longer in effect. */
    public static final String CHANGED = "tinkerer.changed";
    /** The key of the message for a confirm while another exchange of the player is in flight. */
    public static final String BUSY = "tinkerer.busy";
    /** The key of the message for a bottle that was drunk. */
    public static final String REDEEMED = "xp-bottle.redeemed";
    /** The key of the message for a payout the currency declined, after which what was taken is back. */
    public static final String PAYOUT_FAILED = "exchange.payout-failed";
    /** The key of the message for a payout whose outcome is unknown, after which what was taken stays taken. */
    public static final String PAYOUT_UNKNOWN = "exchange.payout-unknown";
    /** The key of the message for an exchange after which not everything that was taken is back. */
    public static final String NEEDS_REVIEW = "exchange.needs-review";

    /** Copies the maps and the lines. */
    public TinkererNotice {
        tags = Map.copyOf(tags);
        named = Map.copyOf(named);
        lines = List.copyOf(lines);
    }

    /**
     * The notice for {@code result}, the end of the sale of {@code count} stacks for {@code totals} under
     * {@code rates}. A sale that went through names the number of stacks as {@code count} and has one line for
     * each part of the payout.
     */
    public static TinkererNotice sold(ExchangeResult result, int count, TinkererPayout.Totals totals,
                                      TinkererFile rates) {
        if (result.success()) {
            return new TinkererNotice(true, SOLD, Map.of("count", Integer.toString(count)), Map.of(),
                TinkererPayout.lines(totals, rates));
        }
        return ended(result);
    }

    /** The notice for {@code result}, the end of the exchange that turned a bottle into {@code points}. */
    public static TinkererNotice redeemed(ExchangeResult result, int points) {
        if (result.success()) {
            return new TinkererNotice(true, REDEEMED, Map.of("points", Integer.toString(points)), Map.of(),
                List.of());
        }
        return ended(result);
    }

    /** The notice of a sale that starts no exchange and tells {@code key}. Nothing was taken. */
    public static TinkererNotice of(String key) {
        return new TinkererNotice(false, key, Map.of(), Map.of(), List.of());
    }

    /** The notice for a try that failed before anything was taken. */
    public static TinkererNotice error() {
        return of(Refusal.Reason.ERROR.key());
    }

    /**
     * The notice of an exchange that did not go through. A payout that failed or whose outcome is unknown has the
     * message of a payout, and the currency is a named value.
     */
    private static TinkererNotice ended(ExchangeResult result) {
        Map<String, String> tags = new LinkedHashMap<>(result.tags());
        Map<String, String> named = new LinkedHashMap<>();
        String currency = tags.get("currency");
        if (currency != null) {
            named.put("currency", TinkererPayout.CURRENCY + currency);
        }
        tags.putIfAbsent("reason", "");
        tags.putIfAbsent("reference", "");
        String key = switch (result.outcome()) {
            case PAYMENT_FAILED -> PAYOUT_FAILED;
            case PAYMENT_UNKNOWN -> PAYOUT_UNKNOWN;
            default -> result.messageKey();
        };
        return new TinkererNotice(false, key, tags, named, List.of());
    }
}
