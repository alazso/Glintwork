package so.alaz.glintwork.mechanic;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.io.InputStream;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.logging.Logger;
import java.util.random.RandomGenerator;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Boat;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import so.alaz.glintwork.definition.Catalog;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.definition.Vocabulary;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInConditions;
import so.alaz.glintwork.engine.BuiltInTargets;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.DamageBox;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.engine.TestActivations;
import so.alaz.glintwork.mechanic.bukkit.TestPvpServers;

/**
 * The shipped files of the effects on the player a hit struck and {@code groups.yml}, loaded through the catalog,
 * against player builds around a fight, over the server's view of the entities.
 */
class PvpCatalogTest {

    private static final String NOT_A_PLAYER = "The victim is not a player, so disarm did nothing.";

    @TempDir
    Path folder;

    private final EngineTypes types = EngineTypes.empty();
    private final PvpStats stats = new PvpStats();
    /** The screens that are containers rather than a player's own inventory. */
    private final Set<InventoryView> containers = new HashSet<>();
    private final Player steve = player("Steve").player();
    private Catalog catalog;

    /**
     * A player in survival mode with its own inventory open, wearing an iron helmet, chestplate, leggings and boots,
     * and holding a stone sword in hotbar slot 0, which it has selected.
     *
     * @param player the player
     * @param slots what each slot of its inventory holds, by armor slot or by inventory slot number
     * @param inventory its inventory, which reads and writes {@code slots}
     * @param grid the crafting grid of its own inventory screen
     */
    private record Dressed(Player player, Map<Object, ItemStack> slots, PlayerInventory inventory, Inventory grid) {
    }

    /** The jar's {@code groups.yml}, {@code categories.yml} and index, and of its enchantment files only these. */
    private static InputStream pvp(String name) {
        return name.startsWith("enchantments/") && !Set.of("enchantments/index.txt", "enchantments/disarmer.yml",
            "enchantments/disorder.yml", "enchantments/demonforged.yml", "enchantments/skillswipe.yml").contains(name)
            ? null
            : PvpCatalogTest.class.getResourceAsStream("/" + name);
    }

