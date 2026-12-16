package so.alaz.glintwork.hook;

import java.time.Instant;
import java.util.UUID;

/**
 * One exchange an admin has to look at. A text that would be empty is held as {@code -}.
 *
 * @param reference the name of the entry, which the player was shown
 * @param time when the exchange ended
 * @param outcome how it ended
 * @param player the id of the player
 * @param playerName the name of the player
 * @param kind what asked for the exchange, such as {@code shop}
 * @param currency the id of the currency of the price, or {@code -} without a price
 * @param amount the price, {@code payout } followed by the amount for a payout to the player, or {@code -}
 *     without a price
 * @param items the goods in one line
 * @param error what went wrong
 */
public record ReviewEntry(String reference, Instant time, ExchangeOutcome outcome, UUID player, String playerName,
                          String kind, String currency, String amount, String items, String error) {

    /** The text held in place of an empty one. */
    public static final String NONE = "-";

    /** Replaces each empty text. */
    public ReviewEntry {
        reference = filled(reference);
        playerName = filled(playerName);
        kind = filled(kind);
        currency = filled(currency);
        amount = filled(amount);
        items = filled(items);
        error = filled(error);
    }

    private static String filled(String text) {
        return text.isEmpty() ? NONE : text;
    }
}
