package so.alaz.glintwork.item;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.ProtectionCrystalSettings;

/**
 * Keeps the items a protection crystal protects when their player dies: each protected drop moves from
 * {@link PlayerDeathEvent#getDrops} to {@link PlayerDeathEvent#getItemsToKeep}, so the server leaves it in the
 * inventory of the player and gives it back on respawn. Nothing is held by this listener, and the kept item is
 * saved with the player. Items inside a container item, such as a shulker box, are not looked at.
 *
 * <p>The drops move at {@link EventPriority#HIGH}: a plugin that collects drops into a grave at
 * {@link EventPriority#HIGHEST} or later sees the drops without the protected items and the kept list with them.
 * With keepInventory in effect at that point, nothing moves. At {@link EventPriority#MONITOR}, once the death
 * stands and keepInventory is off, with lose-protection-on-death each protected kept item loses its protection,
 * and a protected item on the cursor or in the crafting grid of the player or of an open crafting table is taken
 * out of its place: it is kept too while the storage slots the death leaves free have room for it, and otherwise
 * it moves to the drops with its protection. A death another plugin cancels, or for which a plugin turns
 * keepInventory on at any priority, uses up no protection. Does nothing on standby.
 *
 * <p>The event runs on the thread of the player, which owns the items.
 */
public final class ProtectionCrystalDeathListener implements Listener {

    private final ProtectionCrystalItems crystals;
    private final Supplier<ProtectionCrystalSettings> settings;
    private final BooleanSupplier standby;

    /**
     * @param crystals reads and clears the protection of an item
     * @param settings gives the protection crystal settings in effect
     * @param standby whether Glintwork stands by
     */
    public ProtectionCrystalDeathListener(ProtectionCrystalItems crystals, Supplier<ProtectionCrystalSettings> settings,
                                          BooleanSupplier standby) {
        this.crystals = Objects.requireNonNull(crystals, "crystals");
        this.settings = Objects.requireNonNull(settings, "settings");
        this.standby = Objects.requireNonNull(standby, "standby");
    }

    /**
     * Moves the protected drops of the player to the items the server keeps, as
     * {@link ProtectionCrystalDeath#keep} does. No protection changes.
     */
    @EventHandler(priority = EventPriority.HIGH, ignoreCancelled = true)
    public void onDeath(PlayerDeathEvent event) {
        if (standby.getAsBoolean()) {
            return;
        }
        ProtectionCrystalDeath.keep(event.getDrops(), event.getItemsToKeep(), event.getKeepInventory(),
            crystals::kept);
    }

    /**
     * Settles a death that stands, as {@link ProtectionCrystalDeath#settle} does, with the item on the cursor and
     * the crafting grid items as the items that are no drops and the room {@link ProtectionCrystalDeath#room} gives
     * for the inventory. A protected item past that room moves to the drops.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeathFinal(PlayerDeathEvent event) {
        if (standby.getAsBoolean()) {
            return;
        }
        Player player = event.getPlayer();
        Inventory top = player.getOpenInventory().getTopInventory();
        @Nullable ItemStack[] grid = top instanceof CraftingInventory crafting
            && (crafting.getType() == InventoryType.CRAFTING || crafting.getType() == InventoryType.WORKBENCH)
            ? crafting.getMatrix() : new ItemStack[0];
        List<@Nullable ItemStack> loose = new ArrayList<>(grid.length + 1);
        loose.add(player.getItemOnCursor());
        loose.addAll(Arrays.asList(grid));
        // The drops, and so the kept entries moved from them, are mirrors of the stacks in the inventory slots.
        // clear edits a kept entry in place, so the cleared item still equals its slot and stays in it.
        ProtectionCrystalDeath.Settled settled = ProtectionCrystalDeath.settle(event.getItemsToKeep(), loose,
            () -> room(player.getInventory(), event.getItemsToKeep()), event.getKeepInventory(), settings.get(),
            crystals::kept, crystals::clear);
        boolean gridChanged = false;
        for (int index : settled.dropped()) {
            event.getDrops().add(Objects.requireNonNull(loose.get(index)));
        }
        for (List<Integer> indices : List.of(settled.kept(), settled.dropped())) {
            for (int index : indices) {
                if (index == 0) {
                    player.setItemOnCursor(null);
                } else {
                    grid[index - 1] = null;
                    gridChanged = true;
                }
            }
        }
        if (gridChanged && top instanceof CraftingInventory crafting) {
            crafting.setMatrix(grid);
        }
    }

    private static int room(PlayerInventory inventory, List<ItemStack> kept) {
        List<@Nullable ItemStack> equipment = new ArrayList<>(Arrays.asList(inventory.getArmorContents()));
        equipment.add(inventory.getItemInOffHand());
        return ProtectionCrystalDeath.room(staying(Arrays.asList(inventory.getStorageContents())), staying(equipment),
            kept);
    }

    /** The items with {@code null} for each slot the server empties on death whatever is kept. */
    private static List<@Nullable ItemStack> staying(List<? extends @Nullable ItemStack> items) {
        List<@Nullable ItemStack> staying = new ArrayList<>(items.size());
        for (@Nullable ItemStack item : items) {
            staying.add(item == null || item.isEmpty() || item.containsEnchantment(Enchantment.VANISHING_CURSE)
                ? null : item);
        }
        return staying;
    }
}
