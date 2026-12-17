package so.alaz.glintwork.enchanter;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import java.util.function.Supplier;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Goods;
import so.alaz.glintwork.hook.SlotGoods;

/**
 * Buys one item of the shop that is no book of a category, such as a lost book or a dust, for a player: runs the
 * exchange and tells the player how it ended. A player has one purchase in flight at a time, shared with every
 * other exchange that takes the same guard.
 *
 * @param <I> the type of an item stack
 */
public final class ShopItemPurchase<I> {

    private final Supplier<ShopOffers> offers;
    private final Function<ShopOffer, I> items;
    private final ShopCheckout checkout;

    /**
     * @param offers the items for sale in effect
     * @param items makes one item of an offer
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the purchase in flight of each player
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     */
    public ShopItemPurchase(Supplier<ShopOffers> offers, Function<ShopOffer, I> items,
                            Function<Exchange, CompletableFuture<ExchangeResult>> exchanges, PurchaseGuard guard,
                            BiFunction<UUID, ShopNotice, CompletableFuture<?>> tell,
                            BiConsumer<String, Throwable> errors) {
        this.offers = offers;
        this.items = items;
        this.checkout = new ShopCheckout("shop-item:", exchanges, guard, tell, errors);
    }

    /**
     * Buys one item of {@code shown} for {@code buyer}. Call it on the thread of the player. The price and the item
     * are fixed before the exchange starts. An item the shop no longer sells starts no exchange, and neither does a
     * lost book of a category without an enabled enchantment, or an item whose offer is no longer equal to
     * {@code shown}. The hold of the player ends when the notice is delivered, or when it cannot be handed over.
     * Never throws.
     *
     * @param shown the offer as the buyer saw it
     * @return {@code false} when the player has a purchase in flight, so that nothing was done
     */
    public boolean buy(ShopPurchase.Buyer<I> buyer, ShopOffer shown) {
        return checkout.run(buyer.id(), buyer.name(), () -> {
            Optional<ShopOffers.Entry> found = offers.get().current(shown);
            if (found.isEmpty()) {
                return new ShopCheckout.Refuse(ShopNotices.itemUnavailable());
            }
            if (!found.get().available()) {
                return new ShopCheckout.Refuse(ShopNotices.lostBookEmpty());
            }
            if (!found.get().offer().equals(shown)) {
                return new ShopCheckout.Refuse(ShopNotices.itemChanged());
            }
            Goods goods = SlotGoods.of(buyer.slots()).give(items.apply(shown)).build();
            return new ShopCheckout.Order(shown.price().currency(), shown.price().cost(), goods,
                result -> ShopNotices.item(result, shown));
        });
    }
}
