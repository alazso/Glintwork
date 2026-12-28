package so.alaz.glintwork.enchanter;

import java.math.BigDecimal;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalLong;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.BooleanSupplier;
import java.util.function.Function;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.BlacksmithSettings;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.Goods;
import so.alaz.glintwork.hook.SlotGoods;
import so.alaz.glintwork.hook.Slots;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.Eligibility;

/**
 * Combines the two items a player selected at the blacksmith: plans the result, and on the confirm runs the one
 * exchange that charges the price, puts the result in the slot of the first item and takes the second, or for a
 * pair takes two books of the stack and gives the result, then tells the player how it ended. Nothing leaves the
 * inventory before the confirm. A player has one exchange in flight at a time.
 *
 * @param <I> the type of an item stack
 */
public final class BlacksmithForge<I> {

    /** The name of the exchange in the log. */
    public static final String KIND = "blacksmith";

    private final Function<I, BlacksmithPlan.Piece> pieces;
    private final BiFunction<I, BlacksmithPlan, I> results;
    private final Eligibility eligibility;
    private final Supplier<EnchantmentRegistry> enchantments;
    private final Supplier<BlacksmithSettings> prices;
    private final BooleanSupplier upgrade;
    private final BooleanSupplier chances;
    private final Function<Exchange, CompletableFuture<ExchangeResult>> exchanges;
    private final PurchaseGuard guard;
    private final BiFunction<UUID, BlacksmithNotice, CompletableFuture<?>> tell;
    private final BiConsumer<String, Throwable> errors;
    private volatile Approval<I> approval = (smith, first, plan) -> true;

    /**
     * Who combines.
     *
     * @param id the id of the player
     * @param name the name of the player, for the log
     * @param applicant the player as the policy asks
     * @param slots the inventory of the player
     * @param <I> the type of an item stack
     */
    public record Smith<I>(UUID id, String name, Applicant applicant, Slots<I> slots) {
    }

    /**
     * Asks whether the changes of a plan for two items may be made.
     *
     * @param <I> the type of an item stack
     */
    @FunctionalInterface
    public interface Approval<I> {

        /**
         * Whether the changes of {@code plan} may be made to {@code first} for {@code smith}. Runs on the thread of
         * the confirm, before anything is taken.
         */
        boolean allows(Smith<I> smith, I first, BlacksmithPlan plan);
    }

    /**
     * @param pieces reads a stack as the blacksmith sees it
     * @param results makes the result of a plan from a copy of the first item: a new stack of one item, never the
     *     one given
     * @param eligibility the policy for putting an enchantment on an item
     * @param enchantments the enchantments in effect
     * @param prices the prices in effect
     * @param upgrade whether an enchantment an item holds may rise, as {@code books.upgrade} says
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the exchange in flight of each player
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     */
    public BlacksmithForge(Function<I, BlacksmithPlan.Piece> pieces, BiFunction<I, BlacksmithPlan, I> results,
                           Eligibility eligibility, Supplier<EnchantmentRegistry> enchantments,
                           Supplier<BlacksmithSettings> prices, BooleanSupplier upgrade,
                           Function<Exchange, CompletableFuture<ExchangeResult>> exchanges, PurchaseGuard guard,
                           BiFunction<UUID, BlacksmithNotice, CompletableFuture<?>> tell,
                           BiConsumer<String, Throwable> errors) {
        this(pieces, results, eligibility, enchantments, prices, upgrade, exchanges, guard, tell, errors, () -> true);
    }

