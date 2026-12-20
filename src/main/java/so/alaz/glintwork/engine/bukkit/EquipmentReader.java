package so.alaz.glintwork.engine.bukkit;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.engine.Held;
import so.alaz.glintwork.item.ItemAccess;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.StoredEnchant;

/**
 * Reads the enchantments an entity wears and holds. An enchantment counts in the slots its definition lists, or
 * in the slot its item is made for when the definition lists none: a helmet on the head, a sword in the main
 * hand, a shield in the off hand. Call it on the thread that owns the entity.
 */
public final class EquipmentReader {

    private final ItemAccess items;
    private final Supplier<EnchantmentRegistry> registry;
    private final BooleanSupplier mobs;

    /**
     * @param items reads item state
     * @param registry gives the enchantments in effect
     * @param mobs whether entities other than players use enchantments
     */
    public EquipmentReader(ItemAccess items, Supplier<EnchantmentRegistry> registry, BooleanSupplier mobs) {
        this.items = items;
        this.registry = registry;
        this.mobs = mobs;
    }

    /** The enchantments of every item of {@code entity} that sits in a slot it counts in. */
    public List<Held> held(LivingEntity entity) {
        EntityEquipment equipment = entity.getEquipment();
        if (equipment == null || (!(entity instanceof Player) && !mobs.getAsBoolean())) {
            return List.of();
        }
        List<Held> held = new ArrayList<>();
        for (Slot slot : Slot.values()) {
            Held one = held(equipment.getItem(bukkit(slot)), slot);
            if (one != null) {
                held.add(one);
            }
        }
        return held;
    }

    /** The enchantments of {@code item} that count in {@code slot}, or {@code null} when there are none. */
    public @Nullable Held held(@Nullable ItemStack item, Slot slot) {
        if (item == null || item.isEmpty()) {
            return null;
        }
        ItemState state = items.view(item).state();
        if (state.enchants().isEmpty()) {
            return null;
        }
        Slot natural = natural(item);
        List<StoredEnchant> counted = new ArrayList<>();
        for (StoredEnchant stored : StoredEnchant.of(state, registry.get())) {
            EnchantmentDefinition definition = stored.definition();
            if (definition != null
                && (definition.slots().isEmpty() ? slot == natural : definition.slots().contains(slot))) {
                counted.add(stored);
            }
        }
        return counted.isEmpty() ? null : new Held(slot, counted);
    }

    /** The enchantments of {@code item} wherever it is, for an item that is not worn. */
    public List<StoredEnchant> stored(@Nullable ItemStack item) {
        return StoredEnchant.of(items.view(item).state(), registry.get());
    }

    /**
     * The enchantments a projectile {@code shooter} launched with {@code launcher} carries: those of the launcher for
     * a player, and for any other entity only while entities other than players use enchantments; otherwise none.
     */
    public List<StoredEnchant> shot(LivingEntity shooter, @Nullable ItemStack launcher) {
        return shooter instanceof Player || mobs.getAsBoolean() ? stored(launcher) : List.of();
    }

    /**
     * Whether {@link #shot} leaves off enchantments {@code launcher} holds: {@code shooter} is not a player and
     * entities other than players do not use enchantments. Reads the launcher only in that case.
     */
    public boolean withheld(LivingEntity shooter, @Nullable ItemStack launcher) {
        return !(shooter instanceof Player) && !mobs.getAsBoolean() && !stored(launcher).isEmpty();
    }

    /** The server's name for {@code slot}. */
    public static EquipmentSlot bukkit(Slot slot) {
        return switch (slot) {
            case HEAD -> EquipmentSlot.HEAD;
            case CHEST -> EquipmentSlot.CHEST;
            case LEGS -> EquipmentSlot.LEGS;
            case FEET -> EquipmentSlot.FEET;
            case MAIN_HAND -> EquipmentSlot.HAND;
            case OFF_HAND -> EquipmentSlot.OFF_HAND;
        };
    }

    /** The slot for the server's {@code slot}, or {@code null} for a slot players do not have. */
    public static @Nullable Slot slot(EquipmentSlot slot) {
        return switch (slot) {
            case HEAD -> Slot.HEAD;
            case CHEST -> Slot.CHEST;
            case LEGS -> Slot.LEGS;
            case FEET -> Slot.FEET;
            case HAND -> Slot.MAIN_HAND;
            case OFF_HAND -> Slot.OFF_HAND;
            default -> null;
        };
    }

    /** The slot the item type of {@code item} is worn or held in by itself, or {@code null} when it has none. */
    public static @Nullable Slot natural(ItemStack item) {
        return slot(item.getType().getEquipmentSlot());
    }
}
