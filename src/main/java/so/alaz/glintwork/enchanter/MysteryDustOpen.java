package so.alaz.glintwork.enchanter;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import so.alaz.glintwork.config.DustSettings;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Goods;
import so.alaz.glintwork.hook.Slots;
import so.alaz.glintwork.item.Dust;

/**
 * Opens one mystery dust a player holds: draws the dust it becomes, runs the exchange and tells the player how it
 * ended. A single mystery dust is replaced where it is. A stack loses one mystery dust and the drawn dust goes to
 * the storage slots. A player has one exchange in flight at a time.
 *
 * @param <I> the type of an item stack
 */
public final class MysteryDustOpen<I> {

    /** The name of the exchange in the log. */
    public static final String KIND = "mystery-dust";
    /** The key of the message for a mystery dust that is not opened while books have no percents. */
    public static final String NO_CHANCES = "dust.refused.no-chances-mystery";

    private final Supplier<DustSettings> settings;
    private final Function<Dust, I> items;
    private final RandomGenerator random;
    private final BooleanSupplier chances;
    private final InPlaceExchange<DustNotice> exchange;

    /**
     * @param settings the dust settings in effect, read at each opening
     * @param items makes the item of a dust
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the exchange in flight of each player
     * @param random draws the dust
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     */
    public MysteryDustOpen(Supplier<DustSettings> settings, Function<Dust, I> items,
                           Function<Exchange, CompletableFuture<ExchangeResult>> exchanges, PurchaseGuard guard,
                           RandomGenerator random, BiFunction<UUID, DustNotice, CompletableFuture<?>> tell,
                           BiConsumer<String, Throwable> errors) {
        this(settings, items, exchanges, guard, random, tell, errors, () -> true);
    }

    /**
     * @param settings the dust settings in effect, read at each opening
     * @param items makes the item of a dust
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the exchange in flight of each player
     * @param random draws the dust
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     * @param chances whether books have percents, read at each opening
     */
    public MysteryDustOpen(Supplier<DustSettings> settings, Function<Dust, I> items,
                           Function<Exchange, CompletableFuture<ExchangeResult>> exchanges, PurchaseGuard guard,
                           RandomGenerator random, BiFunction<UUID, DustNotice, CompletableFuture<?>> tell,
                           BiConsumer<String, Throwable> errors, BooleanSupplier chances) {
        this.settings = settings;
        this.items = items;
        this.random = random;
        this.chances = chances;
        this.exchange = new InPlaceExchange<>(KIND, exchanges, guard, tell, errors, DustNotice::error);
    }

    /**
     * The dust a mystery dust of {@code highest} percent becomes. One draw under the sum of the three shares of
     * {@code settings} picks the kind: success first, then destroy, then failed. A success or destroy dust gets
     * a percent from one more draw, from the lowest percent of the settings to {@code highest}, both included,
     * or {@code highest} itself when that is the lower of the two.
     *
     * @param highest the percent of the mystery dust, 1 to 100
     */
    public static Dust draw(int highest, DustSettings settings, RandomGenerator random) {
        int kind = random.nextInt(settings.success() + settings.destroy() + settings.failed());
        if (kind >= settings.success() + settings.destroy()) {
            return Dust.FAILED;
        }
        int lowest = Math.min(settings.lowest(), highest);
        return new Dust(kind < settings.success() ? Dust.Kind.SUCCESS : Dust.Kind.DESTROY,
            lowest + random.nextInt(highest - lowest + 1));
    }

    /**
     * Opens one mystery dust of the stack {@code held} in {@code slot} for {@code holder}. Call it on the thread
     * of the player. A stack of one is replaced in its slot by the drawn dust, which needs no free slot. A larger
     * stack loses one mystery dust and the drawn dust is given, which needs room. While books have no percents
     * the dust is not opened: the player is told {@link #NO_CHANCES} and nothing changes. The hold of the player ends
     * when the notice is delivered, or when it cannot be handed over. Never throws.
     *
     * @param slot the slot of the stack, as {@link Slots} counts it
     * @param held the stack the slot holds
     * @param mystery the mystery dust the stack is of
     * @return {@code false} when the player has an exchange in flight, so that nothing was done
     */
    public boolean open(LostBookOpen.Holder<I> holder, int slot, I held, Dust mystery) {
        return exchange.run(holder.id(), holder.name(), () -> {
            if (!chances.getAsBoolean()) {
                return InPlaceExchange.Step.stop(DustNotice.refused(NO_CHANCES));
            }
            Dust made = draw(mystery.percent(), settings.get(), random);
            Goods goods = InPlaceExchange.turn(holder.slots(), slot, held, items.apply(made));
            return InPlaceExchange.Step.exchange(goods, result -> DustNotice.opened(result, made));
        });
    }
}