    /**
     * @param pieces reads a stack as the blacksmith sees it
     * @param results makes the result of a plan from a copy of the first item: a new stack of one item, never the
     *     one given
     * @param eligibility the policy for putting an enchantment on an item
     * @param enchantments the enchantments in effect
     * @param prices the prices in effect
     * @param upgrade whether an enchantment an item holds may rise, as {@code books.upgrade} says
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the exchange in flight of each player
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     * @param chances whether books have percents, as {@code books.chances} says
     */
    public BlacksmithForge(Function<I, BlacksmithPlan.Piece> pieces, BiFunction<I, BlacksmithPlan, I> results,
                           Eligibility eligibility, Supplier<EnchantmentRegistry> enchantments,
                           Supplier<BlacksmithSettings> prices, BooleanSupplier upgrade,
                           Function<Exchange, CompletableFuture<ExchangeResult>> exchanges, PurchaseGuard guard,
                           BiFunction<UUID, BlacksmithNotice, CompletableFuture<?>> tell,
                           BiConsumer<String, Throwable> errors, BooleanSupplier chances) {
        this.chances = chances;
        this.pieces = pieces;
        this.results = results;
        this.eligibility = eligibility;
        this.enchantments = enchantments;
        this.prices = prices;
        this.upgrade = upgrade;
        this.exchanges = exchanges;
        this.guard = guard;
        this.tell = tell;
        this.errors = errors;
    }

    /** Sets what is asked before two items combine; until it is set, every plan is allowed. */
    public void approval(Approval<I> approval) {
        this.approval = Objects.requireNonNull(approval, "approval");
    }

    /** What {@code applicant} would get from {@code first} and {@code second} with the rules in effect. */
    public BlacksmithPlan plan(I first, I second, Applicant applicant) {
        return BlacksmithPlan.of(pieces.apply(first), pieces.apply(second), rules(applicant));
    }

    /**
     * What {@code applicant} would get from the two items of {@code selection} with the rules in effect: from
     * two books of its stack for a pair.
     *
     * @throws IllegalArgumentException when fewer than two items are selected
     */
    public BlacksmithPlan plan(BlacksmithSelection<I> selection, Applicant applicant) {
        BlacksmithSelection.Pick<I> first = selection.first();
        BlacksmithSelection.Pick<I> second = selection.second();
        if (first == null || second == null) {
            throw new IllegalArgumentException("Fewer than two items are selected.");
        }
        return selection.pair() ? BlacksmithPlan.pair(pieces.apply(first.snapshot()), rules(applicant))
            : plan(first.snapshot(), second.snapshot(), applicant);
    }

    /** Whether {@code item} is a stack of two or more equal books, which a click selects as a pair. */
    public boolean pairs(I item) {
        return BlacksmithPlan.pairs(pieces.apply(item));
    }

    private BlacksmithPlan.Rules rules(Applicant applicant) {
        return new BlacksmithPlan.Rules(eligibility, enchantments.get(), prices.get(), applicant,
            upgrade.getAsBoolean());
    }

    /** The result of {@code plan} made from a copy of {@code first}. */
    public I result(I first, BlacksmithPlan plan) {
        return results.apply(first, plan);
    }

