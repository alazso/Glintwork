package so.alaz.glintwork.enchanter;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;

/**
 * The items a player selected at the blacksmith: up to two slots of the player's inventory, each with a copy of
 * the stack it held when it was clicked, or one slot whose stack of equal books is both items. A selection holds
 * no item of the player. Immutable.
 *
 * @param picks the selected slots, the first item first
 * @param pair whether the one selected slot holds both items, two books of its stack
 * @param <I> the type of an item stack
 */
public record BlacksmithSelection<I>(List<Pick<I>> picks, boolean pair) {

    /** The most items a selection holds. */
    public static final int MOST = 2;

    /**
     * One selected slot.
     *
     * @param slot the slot, as {@link so.alaz.glintwork.hook.Slots} counts it
     * @param snapshot a copy of the stack the slot held when it was selected
     * @param <I> the type of an item stack
     */
    public record Pick<I>(int slot, I snapshot) {
    }

    /**
     * Copies the list.
     *
     * @throws IllegalArgumentException when it holds more than {@link #MOST} picks or one slot twice, or when a
     *     pair holds other than one pick
     */
    public BlacksmithSelection {
        picks = List.copyOf(picks);
        if (picks.size() > MOST || picks.size() == MOST && picks.get(0).slot() == picks.get(1).slot()) {
            throw new IllegalArgumentException("A selection holds up to two different slots.");
        }
        if (pair && picks.size() != 1) {
            throw new IllegalArgumentException("A pair is one slot.");
        }
    }

    /**
     * A selection of {@code picks} that is no pair.
     *
     * @throws IllegalArgumentException when it holds more than {@link #MOST} picks or one slot twice
     */
    public BlacksmithSelection(List<Pick<I>> picks) {
        this(picks, false);
    }

    /** A selection of nothing. */
    public static <I> BlacksmithSelection<I> empty() {
        return new BlacksmithSelection<>(List.of());
    }

    /** The selection after a click on {@code slot}, which holds {@code copy}, a stack that is no pair. */
    public BlacksmithSelection<I> click(int slot, @Nullable I copy) {
        return click(slot, copy, false);
    }

    /**
     * The selection after a click on {@code slot}, which holds {@code copy}. A selected slot is unselected. An
     * empty slot is not selected. A click on another slot while a pair is selected starts a new selection with
     * that slot. While nothing is selected, a slot whose stack {@code pairs} is selected as a pair. Otherwise the
     * slot is added while fewer than two are selected, and takes the place of the second when two are.
     *
     * @param copy a copy of the stack in the slot, or {@code null} when the slot is empty
     * @param pairs whether the stack is two or more equal books, which can be both items
     */
    public BlacksmithSelection<I> click(int slot, @Nullable I copy, boolean pairs) {
        if (pair) {
            return picks.getFirst().slot() == slot ? empty() : BlacksmithSelection.<I>empty().click(slot, copy, pairs);
        }
        List<Pick<I>> next = new ArrayList<>(picks);
        if (next.removeIf(pick -> pick.slot() == slot) || copy == null) {
            return new BlacksmithSelection<>(next);
        }
        if (next.isEmpty() && pairs) {
            return new BlacksmithSelection<>(List.of(new Pick<>(slot, copy)), true);
        }
        if (next.size() == MOST) {
            next.removeLast();
        }
        next.add(new Pick<>(slot, copy));
        return new BlacksmithSelection<>(next);
    }

    /** The first selected item, the one that changes, or {@code null}. */
    public @Nullable Pick<I> first() {
        return picks.isEmpty() ? null : picks.getFirst();
    }

    /** The second selected item, the one that is used up, or {@code null}. For a pair it is the first. */
    public @Nullable Pick<I> second() {
        if (pair) {
            return picks.getFirst();
        }
        return picks.size() < MOST ? null : picks.get(1);
    }

    /** Whether two items are selected, as two slots or as a pair. */
    public boolean full() {
        return pair || picks.size() == MOST;
    }
}
