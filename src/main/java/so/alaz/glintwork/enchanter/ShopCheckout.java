package so.alaz.glintwork.enchanter;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Goods;

/**
 * Runs one purchase of the shop for a player: holds the player in the guard, runs the exchange of the order and
 * tells the player how it ended. A player has one purchase in flight at a time, shared with every other exchange
 * that takes the same guard. The hold of the player ends when the notice is delivered, or when it cannot be handed
 * over.
 */
final class ShopCheckout {

    /** What a purchase does once its player holds the guard. */
    sealed interface Step permits Refuse, Order {
    }

    /**
     * Ends the purchase without an exchange.
     *
     * @param notice what the player is told
     */
    record Refuse(ShopNotice notice) implements Step {
    }

    /**
     * Runs one exchange that gives {@code goods} for {@code cost} of {@code currency}, or for nothing when
     * {@code cost} is 0.
     *
     * @param notice what the player is told for the result of the exchange; may throw
     */
    record Order(String currency, int cost, Goods goods, Function<ExchangeResult, ShopNotice> notice)
        implements Step {
    }

    private final String source;
    private final Function<Exchange, CompletableFuture<ExchangeResult>> exchanges;
    private final PurchaseGuard guard;
    private final BiFunction<UUID, ShopNotice, CompletableFuture<?>> tell;
    private final BiConsumer<String, Throwable> errors;

    /**
     * @param source the prefix of the name of the source each failure is reported with, such as {@code shop:}
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the purchase in flight of each player
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     */
    ShopCheckout(String source, Function<Exchange, CompletableFuture<ExchangeResult>> exchanges, PurchaseGuard guard,
                 BiFunction<UUID, ShopNotice, CompletableFuture<?>> tell, BiConsumer<String, Throwable> errors) {
        this.source = source;
        this.exchanges = exchanges;
        this.guard = guard;
        this.tell = tell;
        this.errors = errors;
    }

    /**
     * Runs the purchase of {@code step} for the player {@code player}, named {@code name} in the log. {@code step}
     * is called once the player holds the guard, on the calling thread. A failure of {@code step} tells the player
     * of an error. Never throws.
     *
     * @return {@code false} when the player has a purchase in flight, so that nothing was done
     */
    boolean run(UUID player, String name, Supplier<Step> step) {
        OptionalLong entered = guard.enter(player);
        if (entered.isEmpty()) {
            return false;
        }
        long token = entered.getAsLong();
        try {
            switch (step.get()) {
                case Refuse refuse -> finish(player, token, refuse.notice());
                case Order order -> {
                    Exchange exchange = order.cost() == 0
                        ? Exchange.items(player, name, ShopPurchase.KIND, Optional::empty, order.goods())
                        : Exchange.charge(player, name, ShopPurchase.KIND, order.currency(),
                            new BigDecimal(order.cost()), Optional::empty, order.goods());
                    exchanges.apply(exchange).whenComplete((result, failure) -> {
                        ShopNotice notice = ShopNotices.error();
                        try {
                            notice = notice(result, failure, order);
                        } finally {
                            finish(player, token, notice);
                        }
                    });
                }
            }
        } catch (Throwable failure) {
            try {
                errors.accept(source + "buy", failure);
            } finally {
                finish(player, token, ShopNotices.error());
            }
        }
        return true;
    }

    private ShopNotice notice(@Nullable ExchangeResult result, @Nullable Throwable failure, Order order) {
        if (failure != null) {
            errors.accept(source + "exchange", failure);
            return ShopNotices.error();
        }
        try {
            if (result == null) {
                throw new IllegalStateException("the exchange ended without a result");
            }
            return order.notice().apply(result);
        } catch (Throwable thrown) {
            errors.accept(source + "notice", thrown);
            return ShopNotices.error();
        }
    }

    private void finish(UUID player, long token, ShopNotice notice) {
        try {
            tell.apply(player, notice).whenComplete((done, failure) -> guard.leave(player, token));
        } catch (Throwable failure) {
            try {
                errors.accept(source + "tell", failure);
            } finally {
                guard.leave(player, token);
            }
        }
    }
}
