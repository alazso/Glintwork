package so.alaz.glintwork.item;

import io.papermc.paper.event.entity.EntityCompostItemEvent;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockCookEvent;
import org.bukkit.event.enchantment.EnchantItemEvent;
import org.bukkit.event.enchantment.PrepareItemEnchantEvent;
import org.bukkit.event.inventory.BrewEvent;
import org.bukkit.event.inventory.BrewingStandFuelEvent;
import org.bukkit.event.inventory.FurnaceBurnEvent;
import org.bukkit.event.inventory.InventoryAction;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.event.inventory.PrepareAnvilEvent;
import org.bukkit.event.inventory.PrepareGrindstoneEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.EnchantSettings;

/**
 * Keeps tokens from being used up by the anvil, the grindstone, the enchanting table, villager trades, the
 * cartography table, the loom, the stonecutter, the brewing stand, furnaces, campfires and the composter, and
 * applies the grindstone rule for enchanted items. Crafting, the crafter and smithing are guarded by the recipe
 * guard, a composter fed by a hopper by {@link TokenFeedListener}, and the use of a token as a plain item by
 * {@link TokenUseListener}.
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

    /**
     * Whether a station gives no result because a slot other than its result slot holds a token.
     *
     * @param slots the station's slots in order
     * @param result the index of the result slot
     */
    public static <T> boolean refuses(Predicate<@Nullable T> token, List<? extends @Nullable T> slots, int result) {
        for (int slot = 0; slot < slots.size(); slot++) {
            if (slot != result && token.test(slots.get(slot))) {
                return true;
            }
        }
        return false;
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

    /** Offers nothing at an enchanting table with a token in either slot. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onOffer(PrepareItemEnchantEvent event) {
        if (token.test(event.getItem()) || token.test(payment(event.getInventory()))) {
            event.setCancelled(true);
        }
    }

    /** Refuses to enchant at an enchanting table with a token in either slot. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEnchant(EnchantItemEvent event) {
        if (token.test(event.getItem()) || token.test(payment(event.getInventory()))) {
            event.setCancelled(true);
        }
    }

    /**
     * Refuses to take the result of a trade, an anvil, a grindstone, a cartography table, a loom or a stonecutter
     * whose input holds a token, by a click on the result slot or by a double click anywhere in the view that
     * collects to the cursor.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onResult(InventoryClickEvent event) {
        Inventory top = event.getView().getTopInventory();
        int result = resultSlot(top.getType());
        if (refusesClick(token, Arrays.asList(top.getContents()), result, event.getRawSlot(), event.getAction())) {
            event.setCancelled(true);
        }
    }

    /**
     * Whether a click in the view of a station is refused because it can take the result while a slot other than
     * the result slot holds a token.
     *
     * @param slots the slots of the station in order
     * @param result the index of the result slot, or -1 for a station not guarded on the click
     * @param raw the raw slot of the click
     */
    public static <T> boolean refusesClick(Predicate<@Nullable T> token, List<? extends @Nullable T> slots,
                                           int result, int raw, InventoryAction action) {
        return result >= 0 && reachesResult(raw, action, result) && refuses(token, slots, result);
    }

    /**
     * Whether a click on the raw slot {@code slot} can take the item in the result slot {@code result}. A double
     * click that collects to the cursor can take it from any slot of the view: the anvil, the grindstone and the
     * loom let it.
     */
    public static boolean reachesResult(int slot, InventoryAction action, int result) {
        return slot == result || action == InventoryAction.COLLECT_TO_CURSOR;
    }

    /** Stops a brewing stand with a token in any slot from brewing. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBrew(BrewEvent event) {
        if (refuses(token, Arrays.asList(event.getContents().getContents()), -1)) {
            event.setCancelled(true);
        }
    }

    /** Stops a beacon from taking a token as its payment. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBeacon(io.papermc.paper.event.player.PlayerChangeBeaconEffectEvent event) {
        Inventory open = event.getPlayer().getOpenInventory().getTopInventory();
        if (open.getType() == InventoryType.BEACON && token.test(open.getItem(0))) {
            event.setCancelled(true);
        }
    }

    /**
     * Gives back the fuel charge a brewing stand takes when it starts a brew that {@link #onBrew} will cancel.
     * The start itself cannot be cancelled.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onBrewingStart(org.bukkit.event.block.BrewingStartEvent event) {
        if (event.getBlock().getState(false) instanceof org.bukkit.block.BrewingStand stand
            && refuses(token, Arrays.asList(stand.getInventory().getContents()), -1)) {
            stand.setFuelLevel(stand.getFuelLevel() + 1);
        }
    }

    /** Refuses a token as brewing stand fuel. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBrewingFuel(BrewingStandFuelEvent event) {
        if (token.test(event.getFuel())) {
            event.setCancelled(true);
        }
    }

    /**
     * Burns nothing when the fuel is a token or a token waits to be smelted. The event is not cancelled, so the
     * furnace still updates its lit state.
     */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBurn(FurnaceBurnEvent event) {
        if (token.test(event.getFuel()) || event.getBlock().getState(false) instanceof org.bukkit.block.Furnace furnace
            && token.test(furnace.getInventory().getSmelting())) {
            event.setBurnTime(0);
            event.setBurning(false);
        }
    }

    /** Refuses to cook a token in a furnace, a blast furnace, a smoker or a campfire. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCook(BlockCookEvent event) {
        if (token.test(event.getSource())) {
            event.setCancelled(true);
        }
    }

    /** Refuses a token that a player or a mob puts into a composter. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onCompost(EntityCompostItemEvent event) {
        if (token.test(event.getItem())) {
            event.setCancelled(true);
        }
    }

    /** The index of the result slot of a station guarded on the click that takes its result, or -1 for any other. */
    private static int resultSlot(InventoryType type) {
        return switch (type) {
            case MERCHANT, ANVIL, GRINDSTONE, CARTOGRAPHY -> 2;
            case STONECUTTER -> 1;
            case LOOM -> 3;
            default -> -1;
        };
    }

    /** The item in the lapis slot of an enchanting table. */
    private static @Nullable ItemStack payment(Inventory table) {
        return table.getItem(1);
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
