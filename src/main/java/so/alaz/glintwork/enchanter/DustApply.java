package so.alaz.glintwork.enchanter;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Goods;
import so.alaz.glintwork.hook.SlotGoods;
import so.alaz.glintwork.hook.Slots;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.Dust;

/**
 * Uses the dust on the cursor of a player on the book the player clicked: decides what the click does, runs the
 * exchange that takes one dust and rewrites the book, and tells the player how it ended. A player has one
 * exchange in flight at a time.
 *
 * @param <I> the type of an item stack
 */
public final class DustApply<I> {

    /** The name of the exchange in the log. */
    public static final String KIND = "dust";
    /** The key of the message for a success or destroy dust clicked on a book while books have no percents. */
    public static final String NO_CHANCES = "dust.refused.no-chances";

    private final BiFunction<I, Book, I> rewrite;
    private final InPlaceExchange<DustNotice> exchange;

    /** What a click with a dust on the cursor does. */
    public enum Outcome {
        /** The dust does not concern the item, and the click stays an ordinary click. */
        PASS,
        /** The item is no book. The player is told, and the click stays an ordinary click. */
        MISSED,
        /** The dust is not used on the book. Nothing changes and nothing is used up. */
        REFUSED,
        /** One dust is used up and the book has a new rate. */
        APPLIED
    }

    /**
     * The clicked item.
     *
     * @param book the book the item is, or {@code null} for an item that is no book
     * @param amount the size of the stack
     * @param dust whether the item is a dust
     * @param own whether the item is in the inventory of the player who clicked
     */
    public record Target(@Nullable Book book, int amount, boolean dust, boolean own) {
    }

    /**
     * The decision.
     *
     * @param outcome what happens
     * @param next the book afterwards, for {@link Outcome#APPLIED}, else {@code null}
     * @param message the key of the message for the player, or {@code null} for {@link Outcome#PASS} and
     *     {@link Outcome#APPLIED}
     * @param tags the values the message names
     */
    public record Plan(Outcome outcome, @Nullable Book next, @Nullable String message, Map<String, String> tags) {

        /** Copies the tags. */
        public Plan {
            tags = Map.copyOf(tags);
        }

        /**
         * Whether the click is cancelled. A refusal in the creative inventory is not: the server answers a
         * cancelled creative click by emptying the cursor of the client, which holds the only copy of the dust.
         *
         * @param creativeClick whether the click was made in the creative inventory
         */
        public boolean cancels(boolean creativeClick) {
            return outcome == Outcome.APPLIED || outcome == Outcome.REFUSED && !creativeClick;
        }
    }

    /**
     * @param rewrite gives the item of a book with new rates: the item it was, and the book it is to be
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the exchange in flight of each player
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     */
    public DustApply(BiFunction<I, Book, I> rewrite, Function<Exchange, CompletableFuture<ExchangeResult>> exchanges,
                     PurchaseGuard guard, BiFunction<UUID, DustNotice, CompletableFuture<?>> tell,
                     BiConsumer<String, Throwable> errors) {
        this.rewrite = rewrite;
        this.exchange = new InPlaceExchange<>(KIND, exchanges, guard, tell, errors, DustNotice::error);
    }

    /**
     * Whether the item on the cursor is used as a dust. An item that is a dust and also a book is not: it is
     * applied as a book.
     *
     * @param dust whether the item on the cursor is a dust
     * @param book whether the item on the cursor is a book
     */
    public static boolean uses(boolean dust, boolean book) {
        return dust && !book;
    }

