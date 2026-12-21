package so.alaz.glintwork.mechanic.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.util.HashSet;
import java.util.Set;
import org.bukkit.GameMode;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.Event;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.mechanic.PvpServer;

class BukkitPvpServerTest {

    private final Set<Entity> owned = new HashSet<>();
    private final Set<InventoryView> containers = new HashSet<>();
    private final BukkitPvpServer server = new BukkitPvpServer(owned::contains, view -> !containers.contains(view));
    private final Player player = mock(Player.class);
    private final InventoryView view = mock(InventoryView.class);
    private final Inventory grid = mock(Inventory.class);
    private final ItemStack cursor = mock(ItemStack.class);

    BukkitPvpServerTest() {
        when(player.getGameMode()).thenReturn(GameMode.SURVIVAL);
        when(player.getOpenInventory()).thenReturn(view);
        when(player.getItemOnCursor()).thenReturn(cursor);
        when(view.getTopInventory()).thenReturn(grid);
        when(cursor.isEmpty()).thenReturn(true);
        when(grid.isEmpty()).thenReturn(true);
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
}
