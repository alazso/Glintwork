package so.alaz.glintwork.mechanic.bukkit;

import io.papermc.paper.datacomponent.DataComponentTypes;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.inventory.InventoryType;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.definition.ServerMaterials;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.engine.bukkit.EquipmentReader;
import so.alaz.glintwork.hook.XpBars;
import so.alaz.glintwork.mechanic.PvpServer;

/**
 * The view of the effects on the player a hit struck of a Paper or Folia server. Every method runs on the thread that
 * owns the entities it is given, except {@link #owned}.
 */
public final class BukkitPvpServer implements PvpServer {

    /** The metadata key plugins such as Citizens set on a player that stands for a non-player character. */
    static final String NPC = "NPC";

    private final Predicate<Entity> owned;
    private final Registries registries;

    /** @param owned whether the current thread owns an entity, as the server answers */
    public BukkitPvpServer(Predicate<Entity> owned) {
        this(owned, new ServerRegistries());
    }

    /**
     * @param owned whether the current thread owns an entity
     * @param registries what the server's registries decide
     */
    BukkitPvpServer(Predicate<Entity> owned, Registries registries) {
        this.owned = owned;
        this.registries = registries;
    }

    @Override
    public boolean owned(LivingEntity entity) {
        return owned.test(entity);
    }

    /**
     * {@inheritDoc} An armor stand, a mannequin and every mob are no player. The open screen of a player with no
     * container open is its own inventory, whose top part is the crafting grid.
     */
    @Override
    public Person person(LivingEntity entity) {
        if (!(entity instanceof Player player)) {
            return Person.NONE;
        }
        InventoryView view = player.getOpenInventory();
        boolean own = registries.own(view);
        boolean carrying = !player.getItemOnCursor().isEmpty() || own && !view.getTopInventory().isEmpty();
        return new Person(true, player.hasMetadata(NPC), player.getGameMode(), !own, carrying);
    }

    @Override
    @SuppressWarnings("deprecation")
    public boolean shieldBlocked(Event event) {
        // A negative BLOCKING modifier is the damage a shield blocks.
        return event instanceof EntityDamageEvent hit
            && hit.getDamage(EntityDamageEvent.DamageModifier.BLOCKING) < 0;
    }

    @Override
    public boolean lethal(Event event, LivingEntity victim) {
        return event instanceof EntityDamageEvent hit && hit.getFinalDamage() >= victim.getHealth();
    }

    /** {@inheritDoc} An entity that is no player wears nothing and holds nothing. */
    @Override
    public Snapshot snapshot(LivingEntity player) {
        Map<Slot, ItemStack> armor = new EnumMap<>(Slot.class);
        List<@Nullable ItemStack> hotbar = new ArrayList<>(Collections.nCopies(HOTBAR, null));
        if (player instanceof Player found) {
            PlayerInventory inventory = found.getInventory();
            for (Slot slot : ARMOR) {
                ItemStack worn = inventory.getItem(EquipmentReader.bukkit(slot));
                if (!empty(worn)) {
                    armor.put(slot, worn.clone());
                }
            }
            for (int slot = 0; slot < HOTBAR; slot++) {
                hotbar.set(slot, copyOf(inventory.getItem(slot)));
            }
        }
        return new Copy(Collections.unmodifiableMap(armor), Collections.unmodifiableList(hotbar));
    }

    /** {@inheritDoc} An entity that is no player wears nothing. */
    @Override
    public List<Piece> pieces(LivingEntity player) {
        if (!(player instanceof Player found)) {
            return List.of();
        }
        PlayerInventory inventory = found.getInventory();
        boolean gliding = found.isGliding();
        List<Piece> pieces = new ArrayList<>();
        for (Slot slot : ARMOR) {
            ItemStack worn = inventory.getItem(EquipmentReader.bukkit(slot));
            if (!empty(worn)) {
                pieces.add(new Piece(slot, ServerMaterials.id(worn.getType()), registries.bound(worn),
                    gliding && registries.glider(worn), registries.wears(worn)));
            }
        }
        return pieces;
    }

