package so.alaz.glintwork.hook;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;

/**
 * One exchange a player asks for, whole at the moment of asking.
 *
 * @param player the id of the player
 * @param playerName the name of the player, for the log
 * @param kind a short name of what asks, for the log, such as {@code shop}
 * @param payment the price or the payout, or {@code null} when only goods change hands
 * @param policy the rule of the caller, read once on the thread of the player before anything is touched
 * @param goods what is taken other than the price, and what the player gets
 */
public record Exchange(UUID player, String playerName, String kind, @Nullable Payment payment,
                       Supplier<Optional<Refusal>> policy, Goods goods) {

    /**
     * An amount of a currency that changes hands with the goods.
     *
     * @param currency the id of the currency
     * @param amount how much of it
     * @param payout whether the player is paid the amount after the goods changed hands, rather than charged it
     *     before
     */
    public record Payment(String currency, BigDecimal amount, boolean payout) {

        /** A price: an amount the player is charged. */
        public Payment(String currency, BigDecimal amount) {
            this(currency, amount, false);
        }
    }

    /** An exchange in which the player pays {@code amount} of {@code currency} for the goods. */
    public static Exchange charge(UUID player, String playerName, String kind, String currency, BigDecimal amount,
                                  Supplier<Optional<Refusal>> policy, Goods goods) {
        return new Exchange(player, playerName, kind, new Payment(currency, amount), policy, goods);
    }

    /** An exchange in which the player gives the goods and is paid {@code amount} of {@code currency} for them. */
    public static Exchange pay(UUID player, String playerName, String kind, String currency, BigDecimal amount,
                               Supplier<Optional<Refusal>> policy, Goods goods) {
        return new Exchange(player, playerName, kind, new Payment(currency, amount, true), policy, goods);
    }

    /** An exchange without a price. */
    public static Exchange items(UUID player, String playerName, String kind, Supplier<Optional<Refusal>> policy,
                                 Goods goods) {
        return new Exchange(player, playerName, kind, null, policy, goods);
    }
}
