package so.alaz.glintwork.hook;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.InventoryFit;

/** The inventory and the cursor of a player on the server. */
public final class BukkitSlots implements Slots<ItemStack> {

    private final Player player;

    /** @param player the player whose inventory is read and written */
    public BukkitSlots(Player player) {
        this.player = player;
    }

    private record Mark(@Nullable ItemStack[] contents, ItemStack cursor) {
    }

    @Override
    public boolean connected() {
        return player.isConnected();
    }

    @Override
    public @Nullable ItemStack get(int slot) {
        ItemStack held = slot == CURSOR ? player.getItemOnCursor() : player.getInventory().getItem(slot);
        return held == null || held.isEmpty() ? null : held;
    }

    @Override
    public void set(int slot, @Nullable ItemStack item) {
        if (slot == CURSOR) {
            player.setItemOnCursor(item);
        } else {
            player.getInventory().setItem(slot, item);
        }
    }

    @Override
    public boolean same(@Nullable ItemStack held, ItemStack expected) {
        return held != null && held.equals(expected);
    }

    @Override
    public int amount(ItemStack item) {
        return item.getAmount();
    }

    @Override
    public @Nullable ItemStack less(ItemStack item, int amount) {
        if (item.getAmount() <= amount) {
            return null;
        }
        ItemStack left = item.clone();
        left.setAmount(item.getAmount() - amount);
        return left;
    }

    @Override
    public boolean fits(Map<Integer, Optional<ItemStack>> writes, List<ItemStack> gives) {
        PlayerInventory inventory = player.getInventory();
        @Nullable ItemStack[] storage = copy(inventory.getStorageContents());
        writes.forEach((slot, item) -> {
            if (slot >= 0 && slot < storage.length) {
                storage[slot] = item.map(ItemStack::clone).orElse(null);
            }
        });
        return InventoryFit.fits(storage, inventory.getMaxStackSize(), gives);
    }

    @Override
    public void add(List<ItemStack> gives) {
        ItemStack[] copies = gives.stream().map(ItemStack::clone).toArray(ItemStack[]::new);
        if (!player.getInventory().addItem(copies).isEmpty()) {
            throw new IllegalStateException("the inventory of " + player.getName() + " is full");
        }
    }

    @Override
    public Object mark() {
        return new Mark(copy(player.getInventory().getContents()), player.getItemOnCursor().clone());
    }

    @Override
    public void restore(Object mark) {
        Mark held = (Mark) mark;
        player.getInventory().setContents(copy(held.contents()));
        player.setItemOnCursor(held.cursor().clone());
    }

    @Override
    public String describe(ItemStack item) {
        return item.getAmount() + "x " + item.getType().getKey().getKey();
    }

    private static @Nullable ItemStack[] copy(@Nullable ItemStack[] stacks) {
        @Nullable ItemStack[] copies = new ItemStack[stacks.length];
        for (int index = 0; index < stacks.length; index++) {
            copies[index] = stacks[index] == null ? null : stacks[index].clone();
        }
        return copies;
    }
}