    /** {@inheritDoc} An entity that is no player has no empty slot. */
    @Override
    public Storage storage(LivingEntity player) {
        if (!(player instanceof Player found)) {
            return new Storage(Collections.nCopies(STORAGE, false), 0);
        }
        PlayerInventory inventory = found.getInventory();
        List<Boolean> empty = new ArrayList<>();
        for (int slot = 0; slot < STORAGE; slot++) {
            empty.add(empty(inventory.getItem(slot)));
        }
        return new Storage(empty, inventory.getHeldItemSlot());
    }

    /**
     * {@inheritDoc} It clears the armor slot before it fills slot {@code to}, so the piece is never in both. The
     * server writes slot {@code to} before it tells the client, which can throw, so when the second write throws, the
     * piece goes back into the armor slot only when slot {@code to} does not hold it, and the failure is thrown on.
     */
    @Override
    public boolean move(LivingEntity player, Slot from, int to, Snapshot before) {
        if (!(player instanceof Player found) || !(before instanceof Copy copy) || to < 0 || to >= STORAGE) {
            return false;
        }
        PlayerInventory inventory = found.getInventory();
        EquipmentSlot slot = EquipmentReader.bukkit(from);
        ItemStack worn = inventory.getItem(slot);
        ItemStack was = copy.armor().get(from);
        if (empty(worn) || was == null || !worn.equals(was) || !empty(inventory.getItem(to))) {
            return false;
        }
        ItemStack piece = worn.clone();
        inventory.setItem(slot, null);
        try {
            inventory.setItem(to, piece);
        } catch (RuntimeException failure) {
            if (!piece.equals(inventory.getItem(to))) {
                inventory.setItem(slot, piece);
            }
            throw failure;
        }
        return true;
    }

    /**
     * {@inheritDoc} A use of the main hand stops before the first write, so a bow drawn from a slot whose item moves
     * shoots no arrow; a use of the off hand goes on. Stopping the use fires a game event a plugin may answer by
     * changing the hotbar, so the hotbar is compared with the copy again after it. Each slot takes a copy of the item,
     * so no stack is in two slots.
     */
    @Override
    public boolean shuffle(LivingEntity player, int[] from, Snapshot before) {
        if (!(player instanceof Player found) || !(before instanceof Copy copy) || !order(from)) {
            return false;
        }
        PlayerInventory inventory = found.getInventory();
        if (!unchanged(inventory, copy)) {
            return false;
        }
        if (found.hasActiveItem() && found.getActiveItemHand() == EquipmentSlot.HAND) {
            found.clearActiveItem();
            if (!unchanged(inventory, copy)) {
                return false;
            }
        }
        try {
            for (int slot = 0; slot < HOTBAR; slot++) {
                inventory.setItem(slot, copyOf(copy.hotbar().get(from[slot])));
            }
        } catch (RuntimeException failure) {
            for (int slot = 0; slot < HOTBAR; slot++) {
                inventory.setItem(slot, copyOf(copy.hotbar().get(slot)));
            }
            throw failure;
        }
        return true;
    }

    /**
     * {@inheritDoc} It wears the piece through the server's own wear, so the game mode, Unbreaking and the events of
     * a damaged and a broken item apply. An entity that is no player wears nothing, so its piece counts as changed.
     */
    @Override
    public Wear wear(LivingEntity player, Slot slot, int amount, Snapshot before) {
        if (!(player instanceof Player found) || !(before instanceof Copy copy)) {
            return Wear.CHANGED;
        }
        PlayerInventory inventory = found.getInventory();
        EquipmentSlot equipment = EquipmentReader.bukkit(slot);
        ItemStack worn = inventory.getItem(equipment);
        ItemStack was = copy.armor().get(slot);
        if (empty(worn) || was == null || !worn.equals(was)) {
            return Wear.CHANGED;
        }
        int lost = registries.lost(worn);
        found.damageItemStack(equipment, amount);
        ItemStack after = inventory.getItem(equipment);
        if (empty(after)) {
            return Wear.BROKE;
        }
        return registries.lost(after) > lost ? Wear.WORN : Wear.SPARED;
    }

