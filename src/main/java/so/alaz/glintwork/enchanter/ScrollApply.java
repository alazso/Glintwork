package so.alaz.glintwork.enchanter;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.TreeSet;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.function.Supplier;
import java.util.random.RandomGenerator;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.ScrollSettings;
import so.alaz.glintwork.definition.IntRange;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.SlotGoods;
import so.alaz.glintwork.hook.Slots;
import so.alaz.glintwork.item.Book;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.Scroll;

/**
 * Uses the scroll on the cursor of a player on the item the player clicked: decides what the click does, runs the
 * exchange that takes one scroll and changes the item in its slot, and tells the player how it ended. A player
 * has one exchange in flight at a time.
 *
 * @param <I> the type of an item stack
 */
public final class ScrollApply<I> {

    /** The name of the exchange in the log. */
    public static final String KIND = "scroll";

    private final Supplier<ScrollSettings> settings;
    private final Predicate<String> active;
    private final RandomGenerator random;
    private final BooleanSupplier chances;
    private final BiFunction<I, Plan, @Nullable I> change;
    private final Function<Book, I> books;
    private final InPlaceExchange<ScrollNotice> exchange;

    /** What a click with a scroll on the cursor does. */
    public enum Outcome {
        /** The scroll does not concern the item, and the click stays an ordinary click. */
        PASS,
        /** The scroll does not go on the item. The player is told, and the click stays an ordinary click. */
        MISSED,
        /** The scroll is not used on the item. Nothing changes and nothing is used up. */
        REFUSED,
        /** One scroll is used up and the item changes. */
        APPLIED
    }

    /**
     * The clicked item.
     *
     * @param book whether the item is an enchantment book
     * @param token whether the item is a dust, lost book, scroll or other token that is no book
     * @param amount the size of the stack
     * @param own whether the item is in the inventory of the player who clicked
     * @param enchantable whether the item is of a type an item group holds
     * @param state what Glintwork keeps on the item, or {@code null} when the item holds data of a newer schema
     * @param arranged whether the item shows what a transmog scroll makes it show already
     * @param suffixed whether the item holds a count suffix a transmog scroll appended to its name
     * @param edited whether another plugin changed the lines Glintwork wrote on the item, so that a transmog
     *     scroll cannot find them to put them in order
     */
    public record Target(boolean book, boolean token, int amount, boolean own, boolean enchantable,
                         @Nullable ItemState state, boolean arranged, boolean suffixed, boolean edited) {
    }

    /**
     * The decision.
     *
     * @param scroll the scroll on the cursor
     * @param outcome what happens
     * @param next the state of the item afterwards, for {@link Outcome#APPLIED}, else {@code null}
     * @param book the book a black scroll gives, for {@link Outcome#APPLIED}, else {@code null}
     * @param message the key of the message for the player, or {@code null} for {@link Outcome#PASS} and
     *     {@link Outcome#APPLIED}
     */
    public record Plan(Scroll scroll, Outcome outcome, @Nullable ItemState next, @Nullable Book book,
                       @Nullable String message) {

        /**
         * Whether the click is cancelled. A refusal in the creative inventory is not: the server answers a
         * cancelled creative click by emptying the cursor of the client, which holds the only copy of the scroll.
         *
         * @param creativeClick whether the click was made in the creative inventory
         */
        public boolean cancels(boolean creativeClick) {
            return outcome == Outcome.APPLIED || outcome == Outcome.REFUSED && !creativeClick;
        }
    }

    /**
     * @param settings gives the scroll settings in effect
     * @param active whether the enchantment with an id is known and enabled
     * @param random draws the enchantment a black scroll takes and the rates of its book
     * @param change gives a changed copy of the item a plan applies to, or {@code null} when the item cannot be
     *     changed
     * @param books makes the item of a book
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the exchange in flight of each player
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     */
    public ScrollApply(Supplier<ScrollSettings> settings, Predicate<String> active, RandomGenerator random,
                       BiFunction<I, Plan, @Nullable I> change, Function<Book, I> books,
                       Function<Exchange, CompletableFuture<ExchangeResult>> exchanges,
                       PurchaseGuard guard, BiFunction<UUID, ScrollNotice, CompletableFuture<?>> tell,
                       BiConsumer<String, Throwable> errors) {
        this(settings, active, random, change, books, exchanges, guard, tell, errors, () -> true);
    }

