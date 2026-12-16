package so.alaz.glintwork.enchanter;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.function.BiPredicate;
import java.util.function.Function;
import java.util.function.IntFunction;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.TinkererFile;
import so.alaz.glintwork.config.TinkererFile.Reward;

/**
 * The stacks a player picked in the tinkerer: slots of the player's inventory, each with a copy of the stack it held
 * when it was picked, for the check before the sale. It holds no item of the player. Immutable.
 *
 * @param rates the rates every pick is priced by
 * @param picks the picks by slot, in the order they were picked
 * @param <I> the type of an item stack
 */
public record TinkererSelection<I>(TinkererFile rates, Map<Integer, Pick<I>> picks) {

    /**
     * One picked stack.
     *
     * @param snapshot a copy of the stack the slot held when it was picked
     * @param reward what the stack is paid in
     * @param amount how much of the reward the whole stack pays
     * @param <I> the type of an item stack
     */
    public record Pick<I>(I snapshot, Reward reward, long amount) {
    }

    /**
     * What a click on a slot did.
     *
     * @param selection the selection after the click
     * @param refusal the key of the message that says why the slot was not picked, or {@code null}
     * @param <I> the type of an item stack
     */
    public record Toggle<I>(TinkererSelection<I> selection, @Nullable String refusal) {
    }

    /** Copies the picks and keeps their order. */
    public TinkererSelection {
        Objects.requireNonNull(rates, "rates");
        picks = Collections.unmodifiableMap(new LinkedHashMap<>(picks));
    }

    /** A selection without picks, priced by {@code rates}. */
    public static <I> TinkererSelection<I> empty(TinkererFile rates) {
        return new TinkererSelection<>(rates, Map.of());
    }

    /** What the picks pay together. */
    public TinkererPayout.Totals totals() {
        TinkererPayout.Totals totals = TinkererPayout.Totals.NONE;
        for (Pick<I> pick : picks.values()) {
            totals = totals.plus(pick.reward(), pick.amount());
        }
        return totals;
    }

    /**
     * This selection with only the picks whose slot still holds the copy of the pick, in order. A slot that was
     * sold, emptied or changed since it was picked is left out.
     *
     * @param held the stack a slot holds now, or {@code null} when it is empty
     * @param same whether a stack a slot holds is the same item in the same amount as a copy
     */
    public TinkererSelection<I> held(IntFunction<@Nullable I> held, BiPredicate<@Nullable I, I> same) {
        Map<Integer, Pick<I>> kept = new LinkedHashMap<>();
        picks.forEach((slot, pick) -> {
            if (same.test(held.apply(slot), pick.snapshot())) {
                kept.put(slot, pick);
            }
        });
        return kept.size() == picks.size() ? this : new TinkererSelection<>(rates, kept);
    }

    /**
     * This selection once the player was told {@code notice}. After a sale that went through, a payout whose
     * outcome is unknown or an exchange after which not everything that was taken is back, it holds no pick and is
     * priced by {@code current}, so a stack equal to a taken one that a taken slot holds, then or later, is not
     * picked until a click picks it. After any other notice it keeps only the picks whose slot still holds the
     * copy, as {@link #held} does.
     *
     * @param held the stack a slot holds now, or {@code null} when it is empty
     * @param same whether a stack a slot holds is the same item in the same amount as a copy
     * @param current the rates in effect
     */
    public TinkererSelection<I> told(TinkererNotice notice, IntFunction<@Nullable I> held,
                                     BiPredicate<@Nullable I, I> same, TinkererFile current) {
        String key = notice.key();
        if ((notice.done() && TinkererNotice.SOLD.equals(key)) || TinkererNotice.PAYOUT_UNKNOWN.equals(key)
            || TinkererNotice.NEEDS_REVIEW.equals(key)) {
            return empty(current);
        }
        return held(held, same);
    }

    /**
     * This selection priced by {@code current}: each pick appraised again from its copy, in order. A pick that can
     * no longer be sold, or that would take a total above what one sale pays, is left out.
     *
     * @param read reads a copy as the tinkerer sees it
     */
    public TinkererSelection<I> priced(TinkererFile current, Function<I, TinkererPayout.Item> read) {
        if (current.equals(rates)) {
            return this;
        }
        TinkererSelection<I> priced = empty(current);
        for (Map.Entry<Integer, Pick<I>> pick : picks.entrySet()) {
            I snapshot = pick.getValue().snapshot();
            priced = priced.add(pick.getKey(), snapshot, TinkererPayout.appraise(read.apply(snapshot), current))
                .selection();
        }
        return priced;
    }

    /**
     * A click on {@code slot}, which holds {@code held}. The selection is priced by {@code current} first, as
     * {@link #priced} does. A picked slot is let go, whatever it holds now. An empty slot changes nothing. A stack
     * that cannot be sold, or that would take a total above what one sale pays, is not picked and the toggle names
     * why. Any other stack is picked with a copy of it.
     *
     * @param held a copy of the stack the slot holds, or {@code null} when it is empty
     * @param read reads a stack as the tinkerer sees it
     */
    public Toggle<I> toggle(int slot, @Nullable I held, TinkererFile current, Function<I, TinkererPayout.Item> read) {
        TinkererSelection<I> priced = priced(current, read);
        if (priced.picks().containsKey(slot)) {
            Map<Integer, Pick<I>> left = new LinkedHashMap<>(priced.picks());
            left.remove(slot);
            return new Toggle<>(new TinkererSelection<>(current, left), null);
        }
        if (held == null) {
            return new Toggle<>(priced, null);
        }
        return priced.add(slot, held, TinkererPayout.appraise(read.apply(held), current));
    }

    private Toggle<I> add(int slot, I held, TinkererPayout.Appraisal appraisal) {
        Reward reward = appraisal.reward();
        if (!appraisal.sellable() || reward == null) {
            return new Toggle<>(this, appraisal.refusal());
        }
        try {
            if (!totals().plus(reward, appraisal.amount()).payable(rates.currency())) {
                return new Toggle<>(this, TinkererPayout.TOO_MUCH);
            }
        } catch (ArithmeticException overflow) {
            return new Toggle<>(this, TinkererPayout.TOO_MUCH);
        }
        Map<Integer, Pick<I>> more = new LinkedHashMap<>(picks);
        more.put(slot, new Pick<>(held, reward, appraisal.amount()));
        return new Toggle<>(new TinkererSelection<>(rates, more), null);
    }
}
