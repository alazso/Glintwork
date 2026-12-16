package so.alaz.glintwork.hook;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;

/**
 * Goods that are items of one player: stacks taken from named slots, stacks replaced where they are, and stacks
 * given. A slot changes hands only while it holds exactly the stack it was built with.
 *
 * @param <I> the type of an item stack
 */
public final class SlotGoods<I> implements Goods {

    private final Slots<I> slots;
    private final List<Take<I>> takes;
    private final List<Replace<I>> replaces;
    private final List<I> gives;
    private @Nullable Object mark;
    private boolean committed;
    private Map<Integer, I> placed = Map.of();

    private record Take<I>(int slot, I expected, int amount) {
    }

    private record Replace<I>(int slot, I expected, I result) {
    }

    private SlotGoods(Slots<I> slots, List<Take<I>> takes, List<Replace<I>> replaces, List<I> gives) {
        this.slots = slots;
        this.takes = List.copyOf(takes);
        this.replaces = List.copyOf(replaces);
        this.gives = List.copyOf(gives);
    }

    /** Starts goods over the inventory {@code slots} reads and writes. */
    public static <I> Builder<I> of(Slots<I> slots) {
        return new Builder<>(slots);
    }

    /**
     * Collects what the goods take, replace and give.
     *
     * @param <I> the type of an item stack
     */
    public static final class Builder<I> {

        private final Slots<I> slots;
        private final List<Take<I>> takes = new ArrayList<>();
        private final List<Replace<I>> replaces = new ArrayList<>();
        private final List<I> gives = new ArrayList<>();
        private final Set<Integer> named = new HashSet<>();

        private Builder(Slots<I> slots) {
            this.slots = slots;
        }

        /**
         * Takes {@code amount} items from {@code slot}, which must hold {@code expected}.
         *
         * @throws IllegalArgumentException when the amount is under 1 or the slot is named already
         */
        public Builder<I> take(int slot, I expected, int amount) {
            if (amount < 1) {
                throw new IllegalArgumentException("the amount " + amount + " is under 1");
            }
            name(slot);
            takes.add(new Take<>(slot, expected, amount));
            return this;
        }

        /**
         * Puts {@code result} in {@code slot}, which must hold {@code expected}.
         *
         * @throws IllegalArgumentException when the slot is named already
         */
        public Builder<I> replace(int slot, I expected, I result) {
            name(slot);
            replaces.add(new Replace<>(slot, expected, result));
            return this;
        }

        /** Gives {@code item} to the storage slots. */
        public Builder<I> give(I item) {
            gives.add(item);
            return this;
        }

        /**
         * The goods.
         *
         * @throws IllegalArgumentException when nothing is taken, replaced or given
         */
        public SlotGoods<I> build() {
            if (takes.isEmpty() && replaces.isEmpty() && gives.isEmpty()) {
                throw new IllegalArgumentException("the goods take, replace and give nothing");
            }
            return new SlotGoods<>(slots, takes, replaces, gives);
        }

        private void name(int slot) {
            if (!named.add(slot)) {
                throw new IllegalArgumentException("the slot " + slot + " is named twice");
            }
        }
    }

    @Override
    public Optional<Refusal> check() {
        if (!slots.connected()) {
            return Optional.of(Refusal.of(Refusal.Reason.OFFLINE));
        }
        Map<Integer, Optional<I>> writes = new LinkedHashMap<>();
        for (Take<I> take : takes) {
            if (!slots.same(slots.get(take.slot()), take.expected())
                || take.amount() > slots.amount(take.expected())) {
                return Optional.of(Refusal.of(Refusal.Reason.SLOTS));
            }
            writes.put(take.slot(), Optional.ofNullable(slots.less(take.expected(), take.amount())));
        }
        for (Replace<I> replace : replaces) {
            if (!slots.same(slots.get(replace.slot()), replace.expected())) {
                return Optional.of(Refusal.of(Refusal.Reason.SLOTS));
            }
            writes.put(replace.slot(), Optional.of(replace.result()));
        }
        return slots.fits(writes, gives) ? Optional.empty() : Optional.of(Refusal.of(Refusal.Reason.CAPACITY));
    }

