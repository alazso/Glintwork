package so.alaz.glintwork.item;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * What Glintwork keeps on one item. Immutable.
 *
 * @param enchants the level of each enchantment by id, each 1 or more
 * @param slots the adjustment to the number of enchantments the item may hold: above zero for added slots,
 *     below zero for lost ones
 * @param whiteScroll whether a white scroll protects the item
 * @param crystal whether a protection crystal protects the item
 */
public record ItemState(Map<String, Integer> enchants, int slots, boolean whiteScroll, boolean crystal) {

    /** The state of an item that holds nothing. */
    public static final ItemState EMPTY = new ItemState(Map.of(), 0, false, false);

    /**
     * Copies the map and keeps its order.
     *
     * @throws IllegalArgumentException when a level is below 1
     */
    public ItemState {
        enchants.forEach((id, level) -> {
            if (level < 1) {
                throw new IllegalArgumentException("the level of " + id + " is " + level);
            }
        });
        enchants = Collections.unmodifiableMap(new LinkedHashMap<>(enchants));
    }

    /** Whether the item holds no enchantment, no slot adjustment and no protection. */
    public boolean isEmpty() {
        return enchants.isEmpty() && slots == 0 && !whiteScroll && !crystal;
    }

    /** The level of the enchantment {@code id}, or 0 when the item does not hold it. */
    public int level(String id) {
        return enchants.getOrDefault(id, 0);
    }

    /**
     * This state with the enchantment {@code id} at {@code level}, in the place it had or at the end.
     *
     * @throws IllegalArgumentException when {@code level} is below 1
     */
    public ItemState with(String id, int level) {
        Map<String, Integer> changed = new LinkedHashMap<>(enchants);
        changed.put(id, level);
        return new ItemState(changed, slots, whiteScroll, crystal);
    }

    /** This state without the enchantment {@code id}. */
    public ItemState without(String id) {
        Map<String, Integer> changed = new LinkedHashMap<>(enchants);
        changed.remove(id);
        return new ItemState(changed, slots, whiteScroll, crystal);
    }

    /** This state with the slot adjustment {@code slots}. */
    public ItemState withSlots(int slots) {
        return new ItemState(enchants, slots, whiteScroll, crystal);
    }

    /** This state with or without white scroll protection. */
    public ItemState withWhiteScroll(boolean whiteScroll) {
        return new ItemState(enchants, slots, whiteScroll, crystal);
    }

    /** This state with or without crystal protection. */
    public ItemState withCrystal(boolean crystal) {
        return new ItemState(enchants, slots, whiteScroll, crystal);
    }
}
