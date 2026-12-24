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
import so.alaz.glintwork.hook.SlotGoods;
import so.alaz.glintwork.hook.Slots;
import so.alaz.glintwork.item.Book;

/**
 * Buys one random book of a category for a player: draws the book, runs the exchange and tells the player how it
 * ended. A player has one purchase in flight at a time.
 *
 * @param <I> the type of an item stack
 */
public final class ShopPurchase<I> {

    /** The name of the exchange in the log. */
    public static final String KIND = "shop";

    private final Supplier<Categories> categories;
    private final Supplier<EnchantmentRegistry> enchantments;
    private final Function<Book, I> items;
    private final RandomGenerator random;
    private final BooleanSupplier chances;
    private final ShopCheckout checkout;

    /**
     * Who buys.
     *
     * @param id the id of the player
     * @param name the name of the player, for the log
     * @param slots the inventory of the player
     * @param <I> the type of an item stack
     */
    public record Buyer<I>(UUID id, String name, Slots<I> slots) {
    }

    /**
     * @param categories the categories in effect
     * @param enchantments the enchantments in effect
     * @param items makes the item of a book
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the purchase in flight of each player
     * @param random draws the book
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     */
    public ShopPurchase(Supplier<Categories> categories, Supplier<EnchantmentRegistry> enchantments,
                        Function<Book, I> items,
                        Function<Exchange, CompletableFuture<ExchangeResult>> exchanges, PurchaseGuard guard,
                        RandomGenerator random, BiFunction<UUID, ShopNotice, CompletableFuture<?>> tell,
                        BiConsumer<String, Throwable> errors) {
        this(categories, enchantments, items, exchanges, guard, random, tell, errors, () -> true);
    }

    /**
     * @param categories the categories in effect
     * @param enchantments the enchantments in effect
     * @param items makes the item of a book
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the purchase in flight of each player
     * @param random draws the book
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     * @param chances whether books have percents, read at each purchase
     */
    public ShopPurchase(Supplier<Categories> categories, Supplier<EnchantmentRegistry> enchantments,
                        Function<Book, I> items,
                        Function<Exchange, CompletableFuture<ExchangeResult>> exchanges, PurchaseGuard guard,
                        RandomGenerator random, BiFunction<UUID, ShopNotice, CompletableFuture<?>> tell,
                        BiConsumer<String, Throwable> errors, BooleanSupplier chances) {
        this.categories = categories;
        this.enchantments = enchantments;
        this.items = items;
        this.random = random;
        this.chances = chances;
        this.checkout = new ShopCheckout("shop:", exchanges, guard, tell, errors);
    }

    /**
     * Buys one book of the category {@code shown} for {@code buyer}. Call it on the thread of the player. The
     * price, the currency and the book are fixed before the exchange starts. A category that is gone or offers no
     * enabled enchantment starts no exchange, and neither does one that is no longer equal to {@code shown}. The
     * hold of the player ends when the notice is delivered, or when it cannot be handed over. Never throws.
     *
     * @param shown the category as the buyer saw it
     * @return {@code false} when the player has a purchase in flight, so that nothing was done
     */
    public boolean buy(Buyer<I> buyer, Category shown) {
        return checkout.run(buyer.id(), buyer.name(), () -> {
            Optional<Category> found = categories.get().find(shown.id());
            List<EnchantmentDefinition> pool = ShopDraw.pool(enchantments.get(), shown.id());
            if (found.isEmpty() || pool.isEmpty()) {
                return new ShopCheckout.Refuse(ShopNotices.empty());
            }
            Category category = found.get();
            if (!category.equals(shown)) {
                return new ShopCheckout.Refuse(ShopNotices.changed());
            }
            boolean percents = chances.getAsBoolean();
            Book book = ShopDraw.draw(category, pool, random, percents);
            Goods goods = SlotGoods.of(buyer.slots()).give(items.apply(book)).build();
            return new ShopCheckout.Order(category.currency(), category.cost(), goods,
                result -> ShopNotices.of(result, category, book, percents));
        });
    }
}