    /** A living entity of {@code type} named {@code name}. */
    private static <T extends LivingEntity> T mob(Class<T> type, String name) {
        T entity = mock(type);
        when(entity.getName()).thenReturn(name);
        when(entity.getUniqueId()).thenReturn(UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8)));
        when(entity.toString()).thenReturn(name);
        return entity;
    }

    private static Dressed player(String name) {
        Player player = mob(Player.class, name);
        InventoryView own = mock(InventoryView.class);
        Inventory grid = mock(Inventory.class);
        PlayerInventory inventory = mock(PlayerInventory.class);
        Map<Object, ItemStack> slots = new HashMap<>();
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(player.getOpenInventory()).thenReturn(own);
        when(player.getItemOnCursor()).thenReturn(TestPvpServers.stack(Material.AIR));
        when(player.getInventory()).thenReturn(inventory);
        when(player.getHealth()).thenReturn(20.0);
        when(own.getTopInventory()).thenReturn(grid);
        when(grid.isEmpty()).thenReturn(true);
        when(inventory.getItem(any(EquipmentSlot.class))).thenAnswer(call -> slots.getOrDefault(call.getArgument(0),
            TestPvpServers.stack(Material.AIR)));
        when(inventory.getItem(anyInt())).thenAnswer(call -> slots.get(call.<Integer>getArgument(0)));
        doAnswer(call -> slots.put(call.getArgument(0), call.getArgument(1))).when(inventory)
            .setItem(any(EquipmentSlot.class), any());
        doAnswer(call -> slots.put(call.getArgument(0), call.getArgument(1))).when(inventory).setItem(anyInt(), any());
        slots.put(EquipmentSlot.HEAD, TestPvpServers.stack(Material.IRON_HELMET));
        slots.put(EquipmentSlot.CHEST, TestPvpServers.stack(Material.IRON_CHESTPLATE));
        slots.put(EquipmentSlot.LEGS, TestPvpServers.stack(Material.IRON_LEGGINGS));
        slots.put(EquipmentSlot.FEET, TestPvpServers.stack(Material.IRON_BOOTS));
        slots.put(0, TestPvpServers.stack(Material.STONE_SWORD));
        return new Dressed(player, slots, inventory, grid);
    }

    /** The equipment of {@code statue}, which wears iron boots in every slot. */
    private static EntityEquipment statue(LivingEntity statue) {
        EntityEquipment equipment = mock(EntityEquipment.class);
        when(statue.getEquipment()).thenReturn(equipment);
        when(equipment.getItem(any(EquipmentSlot.class))).thenReturn(TestPvpServers.stack(Material.IRON_BOOTS));
        return equipment;
    }

    private void load() throws Exception {
        BuiltInTriggers.register(types.triggers());
        BuiltInTargets.register(types.targets());
        Names names = new Names(List::of, () -> List.of("player"), List::of, List::of, List::of,
            () -> Vocabulary.parsing().map(Vocabulary::groups).orElse(Set.of()),
            () -> Vocabulary.parsing().map(Vocabulary::blockGroups).orElse(Set.of()));
        Host host = (Host) Proxy.newProxyInstance(PvpCatalogTest.class.getClassLoader(), new Class<?>[] {Host.class},
            (proxy, method, arguments) -> switch (method.getName()) {
                case "owned" -> true;
                case "type" -> arguments[0] instanceof Player ? "player" : "other";
                case "hashCode" -> 0;
                default -> throw new UnsupportedOperationException(method.getName());
            });
        BuiltInConditions.register(types, host, names, Relations.NONE);
        RandomGenerator last = new RandomGenerator() {
            @Override
            public long nextLong() {
                return 0;
            }

            @Override
            public int nextInt(int bound) {
                return bound - 1;
            }
        };
        PvpEffects.register(types, names, new PvpEffects.Context(TestPvpServers.of(entity -> true,
            view -> !containers.contains(view)), () -> catalog.groups(), last, stats));
        Logger logger = Logger.getAnonymousLogger();
        logger.setUseParentHandlers(false);
        catalog = Catalog.load(folder, PvpCatalogTest::pvp, types, new TestMaterials(), logger);
    }

    /**
     * Runs the shipped Disarmer at level 1 for a sword hit of {@code holder} on {@code struck} that deals 6 of its 20
     * health; gives whether each condition held, then the notes. The effects run whatever the conditions say, as they
     * would from a copy of the file without them.
     */
    private List<String> disarmer(LivingEntity holder, LivingEntity struck) {
        return fire("disarmer", holder, struck);
    }

    /** Runs the shipped enchantment {@code id} at level 1 as {@link #disarmer} runs Disarmer. */
    private List<String> fire(String id, LivingEntity holder, LivingEntity struck) {
        TriggerBinding binding = catalog.enchantments().find(id).orElseThrow().triggers().getFirst();
        assertThat(binding.trigger()).isEqualTo(BuiltInTriggers.MELEE_HIT);
        assertThat(binding.onGenerated()).isFalse();
        EntityDamageByEntityEvent event = mock(EntityDamageByEntityEvent.class);
        when(event.getFinalDamage()).thenReturn(6.0);
        Activation activation = new Activation(BuiltInTriggers.MELEE_HIT, holder, id, 1, Slot.MAIN_HAND)
            .set(Keys.VICTIM, struck).set(Keys.EVENT, event).set(Keys.DAMAGE, new DamageBox(6))
            .set(Keys.CAUSE, "entity_attack");
        List<String> lines = new ArrayList<>();
        for (TypeUse use : binding.conditions()) {
            lines.add(use.type() + (types.conditions().find(use.type()).orElseThrow().test(activation, use.options())
                ? " holds" : " fails"));
        }
        for (TypeUse use : binding.effects()) {
            types.effects().find(use.type()).orElseThrow().apply(activation, use.options());
        }
        lines.addAll(TestActivations.notes(activation));
        return lines;
    }

    /** The value of the line on disarm. */
    private String line() {
        return line("Disarm");
    }

    /** The value of the line labelled {@code label}. */
    private String line(String label) {
        return stats.lines().stream().filter(line -> line.label().equals(label)).findFirst().orElseThrow().value();
    }

    /** Checks that nothing was written to the inventory of {@code dressed}. */
    private static void untouched(Dressed dressed) {
        verify(dressed.inventory(), never()).setItem(any(EquipmentSlot.class), any());
        verify(dressed.inventory(), never()).setItem(anyInt(), any());
        assertThat(dressed.slots()).containsEntry(EquipmentSlot.FEET, TestPvpServers.stack(Material.IRON_BOOTS))
            .hasSize(5);
    }

    @Test
    void theShippedFileLoadsWithItsCondition() throws Exception {
        load();

        assertThat(catalog.enchantments().find("disarmer").orElseThrow().triggers()).singleElement()
            .satisfies(binding -> {
                assertThat(binding.conditions()).extracting(TypeUse::type).containsExactly("target_type");
                assertThat(binding.effects()).extracting(TypeUse::type).containsExactly(Disarm.ID);
            });
        assertThat(catalog.applies("disarmer", "iron_sword")).isTrue();
        assertThat(catalog.applies("disarmer", "iron_axe")).isFalse();
    }

    @Test
    void aDisplayRoomArmorStandKeepsItsArmor() throws Exception {
        load();
        ArmorStand stand = mob(ArmorStand.class, "stand");
        EntityEquipment equipment = statue(stand);

        assertThat(disarmer(steve, stand)).containsExactly("target_type fails", NOT_A_PLAYER);

        verifyNoInteractions(equipment);
        assertThat(line()).endsWith(", 1 hits left alone");
    }

    @Test
    void aMannequinKeepsItsArmorAndHands() throws Exception {
        load();
        Mannequin mannequin = mob(Mannequin.class, "mannequin");
        EntityEquipment equipment = statue(mannequin);

        assertThat(disarmer(steve, mannequin)).containsExactly("target_type fails", NOT_A_PLAYER);

        verifyNoInteractions(equipment);
    }

    @Test
    void aCitizensShopkeeperKeepsItsArmor() throws Exception {
        load();
        Dressed shopkeeper = player("Shopkeeper");
        when(shopkeeper.player().hasMetadata("NPC")).thenReturn(true);

        assertThat(disarmer(steve, shopkeeper.player())).containsExactly("target_type holds",
            "The victim is a non-player character, so disarm did nothing.");

        untouched(shopkeeper);
    }

    @Test
    void aPlayerTradingWithAVillagerIsLeftAlone() throws Exception {
        load();
        Dressed alex = player("Alex");
        InventoryView merchant = mock(InventoryView.class);
        containers.add(merchant);
        when(merchant.getTopInventory()).thenReturn(mock(Inventory.class));
        when(alex.player().getOpenInventory()).thenReturn(merchant);

        assertThat(disarmer(steve, alex.player())).containsExactly("target_type holds",
            "The victim has a container open, so disarm did nothing.");

        untouched(alex);
    }

    @Test
    void aPlayerInAMinecartOrBoatIsDisarmedAndTheVehicleUntouched() throws Exception {
        load();
        Dressed alex = player("Alex");
        Minecart minecart = mock(Minecart.class);
        when(alex.player().getVehicle()).thenReturn(minecart);
        Dressed bob = player("Bob");
        Boat boat = mock(Boat.class);
        when(bob.player().getVehicle()).thenReturn(boat);

        assertThat(disarmer(steve, alex.player())).containsExactly("target_type holds");
        assertThat(disarmer(steve, bob.player())).containsExactly("target_type holds");

        for (Dressed rider : List.of(alex, bob)) {
            assertThat(rider.slots().get(EquipmentSlot.FEET)).isNull();
            assertThat(rider.slots().get(9)).isEqualTo(TestPvpServers.stack(Material.IRON_BOOTS));
        }
        verifyNoInteractions(minecart, boat);
        assertThat(line()).startsWith("2 pieces moved");
    }

    @Test
    void aPlayerCraftingInTheInventoryWithOneFreeSlotKeepsItsArmor() throws Exception {
        load();
        Dressed alex = player("Alex");
        for (int slot = 1; slot < PvpServer.STORAGE - 1; slot++) {
            alex.slots().put(slot, TestPvpServers.stack(Material.DIRT));
        }
        when(alex.grid().isEmpty()).thenReturn(false);

        assertThat(disarmer(steve, alex.player())).containsExactly("target_type holds",
            "The victim holds an item on the cursor or in the crafting grid, so disarm did nothing.");

        verify(alex.inventory(), never()).setItem(any(EquipmentSlot.class), any());
        verify(alex.inventory(), never()).setItem(anyInt(), any());
        assertThat(alex.slots()).doesNotContainKey(PvpServer.STORAGE - 1)
            .containsEntry(EquipmentSlot.FEET, TestPvpServers.stack(Material.IRON_BOOTS));
    }

    @Test
    void aMobFarmZombieIsLeftAlone() throws Exception {
        load();
        Zombie zombie = mob(Zombie.class, "zombie");
        EntityEquipment equipment = statue(zombie);

        assertThat(disarmer(steve, zombie)).containsExactly("target_type fails", NOT_A_PLAYER);

        verifyNoInteractions(equipment);
    }

    @Test
    void aZombieHolderDisarmsAPlayerAndStealsNoPoints() throws Exception {
        load();
        Zombie zombie = mob(Zombie.class, "zombie");
        Dressed alex = player("Alex");
        when(alex.player().getLevel()).thenReturn(10);

        assertThat(disarmer(zombie, alex.player())).containsExactly("target_type holds");
        assertThat(fire("skillswipe", zombie, alex.player())).containsExactly("target_type holds",
            "The holder is not a player in survival or adventure mode, so no points moved.");

        assertThat(alex.slots().get(EquipmentSlot.FEET)).isNull();
        assertThat(alex.slots().get(9)).isEqualTo(TestPvpServers.stack(Material.IRON_BOOTS));
        assertThat(line()).isEqualTo("1 pieces moved, 0 left on for want of a free slot, 0 hits with nothing to take,"
            + " 0 hits left alone");
        verify(alex.player(), never()).setLevel(anyInt());
        verify(alex.player(), never()).setExp(anyFloat());
        verifyNoInteractions(zombie);
        assertThat(line("XP steal")).isEqualTo("0 points moved in 0 steals, 0 hits on victims without points, 1 hits"
            + " left alone");
    }

    @Test
    void disorderLeavesTheHotbarOfAStatueAShopkeeperAndATradingPlayer() throws Exception {
        load();
        ArmorStand stand = mob(ArmorStand.class, "stand");
        EntityEquipment equipment = statue(stand);
        Dressed shopkeeper = player("Shopkeeper");
        when(shopkeeper.player().hasMetadata("NPC")).thenReturn(true);
        Dressed alex = player("Alex");
        InventoryView merchant = mock(InventoryView.class);
        containers.add(merchant);
        when(merchant.getTopInventory()).thenReturn(mock(Inventory.class));
        when(alex.player().getOpenInventory()).thenReturn(merchant);

        assertThat(fire("disorder", steve, stand)).containsExactly("target_type fails",
            "The victim is not a player, so hotbar_shuffle did nothing.");
        assertThat(fire("disorder", steve, shopkeeper.player())).containsExactly("target_type holds",
            "The victim is a non-player character, so hotbar_shuffle did nothing.");
        assertThat(fire("disorder", steve, alex.player())).containsExactly("target_type holds",
            "The victim has a container open, so hotbar_shuffle did nothing.");

        verifyNoInteractions(equipment);
        untouched(shopkeeper);
        untouched(alex);
        assertThat(line("Hotbar shuffle")).isEqualTo("0 hotbars shuffled, 0 empty, 3 hits left alone");
    }

    @Test
    void disorderShufflesTheHotbarOfAMinecartRiderAndLeavesTheVehicle() throws Exception {
        load();
        Dressed alex = player("Alex");
        alex.slots().put(4, TestPvpServers.stack(Material.BREAD));
        alex.slots().put(20, TestPvpServers.stack(Material.DIRT));
        Minecart minecart = mock(Minecart.class);
        when(alex.player().getVehicle()).thenReturn(minecart);

        assertThat(fire("disorder", steve, alex.player())).containsExactly("target_type holds");

        assertThat(alex.slots().get(0)).isNull();
        assertThat(alex.slots().get(1)).isEqualTo(TestPvpServers.stack(Material.STONE_SWORD));
        assertThat(alex.slots().get(4)).isNull();
        assertThat(alex.slots().get(5)).isEqualTo(TestPvpServers.stack(Material.BREAD));
        assertThat(alex.slots()).containsEntry(20, TestPvpServers.stack(Material.DIRT))
            .containsEntry(EquipmentSlot.FEET, TestPvpServers.stack(Material.IRON_BOOTS));
        verify(alex.inventory(), never()).setHeldItemSlot(anyInt());
        verifyNoInteractions(minecart);
        assertThat(line("Hotbar shuffle")).isEqualTo("1 hotbars shuffled, 0 empty, 0 hits left alone");
    }

    @Test
    void demonforgedLeavesTheArmorOfAStatueAShopkeeperAndACreativePlayer() throws Exception {
        load();
        ArmorStand stand = mob(ArmorStand.class, "stand");
        EntityEquipment equipment = statue(stand);
        Dressed shopkeeper = player("Shopkeeper");
        when(shopkeeper.player().hasMetadata("NPC")).thenReturn(true);
        Dressed alex = player("Alex");
        when(alex.player().getGameMode()).thenReturn(GameMode.CREATIVE);

        assertThat(fire("demonforged", steve, stand)).containsExactly("target_type fails",
            "The victim is not a player, so armor_wear did nothing.");
        assertThat(fire("demonforged", steve, shopkeeper.player())).containsExactly("target_type holds",
            "The victim is a non-player character, so armor_wear did nothing.");
        assertThat(fire("demonforged", steve, alex.player())).containsExactly("target_type holds",
            "The victim is in creative mode, so armor_wear did nothing.");

        verifyNoInteractions(equipment);
        verify(shopkeeper.player(), never()).damageItemStack(any(EquipmentSlot.class), anyInt());
        verify(alex.player(), never()).damageItemStack(any(EquipmentSlot.class), anyInt());
        assertThat(line("Armor wear")).isEqualTo("0 pieces worn, 0 broke, 0 spared by Unbreaking or a plugin, 0 hits"
            + " with nothing to wear, 3 hits left alone");
    }

    @Test
    void demonforgedWearsAPlayerTradingWithAVillagerAndPassesOverTheUnbreakableBoots() throws Exception {
        load();
        Dressed alex = player("Alex");
        InventoryView merchant = mock(InventoryView.class);
        containers.add(merchant);
        when(merchant.getTopInventory()).thenReturn(mock(Inventory.class));
        when(alex.player().getOpenInventory()).thenReturn(merchant);
        alex.slots().put(EquipmentSlot.FEET, TestPvpServers.unbreakable(Material.IRON_BOOTS));
        doAnswer(call -> alex.slots().put(EquipmentSlot.LEGS, TestPvpServers.worn(Material.IRON_LEGGINGS,
            call.getArgument(1)))).when(alex.player()).damageItemStack(eq(EquipmentSlot.LEGS), anyInt());

        assertThat(fire("demonforged", steve, alex.player())).containsExactly("target_type holds");

        verify(alex.player()).damageItemStack(EquipmentSlot.LEGS, 5);
        assertThat(alex.slots()).containsEntry(EquipmentSlot.LEGS, TestPvpServers.worn(Material.IRON_LEGGINGS, 5))
            .containsEntry(EquipmentSlot.FEET, TestPvpServers.unbreakable(Material.IRON_BOOTS));
        verify(alex.inventory(), never()).setItem(any(EquipmentSlot.class), any());
        verify(alex.inventory(), never()).setItem(anyInt(), any());
        assertThat(line("Armor wear")).isEqualTo("1 pieces worn, 0 broke, 0 spared by Unbreaking or a plugin, 0 hits"
            + " with nothing to wear, 0 hits left alone");
    }

    @Test
    void skillswipeMovesPointsFromAPlayerInAMinecartToTheAttackerAndNoneToACreativeOne() throws Exception {
        load();
        Dressed alex = player("Alex");
        when(alex.player().getLevel()).thenReturn(10);
        Minecart minecart = mock(Minecart.class);
        when(alex.player().getVehicle()).thenReturn(minecart);

        assertThat(fire("skillswipe", steve, alex.player())).containsExactly("target_type holds");

        verify(alex.player()).setLevel(9);
        verify(alex.player()).setExp(20f / 25);
        verify(steve).setLevel(0);
        verify(steve).setExp(5f / 7);
        verify(steve, never()).giveExp(anyInt());
        verifyNoInteractions(minecart);

        Dressed bob = player("Bob");
        when(bob.player().getGameMode()).thenReturn(GameMode.CREATIVE);
        when(alex.player().getLevel()).thenReturn(9);
        when(alex.player().getExp()).thenReturn(20f / 25);

        assertThat(fire("skillswipe", bob.player(), alex.player())).containsExactly("target_type holds",
            "The holder is not a player in survival or adventure mode, so no points moved.");

        verify(alex.player()).setLevel(anyInt());
        verify(bob.player(), never()).setLevel(anyInt());
        assertThat(line("XP steal")).isEqualTo("5 points moved in 1 steals, 0 hits on victims without points, 1 hits"
            + " left alone");
    }
}
