package so.alaz.glintwork.hook;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/**
 * How an exchange ended, with what the caller shows the player.
 *
 * @param outcome how it ended
 * @param refusal the check that said no, for a refused exchange and for one reverted by the check after the
 *     withdrawal, else {@code null}
 * @param detail the words of the source of the price or of an error, as plain text, or empty
 * @param reference the name of the entry in the list for admins, for an outcome that is listed, else {@code null}
 * @param tags the values the message names, by placeholder: those of the refusal, {@code currency} (the id) and
 *     {@code amount} of a price, {@code reason} for a detail and {@code reference}. None of them is markup
 */
public record ExchangeResult(ExchangeOutcome outcome, @Nullable Refusal refusal, String detail,
                             @Nullable String reference, Map<String, String> tags) {

    /**
     * Copies the tags.
     *
     * @throws IllegalArgumentException when a refused exchange has no refusal
     */
    public ExchangeResult {
        if (outcome == ExchangeOutcome.REFUSED && refusal == null) {
            throw new IllegalArgumentException("a refused exchange names its refusal");
        }
        tags = Map.copyOf(tags);
    }

    /** A result whose tags are those of the refusal, of the price of {@code exchange}, the detail and the reference. */
    static ExchangeResult of(ExchangeOutcome outcome, Exchange exchange, @Nullable Refusal refusal, String detail,
                             @Nullable String reference) {
        Map<String, String> tags = new LinkedHashMap<>();
        if (refusal != null) {
            tags.putAll(refusal.tags());
        }
        Exchange.Payment payment = exchange.payment();
        if (payment != null) {
            tags.put("currency", payment.currency());
            tags.put("amount", payment.amount().toPlainString());
        }
        if (!detail.isEmpty()) {
            tags.put("reason", detail);
        }
        if (reference != null) {
            tags.put("reference", reference);
        }
        return new ExchangeResult(outcome, refusal, detail, reference, tags);
    }

    /** Whether the price was taken and the goods changed hands. */
    public boolean success() {
        return outcome == ExchangeOutcome.SUCCESS;
    }

    /**
     * The key of the message for the player in the language file.
     *
     * @throws IllegalStateException for a success, which has no message here
     */
    public String messageKey() {
        if (outcome == ExchangeOutcome.SUCCESS) {
            throw new IllegalStateException("a success has no message");
        }
        if (outcome == ExchangeOutcome.REFUSED) {
            return refusal.messageKey();
        }
        return "exchange." + outcome.name().toLowerCase(Locale.ROOT).replace('_', '-');
    }
}