    /**
     * What a click with {@code dust} on the cursor does to {@code target}. A dust clicked on a dust passes, and
     * so does a failed or mystery dust clicked on an item that is no book. A success or destroy dust clicked on
     * another item misses. On a book, a failed and a mystery dust are refused, and a success or destroy dust is
     * refused in the creative inventory, outside the inventory of the player and on a stack of books. A success
     * dust is also refused on a book of success 100, and a destroy dust on a book of success 100, which never
     * fails, or of destroy 0. Any other book gets the new rate, which stays within 0 to 100.
     *
     * @param creativeClick whether the click was made in the creative inventory
     */
    public static Plan plan(Dust dust, Target target, boolean creativeClick) {
        Book book = target.book();
        boolean applies = dust.kind() == Dust.Kind.SUCCESS || dust.kind() == Dust.Kind.DESTROY;
        if (target.dust() || book == null && !applies) {
            return new Plan(Outcome.PASS, null, null, Map.of());
        }
        if (book == null) {
            return new Plan(Outcome.MISSED, null, "dust.refused.not-a-book", Map.of());
        }
        if (!applies) {
            return refused(dust.kind() == Dust.Kind.FAILED ? "dust.refused.failed" : "dust.refused.mystery");
        }
        if (creativeClick) {
            return refused("dust.refused.creative");
        }
        if (!target.own()) {
            return refused("dust.refused.other-inventory");
        }
        if (target.amount() != 1) {
            return refused("dust.refused.stacked-book");
        }
        if (dust.kind() == Dust.Kind.SUCCESS) {
            return book.success() >= 100 ? refused("dust.refused.success-full")
                : applied(new Book(book.enchantment(), book.level(), Math.min(100, book.success() + dust.percent()),
                    book.destroy()));
        }
        if (book.success() >= 100) {
            return refused("dust.refused.never-fails");
        }
        return book.destroy() <= 0 ? refused("dust.refused.destroy-empty")
            : applied(new Book(book.enchantment(), book.level(), book.success(),
                Math.max(0, book.destroy() - dust.percent())));
    }

    /**
     * {@link #plan(Dust, Target, boolean)} while {@code chances} holds. Otherwise a success or destroy dust
     * clicked on a book is refused with {@link #NO_CHANCES}, and a mystery dust clicked on a book with
     * {@link MysteryDustOpen#NO_CHANCES}, whatever the book and wherever it is.
     *
     * @param creativeClick whether the click was made in the creative inventory
     * @param chances whether books have percents
     */
    public static Plan plan(Dust dust, Target target, boolean creativeClick, boolean chances) {
        if (chances || dust.kind() == Dust.Kind.FAILED || target.dust() || target.book() == null) {
            return plan(dust, target, creativeClick);
        }
        return refused(dust.kind() == Dust.Kind.MYSTERY ? MysteryDustOpen.NO_CHANCES : NO_CHANCES);
    }

    private static Plan refused(String message) {
        return new Plan(Outcome.REFUSED, null, message, Map.of());
    }

    private static Plan applied(Book next) {
        return new Plan(Outcome.APPLIED, next, null, Map.of());
    }

    /**
     * Carries out {@code plan} for {@code holder}. Call it on the thread of the player. A plan that applies takes
     * one dust from the cursor and puts the rewritten book in {@code slot}, as one exchange: nothing changes
     * unless the cursor holds {@code cursor} and the slot holds {@code clicked}. A plan that misses or refuses
     * tells the player why and changes nothing, and a plan that passes does nothing. The hold of the player ends
     * when the notice is delivered, or when it cannot be handed over. Never throws.
     *
     * @param slot the slot of the book, as {@link Slots} counts it
     * @param clicked the stack the slot holds
     * @param cursor the stack on the cursor
     * @param dust the dust the cursor holds
     * @param book the book the slot holds, or {@code null} for an item that is no book
     * @param plan what {@link #plan} decided for them
     * @return {@code false} when the plan passes or the player has an exchange in flight, so that nothing was done
     */
    public boolean apply(LostBookOpen.Holder<I> holder, int slot, I clicked, I cursor, Dust dust,
                         @Nullable Book book, Plan plan) {
        if (plan.outcome() == Outcome.PASS) {
            return false;
        }
        return exchange.run(holder.id(), holder.name(), () -> {
            Book next = plan.next();
            if (plan.outcome() != Outcome.APPLIED || next == null || book == null) {
                return InPlaceExchange.Step.stop(DustNotice.refused(plan));
            }
            Goods goods = SlotGoods.of(holder.slots()).take(Slots.CURSOR, cursor, 1)
                .replace(slot, clicked, rewrite.apply(clicked, next)).build();
            return InPlaceExchange.Step.exchange(goods, result -> DustNotice.applied(result, dust, book, next));
        });
    }
}
