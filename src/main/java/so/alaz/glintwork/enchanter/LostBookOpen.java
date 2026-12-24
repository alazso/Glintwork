package so.alaz.glintwork.enchanter;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Goods;
import so.alaz.glintwork.hook.Slots;
import so.alaz.glintwork.item.Book;

/**
 * Opens one lost book a player holds: draws a book of its category, runs the exchange and tells the player how it
 * ended. A single lost book is replaced where it is. A stack loses one lost book and the drawn book goes to the
 * storage slots. A player has one exchange in flight at a time.
 *
 * @param <I> the type of an item stack
 */
public final class LostBookOpen<I> {

    /** The name of the exchange in the log. */
    public static final String KIND = "lost-book";

    private final Supplier<Categories> categories;
    private final Supplier<EnchantmentRegistry> enchantments;
    private final Function<Book, I> items;
    private final RandomGenerator random;
    private final BooleanSupplier chances;
    private final InPlaceExchange<LostBookNotice> exchange;

    /**
     * Who opens.
     *
     * @param id the id of the player
     * @param name the name of the player, for the log
     * @param slots the inventory of the player
     * @param <I> the type of an item stack
     */
    public record Holder<I>(UUID id, String name, Slots<I> slots) {
    }

    /**
     * @param categories the categories in effect
     * @param enchantments the enchantments in effect
     * @param items makes the item of a book
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the exchange in flight of each player
     * @param random draws the book
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     */
    public LostBookOpen(Supplier<Categories> categories, Supplier<EnchantmentRegistry> enchantments,
                        Function<Book, I> items,
                        Function<Exchange, CompletableFuture<ExchangeResult>> exchanges, PurchaseGuard guard,
                        RandomGenerator random, BiFunction<UUID, LostBookNotice, CompletableFuture<?>> tell,
                        BiConsumer<String, Throwable> errors) {
        this(categories, enchantments, items, exchanges, guard, random, tell, errors, () -> true);
    }

    /**
     * @param categories the categories in effect
     * @param enchantments the enchantments in effect
     * @param items makes the item of a book
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the exchange in flight of each player
     * @param random draws the book
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     * @param chances whether books have percents, read at each opening
     */
    public LostBookOpen(Supplier<Categories> categories, Supplier<EnchantmentRegistry> enchantments,
                        Function<Book, I> items,
                        Function<Exchange, CompletableFuture<ExchangeResult>> exchanges, PurchaseGuard guard,
                        RandomGenerator random, BiFunction<UUID, LostBookNotice, CompletableFuture<?>> tell,
                        BiConsumer<String, Throwable> errors, BooleanSupplier chances) {
        this.categories = categories;
        this.enchantments = enchantments;
        this.items = items;
        this.random = random;
        this.chances = chances;
        this.exchange = new InPlaceExchange<>(KIND, exchanges, guard, tell, errors, LostBookNotice::error);
    }

    /**
     * Opens one lost book of the stack {@code held} in {@code slot} for {@code holder}. Call it on the thread of
     * the player. A stack of one is replaced in its slot by the drawn book, which needs no free slot. A larger
     * stack loses one lost book and the drawn book is given, which needs room. A category that is not in effect
     * or offers no enabled enchantment starts no exchange. The hold of the player ends when the notice is
     * delivered, or when it cannot be handed over. Never throws.
     *
     * @param slot the slot of the stack, as {@link Slots} counts it
     * @param held the stack the slot holds
     * @param category the id of the category the lost book names
     * @return {@code false} when the player has an exchange in flight, so that nothing was done
     */
    public boolean open(Holder<I> holder, int slot, I held, String category) {
        return exchange.run(holder.id(), holder.name(), () -> {
            Optional<Category> found = categories.get().find(category);
            if (found.isEmpty()) {
                return InPlaceExchange.Step.stop(LostBookNotice.unknown(category));
            }
            Category drawn = found.get();
            List<EnchantmentDefinition> pool = ShopDraw.pool(enchantments.get(), category);
            if (pool.isEmpty()) {
                return InPlaceExchange.Step.stop(LostBookNotice.empty(drawn));
            }
            boolean percents = chances.getAsBoolean();
            Book book = ShopDraw.draw(drawn, pool, random, percents);
            Goods goods = InPlaceExchange.turn(holder.slots(), slot, held, items.apply(book));
            return InPlaceExchange.Step.exchange(goods,
                result -> LostBookNotice.of(result, drawn, book, percents));
        });
    }
}