    /**
     * @param settings gives the scroll settings in effect
     * @param active whether the enchantment with an id is known and enabled
     * @param random draws the enchantment a black scroll takes and the rates of its book
     * @param change gives a changed copy of the item a plan applies to, or {@code null} when the item cannot be
     *     changed
     * @param books makes the item of a book
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the exchange in flight of each player
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     * @param chances whether books have percents, read at each click
     */
    public ScrollApply(Supplier<ScrollSettings> settings, Predicate<String> active, RandomGenerator random,
                       BiFunction<I, Plan, @Nullable I> change, Function<Book, I> books,
                       Function<Exchange, CompletableFuture<ExchangeResult>> exchanges,
                       PurchaseGuard guard, BiFunction<UUID, ScrollNotice, CompletableFuture<?>> tell,
                       BiConsumer<String, Throwable> errors, BooleanSupplier chances) {
        this.settings = settings;
        this.active = active;
        this.random = random;
        this.chances = chances;
        this.change = change;
        this.books = books;
        this.exchange = new InPlaceExchange<>(KIND, exchanges, guard, tell, errors, ScrollNotice::error);
    }

    /**
     * Whether the item on the cursor is used as a scroll. An item that is a scroll and also a book or a dust is
     * not: it is used as that.
     *
     * @param scroll whether the item on the cursor is a scroll
     * @param other whether the item on the cursor is also a book or a dust
     */
    public static boolean uses(boolean scroll, boolean other) {
        return scroll && !other;
    }

