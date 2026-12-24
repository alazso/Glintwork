package so.alaz.glintwork.enchanter;

import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.definition.Categories;
import so.alaz.glintwork.definition.Category;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.IntRange;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Goods;
import so.alaz.glintwork.hook.SlotGoods;
import so.alaz.glintwork.hook.Slots;
import so.alaz.glintwork.item.Book;

/**
 * Uses the scrambler on the cursor of a player on the book the player clicked: decides what the click does, runs
 * the exchange that takes one scrambler and puts the book with new rates in its slot, and tells the player how it
 * ended. The book changes in the click, before any animation. A player has one exchange in flight at a time.
 *
 * @param <I> the type of an item stack
 */
public final class ScramblerApply<I> {

    /** The name of the exchange in the log. */
    public static final String KIND = "scrambler";
    /** The key of the message for a scrambler clicked on a book while books have no percents. */
    public static final String NO_CHANCES = "scrambler.refused.no-chances";

    private final Supplier<Categories> categories;
    private final Supplier<EnchantmentRegistry> enchantments;
    private final RandomGenerator random;
    private final BooleanSupplier chances;
    private final BiFunction<I, Book, I> rewrite;
    private final InPlaceExchange<ScramblerNotice> exchange;

    /** What a click with a scrambler on the cursor does. */
    public enum Outcome {
        /** The scrambler does not concern the item, and the click stays an ordinary click. */
        PASS,
        /** The scrambler does not go on the item. The player is told, and the click stays an ordinary click. */
        MISSED,
        /** The scrambler is not used on the book. Nothing changes and nothing is used up. */
        REFUSED,
        /** One scrambler is used up and the book has new rates. */
        APPLIED
    }

    /**
     * The clicked item.
     *
     * @param book the book the item is, or {@code null} for an item that is no book
     * @param token whether the item is a dust, lost book, scroll, scrambler or other token that is no book
     * @param amount the size of the stack
     * @param own whether the item is in the inventory of the player who clicked
     * @param marked whether the item has a Glintwork enchantment or a protection
     */
    public record Target(@Nullable Book book, boolean token, int amount, boolean own, boolean marked) {
    }

    /**
     * The decision.
     *
     * @param outcome what happens
     * @param before the book in the slot, for {@link Outcome#APPLIED}, else {@code null}
     * @param next the book afterwards, for {@link Outcome#APPLIED}, else {@code null}
     * @param category the category whose ranges the new rates come from, for {@link Outcome#APPLIED}, else
     *     {@code null}
     * @param message the key of the message for the player, or {@code null} for {@link Outcome#PASS} and
     *     {@link Outcome#APPLIED}
     */
    public record Plan(Outcome outcome, @Nullable Book before, @Nullable Book next, @Nullable Category category,
                       @Nullable String message) {

        /**
         * Whether the click is cancelled. A refusal in the creative inventory is not: the server answers a
         * cancelled creative click by emptying the cursor of the client, which holds the only copy of the
         * scrambler.
         *
         * @param creativeClick whether the click was made in the creative inventory
         */
        public boolean cancels(boolean creativeClick) {
            return outcome == Outcome.APPLIED || outcome == Outcome.REFUSED && !creativeClick;
        }
    }

    /**
     * @param categories the categories in effect
     * @param enchantments the enchantments in effect
     * @param random draws the new rates
     * @param rewrite gives the item of a book with new rates: the item it was, and the book it is to be
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the exchange in flight of each player
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     */
    public ScramblerApply(Supplier<Categories> categories, Supplier<EnchantmentRegistry> enchantments,
                          RandomGenerator random, BiFunction<I, Book, I> rewrite,
                          Function<Exchange, CompletableFuture<ExchangeResult>> exchanges, PurchaseGuard guard,
                          BiFunction<UUID, ScramblerNotice, CompletableFuture<?>> tell,
                          BiConsumer<String, Throwable> errors) {
        this(categories, enchantments, random, rewrite, exchanges, guard, tell, errors, () -> true);
    }

    /**
     * @param categories the categories in effect
     * @param enchantments the enchantments in effect
     * @param random draws the new rates
     * @param rewrite gives the item of a book with new rates: the item it was, and the book it is to be
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the exchange in flight of each player
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     * @param chances whether books have percents, read at each click
     */
    public ScramblerApply(Supplier<Categories> categories, Supplier<EnchantmentRegistry> enchantments,
                          RandomGenerator random, BiFunction<I, Book, I> rewrite,
                          Function<Exchange, CompletableFuture<ExchangeResult>> exchanges, PurchaseGuard guard,
                          BiFunction<UUID, ScramblerNotice, CompletableFuture<?>> tell,
                          BiConsumer<String, Throwable> errors, BooleanSupplier chances) {
        this.categories = categories;
        this.enchantments = enchantments;
        this.random = random;
        this.rewrite = rewrite;
        this.chances = chances;
        this.exchange = new InPlaceExchange<>(KIND, exchanges, guard, tell, errors, ScramblerNotice::error);
    }

    /**
     * Whether the item on the cursor is used as a scrambler. An item that is a scrambler and also a book, a dust
     * or a scroll is not: it is used as that.
     *
     * @param scrambler whether the item on the cursor is a scrambler
     * @param other whether the item on the cursor is also a book, a dust or a scroll
     */
    public static boolean uses(boolean scrambler, boolean other) {
        return scrambler && !other;
    }

    /**
     * Whether the player is told to try again: the click {@code plan} decided is cancelled, and {@link #apply}
     * did nothing with it because the player has an exchange in flight.
     *
     * @param creativeClick whether the click was made in the creative inventory
     * @param applied what {@link #apply} gave for the plan
     */
    public static boolean busy(Plan plan, boolean creativeClick, boolean applied) {
        return !applied && plan.cancels(creativeClick);
    }

