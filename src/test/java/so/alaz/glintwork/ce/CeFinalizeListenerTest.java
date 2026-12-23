package so.alaz.glintwork.ce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;

class CeFinalizeListenerTest {

    private final SweepFixture server = new SweepFixture();
    private final CeFinalizeListener listener = new CeFinalizeListener(server.sweeps, server.conversion,
        server.finalized::get);
    private final Player steve = server.player(1);

    private PlayerJoinEvent join() {
        PlayerJoinEvent event = mock(PlayerJoinEvent.class);
        when(event.getPlayer()).thenReturn(steve);
        return event;
    }

    private InventoryOpenEvent open(Inventory top) {
        InventoryOpenEvent event = mock(InventoryOpenEvent.class);
        when(event.getPlayer()).thenReturn(steve);
        when(event.getInventory()).thenReturn(top);
        server.show(steve, top);
        return event;
    }

    private InventoryCloseEvent close() {
        InventoryCloseEvent event = mock(InventoryCloseEvent.class);
        when(event.getPlayer()).thenReturn(steve);
        server.show(steve, null);
        return event;
    }

    private EntityPickupItemEvent pickup(ItemStack stack) {
        Item dropped = mock(Item.class);
        when(dropped.getItemStack()).thenReturn(stack);
        EntityPickupItemEvent event = mock(EntityPickupItemEvent.class);
        when(event.getEntity()).thenReturn(steve);
        when(event.getItem()).thenReturn(dropped);
        return event;
    }

    private PlayerItemHeldEvent held(int slot) {
        PlayerItemHeldEvent event = mock(PlayerItemHeldEvent.class);
        when(event.getPlayer()).thenReturn(steve);
        when(event.getNewSlot()).thenReturn(slot);
        return event;
    }

    private PlayerInteractEvent click(@Nullable ItemStack item) {
        PlayerInteractEvent event = mock(PlayerInteractEvent.class);
        when(event.getPlayer()).thenReturn(steve);
        when(event.getItem()).thenReturn(item);
        return event;
    }

    private boolean crazy(@Nullable ItemStack item) {
        return item != null && CeItems.READ_KEYS.stream().anyMatch(item.getPersistentDataContainer()::has);
    }

    @Test
    void beforeTheFinalizeNoEventStartsASweep() {
        server.finalized.set(false);
        steve.getInventory().setItem(3, CeItems.fixture("items/book"));
        Inventory chest = server.chest(27);
        PlayerQuitEvent quit = mock(PlayerQuitEvent.class);
        when(quit.getPlayer()).thenReturn(steve);

        listener.onJoin(join());
        listener.onOpen(open(chest));
        listener.onClose(close());
        listener.onPickup(pickup(CeItems.fixture("items/book")));
        listener.onHeld(held(3));
        listener.onInteract(click(CeItems.fixture("items/book")));
        listener.onQuit(quit);

        assertThat(server.sweeps.running()).isZero();
        assertThat(server.steps).isEmpty();
        assertThat(crazy(steve.getInventory().getItem(3))).isTrue();
    }

    @Test
    void aJoinSweepsTheInventoryAndTheEnderChest() {
        steve.getInventory().setItem(39, CeItems.fixture("items/enchanted-item"));
        steve.getEnderChest().setItem(26, CeItems.fixture("items/book"));

        listener.onJoin(join());
        server.settle();

        assertThat(crazy(steve.getInventory().getItem(39))).isFalse();
        assertThat(crazy(steve.getEnderChest().getItem(26))).isFalse();
        assertThat(server.stats.convertedCount()).isEqualTo(2);
    }

    @Test
    void anOpenedChestIsSweptAndAMenuOfAPluginIsNot() {
        Inventory chest = server.chest(27);
        chest.setItem(5, CeItems.fixture("items/book"));
        Inventory menu = server.inventory(Inventory.class, 27, mock(InventoryHolder.class));
        menu.setItem(5, CeItems.fixture("items/book"));

        listener.onOpen(open(menu));
        assertThat(server.sweeps.running()).isZero();
        listener.onOpen(open(chest));
        server.settle();

        assertThat(crazy(chest.getItem(5))).isFalse();
        assertThat(crazy(menu.getItem(5))).isTrue();
    }

    @Test
    void openingTheOwnEnderChestSweepsThePlayer() {
        steve.getEnderChest().setItem(0, CeItems.fixture("items/book"));

        listener.onOpen(open(steve.getEnderChest()));
        server.settle();

        assertThat(crazy(steve.getEnderChest().getItem(0))).isFalse();
    }

    @Test
    void aViewerWhoIsNoPlayerStartsNothing() {
        InventoryOpenEvent opened = mock(InventoryOpenEvent.class);
        InventoryCloseEvent closed = mock(InventoryCloseEvent.class);
        EntityPickupItemEvent picked = mock(EntityPickupItemEvent.class);
        when(picked.getEntity()).thenReturn(mock(Zombie.class));

        listener.onOpen(opened);
        listener.onClose(closed);
        listener.onPickup(picked);

        assertThat(server.sweeps.running()).isZero();
    }

    @Test
    void closingAnInventorySweepsThePlayer() {
        steve.getInventory().setItem(8, CeItems.fixture("items/scroll-white"));

        listener.onClose(close());
        server.settle();

        assertThat(crazy(steve.getInventory().getItem(8))).isFalse();
    }

    @Test
    void anItemPickedUpSelectedOrUsedStartsASweepOnlyWhenItIsStillToBeConverted() {
        listener.onPickup(pickup(CeItems.fixture("items/dust-failed")));
        listener.onHeld(held(4));
        listener.onInteract(click(null));
        listener.onInteract(click(CeItems.fixture("items/dust-failed")));
        assertThat(server.sweeps.running()).isZero();

        listener.onPickup(pickup(CeItems.fixture("items/dust-success")));
        assertThat(server.sweeps.running()).isEqualTo(1);
        server.settle();
        steve.getInventory().setItem(4, CeItems.fixture("items/slot-crystal"));
        listener.onHeld(held(4));
        assertThat(server.sweeps.running()).isEqualTo(1);
        server.settle();
        assertThat(crazy(steve.getInventory().getItem(4))).isFalse();
        steve.getInventory().setItem(7, CeItems.fixture("items/xp-bottle"));
        listener.onInteract(click(steve.getInventory().getItem(7)));
        server.settle();

        assertThat(crazy(steve.getInventory().getItem(7))).isFalse();
    }

    @Test
    void aQuitEndsTheSweep() {
        steve.getInventory().setItem(0, CeItems.fixture("items/book"));
        PlayerQuitEvent quit = mock(PlayerQuitEvent.class);
        when(quit.getPlayer()).thenReturn(steve);
        listener.onJoin(join());

        listener.onQuit(quit);

        assertThat(server.sweeps.running()).isZero();
        assertThat(server.steps).isEmpty();
        assertThat(crazy(steve.getInventory().getItem(0))).isTrue();
    }
}
