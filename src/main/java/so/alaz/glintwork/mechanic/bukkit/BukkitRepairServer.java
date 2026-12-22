package so.alaz.glintwork.mechanic.bukkit;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.function.Predicate;
import java.util.function.Supplier;
import org.bukkit.GameMode;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.engine.Held;
import so.alaz.glintwork.engine.bukkit.EquipmentReader;
import so.alaz.glintwork.mechanic.RepairServer;

/**
 * The view of the repair types of a Paper or Folia server. It reads the item in a slot through the player's
 * inventory, which gives the stack the slot holds, and writes its damage on that stack in place. Every method runs on
 * the thread that owns the player.
 */
public final class BukkitRepairServer implements RepairServer {

    private final Predicate<Entity> owned;
    private final Registries registries;

    /**
     * @param owned whether the current thread owns an entity, as the server answers
     * @param equipment gives the reader of the enchantments on an item; asked at each read, so it may be made after
     *     this server
     */
    public BukkitRepairServer(Predicate<Entity> owned, Supplier<EquipmentReader> equipment) {
        this(owned, new ServerRegistries(equipment));
    }

    /**
     * @param owned whether the current thread owns an entity
     * @param registries what the server's registries decide
     */
    BukkitRepairServer(Predicate<Entity> owned, Registries registries) {
        this.owned = owned;
        this.registries = registries;
    }

    @Override
    public boolean repairs(LivingEntity actor) {
        if (!(actor instanceof Player player) || !owned.test(player) || !player.isConnected() || player.isDead()) {
            return false;
        }
        GameMode mode = player.getGameMode();
        return mode == GameMode.SURVIVAL || mode == GameMode.ADVENTURE;
    }

    @Override
    public int wear(LivingEntity actor, Slot slot, String id) {
        ItemStack stack = carrier(actor, slot, id);
        if (stack == null) {
            return -1;
        }
        return registries.repairable(stack) ? Math.max(0, registries.lost(stack)) : 0;
    }

    /**
     * {@inheritDoc} It reads the slot again after the write and gives back nothing when the slot does not show the
     * new damage, as when the server handed out a copy of the stack.
     */
    @Override
    public int repair(LivingEntity actor, Slot slot, String id, int points) {
        ItemStack stack = carrier(actor, slot, id);
        if (stack == null || !registries.repairable(stack)) {
            return 0;
        }
        int lost = registries.lost(stack);
        int restored = Math.min(lost, points);
        if (restored <= 0) {
            return 0;
        }
        registries.write(stack, lost - restored);
        ItemStack after = item(actor, slot);
        return after != null && registries.lost(after) == lost - restored ? restored : 0;
    }

    /** The item {@code actor} has in {@code slot} when the active enchantment {@code id} counts on it there. */
    private @Nullable ItemStack carrier(LivingEntity actor, Slot slot, String id) {
        ItemStack stack = item(actor, slot);
        return stack != null && registries.carries(stack, slot, id) ? stack : null;
    }

    /** The item {@code actor} has in {@code slot}, or {@code null} for an empty slot or an entity that is no player. */
    private static @Nullable ItemStack item(LivingEntity actor, Slot slot) {
        if (!(actor instanceof Player player)) {
            return null;
        }
        ItemStack stack = player.getInventory().getItem(EquipmentReader.bukkit(slot));
        return stack == null || stack.isEmpty() ? null : stack;
    }

    /** What the server's registries decide, which a test without a server cannot load. */
    interface Registries {

        /** Whether the active enchantment {@code id} is on {@code stack} and counts in {@code slot}. */
        boolean carries(ItemStack stack, Slot slot, String id);

        /** Whether {@code stack} can regain durability: it has durability and is not unbreakable. */
        boolean repairable(ItemStack stack);

        /** The durability {@code stack} has lost. */
        int lost(ItemStack stack);

        /** Sets the durability {@code stack} has lost to {@code lost}, on the stack itself. */
        void write(ItemStack stack, int lost);
    }

    /** The registries of the running server. */
    private static final class ServerRegistries implements Registries {

        private final Supplier<EquipmentReader> equipment;

        ServerRegistries(Supplier<EquipmentReader> equipment) {
            this.equipment = equipment;
        }

        @Override
        public boolean carries(ItemStack stack, Slot slot, String id) {
            Held held = equipment.get().held(stack, slot);
            return held != null && held.enchants().stream().anyMatch(stored -> stored.active()
                && stored.id().equals(id));
        }

        @Override
        public boolean repairable(ItemStack stack) {
            return stack.hasData(DataComponentTypes.MAX_DAMAGE) && !stack.hasData(DataComponentTypes.UNBREAKABLE);
        }

        @Override
        public int lost(ItemStack stack) {
            return stack.getDataOrDefault(DataComponentTypes.DAMAGE, 0);
        }

        /** {@inheritDoc} No damage resets the component to its default, so a whole item equals a new one. */
        @Override
        public void write(ItemStack stack, int lost) {
            if (lost == 0) {
                stack.resetData(DataComponentTypes.DAMAGE);
            } else {
                stack.setData(DataComponentTypes.DAMAGE, lost);
            }
        }
    }
}
