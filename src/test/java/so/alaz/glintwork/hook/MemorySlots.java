package so.alaz.glintwork.hook;

import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * An inventory held in an array. A stack is a text such as {@code diamond*3}: the item and the amount. The first
 * slots are the storage slots, and a stack holds up to 64 items. An add places items as the server does: in the
 * first stack of the same item with room, then in the lowest empty slot.
 */
public final class MemorySlots implements Slots<String> {

    private static final int MAX = 64;

    final @Nullable String[] slots = new String[41];
    @Nullable String cursor;
    boolean connected = true;
    @Nullable RuntimeException addFailure;
    @Nullable RuntimeException restoreFailure;
    private final int storage;

    /** @param storage how many of the first slots are storage slots */
    public MemorySlots(int storage) {
        this.storage = storage;
    }

    private record Mark(@Nullable String[] slots, @Nullable String cursor) {
    }

    @Override
    public boolean connected() {
        return connected;
    }

    @Override
    public @Nullable String get(int slot) {
        return slot == CURSOR ? cursor : slots[slot];
    }

    @Override
    public void set(int slot, @Nullable String item) {
        if (slot == CURSOR) {
            cursor = item;
        } else {
            slots[slot] = item;
        }
    }

    @Override
    public boolean same(@Nullable String held, String expected) {
        return Objects.equals(held, expected);
    }

    @Override
    public int amount(String item) {
        return Integer.parseInt(item.substring(item.indexOf('*') + 1));
    }

    @Override
    public @Nullable String less(String item, int amount) {
        int left = amount(item) - amount;
        return left <= 0 ? null : name(item) + "*" + left;
    }

    @Override
    public boolean fits(Map<Integer, Optional<String>> writes, List<String> gives) {
        @Nullable String[] copy = Arrays.copyOf(slots, storage);
        writes.forEach((slot, item) -> {
            if (slot >= 0 && slot < storage) {
                copy[slot] = item.orElse(null);
            }
        });
        return gives.stream().allMatch(give -> put(copy, give) == 0);
    }

    @Override
    public Map<Integer, String> add(List<String> gives) {
        if (addFailure != null) {
            throw addFailure;
        }
        @Nullable String[] copy = Arrays.copyOf(slots, storage);
        for (String give : gives) {
            if (put(copy, give) > 0) {
                throw new IllegalStateException("full");
            }
        }
        Map<Integer, String> placed = new LinkedHashMap<>();
        for (int slot = 0; slot < storage; slot++) {
            String now = copy[slot];
            String was = slots[slot];
            int had = was == null ? 0 : amount(was);
            if (now != null && amount(now) > had) {
                placed.put(slot, name(now) + "*" + (amount(now) - had));
            }
        }
        System.arraycopy(copy, 0, slots, 0, storage);
        return placed;
    }

    @Override
    public Object mark() {
        return new Mark(slots.clone(), cursor);
    }

    @Override
    public void restore(Object mark) {
        if (restoreFailure != null) {
            throw restoreFailure;
        }
        Mark held = (Mark) mark;
        System.arraycopy(held.slots(), 0, slots, 0, slots.length);
        cursor = held.cursor();
    }

    @Override
    public String describe(String item) {
        return item;
    }

    private static String name(String item) {
        return item.substring(0, item.indexOf('*'));
    }

    /** Adds {@code give} to {@code storage}, to stacks of its item first, and answers how many items are left over. */
    private int put(@Nullable String[] storage, String give) {
        int left = amount(give);
        for (int slot = 0; slot < storage.length && left > 0; slot++) {
            String held = storage[slot];
            if (held != null && name(held).equals(name(give)) && amount(held) < MAX) {
                int moved = Math.min(left, MAX - amount(held));
                storage[slot] = name(held) + "*" + (amount(held) + moved);
                left -= moved;
            }
        }
        for (int slot = 0; slot < storage.length && left > 0; slot++) {
            if (storage[slot] == null) {
                int moved = Math.min(left, MAX);
                storage[slot] = name(give) + "*" + moved;
                left -= moved;
            }
        }
        return left;
    }
}
