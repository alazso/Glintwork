package so.alaz.glintwork.enchanter;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.jspecify.annotations.Nullable;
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
    private final Function<Exchange, CompletableFuture<ExchangeResult>> exchanges;
    private final PurchaseGuard guard;
    private final RandomGenerator random;
    private final BiFunction<UUID, ShopNotice, CompletableFuture<?>> tell;
    private final BiConsumer<String, Throwable> errors;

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
        this.categories = categories;
        this.enchantments = enchantments;
        this.items = items;
        this.exchanges = exchanges;
        this.guard = guard;
        this.random = random;
        this.tell = tell;
        this.errors = errors;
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
        OptionalLong entered = guard.enter(buyer.id());
        if (entered.isEmpty()) {
            return false;
        }
        long token = entered.getAsLong();
        try {
            Optional<Category> found = categories.get().find(shown.id());
            List<EnchantmentDefinition> pool = ShopDraw.pool(enchantments.get(), shown.id());
            if (found.isEmpty() || pool.isEmpty()) {
                finish(buyer.id(), token, ShopNotices.empty());
                return true;
            }
            Category category = found.get();
            if (!category.equals(shown)) {
                finish(buyer.id(), token, ShopNotices.changed());
                return true;
            }
            Book book = ShopDraw.draw(category, pool, random);
            Goods goods = SlotGoods.of(buyer.slots()).give(items.apply(book)).build();
            Exchange exchange = category.cost() == 0
                ? Exchange.items(buyer.id(), buyer.name(), KIND, Optional::empty, goods)
                : Exchange.charge(buyer.id(), buyer.name(), KIND, category.currency(),
                    new BigDecimal(category.cost()), Optional::empty, goods);
            exchanges.apply(exchange).whenComplete((result, failure) -> {
                ShopNotice notice = ShopNotices.error();
                try {
                    notice = notice(result, failure, category, book);
                } finally {
                    finish(buyer.id(), token, notice);
                }
            });
        } catch (Throwable failure) {
            try {
                errors.accept("shop:buy", failure);
            } finally {
                finish(buyer.id(), token, ShopNotices.error());
            }
        }
        return true;
    }

    private ShopNotice notice(@Nullable ExchangeResult result, @Nullable Throwable failure, Category category,
                              Book book) {
        if (failure != null) {
            errors.accept("shop:exchange", failure);
            return ShopNotices.error();
        }
        try {
            return ShopNotices.of(result, category, book);
        } catch (Throwable thrown) {
            errors.accept("shop:notice", thrown);
            return ShopNotices.error();
        }
    }

    private void finish(UUID player, long token, ShopNotice notice) {
        try {
            tell.apply(player, notice).whenComplete((done, failure) -> guard.leave(player, token));
        } catch (Throwable failure) {
            try {
                errors.accept("shop:tell", failure);
            } finally {
                guard.leave(player, token);
            }
        }
    }
}
