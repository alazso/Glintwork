package so.alaz.glintwork.drop.bukkit;

import java.util.Collection;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.bukkit.entity.Item;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import so.alaz.glintwork.drop.DropList;

/**
 * The drop list of one {@code BlockDropItemEvent} and the inventory of its player. An {@link Item} the list holds
 * that is not in the world yet is spawned at the block by the server after the event; one taken out of the list
 * never spawns. New entries are such unspawned items. No data is written to any stack. Use it only on the thread
 * of the event, which owns the block and the player.
 */
public final class EventDrops implements DropList {

    /** The pickup delay of an item a block drops, in ticks. */
    private static final int PICKUP_DELAY = 10;

    private final List<Item> items;
    private final PlayerInventory inventory;
    private final FurnaceRecipes recipes;
    private final Set<Item> offered = Collections.newSetFromMap(new IdentityHashMap<>());

    /**
     * @param items the drops of the event, changed in place
     * @param inventory the inventory picked up drops go into
     * @param recipes the furnace recipes smelting uses
     * @param offered the items a pickup may take, compared by identity
     */
    public EventDrops(List<Item> items, PlayerInventory inventory, FurnaceRecipes recipes,
                      Collection<Item> offered) {
        this.items = Objects.requireNonNull(items, "items");
        this.inventory = Objects.requireNonNull(inventory, "inventory");
        this.recipes = Objects.requireNonNull(recipes, "recipes");
        this.offered.addAll(offered);
    }

    @Override
    public int size() {
        return items.size();
    }

    @Override
    public int amount(int index) {
        return items.get(index).getItemStack().getAmount();
    }

    @Override
    public boolean spawned(int index) {
        return items.get(index).isValid();
    }

    @Override
    public boolean offered(int index) {
        return offered.contains(items.get(index));
    }

    @Override
    public int smelt(int index) {
        Item item = items.get(index);
        ItemStack stack = item.getItemStack();
        if (stack.isEmpty() || stack.hasItemMeta()) {
            return 0;
        }
        ItemStack result = recipes.result(stack);
        if (result == null || result.isEmpty()) {
            return 0;
        }
        int total = (int) Math.min(Integer.MAX_VALUE, (long) stack.getAmount() * result.getAmount());
        int max = Math.max(1, result.getMaxStackSize());
        int first = Math.min(total, max);
        item.setItemStack(result.asQuantity(first));
        append(item, result, total - first, max);
        return total;
    }

    @Override
    public int grow(int index, int amount) {
        if (amount <= 0) {
            return 0;
        }
        Item item = items.get(index);
        ItemStack base = item.getItemStack();
        int max = Math.max(1, base.getMaxStackSize());
        int fill = Math.min(amount, Math.max(0, max - base.getAmount()));
        if (fill > 0) {
            item.setItemStack(base.asQuantity(base.getAmount() + fill));
        }
        append(item, base, amount - fill, max);
        return amount;
    }

    /** Appends {@code count} more of {@code kind} beside {@code at}, in unspawned items of {@code max} at most. */
    private void append(Item at, ItemStack kind, int count, int max) {
        int rest = count;
        while (rest > 0) {
            int part = Math.min(rest, max);
            Item extra = at.getWorld().createEntity(at.getLocation(), Item.class);
            extra.setItemStack(kind.asQuantity(part));
            extra.setPickupDelay(PICKUP_DELAY);
            items.add(extra);
            rest -= part;
        }
    }

    @Override
    public Given give(int index) {
        Item item = items.get(index);
        ItemStack stack = item.getItemStack();
        int amount = stack.getAmount();
        if (item.isValid() || stack.isEmpty()) {
            return new Given(0, amount, false);
        }
        Map<Integer, ItemStack> leftover = inventory.addItem(stack.clone());
        if (leftover.isEmpty()) {
            items.remove(index);
            return new Given(amount, 0, true);
        }
        ItemStack rest = leftover.values().iterator().next();
        item.setItemStack(rest);
        return new Given(amount - rest.getAmount(), rest.getAmount(), false);
    }
}
