package so.alaz.glintwork.enchanter;

import java.math.BigDecimal;
import java.util.Objects;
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
import so.alaz.glintwork.hook.SlotGoods;
import so.alaz.glintwork.hook.Slots;

/**
 * Runs one exchange without a price, or with a payout, for a player and tells the player how it ended. A player
 * has one exchange in flight at a time: the hold of the player ends when the notice is delivered, or when it
 * cannot be handed over.
 *
 * @param <N> the type of a notice
 */
public final class InPlaceExchange<N> {

    private final String kind;
    private final Function<Exchange, CompletableFuture<ExchangeResult>> exchanges;
    private final PurchaseGuard guard;
    private final BiFunction<UUID, N, CompletableFuture<?>> tell;
    private final BiConsumer<String, Throwable> errors;
    private final Supplier<N> error;

    /**
     * What one try does: it ends with a notice and no exchange, or it runs an exchange.
     *
     * @param stop the notice of a try that starts no exchange, else {@code null}
     * @param goods the goods of the exchange, or {@code null} when there is none
     * @param ending gives the notice for the end of the exchange, or {@code null} when there is none
     * @param payout what the player is paid once the goods changed hands, or {@code null} for an exchange without
     *     a payout
     * @param <N> the type of a notice
     */
    public record Step<N>(@Nullable N stop, @Nullable Goods goods, @Nullable Function<ExchangeResult, N> ending,
                          Exchange.@Nullable Payment payout) {

        /** A try that starts no exchange and tells {@code notice}. */
        public static <N> Step<N> stop(N notice) {
            return new Step<>(Objects.requireNonNull(notice, "notice"), null, null, null);
        }

        /** A try that exchanges {@code goods} and tells what {@code ending} makes of the result. */
        public static <N> Step<N> exchange(Goods goods, Function<ExchangeResult, N> ending) {
            return new Step<>(null, Objects.requireNonNull(goods, "goods"), Objects.requireNonNull(ending, "ending"),
                null);
        }

        /**
         * A try that exchanges {@code goods}, then pays the player {@code amount} of {@code currency}, and tells
         * what {@code ending} makes of the result.
         */
        public static <N> Step<N> payout(Goods goods, String currency, BigDecimal amount,
                                         Function<ExchangeResult, N> ending) {
            return new Step<>(null, Objects.requireNonNull(goods, "goods"), Objects.requireNonNull(ending, "ending"),
                new Exchange.Payment(currency, amount, true));
        }
    }

    /**
     * @param kind the name of the exchange in the log, and the start of the name of each failure source
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the exchange in flight of each player
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     * @param error gives the notice for a try that failed
     */
    public InPlaceExchange(String kind, Function<Exchange, CompletableFuture<ExchangeResult>> exchanges,
                           PurchaseGuard guard, BiFunction<UUID, N, CompletableFuture<?>> tell,
                           BiConsumer<String, Throwable> errors, Supplier<N> error) {
        this.kind = kind;
        this.exchanges = exchanges;
        this.guard = guard;
        this.tell = tell;
        this.errors = errors;
        this.error = error;
    }

    /**
     * Runs the try {@code prepare} gives for the player {@code id}. Call it on the thread of the player.
     * {@code prepare} is asked once, and only while the player has no other exchange in flight. A try that throws
     * ends with the notice for a failure. Never throws.
     *
     * @param name the name of the player, for the log
     * @return {@code false} when the player has an exchange in flight, so that nothing was done
     */
    public boolean run(UUID id, String name, Supplier<Step<N>> prepare) {
        OptionalLong entered = guard.enter(id);
        if (entered.isEmpty()) {
            return false;
        }
        long token = entered.getAsLong();
        try {
            Step<N> step = prepare.get();
            Goods goods = step.goods();
            Function<ExchangeResult, N> ending = step.ending();
            if (goods == null || ending == null) {
                finish(id, token, step.stop());
                return true;
            }
            Exchange.Payment payout = step.payout();
            Exchange exchange = payout == null ? Exchange.items(id, name, kind, Optional::empty, goods)
                : Exchange.pay(id, name, kind, payout.currency(), payout.amount(), Optional::empty, goods);
            exchanges.apply(exchange)
                .whenComplete((result, failure) -> {
                    N notice = error.get();
                    try {
                        notice = notice(result, failure, ending);
                    } finally {
                        finish(id, token, notice);
                    }
                });
        } catch (Throwable failure) {
            try {
                errors.accept(kind + ":open", failure);
            } finally {
                finish(id, token, error.get());
            }
        }
        return true;
    }

    /**
     * The goods that turn one item of the stack {@code held} in {@code slot} into {@code made}. A stack of one is
     * replaced in its slot, which needs no free slot. A larger stack loses one item and {@code made} is given,
     * which needs room.
     *
     * @param slot the slot of the stack, as {@link Slots} counts it
     * @param <I> the type of an item stack
     */
    public static <I> Goods turn(Slots<I> slots, int slot, I held, I made) {
        SlotGoods.Builder<I> goods = SlotGoods.of(slots);
        return slots.amount(held) == 1 ? goods.replace(slot, held, made).build()
            : goods.take(slot, held, 1).give(made).build();
    }

    private N notice(@Nullable ExchangeResult result, @Nullable Throwable failure,
                     Function<ExchangeResult, N> ending) {
        if (failure != null) {
            errors.accept(kind + ":exchange", failure);
            return error.get();
        }
        try {
            return ending.apply(result);
        } catch (Throwable thrown) {
            errors.accept(kind + ":notice", thrown);
            return error.get();
        }
    }

    private void finish(UUID player, long token, @Nullable N notice) {
        try {
            tell.apply(player, notice).whenComplete((done, failure) -> guard.leave(player, token));
        } catch (Throwable failure) {
            try {
                errors.accept(kind + ":tell", failure);
            } finally {
                guard.leave(player, token);
            }
        }
    }
}