    /**
     * {@link #plan(Scroll, Target, boolean, ScrollSettings, Predicate, RandomGenerator, boolean)} with the
     * settings, the enchantments and the book chances in effect.
     */
    public Plan plan(Scroll scroll, Target target, boolean creativeClick) {
        return plan(scroll, target, creativeClick, settings.get(), active, random, chances.getAsBoolean());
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
     * What a click with {@code scroll} on the cursor does to {@code target}.
     *
     * <p>A scroll clicked on a token that is no book passes. Outside the inventory of the player, a click that is
     * not in the creative inventory misses when the item has a Glintwork enchantment or is protected, and passes
     * otherwise. A scroll clicked on a book misses, and so does a white scroll on an item of a type no item group
     * holds and without a Glintwork enchantment, a black scroll on an item without a Glintwork enchantment that is
     * known and enabled, and a transmog scroll on an item without a Glintwork enchantment, unless the transmog
     * scroll takes a count suffix off its name. Every other click is refused in the creative inventory, on a
     * stack, and on an item with data of a newer schema. A white scroll is refused on an item it protects already,
     * and a transmog scroll on an item whose lines another plugin changed and on an item that shows its
     * enchantments in order and their number already.
     *
     * <p>A white scroll gives the item its protection. A black scroll takes one of the enchantments of the item
     * that are known and enabled, each as likely as the others, and makes a book of it at its level, with a
     * success percent and then a destroy percent drawn from the ranges of {@code settings}. A transmog scroll
     * changes no state.
     *
     * @param creativeClick whether the click was made in the creative inventory
     * @param active whether the enchantment with an id is known and enabled
     * @param random draws, in this order, the enchantment, the success percent and the destroy percent; asked
     *     only for a black scroll that applies
     */
    public static Plan plan(Scroll scroll, Target target, boolean creativeClick, ScrollSettings settings,
                            Predicate<String> active, RandomGenerator random) {
        return plan(scroll, target, creativeClick, settings, active, random, true);
    }

    /**
     * {@link #plan(Scroll, Target, boolean, ScrollSettings, Predicate, RandomGenerator)} while {@code chances}
     * holds. Otherwise the book of a black scroll has 100 success and 0 destroy, and {@code random} draws the
     * enchantment only.
     *
     * @param creativeClick whether the click was made in the creative inventory
     * @param active whether the enchantment with an id is known and enabled
     * @param chances whether books have percents
     */
    public static Plan plan(Scroll scroll, Target target, boolean creativeClick, ScrollSettings settings,
                            Predicate<String> active, RandomGenerator random, boolean chances) {
        ItemState state = target.state();
        if (target.token() && !target.book()) {
            return new Plan(scroll, Outcome.PASS, null, null, null);
        }
        boolean enchanted = state != null && !state.enchants().isEmpty();
        if (!target.own() && !creativeClick) {
            return enchanted || state != null && state.whiteScroll() ? missed(scroll, "scroll.refused.other-inventory")
                : new Plan(scroll, Outcome.PASS, null, null, null);
        }
        if (target.book()) {
            return missed(scroll, "scroll.refused.book");
        }
        if (scroll == Scroll.WHITE && !target.enchantable() && !enchanted) {
            return missed(scroll, "scroll.refused.not-enchantable");
        }
        List<String> drawable = state == null ? List.of()
            : new TreeSet<>(state.enchants().keySet()).stream().filter(active).toList();
        boolean unsuffixed = !target.suffixed() || target.arranged();
        if (state != null && (scroll == Scroll.BLACK && drawable.isEmpty()
            || scroll == Scroll.TRANSMOG && !enchanted && unsuffixed)) {
            return missed(scroll, "scroll.refused.no-enchantment");
        }
        if (creativeClick) {
            return refused(scroll, "scroll.refused.creative");
        }
        if (target.amount() != 1) {
            return refused(scroll, "scroll.refused.stacked-item");
        }
        if (state == null) {
            return refused(scroll, "scroll.refused.newer");
        }
        return switch (scroll) {
            case WHITE -> state.whiteScroll() ? refused(scroll, "scroll.refused.protected")
                : new Plan(scroll, Outcome.APPLIED, state.withWhiteScroll(true), null, null);
            case BLACK -> {
                String id = drawable.get(random.nextInt(drawable.size()));
                Book book = chances ? new Book(id, state.level(id), within(settings.blackSuccess(), random),
                    within(settings.blackDestroy(), random)) : Book.sure(id, state.level(id));
                yield new Plan(scroll, Outcome.APPLIED, state.without(id), book, null);
            }
            case TRANSMOG -> target.edited() ? refused(scroll, "scroll.refused.edited")
                : target.arranged() ? refused(scroll, "scroll.refused.arranged")
                : new Plan(scroll, Outcome.APPLIED, state, null, null);
        };
    }

    private static int within(IntRange range, RandomGenerator random) {
        return range.min() + random.nextInt(range.max() - range.min() + 1);
    }

    private static Plan missed(Scroll scroll, String message) {
        return new Plan(scroll, Outcome.MISSED, null, null, message);
    }

    private static Plan refused(Scroll scroll, String message) {
        return new Plan(scroll, Outcome.REFUSED, null, null, message);
    }

    /**
     * Carries out {@code plan} for {@code holder}. Call it on the thread of the player. A plan that applies takes
     * one scroll from the cursor and puts the changed item in {@code slot}, and a black scroll also gives its
     * book to the storage slots, as one exchange: nothing changes unless the cursor holds {@code cursor}, the slot
     * holds {@code clicked} and the book fits in the slots left free. A plan that misses or refuses tells the
     * player why and changes nothing, and a plan that passes does nothing. The hold of the player ends when the
     * notice is delivered, or when it cannot be handed over. Never throws.
     *
     * @param slot the slot of the item, as {@link Slots} counts it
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
            if (plan.outcome() != Outcome.APPLIED) {
                return InPlaceExchange.Step.stop(ScrollNotice.refused(plan));
            }
            I changed = change.apply(clicked, plan);
            if (changed == null) {
                return InPlaceExchange.Step.stop(ScrollNotice.unchanged());
            }
            SlotGoods.Builder<I> goods = SlotGoods.of(holder.slots()).take(Slots.CURSOR, cursor, 1)
                .replace(slot, clicked, changed);
            Book book = plan.book();
            if (book != null) {
                goods.give(Objects.requireNonNull(books.apply(book), "book"));
            }
            boolean percents = chances.getAsBoolean();
            return InPlaceExchange.Step.exchange(goods.build(),
                result -> ScrollNotice.applied(result, plan, percents));
        });
    }
}
