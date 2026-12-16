package so.alaz.glintwork.enchanter;

import java.math.BigDecimal;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import so.alaz.glintwork.hook.Currencies;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Goods;
import so.alaz.glintwork.hook.SlotGoods;
import so.alaz.glintwork.hook.Slots;

/**
 * Drinks one bottle of experience a player holds, as one exchange: the bottle is taken from its slot, then its
 * points are paid in {@link Currencies#XP_POINTS}. A payout that is declined puts the bottle back. A player has one
 * exchange in flight at a time.
 *
 * @param <I> the type of an item stack
 */
public final class XpBottleRedeem<I> {

    /** The name of the exchange in the log. */
    public static final String KIND = "xp-bottle";

    private final InPlaceExchange<TinkererNotice> exchange;

    /**
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the exchange in flight of each player
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     */
    public XpBottleRedeem(Function<Exchange, CompletableFuture<ExchangeResult>> exchanges, PurchaseGuard guard,
                          BiFunction<UUID, TinkererNotice, CompletableFuture<?>> tell,
                          BiConsumer<String, Throwable> errors) {
        this.exchange = new InPlaceExchange<>(KIND, exchanges, guard, tell, errors, TinkererNotice::error);
    }

    /**
     * Drinks one bottle of the stack {@code held} in {@code slot} for {@code holder}. Call it on the thread of the
     * player. The hold of the player ends when the notice is delivered, or when it cannot be handed over. Never
     * throws.
     *
     * @param slot the slot of the stack, as {@link Slots} counts it
     * @param held the stack the slot holds
     * @param points the experience points of one bottle of the stack, 1 or more
     * @return {@code false} when the player has an exchange in flight, so that nothing was done
     */
    public boolean open(LostBookOpen.Holder<I> holder, int slot, I held, int points) {
        return exchange.run(holder.id(), holder.name(), () -> {
            Goods goods = SlotGoods.of(holder.slots()).take(slot, held, 1).build();
            return InPlaceExchange.Step.payout(goods, Currencies.XP_POINTS, BigDecimal.valueOf(points),
                result -> TinkererNotice.redeemed(result, points));
        });
    }
}
