package so.alaz.glintwork.item;

import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.enchantment.PrepareItemEnchantEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.EnchantSettings;

/**
 * Keeps tokens out of the anvil, the grindstone, the enchanting table and villager trades, and applies the
 * grindstone rule for enchanted items. Crafting, the crafter and smithing are guarded by the recipe guard.
 */
public final class StationListener implements Listener {

    private final Predicate<@Nullable ItemStack> token;
    private final ItemAccess items;
    private final Supplier<EnchantSettings> settings;

    /**
     * @param token whether an item is a book or another token that no station may use up
     * @param items reads and changes the state on an item
     * @param settings gives the settings in effect
     */
    public StationListener(Predicate<@Nullable ItemStack> token, ItemAccess items,
                           Supplier<EnchantSettings> settings) {
        this.token = Objects.requireNonNull(token, "token");
        this.items = Objects.requireNonNull(items, "items");
        this.settings = Objects.requireNonNull(settings, "settings");
    }

    /** Whether a station whose two input slots hold these items gives no result. */
    public static <T> boolean refuses(Predicate<@Nullable T> token, @Nullable T first, @Nullable T second) {
        return token.test(first) || token.test(second);
    }

    /** The state a grindstone leaves on an item: its enchantments gone, the rest kept. */
    public static ItemState ground(ItemState state) {
        return new ItemState(Map.of(), state.slots(), state.whiteScroll(), state.crystal());
    }

    /** Gives an anvil with a token in it no result. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onAnvil(PrepareAnvilEvent event) {
        if (refuses(token, event.getInventory().getFirstItem(), event.getInventory().getSecondItem())) {
            event.setResult(null);
        }
    }

    /** Gives a grindstone with a token in it no result, and removes enchantments from the result when configured. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onGrindstone(PrepareGrindstoneEvent event) {
        ItemStack upper = event.getInventory().getUpperItem();
        ItemStack lower = event.getInventory().getLowerItem();
        if (refuses(token, upper, lower)) {
            event.setResult(null);
            return;
        }
        if (!settings.get().grindstoneRemoves()) {
            return;
        }
        ItemStack result = event.getResult();
        if (result == null || result.isEmpty()) {
            ItemStack only = single(upper, lower);
            if (only == null || items.view(only).state().enchants().isEmpty()) {
                return;
            }
            result = only.clone();
        } else {
            result = result.clone();
        }
        if (items.edit(result, StationListener::ground) == ItemAccess.Edit.CHANGED) {
            event.setResult(result);
        }
    }

    /** Offers a token nothing at the enchanting table. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onOffer(PrepareItemEnchantEvent event) {
        if (token.test(event.getItem())) {
            event.setCancelled(true);
        }
    }

    /** Refuses to enchant a token at the enchanting table. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent event) {
        if (token.test(event.getItem())) {
            event.setCancelled(true);
        }
    }

    /** Refuses to take the result of a trade, an anvil or a grindstone whose input holds a token. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onResult(InventoryClickEvent event) {
        if (event.getSlotType() != InventoryType.SlotType.RESULT) {
            return;
        }
        Inventory top = event.getView().getTopInventory();
        InventoryType type = top.getType();
        if (type != InventoryType.MERCHANT && type != InventoryType.ANVIL && type != InventoryType.GRINDSTONE) {
            return;
        }
        if (refuses(token, top.getItem(0), top.getItem(1))) {
            event.setCancelled(true);
        }
    }

    private static @Nullable ItemStack single(@Nullable ItemStack upper, @Nullable ItemStack lower) {
        boolean noUpper = upper == null || upper.isEmpty();
        boolean noLower = lower == null || lower.isEmpty();
        if (noUpper == noLower) {
            return null;
        }
        return noUpper ? lower : upper;
    }
}
