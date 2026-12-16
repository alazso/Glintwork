package so.alaz.glintwork.enchanter;

import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.function.BiConsumer;
import java.util.function.BiFunction;
import java.util.function.Function;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.hook.Exchange;
import so.alaz.glintwork.hook.ExchangeResult;
import so.alaz.glintwork.hook.SlotGoods;
import so.alaz.glintwork.hook.Slots;
import so.alaz.glintwork.item.Applicant;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.SlotLimit;

/**
 * Uses the slot crystal on the cursor of a player on the item the player clicked: decides what the click does,
 * runs the exchange that takes one slot crystal and puts the item with one more slot in its slot, and tells the
 * player how it ended. A player has one exchange in flight at a time.
 *
 * @param <I> the type of an item stack
 */
public final class SlotCrystalApply<I> {

    /** The name of the exchange in the log. */
    public static final String KIND = "slot-crystal";

    private final BiFunction<ItemState, Applicant, SlotLimit> limits;
    private final BiFunction<I, ItemState, @Nullable I> change;
    private final InPlaceExchange<SlotCrystalNotice> exchange;

    /** What a click with a slot crystal on the cursor does. */
    public enum Outcome {
        /** The slot crystal does not concern the item, and the click stays an ordinary click. */
        PASS,
        /** The slot crystal does not go on the item. The player is told, and the click stays an ordinary click. */
        MISSED,
        /** The slot crystal is not used on the item. Nothing changes and nothing is used up. */
        REFUSED,
        /** One slot crystal is used up and the item has one more slot. */
        APPLIED
    }

    /**
     * The clicked item.
     *
     * @param book whether the item is an enchantment book
     * @param token whether the item is a dust, lost book, scroll, crystal or other token that is no book
     * @param amount the size of the stack
     * @param own whether the item is in the inventory of the player who clicked
     * @param enchantable whether the item is of a type an item group holds
     * @param state what Glintwork keeps on the item, or {@code null} when the item holds data of a newer schema
     */
    public record Target(boolean book, boolean token, int amount, boolean own, boolean enchantable,
                         @Nullable ItemState state) {
    }

    /**
     * The decision.
     *
     * @param outcome what happens
     * @param next the state of the item afterwards, for {@link Outcome#APPLIED}, else {@code null}
     * @param before the limit of the item before the slot crystal, for {@link Outcome#APPLIED} and for a refusal
     *     at the maximum, else {@code null}
     * @param message the key of the message for the player, or {@code null} for {@link Outcome#PASS} and
     *     {@link Outcome#APPLIED}
     */
    public record Plan(Outcome outcome, @Nullable ItemState next, @Nullable SlotLimit before,
                       @Nullable String message) {

        /**
         * Whether the click is cancelled. A refusal in the creative inventory is not: the server answers a
         * cancelled creative click by emptying the cursor of the client, which holds the only copy of the slot
         * crystal.
         *
         * @param creativeClick whether the click was made in the creative inventory
         */
        public boolean cancels(boolean creativeClick) {
            return outcome == Outcome.APPLIED || outcome == Outcome.REFUSED && !creativeClick;
        }
    }

    /**
     * @param limits gives the limit of the item of a state for an applicant: the one function the enchanting
     *     rules use
     * @param change gives a copy of the item with a new state, or {@code null} when the item cannot be changed
     * @param exchanges runs an exchange and gives how it ended
     * @param guard holds the exchange in flight of each player
     * @param tell delivers a notice to a player; its future completes, with a failure or without, once the notice
     *     is delivered or cannot be
     * @param errors takes each failure with the name of its source
     */
    public SlotCrystalApply(BiFunction<ItemState, Applicant, SlotLimit> limits,
                            BiFunction<I, ItemState, @Nullable I> change,
                            Function<Exchange, CompletableFuture<ExchangeResult>> exchanges, PurchaseGuard guard,
                            BiFunction<UUID, SlotCrystalNotice, CompletableFuture<?>> tell,
                            BiConsumer<String, Throwable> errors) {
        this.limits = limits;
        this.change = change;
        this.exchange = new InPlaceExchange<>(KIND, exchanges, guard, tell, errors, SlotCrystalNotice::error);
    }

