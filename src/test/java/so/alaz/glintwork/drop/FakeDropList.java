package so.alaz.glintwork.drop;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;

/**
 * A drop list over plain entries and an inventory of a few slots of 64. It fails the test when an entry that is
 * already in the world is smelted, grown or given.
 */
final class FakeDropList implements DropList {

    /**
     * One drop: a type id, an amount, whether it is already in the world and whether it was in the list when the
     * transforms finished.
     */
    record Entry(String type, int amount, boolean spawned, boolean offered) {

        Entry(String type, int amount, boolean spawned) {
            this(type, amount, spawned, true);
        }
    }

    private static final int STACK = 64;
    /** Each input type and the result type and amount one input makes. */
    private static final Map<String, Map.Entry<String, Integer>> FURNACE = Map.of(
        "raw_iron", Map.entry("iron_ingot", 1), "raw_gold", Map.entry("gold_ingot", 1),
        "iron_clump", Map.entry("iron_ingot", 2));

    final List<Entry> entries = new ArrayList<>();
    final List<String> calls = new ArrayList<>();
    final String[] slotTypes;
    final int[] slotAmounts;

    /** A list with an empty inventory of {@code slots} slots. */
    FakeDropList(int slots) {
        slotTypes = new String[slots];
        slotAmounts = new int[slots];
    }

    FakeDropList drop(String type, int amount) {
        entries.add(new Entry(type, amount, false));
        return this;
    }

    FakeDropList onTheGround(String type, int amount) {
        entries.add(new Entry(type, amount, true));
        return this;
    }

    /** Appends a drop another plugin adds after the transforms finished. */
    FakeDropList added(String type, int amount) {
        entries.add(new Entry(type, amount, false, false));
        return this;
    }

    FakeDropList holding(int slot, String type, int amount) {
        slotTypes[slot] = type;
        slotAmounts[slot] = amount;
        return this;
    }

    /** How many items of {@code type} the inventory holds. */
    int inInventory(String type) {
        int count = 0;
        for (int slot = 0; slot < slotTypes.length; slot++) {
            count += type.equals(slotTypes[slot]) ? slotAmounts[slot] : 0;
        }
        return count;
    }

    List<String> types() {
        return entries.stream().map(entry -> entry.type() + " " + entry.amount()).toList();
    }

    private Entry living(int index, String call) {
        Entry entry = entries.get(index);
        if (entry.spawned()) {
            throw new AssertionError(call + " on an entry that is already in the world: " + index);
        }
        calls.add(call + " " + index);
        return entry;
    }

    @Override
    public int size() {
        return entries.size();
    }

    @Override
    public int amount(int index) {
        return entries.get(index).amount();
    }

    @Override
    public boolean spawned(int index) {
        return entries.get(index).spawned();
    }

    @Override
    public boolean offered(int index) {
        return entries.get(index).offered();
    }

    @Override
    public int smelt(int index) {
        Entry entry = living(index, "smelt");
        Map.Entry<String, Integer> result = FURNACE.get(entry.type());
        if (result == null) {
            return 0;
        }
        int total = entry.amount() * result.getValue();
        entries.set(index, new Entry(result.getKey(), Math.min(total, STACK), false, entry.offered()));
        append(result.getKey(), total - Math.min(total, STACK));
        return total;
    }

    @Override
    public int grow(int index, int amount) {
        Entry entry = living(index, "grow");
        int fill = Math.min(amount, STACK - entry.amount());
        entries.set(index, new Entry(entry.type(), entry.amount() + fill, false, entry.offered()));
        append(entry.type(), amount - fill);
        return amount;
    }

    private void append(String type, int count) {
        for (int rest = count; rest > 0; rest -= STACK) {
            entries.add(new Entry(type, Math.min(rest, STACK), false));
        }
    }

    @Override
    public Given give(int index) {
        Entry entry = living(index, "give");
        int rest = entry.amount();
        for (int slot = 0; slot < slotTypes.length && rest > 0; slot++) {
            if (entry.type().equals(slotTypes[slot])) {
                int moved = Math.min(rest, STACK - slotAmounts[slot]);
                slotAmounts[slot] += moved;
                rest -= moved;
            }
        }
        for (int slot = 0; slot < slotTypes.length && rest > 0; slot++) {
            if (slotTypes[slot] == null) {
                slotTypes[slot] = entry.type();
                slotAmounts[slot] = Math.min(rest, STACK);
                rest -= slotAmounts[slot];
            }
        }
        if (rest == 0) {
            entries.remove(index);
            return new Given(entry.amount(), 0, true);
        }
        entries.set(index, new Entry(entry.type(), rest, false, entry.offered()));
        return new Given(entry.amount() - rest, rest, false);
    }

    @Override
    public String toString() {
        return types() + " " + Arrays.toString(slotTypes);
    }
}
