package so.alaz.glintwork.enchanter;

import java.math.BigDecimal;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.IntFunction;
import java.util.function.Supplier;
import so.alaz.glintwork.config.TinkererFile;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Goods;
import so.alaz.glintwork.hook.SlotGoods;
import so.alaz.glintwork.hook.Slots;
import so.alaz.glintwork.item.Dust;

/**
 * Sells the stacks a player picked in the tinkerer, as one exchange: every picked slot is checked against its copy
 * and the room for the bottle and the dust is checked, then the stacks are taken, the bottle and the dust given,
 * and the currency paid last. A payout the currency declines takes back what was given and puts every stack back
 * in its slot, or in a free slot when that slot was filled in the meantime; a payout whose outcome is unknown
 * keeps them taken and is listed for an admin. A player has one exchange in flight at a time.
 *
 * @param <I> the type of an item stack
 */
public final class TinkererSale<I> {

    /** The name of the exchange in the log. */
    public static final String KIND = "tinkerer";
    /** The most mystery dust in one stack. */
    static final int STACK = 64;

    private final Supplier<TinkererFile> rates;
    private final IntFunction<I> bottles;
    private final BiFunction<Dust, Integer, I> dusts;
    private final InPlaceExchange<TinkererNotice> exchange;
    private final PurchaseGuard guard;

    /**
     * @param rates the rates in effect
     * @param bottles makes one bottle of experience that holds the given points
     * @param dusts makes a stack of the given size of a dust
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the exchange in flight of each player
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     */
    public TinkererSale(Supplier<TinkererFile> rates, IntFunction<I> bottles, BiFunction<Dust, Integer, I> dusts,
                        Function<Exchange, CompletableFuture<ExchangeResult>> exchanges, PurchaseGuard guard,
                        BiFunction<UUID, TinkererNotice, CompletableFuture<?>> tell,
                        BiConsumer<String, Throwable> errors) {
        this.rates = rates;
        this.bottles = bottles;
        this.dusts = dusts;
        this.guard = guard;
        this.exchange = new InPlaceExchange<>(KIND, exchanges, guard, tell, errors, TinkererNotice::error);
    }

    /** Whether {@code player} has an exchange in flight. */
    public boolean busy(UUID player) {
        return guard.held(player);
    }

    /**
     * Sells {@code selection} for {@code holder}. Call it on the thread of the player. A selection without picks,
     * or one priced by rates that are no longer in effect, starts no exchange and tells the player why. Any other
     * takes every picked stack whole from its slot while the slot holds the copy of the pick, gives one bottle of
     * the experience points and the mystery dust in stacks of 64, and pays the currency, all as one exchange. The
     * hold of the player ends when the notice is delivered, or when it cannot be handed over. Never throws.
     *
     * @return {@code false} when the player has an exchange in flight, so that nothing was done
     */
    public boolean sell(LostBookOpen.Holder<I> holder, TinkererSelection<I> selection) {
        return exchange.run(holder.id(), holder.name(), () -> {
            if (selection.picks().isEmpty()) {
                return InPlaceExchange.Step.stop(TinkererNotice.of(TinkererNotice.EMPTY));
            }
            TinkererFile current = rates.get();
            if (!selection.rates().equals(current)) {
                return InPlaceExchange.Step.stop(TinkererNotice.of(TinkererNotice.CHANGED));
            }
            Slots<I> slots = holder.slots();
            SlotGoods.Builder<I> goods = SlotGoods.of(slots);
            for (Map.Entry<Integer, TinkererSelection.Pick<I>> pick : selection.picks().entrySet()) {
                I snapshot = pick.getValue().snapshot();
                goods.take(pick.getKey(), snapshot, slots.amount(snapshot));
            }
            TinkererPayout.Totals totals = selection.totals();
            if (totals.points() > 0) {
                goods.give(bottles.apply(Math.toIntExact(totals.points())));
            }
            Dust mystery = new Dust(Dust.Kind.MYSTERY, current.dustPercent());
            for (long left = totals.dust(); left > 0; left -= STACK) {
                goods.give(dusts.apply(mystery, (int) Math.min(STACK, left)));
            }
            Goods built = goods.build();
            int count = selection.picks().size();
            Function<ExchangeResult, TinkererNotice> ending =
                result -> TinkererNotice.sold(result, count, totals, current);
            return totals.money() > 0
                ? InPlaceExchange.Step.payout(built, current.currency(), BigDecimal.valueOf(totals.money()), ending)
                : InPlaceExchange.Step.exchange(built, ending);
        });
    }
}
