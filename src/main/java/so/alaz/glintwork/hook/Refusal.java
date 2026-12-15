package so.alaz.glintwork.hook;

import java.util.Locale;
import java.util.Map;

/**
 * Why a check of an exchange said no.
 *
 * @param reason the kind of the refusal
 * @param messageKey the key of the message for the player in the language file
 * @param tags the values the message names, by placeholder
 */
public record Refusal(Reason reason, String messageKey, Map<String, String> tags) {

    /** The kinds of refusal. */
    public enum Reason {
        /** Glintwork stands by. */
        STANDBY,
        /** The player is not on the server. */
        OFFLINE,
        /** A rule of the caller said no. The caller names the message. */
        POLICY,
        /** A slot no longer holds the stack the exchange was made for. */
        SLOTS,
        /** The inventory has no room for what the player would get. */
        CAPACITY,
        /** No currency has the id, or its source cannot be asked now. */
        CURRENCY_UNAVAILABLE,
        /** The currency cannot move the amount exactly. */
        AMOUNT,
        /** The player holds less than the price. */
        BALANCE,
        /** The thread of the currency took no work, as while the plugin is being disabled. */
        UNAVAILABLE,
        /** A check threw. */
        ERROR;

        /** The key of the message for the reason, such as {@code exchange.refused.currency-unavailable}. */
        public String key() {
            return "exchange.refused." + name().toLowerCase(Locale.ROOT).replace('_', '-');
        }
    }

    /** Copies the tags. */
    public Refusal {
        tags = Map.copyOf(tags);
    }

    /** A refusal with the message of {@code reason} and no tags. */
    public static Refusal of(Reason reason) {
        return of(reason, Map.of());
    }

    /** A refusal with the message of {@code reason}. */
    public static Refusal of(Reason reason, Map<String, String> tags) {
        return new Refusal(reason, reason.key(), tags);
    }

    /** A refusal by a rule of the caller, with the caller's own message. */
    public static Refusal policy(String messageKey, Map<String, String> tags) {
        return new Refusal(Reason.POLICY, messageKey, tags);
    }
}