    /** {@inheritDoc} An entity that is no player has no bar. */
    @Override
    public @Nullable XpBars.Bar xp(LivingEntity player) {
        return player instanceof Player found ? new XpBars.Bar(found.getLevel(), found.getExp()) : null;
    }

    /** {@inheritDoc} It sets the level and the bar, never through {@code giveExp}. */
    @Override
    public boolean xp(LivingEntity player, XpBars.Bar before, XpBars.Bar after) {
        if (!(player instanceof Player found) || !before.equals(new XpBars.Bar(found.getLevel(), found.getExp()))) {
            return false;
        }
        found.setLevel(after.level());
        found.setExp(after.progress());
        return true;
    }

    /** Whether {@code from} names each hotbar slot once. */
    private static boolean order(int[] from) {
        if (from.length != HOTBAR) {
            return false;
        }
        boolean[] named = new boolean[HOTBAR];
        for (int slot : from) {
            if (slot < 0 || slot >= HOTBAR || named[slot]) {
                return false;
            }
            named[slot] = true;
        }
        return true;
    }

    /** Whether each hotbar slot of {@code inventory} still holds what {@code copy} copied. */
    private static boolean unchanged(PlayerInventory inventory, Copy copy) {
        for (int slot = 0; slot < HOTBAR; slot++) {
            ItemStack held = inventory.getItem(slot);
            ItemStack was = copy.hotbar().get(slot);
            if (empty(held) ? was != null : !held.equals(was)) {
                return false;
            }
        }
        return true;
    }

    private static boolean empty(@Nullable ItemStack stack) {
        return stack == null || stack.isEmpty();
    }

    /** A copy of {@code stack}, {@code null} for an empty slot. */
    private static @Nullable ItemStack copyOf(@Nullable ItemStack stack) {
        return empty(stack) ? null : stack.clone();
    }

    /**
     * What a player's armor and hotbar slots held when the copy was taken.
     *
     * @param armor a copy of each item worn, by armor slot; an empty slot is left out
     * @param hotbar a copy of the item in each hotbar slot, {@code null} for an empty one
     */
    private record Copy(Map<Slot, ItemStack> armor, List<@Nullable ItemStack> hotbar) implements Snapshot {
    }

    /** What the server's registries decide, which a test without a server cannot load. */
    interface Registries {

        /**
         * Whether {@code view} is the screen of a player's own inventory: the crafting inventory, or the creative
         * inventory in creative mode.
         */
        boolean own(InventoryView view);

        /** Whether {@code stack} carries Curse of Binding. */
        boolean bound(ItemStack stack);

        /** Whether a player may glide with {@code stack} worn, as with an elytra. */
        boolean glider(ItemStack stack);

        /** Whether wear takes durability from {@code stack}: it has durability and is not unbreakable. */
        boolean wears(ItemStack stack);

        /** The durability {@code stack} has lost. */
        int lost(ItemStack stack);
    }

    /** The registries of the running server. */
    private static final class ServerRegistries implements Registries {

        @Override
        public boolean own(InventoryView view) {
            InventoryType type = view.getType();
            return type == InventoryType.CRAFTING || type == InventoryType.CREATIVE;
        }

        @Override
        public boolean bound(ItemStack stack) {
            return stack.containsEnchantment(Enchantment.BINDING_CURSE);
        }

        @Override
        public boolean glider(ItemStack stack) {
            return stack.hasData(DataComponentTypes.GLIDER);
        }

        @Override
        public boolean wears(ItemStack stack) {
            return stack.hasData(DataComponentTypes.MAX_DAMAGE) && !stack.hasData(DataComponentTypes.UNBREAKABLE);
        }

        @Override
        public int lost(ItemStack stack) {
            return stack.getDataOrDefault(DataComponentTypes.DAMAGE, 0);
        }
    }
}