    @Override
    public void commit() {
        mark = slots.mark();
        for (Take<I> take : takes) {
            slots.set(take.slot(), slots.less(take.expected(), take.amount()));
        }
        for (Replace<I> replace : replaces) {
            slots.set(replace.slot(), replace.result());
        }
        placed = Map.copyOf(slots.add(gives));
        mark = null;
        committed = true;
    }

    @Override
    public boolean rollback() {
        Object held = mark;
        mark = null;
        if (held == null) {
            return true;
        }
        try {
            slots.restore(held);
            return true;
        } catch (RuntimeException failure) {
            return false;
        }
    }

    /**
     * Takes back the last commit. The given stacks are taken out of the slots the commit put them in first, while
     * each of those slots holds at least what the commit added to it. Then each stack taken from a slot goes back
     * to that slot while the slot holds what the commit left there, and to the storage slots otherwise, and each
     * replaced stack goes back while its slot holds the stack that replaced it. Nothing is written unless all of
     * that can be done. A commit that did not go through has nothing to take back.
     */
    @Override
    public boolean undo() {
        if (!committed) {
            return true;
        }
        Map<Integer, Optional<I>> writes = new LinkedHashMap<>();
        for (Map.Entry<Integer, I> put : placed.entrySet()) {
            I now = slots.get(put.getKey());
            int added = slots.amount(put.getValue());
            if (now == null || slots.amount(now) < added) {
                return false;
            }
            int kept = slots.amount(now) - added;
            if (!slots.same(kept == 0 ? now : slots.less(now, kept), put.getValue())) {
                return false;
            }
            writes.put(put.getKey(), Optional.ofNullable(slots.less(now, added)));
        }
        for (Replace<I> replace : replaces) {
            if (!slots.same(held(writes, replace.slot()), replace.result())) {
                return false;
            }
            writes.put(replace.slot(), Optional.of(replace.expected()));
        }
        List<I> strays = new ArrayList<>();
        for (Take<I> take : takes) {
            I left = slots.less(take.expected(), take.amount());
            I now = held(writes, take.slot());
            if (left == null ? now == null : slots.same(now, left)) {
                writes.put(take.slot(), Optional.of(take.expected()));
            } else {
                strays.add(taken(take));
            }
        }
        if (!strays.isEmpty() && !slots.fits(writes, strays)) {
            return false;
        }
        Object before = slots.mark();
        try {
            writes.forEach((slot, item) -> slots.set(slot, item.orElse(null)));
            if (!strays.isEmpty()) {
                slots.add(strays);
            }
            committed = false;
            return true;
        } catch (RuntimeException failure) {
            try {
                slots.restore(before);
            } catch (RuntimeException restoring) {
                failure.addSuppressed(restoring);
            }
            return false;
        }
    }

    private @Nullable I held(Map<Integer, Optional<I>> writes, int slot) {
        Optional<I> written = writes.get(slot);
        return written != null ? written.orElse(null) : slots.get(slot);
    }

    /** The items {@code take} took, as one stack. */
    private I taken(Take<I> take) {
        int all = slots.amount(take.expected());
        I part = take.amount() >= all ? null : slots.less(take.expected(), all - take.amount());
        return part == null ? take.expected() : part;
    }

    @Override
    public String describe() {
        List<String> parts = new ArrayList<>();
        takes.forEach(take -> parts.add("take " + take.amount() + " of " + slots.describe(take.expected())
            + "@" + take.slot()));
        replaces.forEach(replace -> parts.add("replace " + slots.describe(replace.expected()) + "@" + replace.slot()
            + " with " + slots.describe(replace.result())));
        gives.forEach(give -> parts.add("give " + slots.describe(give)));
        return String.join("; ", parts);
    }
}