    /**
     * Carries out {@code selection} for {@code smith}. Call it on the thread of the player.
     *
     * <p>Nothing changes and the player is told why when fewer than two items are selected, a selected slot no
     * longer holds its copy, the items do not combine, the plan made now differs from {@code shown}, or the
     * approval refuses the changes of two items. Otherwise
     * one exchange charges the price of the plan in its currency, or nothing for a plan that costs 0, puts the
     * result in the slot of the first item and takes the second. For a pair it takes two books of the stack and
     * puts the result in that slot when the stack was two books, else gives it to a free place of the inventory;
     * without room it is refused before anything is taken. The exchange runs only while the slots hold their
     * copies; a result that cannot be put in place is undone and the price refunded. Each notice is about
     * {@code selection}. The hold of the player ends when the notice is delivered, or when it cannot be handed
     * over. Never throws.
     *
     * @param shown the plan the menu showed, or {@code null} when it showed none
     * @return {@code false} when the player has an exchange in flight, so that nothing was done
     */
    public boolean confirm(Smith<I> smith, BlacksmithSelection<I> selection, @Nullable BlacksmithPlan shown) {
        OptionalLong entered = guard.enter(smith.id());
        if (entered.isEmpty()) {
            return false;
        }
        long token = entered.getAsLong();
        try {
            BlacksmithSelection.Pick<I> first = selection.first();
            BlacksmithSelection.Pick<I> second = selection.second();
            if (first == null || second == null) {
                finish(smith.id(), token, BlacksmithNotice.select().about(selection));
                return true;
            }
            Slots<I> slots = smith.slots();
            if (!holds(slots, first) || !holds(slots, second)) {
                finish(smith.id(), token, BlacksmithNotice.moved().about(selection));
                return true;
            }
            BlacksmithPlan plan = plan(selection, smith.applicant());
            if (!plan.combines()) {
                finish(smith.id(), token, BlacksmithNotice.refused(plan).about(selection));
                return true;
            }
            if (!plan.equals(shown)) {
                finish(smith.id(), token, BlacksmithNotice.changed().about(selection));
                return true;
            }
            if (plan.kind() == BlacksmithPlan.Kind.ITEMS && !approval.allows(smith, first.snapshot(), plan)) {
                finish(smith.id(), token, BlacksmithNotice.cancelled().about(selection));
                return true;
            }
            I result = Objects.requireNonNull(result(first.snapshot(), plan), "result");
            Goods goods = goods(slots, selection, first, second, result);
            Exchange exchange = plan.total() == 0
                ? Exchange.items(smith.id(), smith.name(), KIND, Optional::empty, goods)
                : Exchange.charge(smith.id(), smith.name(), KIND, plan.currency(), BigDecimal.valueOf(plan.total()),
                    Optional::empty, goods);
            exchanges.apply(exchange).whenComplete((ended, failure) -> {
                BlacksmithNotice notice = BlacksmithNotice.error().about(selection);
                try {
                    notice = notice(ended, failure, plan).about(selection);
                } finally {
                    finish(smith.id(), token, notice);
                }
            });
        } catch (Throwable failure) {
            try {
                errors.accept(KIND + ":confirm", failure);
            } finally {
                finish(smith.id(), token, BlacksmithNotice.error().about(selection));
            }
        }
        return true;
    }

    private static <I> Goods goods(Slots<I> slots, BlacksmithSelection<I> selection, BlacksmithSelection.Pick<I> first,
                                   BlacksmithSelection.Pick<I> second, I result) {
        SlotGoods.Builder<I> goods = SlotGoods.of(slots);
        if (!selection.pair()) {
            return goods.replace(first.slot(), first.snapshot(), result).take(second.slot(), second.snapshot(), 1)
                .build();
        }
        if (slots.amount(first.snapshot()) == BlacksmithPlan.PAIR) {
            return goods.replace(first.slot(), first.snapshot(), result).build();
        }
        return goods.take(first.slot(), first.snapshot(), BlacksmithPlan.PAIR).give(result).build();
    }

    /** Whether books have no percents, so that no text of a combination names one. */
    public boolean sure() {
        return !chances.getAsBoolean();
    }

    private static <I> boolean holds(Slots<I> slots, BlacksmithSelection.Pick<I> pick) {
        return slots.same(slots.get(pick.slot()), pick.snapshot());
    }

    private BlacksmithNotice notice(@Nullable ExchangeResult result, @Nullable Throwable failure,
                                    BlacksmithPlan plan) {
        if (failure != null) {
            errors.accept(KIND + ":exchange", failure);
            return BlacksmithNotice.error();
        }
        try {
            return BlacksmithNotice.of(result, plan, chances.getAsBoolean());
        } catch (Throwable thrown) {
            errors.accept(KIND + ":notice", thrown);
            return BlacksmithNotice.error();
        }
    }

    private void finish(UUID player, long token, BlacksmithNotice notice) {
        try {
            tell.apply(player, notice).whenComplete((done, failure) -> guard.leave(player, token));
        } catch (Throwable failure) {
            try {
                errors.accept(KIND + ":tell", failure);
            } finally {
                guard.leave(player, token);
            }
        }
    }
}
