package so.alaz.glintwork.mechanic.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyFloat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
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
import org.mockito.InOrder;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.hook.XpBars;
import so.alaz.glintwork.mechanic.PvpServer;

class BukkitPvpServerTest {

    /** Nine different items, one for each hotbar slot. */
    private static final List<Material> NINE = List.of(Material.STONE_SWORD, Material.BOW, Material.BREAD,
        Material.TORCH, Material.OAK_PLANKS, Material.WATER_BUCKET, Material.ENDER_PEARL, Material.TOTEM_OF_UNDYING,
        Material.GOLDEN_APPLE);
    /** The order in which each hotbar slot takes the item of the slot before it, and slot 0 that of slot 8. */
    private static final int[] TURN = {8, 0, 1, 2, 3, 4, 5, 6, 7};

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

    /** Puts the nine different items in the hotbar. */
    private void hotbar() {
        for (int slot = 0; slot < PvpServer.HOTBAR; slot++) {
            slots.put(slot, TestPvpServers.stack(NINE.get(slot)));
        }
    }

    /** What the hotbar slots hold, slot 0 first; {@code null} for an empty one. */
    private List<ItemStack> held() {
        return IntStream.range(0, PvpServer.HOTBAR).mapToObj(slots::get).toList();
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
    void theWornPiecesAreReadHeadToFeetWithBindingGliderAndWear() {
        slots.put(EquipmentSlot.FEET, TestPvpServers.worn(Material.IRON_BOOTS, 40));
        slots.put(EquipmentSlot.HEAD, TestPvpServers.bound(Material.IRON_HELMET));
        slots.put(EquipmentSlot.CHEST, TestPvpServers.stack(Material.ELYTRA));
        slots.put(EquipmentSlot.LEGS, TestPvpServers.unbreakable(Material.IRON_LEGGINGS));

        assertThat(server.pieces(player)).containsExactly(
            new PvpServer.Piece(Slot.HEAD, "iron_helmet", true, false, true),
            new PvpServer.Piece(Slot.CHEST, "elytra", false, false, true),
            new PvpServer.Piece(Slot.LEGS, "iron_leggings", false, false, false),
            new PvpServer.Piece(Slot.FEET, "iron_boots", false, false, true));

        when(player.isGliding()).thenReturn(true);
        slots.put(EquipmentSlot.HEAD, TestPvpServers.withoutDurability(Material.CARVED_PUMPKIN));

        assertThat(server.pieces(player)).extracting(PvpServer.Piece::gliding)
            .containsExactly(false, true, false, false);
        assertThat(server.pieces(player)).extracting(PvpServer.Piece::wears).containsExactly(false, true, false, true);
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

    @Test
    void aShuffleWritesThePermutationOfTheSnapshot() {
        hotbar();
        slots.remove(5);
        slots.put(20, TestPvpServers.stack(Material.DIRT));
        ItemStack sword = slots.get(0);
        PvpServer.Snapshot before = server.snapshot(player);

        assertThat(server.shuffle(player, TURN, before)).isTrue();

        assertThat(held()).containsExactly(TestPvpServers.stack(Material.GOLDEN_APPLE),
            TestPvpServers.stack(Material.STONE_SWORD), TestPvpServers.stack(Material.BOW),
            TestPvpServers.stack(Material.BREAD), TestPvpServers.stack(Material.TORCH),
            TestPvpServers.stack(Material.OAK_PLANKS), null, TestPvpServers.stack(Material.ENDER_PEARL),
            TestPvpServers.stack(Material.TOTEM_OF_UNDYING));
        assertThat(slots.get(1)).isNotSameAs(sword);
        assertThat(slots.get(20)).isEqualTo(TestPvpServers.stack(Material.DIRT));
        for (int slot = 0; slot < PvpServer.HOTBAR; slot++) {
            verify(inventory).setItem(eq(slot), any());
        }
        verify(inventory, times(PvpServer.HOTBAR)).setItem(anyInt(), any());
    }

    @Test
    void aShuffleStopsAUseOfTheMainHandButNotOfTheOffHand() {
        hotbar();
        when(player.getActiveItemHand()).thenReturn(EquipmentSlot.HAND);
        assertThat(server.shuffle(player, TURN, server.snapshot(player))).isTrue();
        verify(player, never()).clearActiveItem();

        when(player.hasActiveItem()).thenReturn(true);
        assertThat(server.shuffle(player, TURN, server.snapshot(player))).isTrue();
        InOrder order = inOrder(player, inventory);
        order.verify(player).clearActiveItem();
        order.verify(inventory).setItem(eq(0), any());

        when(player.getActiveItemHand()).thenReturn(EquipmentSlot.OFF_HAND);
        assertThat(server.shuffle(player, TURN, server.snapshot(player))).isTrue();
        verify(player, times(1)).clearActiveItem();
    }

    @Test
    void aShuffleAfterAHotbarChangeWritesNothing() {
        hotbar();
        when(player.hasActiveItem()).thenReturn(true);
        when(player.getActiveItemHand()).thenReturn(EquipmentSlot.HAND);
        PvpServer.Snapshot before = server.snapshot(player);
        slots.put(4, TestPvpServers.stack(Material.DIRT));
        assertThat(server.shuffle(player, TURN, before)).isFalse();
        slots.put(4, TestPvpServers.stack(Material.OAK_PLANKS));
        slots.remove(8);
        assertThat(server.shuffle(player, TURN, before)).isFalse();
        before = server.snapshot(player);
        slots.put(8, TestPvpServers.stack(Material.DIRT));
        assertThat(server.shuffle(player, TURN, before)).isFalse();
        before = server.snapshot(player);
        assertThat(server.shuffle(player, new int[] {0, 0, 1, 2, 3, 4, 5, 6, 7}, before)).isFalse();
        assertThat(server.shuffle(player, new int[] {8, 0, 1, 2, 3, 4, 5, 6}, before)).isFalse();
        assertThat(server.shuffle(player, new int[] {9, 0, 1, 2, 3, 4, 5, 6, 7}, before)).isFalse();
        assertThat(server.shuffle(player, new int[] {-1, 0, 1, 2, 3, 4, 5, 6, 7}, before)).isFalse();
        assertThat(server.shuffle(player, TURN, server.snapshot(mock(Zombie.class)))).isFalse();
        assertThat(server.shuffle(mock(Zombie.class), TURN, before)).isFalse();

        verify(inventory, never()).setItem(anyInt(), any());
        verify(player, never()).clearActiveItem();
    }

    @Test
    void aShuffleWritesNothingWhenTheHotbarChangesAsTheUseOfTheMainHandStops() {
        hotbar();
        when(player.hasActiveItem()).thenReturn(true);
        when(player.getActiveItemHand()).thenReturn(EquipmentSlot.HAND);
        PvpServer.Snapshot before = server.snapshot(player);
        doAnswer(call -> slots.put(3, TestPvpServers.stack(Material.DIRT))).when(player).clearActiveItem();

        assertThat(server.shuffle(player, TURN, before)).isFalse();

        verify(player).clearActiveItem();
        verify(inventory, never()).setItem(anyInt(), any());
        assertThat(slots.get(3)).isEqualTo(TestPvpServers.stack(Material.DIRT));
    }

    @Test
    void aShuffleNeverChangesTheSelectedSlot() {
        hotbar();
        when(inventory.getHeldItemSlot()).thenReturn(3);

        assertThat(server.shuffle(player, TURN, server.snapshot(player))).isTrue();

        verify(inventory, never()).setHeldItemSlot(anyInt());
        verify(inventory, never()).setItemInMainHand(any());
        verify(inventory, never()).setItemInOffHand(any());
        verify(inventory, never()).setItem(any(EquipmentSlot.class), any());
        assertThat(server.storage(player).selected()).isEqualTo(3);
    }

    @Test
    void wearGoesThroughDamageItemStackAndTellsABreak() {
        slots.put(EquipmentSlot.HEAD, TestPvpServers.worn(Material.IRON_HELMET, 100));
        doAnswer(call -> slots.put(EquipmentSlot.HEAD, TestPvpServers.worn(Material.IRON_HELMET,
            100 + call.<Integer>getArgument(1)))).when(player).damageItemStack(eq(EquipmentSlot.HEAD), anyInt());

        assertThat(server.wear(player, Slot.HEAD, 25, server.snapshot(player))).isEqualTo(PvpServer.Wear.WORN);

        assertThat(slots.get(EquipmentSlot.HEAD)).isEqualTo(TestPvpServers.worn(Material.IRON_HELMET, 125));
        verify(player).damageItemStack(EquipmentSlot.HEAD, 25);

        doNothing().when(player).damageItemStack(eq(EquipmentSlot.HEAD), anyInt());

        assertThat(server.wear(player, Slot.HEAD, 5, server.snapshot(player))).isEqualTo(PvpServer.Wear.SPARED);

        doAnswer(call -> slots.remove(EquipmentSlot.HEAD)).when(player)
            .damageItemStack(eq(EquipmentSlot.HEAD), anyInt());

        assertThat(server.wear(player, Slot.HEAD, 300, server.snapshot(player))).isEqualTo(PvpServer.Wear.BROKE);

        verify(player).damageItemStack(EquipmentSlot.HEAD, 300);
        verify(inventory, never()).setItem(any(EquipmentSlot.class), any());
    }

    @Test
    void wearOfAPieceThatChangedDoesNothing() {
        slots.put(EquipmentSlot.FEET, TestPvpServers.stack(Material.IRON_BOOTS));
        PvpServer.Snapshot before = server.snapshot(player);
        slots.put(EquipmentSlot.FEET, TestPvpServers.worn(Material.IRON_BOOTS, 1));
        assertThat(server.wear(player, Slot.FEET, 5, before)).isEqualTo(PvpServer.Wear.CHANGED);
        slots.remove(EquipmentSlot.FEET);
        assertThat(server.wear(player, Slot.FEET, 5, before)).isEqualTo(PvpServer.Wear.CHANGED);
        slots.put(EquipmentSlot.HEAD, TestPvpServers.stack(Material.IRON_HELMET));
        assertThat(server.wear(player, Slot.HEAD, 5, before)).isEqualTo(PvpServer.Wear.CHANGED);
        assertThat(server.wear(player, Slot.HEAD, 5, server.snapshot(mock(Zombie.class))))
            .isEqualTo(PvpServer.Wear.CHANGED);
        Zombie zombie = mock(Zombie.class);
        assertThat(server.wear(zombie, Slot.HEAD, 5, server.snapshot(zombie))).isEqualTo(PvpServer.Wear.CHANGED);

        verify(player, never()).damageItemStack(any(EquipmentSlot.class), anyInt());
        verifyNoInteractions(zombie);
    }

    @Test
    void xpIsWrittenToTheBarAndNeverThroughGiveExp() {
        when(player.getLevel()).thenReturn(10);
        when(player.getExp()).thenReturn(0.5f);

        assertThat(server.xp(player)).isEqualTo(new XpBars.Bar(10, 0.5f));
        assertThat(server.xp(player, new XpBars.Bar(10, 0.5f), new XpBars.Bar(9, 0.25f))).isTrue();

        verify(player).setLevel(9);
        verify(player).setExp(0.25f);
        verify(player, never()).giveExp(anyInt());
        verify(player, never()).giveExp(anyInt(), anyBoolean());
        verify(player, never()).giveExpLevels(anyInt());
        verify(player, never()).setTotalExperience(anyInt());
        Zombie zombie = mock(Zombie.class);
        assertThat(server.xp(zombie)).isNull();
        assertThat(server.xp(zombie, new XpBars.Bar(0, 0), new XpBars.Bar(1, 0))).isFalse();
        verifyNoInteractions(zombie);
    }

    @Test
    void aBarThatChangedIsNotWritten() {
        when(player.getLevel()).thenReturn(10);
        when(player.getExp()).thenReturn(0.5f);

        assertThat(server.xp(player, new XpBars.Bar(10, 0.25f), new XpBars.Bar(9, 0))).isFalse();
        assertThat(server.xp(player, new XpBars.Bar(11, 0.5f), new XpBars.Bar(9, 0))).isFalse();

        verify(player, never()).setLevel(anyInt());
        verify(player, never()).setExp(anyFloat());
    }

    @Test
    void aShuffleThatFailsMidwayPutsTheHotbarBack() {
        hotbar();
        List<ItemStack> before = held();
        IllegalStateException failure = new IllegalStateException("the slot is locked");
        doThrow(failure).doAnswer(call -> slots.put(call.getArgument(0), call.getArgument(1))).when(inventory)
            .setItem(eq(5), any());

        assertThat(catchThrowable(() -> server.shuffle(player, TURN, server.snapshot(player)))).isSameAs(failure);

        assertThat(held()).isEqualTo(before);
        assertThat(slots.values()).containsExactlyInAnyOrderElementsOf(before);
    }
}
