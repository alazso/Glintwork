package so.alaz.glintwork.mechanic.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.stream.IntStream;
import org.bukkit.GameMode;
import org.bukkit.Material;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.Event;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.mechanic.PvpServer;

class BukkitPvpServerTest {

    private final Set<Entity> owned = new HashSet<>();
    private final Set<InventoryView> containers = new HashSet<>();
    private final BukkitPvpServer server = TestPvpServers.of(owned::contains, view -> !containers.contains(view));
    private final Player player = mock(Player.class);
    private final InventoryView view = mock(InventoryView.class);
    private final Inventory grid = mock(Inventory.class);
    private final ItemStack cursor = mock(ItemStack.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    /** What each slot of the player's inventory holds, by armor slot or by inventory slot number. */
    private final Map<Object, ItemStack> slots = new HashMap<>();

    BukkitPvpServerTest() {
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(player.getOpenInventory()).thenReturn(view);
        when(player.getItemOnCursor()).thenReturn(cursor);
        when(view.getTopInventory()).thenReturn(grid);
        when(cursor.isEmpty()).thenReturn(true);
        when(grid.isEmpty()).thenReturn(true);
        when(player.getInventory()).thenReturn(inventory);
        when(inventory.getItem(any(EquipmentSlot.class))).thenAnswer(call -> slots.getOrDefault(call.getArgument(0),
            TestPvpServers.stack(Material.AIR)));
        when(inventory.getItem(anyInt())).thenAnswer(call -> slots.get(call.<Integer>getArgument(0)));
        doAnswer(call -> slots.put(call.getArgument(0), call.getArgument(1))).when(inventory)
            .setItem(any(EquipmentSlot.class), any());
        doAnswer(call -> slots.put(call.getArgument(0), call.getArgument(1))).when(inventory).setItem(anyInt(), any());
    }

    /** Fills every inventory slot but {@code free} with dirt. */
    private void fill(int... free) {
        for (int slot = 0; slot < PvpServer.STORAGE; slot++) {
            slots.put(slot, TestPvpServers.stack(Material.DIRT));
        }
        for (int slot : free) {
            slots.remove(slot);
        }
    }

    @Test
    void aPlayerReadsAsItsGameModeViewAndCursor() {
        assertThat(server.person(player)).isEqualTo(person(GameMode.SURVIVAL, false, false));

        when(player.getGameMode()).thenReturn(GameMode.ADVENTURE);
        when(cursor.isEmpty()).thenReturn(false);
        assertThat(server.person(player)).isEqualTo(person(GameMode.ADVENTURE, false, true));

        InventoryView chest = mock(InventoryView.class);
        containers.add(chest);
        when(chest.getTopInventory()).thenReturn(mock(Inventory.class));
        when(player.getOpenInventory()).thenReturn(chest);
        when(cursor.isEmpty()).thenReturn(true);
        assertThat(server.person(player)).isEqualTo(person(GameMode.ADVENTURE, true, false));

        when(player.getGameMode()).thenReturn(GameMode.CREATIVE);
        assertThat(server.person(player).mode()).isEqualTo(GameMode.CREATIVE);
    }

    /** A player that is no non-player character, in {@code mode}. */
    private static PvpServer.Person person(GameMode mode, boolean viewing, boolean carrying) {
        return new PvpServer.Person(true, false, mode, viewing, carrying);
    }

    @Test
    void itemsInTheCraftingGridOfTheInventoryCountAsCarrying() {
        when(grid.isEmpty()).thenReturn(false);
        assertThat(server.person(player).carrying()).isTrue();
        assertThat(server.person(player).viewing()).isFalse();

        InventoryView workbench = mock(InventoryView.class);
        Inventory table = mock(Inventory.class);
        when(table.isEmpty()).thenReturn(false);
        when(workbench.getTopInventory()).thenReturn(table);
        containers.add(workbench);
        when(player.getOpenInventory()).thenReturn(workbench);
        assertThat(server.person(player).carrying()).isFalse();
        assertThat(server.person(player).viewing()).isTrue();
    }

    @Test
    void aPlayerWithTheNpcMarkIsACharacter() {
        assertThat(server.person(player).character()).isFalse();

        when(player.hasMetadata("NPC")).thenReturn(true);

        assertThat(server.person(player).character()).isTrue();
        assertThat(server.person(player).player()).isTrue();
    }

    @Test
    void anArmorStandAndAMannequinAreNotPlayers() {
        assertThat(server.person(mock(ArmorStand.class))).isEqualTo(PvpServer.Person.NONE);
        assertThat(server.person(mock(Mannequin.class))).isEqualTo(PvpServer.Person.NONE);
        assertThat(server.person(mock(Zombie.class))).isEqualTo(PvpServer.Person.NONE);
        assertThat(PvpServer.Person.NONE.player()).isFalse();
        assertThat(PvpServer.Person.NONE.mode()).isNull();
    }

    @Test
    void ownershipIsAskedOfTheServer() {
        LivingEntity far = mock(LivingEntity.class);

        assertThat(server.owned(player)).isFalse();

        owned.add(player);
        assertThat(server.owned(player)).isTrue();
        assertThat(server.owned(far)).isFalse();
    }

    @Test
    @SuppressWarnings("deprecation")
    void aNegativeBlockingModifierIsAShieldBlock() {
        EntityDamageByEntityEvent hit = mock(EntityDamageByEntityEvent.class);
        when(hit.getDamage(EntityDamageEvent.DamageModifier.BLOCKING)).thenReturn(-4.0);

        assertThat(server.shieldBlocked(hit)).isTrue();
    }

    @Test
    @SuppressWarnings("deprecation")
    void aHitWithoutOneIsNot() {
        EntityDamageByEntityEvent hit = mock(EntityDamageByEntityEvent.class);
        when(hit.getDamage(EntityDamageEvent.DamageModifier.BLOCKING)).thenReturn(0.0);

        assertThat(server.shieldBlocked(hit)).isFalse();
        assertThat(server.shieldBlocked(mock(Event.class))).isFalse();
    }

    @Test
    void aHitWhoseFinalDamageReachesTheHealthIsLethal() {
        EntityDamageByEntityEvent hit = mock(EntityDamageByEntityEvent.class);
        when(player.getHealth()).thenReturn(6.0);

        when(hit.getFinalDamage()).thenReturn(5.5);
        assertThat(server.lethal(hit, player)).isFalse();
        when(hit.getFinalDamage()).thenReturn(6.0);
        assertThat(server.lethal(hit, player)).isTrue();
        when(hit.getFinalDamage()).thenReturn(20.0);
        assertThat(server.lethal(hit, player)).isTrue();
        assertThat(server.lethal(mock(Event.class), player)).isFalse();
    }

    @Test
    void theWornPiecesAreReadHeadToFeetWithBindingAndGlider() {
        slots.put(EquipmentSlot.FEET, TestPvpServers.stack(Material.IRON_BOOTS));
        slots.put(EquipmentSlot.HEAD, TestPvpServers.bound(Material.CARVED_PUMPKIN));
        slots.put(EquipmentSlot.CHEST, TestPvpServers.stack(Material.ELYTRA));

        assertThat(server.pieces(player)).containsExactly(
            new PvpServer.Piece(Slot.HEAD, "carved_pumpkin", true, false),
            new PvpServer.Piece(Slot.CHEST, "elytra", false, false),
            new PvpServer.Piece(Slot.FEET, "iron_boots", false, false));

        when(player.isGliding()).thenReturn(true);

        assertThat(server.pieces(player)).extracting(PvpServer.Piece::gliding).containsExactly(false, true, false);
    }

    @Test
    void theStorageTellsEachEmptySlotHotbarFirstAndTheSelectedOne() {
        fill(4, 20);
        slots.put(7, TestPvpServers.stack(Material.AIR));
        when(inventory.getHeldItemSlot()).thenReturn(3);

        PvpServer.Storage storage = server.storage(player);

        assertThat(storage.selected()).isEqualTo(3);
        assertThat(storage.empty()).hasSize(PvpServer.STORAGE);
        assertThat(IntStream.range(0, PvpServer.STORAGE).filter(storage.empty()::get).boxed())
            .containsExactly(4, 7, 20);
    }

    @Test
    void anEntityThatIsNoPlayerWearsNothingAndHasNoRoom() {
        Zombie zombie = mock(Zombie.class);

        assertThat(server.pieces(zombie)).isEmpty();
        assertThat(server.storage(zombie)).isEqualTo(new PvpServer.Storage(Collections.nCopies(PvpServer.STORAGE,
            false), 0));
        assertThat(server.move(zombie, Slot.FEET, 9, server.snapshot(zombie))).isFalse();
        verifyNoInteractions(zombie);
    }

    @Test
    void aMoveClearsTheArmorSlotAndFillsTheFreeSlotWithTheSamePiece() {
        ItemStack boots = TestPvpServers.stack(Material.IRON_BOOTS);
        slots.put(EquipmentSlot.FEET, boots);
        PvpServer.Snapshot before = server.snapshot(player);

        assertThat(server.move(player, Slot.FEET, 9, before)).isTrue();

        assertThat(slots.get(EquipmentSlot.FEET)).isNull();
        assertThat(slots.get(9)).isEqualTo(TestPvpServers.stack(Material.IRON_BOOTS)).isNotSameAs(boots);
        verify(inventory).setItem(EquipmentSlot.FEET, null);
    }

    @Test
    void aMoveIntoASlotThatFilledMeanwhileWritesNothing() {
        slots.put(EquipmentSlot.FEET, TestPvpServers.stack(Material.IRON_BOOTS));
        PvpServer.Snapshot before = server.snapshot(player);
        slots.put(9, TestPvpServers.stack(Material.DIRT));

        assertThat(server.move(player, Slot.FEET, 9, before)).isFalse();

        verify(inventory, never()).setItem(any(EquipmentSlot.class), any());
        verify(inventory, never()).setItem(anyInt(), any());
    }

    @Test
    void aMoveOfAPieceThatChangedWritesNothing() {
        slots.put(EquipmentSlot.FEET, TestPvpServers.stack(Material.IRON_BOOTS));
        PvpServer.Snapshot before = server.snapshot(player);
        slots.put(EquipmentSlot.FEET, TestPvpServers.stack(Material.DIAMOND_BOOTS));
        assertThat(server.move(player, Slot.FEET, 9, before)).isFalse();
        slots.remove(EquipmentSlot.FEET);
        assertThat(server.move(player, Slot.FEET, 9, before)).isFalse();
        slots.put(EquipmentSlot.HEAD, TestPvpServers.stack(Material.IRON_HELMET));
        assertThat(server.move(player, Slot.HEAD, 9, before)).isFalse();
        assertThat(server.move(player, Slot.HEAD, 9, server.snapshot(mock(Zombie.class)))).isFalse();
        assertThat(server.move(player, Slot.HEAD, PvpServer.STORAGE, server.snapshot(player))).isFalse();

        verify(inventory, never()).setItem(any(EquipmentSlot.class), any());
        verify(inventory, never()).setItem(anyInt(), any());
    }

    @Test
    void aWriteOfTheFreeSlotThatLandedAndThenFailedLeavesThePieceThereAlone() {
        slots.put(EquipmentSlot.CHEST, TestPvpServers.stack(Material.IRON_CHESTPLATE));
        PvpServer.Snapshot before = server.snapshot(player);
        IllegalStateException failure = new IllegalStateException("the packet was not sent");
        doAnswer(call -> {
            slots.put(12, call.getArgument(1));
            throw failure;
        }).when(inventory).setItem(eq(12), any());

        assertThat(catchThrowable(() -> server.move(player, Slot.CHEST, 12, before))).isSameAs(failure);

        assertThat(slots.get(12)).isEqualTo(TestPvpServers.stack(Material.IRON_CHESTPLATE));
        assertThat(slots.get(EquipmentSlot.CHEST)).isNull();
        assertThat(slots.values()).containsOnlyOnce(TestPvpServers.stack(Material.IRON_CHESTPLATE));
    }

    @Test
    void aFailedWriteOfTheFreeSlotPutsThePieceBack() {
        slots.put(EquipmentSlot.CHEST, TestPvpServers.stack(Material.IRON_CHESTPLATE));
        PvpServer.Snapshot before = server.snapshot(player);
        IllegalStateException failure = new IllegalStateException("the slot is locked");
        doThrow(failure).when(inventory).setItem(eq(12), any());

        assertThat(catchThrowable(() -> server.move(player, Slot.CHEST, 12, before))).isSameAs(failure);

        assertThat(slots.get(EquipmentSlot.CHEST)).isEqualTo(TestPvpServers.stack(Material.IRON_CHESTPLATE));
        assertThat(slots).doesNotContainKey(12);
        assertThat(slots.values()).containsOnlyOnce(TestPvpServers.stack(Material.IRON_CHESTPLATE));
    }
}