    /**
     * {@link #plan(Target, boolean, Categories, EnchantmentRegistry, RandomGenerator, boolean)} with the
     * categories, the enchantments and the book chances in effect.
     */
    public Plan plan(Target target, boolean creativeClick) {
        return plan(target, creativeClick, categories.get(), enchantments.get(), random, chances.getAsBoolean());
    }

    /**
     * The category whose ranges a book of {@code enchantment} draws its rates from: the rarest category that
     * offers the enchantment, as {@link Categories#rarest} picks it. Empty when the enchantment is unknown or
     * switched off, or no category offers it.
     */
    public static Optional<Category> category(String enchantment, Categories categories,
                                              EnchantmentRegistry enchantments) {
        return enchantments.find(enchantment).filter(EnchantmentDefinition::enabled)
            .flatMap(definition -> categories.rarest(definition.categories()));
    }

    /**
     * What a click with a scrambler on the cursor does to {@code target}.
     *
     * <p>A scrambler clicked on a token that is no book passes. Outside the inventory of the player, a click that
     * is not in the creative inventory misses on a book and on an item that has a Glintwork enchantment or a
     * protection, and passes otherwise. A scrambler clicked on another item that is no book misses. On a book,
     * the scrambler is refused in the creative inventory, on a stack of books, on a book whose enchantment is
     * unknown or switched off, and on a book no category in effect offers.
     *
     * <p>Any other book keeps its enchantment and level and gets a success percent and then a destroy percent,
     * each drawn from the range of the category {@link #category} gives, every number of a range as likely as the
     * others.
     *
     * @param creativeClick whether the click was made in the creative inventory
     * @param random draws the success percent and then the destroy percent; asked only for a plan that applies
     */
    public static Plan plan(Target target, boolean creativeClick, Categories categories,
                            EnchantmentRegistry enchantments, RandomGenerator random) {
        Book book = target.book();
        if (book == null && target.token()) {
            return pass();
        }
        if (!target.own() && !creativeClick) {
            return book != null ? missed("scrambler.refused.other-inventory")
                : target.marked() ? missed("scrambler.refused.not-a-book") : pass();
        }
        if (book == null) {
            return missed("scrambler.refused.not-a-book");
        }
        if (creativeClick) {
            return refused("scrambler.refused.creative");
        }
        if (target.amount() != 1) {
            return refused("scrambler.refused.stacked-book");
        }
        if (enchantments.find(book.enchantment()).filter(EnchantmentDefinition::enabled).isEmpty()) {
            return refused("scrambler.refused.unknown-enchantment");
        }
        Optional<Category> category = category(book.enchantment(), categories, enchantments);
        if (category.isEmpty()) {
            return refused("scrambler.refused.no-category");
        }
        Book next = new Book(book.enchantment(), book.level(), within(category.get().success(), random),
            within(category.get().destroy(), random));
        return new Plan(Outcome.APPLIED, book, next, category.get(), null);
    }

    /**
     * {@link #plan(Target, boolean, Categories, EnchantmentRegistry, RandomGenerator)} while {@code chances}
     * holds. Otherwise a click that would be refused or applied is refused with {@link #NO_CHANCES}, and
     * {@code random} is not asked.
     *
     * @param creativeClick whether the click was made in the creative inventory
     * @param chances whether books have percents
     */
    public static Plan plan(Target target, boolean creativeClick, Categories categories,
                            EnchantmentRegistry enchantments, RandomGenerator random, boolean chances) {
        boolean used = target.book() != null && (target.own() || creativeClick);
        return chances || !used ? plan(target, creativeClick, categories, enchantments, random)
            : refused(NO_CHANCES);
    }

    private static int within(IntRange range, RandomGenerator random) {
        return range.min() + random.nextInt(range.max() - range.min() + 1);
    }

    private static Plan pass() {
        return new Plan(Outcome.PASS, null, null, null, null);
    }

    private static Plan missed(String message) {
        return new Plan(Outcome.MISSED, null, null, null, message);
    }

    private static Plan refused(String message) {
        return new Plan(Outcome.REFUSED, null, null, null, message);
    }

    /**
     * Carries out {@code plan} for {@code holder}. Call it on the thread of the player, in the click. A plan that
     * applies takes one scrambler from the cursor and puts the book with its new rates in {@code slot}, as one
     * exchange: nothing changes unless the cursor holds {@code cursor} and the slot holds {@code clicked}. The
     * notice of an exchange that went through holds the plan. A plan that misses or refuses tells the player why
     * and changes nothing, and a plan that passes does nothing. The hold of the player ends when the notice is
     * delivered, or when it cannot be handed over. Never throws.
     *
     * @param slot the slot of the book, as {@link Slots} counts it
     * @param clicked the stack the slot holds
     * @param cursor the stack on the cursor
     * @param plan what {@link #plan} decided for them
     * @return {@code false} when the plan passes or the player has an exchange in flight, so that nothing was done
     */
    public boolean apply(LostBookOpen.Holder<I> holder, int slot, I clicked, I cursor, Plan plan) {
        if (plan.outcome() == Outcome.PASS) {
            return false;
        }
        return exchange.run(holder.id(), holder.name(), () -> {
            Book next = plan.next();
            if (plan.outcome() != Outcome.APPLIED || next == null) {
                return InPlaceExchange.Step.stop(ScramblerNotice.refused(plan));
            }
            Goods goods = SlotGoods.of(holder.slots()).take(Slots.CURSOR, cursor, 1)
                .replace(slot, clicked, rewrite.apply(clicked, next)).build();
            return InPlaceExchange.Step.exchange(goods, result -> ScramblerNotice.applied(result, plan));
        });
    }
}