    /**
     * Whether the item on the cursor is used as a slot crystal. An item that is a slot crystal and also a book, a
     * dust, a scroll or a scrambler is not: it is used as that.
     *
     * @param crystal whether the item on the cursor is a slot crystal
     * @param other whether the item on the cursor is also a book, a dust, a scroll or a scrambler
     */
    public static boolean uses(boolean crystal, boolean other) {
        return crystal && !other;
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

    /** {@link #plan(Target, boolean, Function)} with the limit {@code applicant} has. */
    public Plan plan(Target target, boolean creativeClick, Applicant applicant) {
        return plan(target, creativeClick, state -> limits.apply(state, applicant));
    }

    /**
     * What a click with a slot crystal on the cursor does to {@code target}.
     *
     * <p>A slot crystal clicked on a token that is no book passes. Outside the inventory of the player, a click
     * that is not in the creative inventory misses when the item has a Glintwork enchantment, a protection or a
     * slot value, and passes otherwise. A slot crystal clicked on a book misses, and so does one on an item of a
     * type no item group holds. Every other click is refused in the creative inventory, on a stack, on an item
     * with data of a newer schema, and on an item whose base adjusted by its slot value is at the maximum or
     * above.
     *
     * <p>Any other item gets a slot value one higher: a slot a failed book took comes back, or the item gains one.
     *
     * @param creativeClick whether the click was made in the creative inventory
     * @param limits gives the limit of the item of a state; asked only for an item that may take the crystal
     */
    public static Plan plan(Target target, boolean creativeClick, Function<ItemState, SlotLimit> limits) {
        ItemState state = target.state();
        if (target.token() && !target.book()) {
            return pass();
        }
        boolean marked = state != null && (!state.enchants().isEmpty() || state.whiteScroll() || state.crystal()
            || state.slots() != 0);
        if (!target.own() && !creativeClick) {
            return marked ? missed("slot-crystal.refused.other-inventory") : pass();
        }
        if (target.book()) {
            return missed("slot-crystal.refused.book");
        }
        if (!target.enchantable()) {
            return missed("slot-crystal.refused.not-enchantable");
        }
        if (creativeClick) {
            return refused("slot-crystal.refused.creative", null);
        }
        if (target.amount() != 1) {
            return refused("slot-crystal.refused.stacked-item", null);
        }
        if (state == null) {
            return refused("slot-crystal.refused.newer", null);
        }
        SlotLimit before = limits.apply(state);
        if (!before.room()) {
            return refused("slot-crystal.refused.maximum", before);
        }
        return new Plan(Outcome.APPLIED, state.withSlots(state.slots() + 1), before, null);
    }

    private static Plan pass() {
        return new Plan(Outcome.PASS, null, null, null);
    }

    private static Plan missed(String message) {
        return new Plan(Outcome.MISSED, null, null, message);
    }

    private static Plan refused(String message, @Nullable SlotLimit before) {
        return new Plan(Outcome.REFUSED, null, before, message);
    }

    /**
     * Carries out {@code plan} for {@code holder}. Call it on the thread of the player, in the click. A plan that
     * applies takes one slot crystal from the cursor and puts the changed item in {@code slot}, as one exchange:
     * nothing changes unless the cursor holds {@code cursor} and the slot holds {@code clicked}. A plan that
     * misses or refuses tells the player why and changes nothing, and a plan that passes does nothing. The hold of
     * the player ends when the notice is delivered, or when it cannot be handed over. Never throws.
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
            ItemState next = plan.next();
            if (plan.outcome() != Outcome.APPLIED || next == null) {
                return InPlaceExchange.Step.stop(SlotCrystalNotice.refused(plan));
            }
            I changed = change.apply(clicked, next);
            if (changed == null) {
                return InPlaceExchange.Step.stop(SlotCrystalNotice.unchanged());
            }
            SlotGoods.Builder<I> goods = SlotGoods.of(holder.slots()).take(Slots.CURSOR, cursor, 1)
                .replace(slot, clicked, changed);
            return InPlaceExchange.Step.exchange(goods.build(), result -> SlotCrystalNotice.applied(result, plan));
        });
    }
}
