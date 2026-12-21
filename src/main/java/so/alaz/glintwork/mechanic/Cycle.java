package so.alaz.glintwork.mechanic;

import java.util.random.RandomGenerator;

/** A random order of slots in which every slot takes the item of another. */
final class Cycle {

    private Cycle() {
    }

    /**
     * A random order of {@code size} slots that forms one cycle, by Sattolo's algorithm: entry {@code i} is the slot
     * whose item slot {@code i} takes. With 2 slots or more, no slot takes its own item.
     *
     * @throws IllegalArgumentException when {@code size} is below 1
     */
    static int[] of(int size, RandomGenerator random) {
        if (size < 1) {
            throw new IllegalArgumentException("a cycle needs a slot, not " + size);
        }
        int[] from = new int[size];
        for (int slot = 0; slot < size; slot++) {
            from[slot] = slot;
        }
        for (int slot = size - 1; slot > 0; slot--) {
            int other = random.nextInt(slot);
            int kept = from[slot];
            from[slot] = from[other];
            from[other] = kept;
        }
        return from;
    }
}
