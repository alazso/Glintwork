package so.alaz.glintwork.mechanic.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.GameMode;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.engine.bukkit.EquipmentReader;

class BukkitRepairServerTest {

    private static final String ID = "hellforged";

    /**
     * An enchantment on a stack that counts in a slot.
     *
     * @param stack the stack
     * @param slot the slot it counts in
     * @param id the id of the enchantment
     */
    private record Carried(ItemStack stack, Slot slot, String id) {
    }

    private final Set<Entity> foreign = new HashSet<>();
    private final Set<Carried> carried = new HashSet<>();
    private final Set<ItemStack> lasting = new HashSet<>();
    private final Map<ItemStack, Integer> damage = new HashMap<>();
    /** The damage each write asked for, in order. */
    private final List<Integer> writes = new ArrayList<>();
    /** Whether a write reaches the stack, as it does on a stack the slot holds rather than a copy. */
    private boolean holds = true;
    private final BukkitRepairServer server = new BukkitRepairServer(entity -> !foreign.contains(entity),
        new BukkitRepairServer.Registries() {
            @Override
            public boolean carries(ItemStack stack, Slot slot, String id) {
                return carried.contains(new Carried(stack, slot, id));
            }

            @Override
            public boolean repairable(ItemStack stack) {
                return !lasting.contains(stack);
            }

            @Override
            public int lost(ItemStack stack) {
                return damage.getOrDefault(stack, 0);
            }

            @Override
            public void write(ItemStack stack, int lost) {
                writes.add(lost);
                if (holds) {
                    damage.put(stack, lost);
                }
            }
        });
    private final Player player = mock(Player.class);
    private final PlayerInventory inventory = mock(PlayerInventory.class);
    private final Map<EquipmentSlot, ItemStack> slots = new EnumMap<>(EquipmentSlot.class);

    BukkitRepairServerTest() {
        when(player.getInventory()).thenReturn(inventory);
        when(player.isConnected()).thenReturn(true);
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(inventory.getItem(any(EquipmentSlot.class)))
            .thenAnswer(call -> slots.get(call.<EquipmentSlot>getArgument(0)));
    }

    /** A stack in {@code slot} of the player that has lost {@code lost} durability and carries {@value #ID} there. */
    private ItemStack carrier(Slot slot, int lost) {
        ItemStack stack = mock(ItemStack.class);
        slots.put(EquipmentReader.bukkit(slot), stack);
        damage.put(stack, lost);
        carried.add(new Carried(stack, slot, ID));
        return stack;
    }

    private void neverPutIntoASlot() {
        verify(inventory, never()).setItem(any(EquipmentSlot.class), any());
        verify(inventory, never()).setItem(anyInt(), any());
    }

    @Test
    void aRepairLowersTheDamageOfTheStackInTheSlotInPlace() {
        ItemStack chest = carrier(Slot.CHEST, 10);

        assertThat(server.wear(player, Slot.CHEST, ID)).isEqualTo(10);
        assertThat(server.repair(player, Slot.CHEST, ID, 4)).isEqualTo(4);

        assertThat(damage.get(chest)).isEqualTo(6);
        assertThat(writes).containsExactly(6);
        neverPutIntoASlot();
    }

    @Test
    void aRepairNeverGivesBackMoreThanWasLost() {
        ItemStack chest = carrier(Slot.CHEST, 3);

        assertThat(server.repair(player, Slot.CHEST, ID, 4)).isEqualTo(3);
        assertThat(damage.get(chest)).isZero();

        assertThat(server.repair(player, Slot.CHEST, ID, 4)).isZero();
        assertThat(server.repair(player, Slot.CHEST, ID, 0)).isZero();
        assertThat(writes).containsExactly(0);
    }

    @Test
    void aWriteThatDidNotHoldGivesBackNothing() {
        carrier(Slot.CHEST, 10);
        holds = false;

        assertThat(server.repair(player, Slot.CHEST, ID, 4)).isZero();
        assertThat(writes).containsExactly(6);
    }

    @Test
    void anItemOnWhichItDoesNotCountInThatSlotIsNoCarrier() {
        ItemStack chest = carrier(Slot.CHEST, 10);
        carried.clear();
        carried.add(new Carried(chest, Slot.LEGS, ID));
        carried.add(new Carried(chest, Slot.CHEST, "savior"));

        assertThat(server.wear(player, Slot.CHEST, ID)).isEqualTo(-1);
        assertThat(server.repair(player, Slot.CHEST, ID, 4)).isZero();
        assertThat(server.wear(player, Slot.LEGS, ID)).isEqualTo(-1);

        ItemStack air = mock(ItemStack.class);
        when(air.isEmpty()).thenReturn(true);
        slots.put(EquipmentSlot.LEGS, air);
        carried.add(new Carried(air, Slot.LEGS, ID));

        assertThat(server.wear(player, Slot.LEGS, ID)).isEqualTo(-1);
        assertThat(server.repair(player, Slot.LEGS, ID, 4)).isZero();
        assertThat(writes).isEmpty();
        assertThat(damage.get(chest)).isEqualTo(10);
    }

    @Test
    void anUnbreakableItemOrOneWithoutDurabilityHasLostNothingToGiveBack() {
        ItemStack chest = carrier(Slot.CHEST, 10);
        lasting.add(chest);

        assertThat(server.wear(player, Slot.CHEST, ID)).isZero();
        assertThat(server.repair(player, Slot.CHEST, ID, 4)).isZero();
        assertThat(writes).isEmpty();
    }

    @Test
    void eachSlotIsReadFromItsOwnInventorySlot() {
        int lost = 1;
        for (Slot slot : Slot.values()) {
            carrier(slot, lost++);
        }

        assertThat(List.of(Slot.values())).extracting(slot -> server.wear(player, slot, ID))
            .containsExactly(1, 2, 3, 4, 5, 6);
        assertThat(server.repair(player, Slot.OFF_HAND, ID, 2)).isEqualTo(2);
        assertThat(damage.get(slots.get(EquipmentSlot.OFF_HAND))).isEqualTo(4);
        assertThat(damage.get(slots.get(EquipmentSlot.HAND))).isEqualTo(5);
    }

    @Test
    void onlyAConnectedLivingPlayerInSurvivalOrAdventureThatTheThreadOwnsIsRepaired() {
        assertThat(server.repairs(player)).isTrue();
        when(player.getGameMode()).thenReturn(GameMode.ADVENTURE);
        assertThat(server.repairs(player)).isTrue();
        when(player.getGameMode()).thenReturn(GameMode.CREATIVE);
        assertThat(server.repairs(player)).isFalse();
        when(player.getGameMode()).thenReturn(GameMode.SPECTATOR);
        assertThat(server.repairs(player)).isFalse();

        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(player.isDead()).thenReturn(true);
        assertThat(server.repairs(player)).isFalse();
        when(player.isDead()).thenReturn(false);
        when(player.isConnected()).thenReturn(false);
        assertThat(server.repairs(player)).isFalse();
        when(player.isConnected()).thenReturn(true);
        foreign.add(player);
        assertThat(server.repairs(player)).isFalse();
    }

    @Test
    void anEntityThatIsNoPlayerHasNothingRepaired() {
        for (LivingEntity entity : List.of(mock(Zombie.class), mock(ArmorStand.class))) {
            assertThat(server.repairs(entity)).isFalse();
            assertThat(server.wear(entity, Slot.CHEST, ID)).isEqualTo(-1);
            assertThat(server.repair(entity, Slot.CHEST, ID, 4)).isZero();
        }
        assertThat(writes).isEmpty();
    }
}
