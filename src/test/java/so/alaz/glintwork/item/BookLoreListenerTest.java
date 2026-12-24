package so.alaz.glintwork.item;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.bukkit.Material;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.InventoryCloseEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

/**
 * A survival player with books made before {@code books.chances} changed in the inventory, the ender chest and a
 * chest: which of them the listener replaces, and when.
 */
class BookLoreListenerTest {

    private static final UUID STEVE = new UUID(1, 2);

    private final MemoryItem stale = new MemoryItem(Material.BOOK, 1, new MemoryData());
    private final MemoryItem fresh = new MemoryItem(Material.BOOK, 1, new MemoryData());
    private final MemoryItem sword = new MemoryItem();
    private final Map<Inventory, Map<Integer, ItemStack>> written = new HashMap<>();
    private final List<Runnable> later = new ArrayList<>();
    private boolean standby;
    private boolean busy;
    private final Player player = mock(Player.class);
    private final PlayerInventory inventory = inventory(PlayerInventory.class, 41, Map.of(3, stale, 4, sword));
    private final Inventory enderChest = inventory(Inventory.class, 27, Map.of(26, stale));
    private final Inventory chest = inventory(Inventory.class, 27, Map.of(0, stale, 1, sword));
    private final BookLoreListener listener = new BookLoreListener(item -> item == stale ? fresh : null,
        () -> standby, id -> busy && id.equals(STEVE), top -> top == chest, (who, task) -> later.add(task));

    BookLoreListenerTest() {
        when(player.getUniqueId()).thenReturn(STEVE);
        when(player.getInventory()).thenReturn(inventory);
        when(player.getEnderChest()).thenReturn(enderChest);
    }

    @AfterEach
    void clear() {
        Mockito.framework().clearInlineMocks();
    }

    private <T extends Inventory> T inventory(Class<T> type, int size, Map<Integer, ItemStack> items) {
        T made = mock(type);
        when(made.getSize()).thenReturn(size);
        when(made.getItem(anyInt())).thenAnswer(call -> items.get(call.<Integer>getArgument(0)));
        Mockito.doAnswer(call -> written.computeIfAbsent(made, key -> new HashMap<>())
            .put(call.getArgument(0), call.getArgument(1))).when(made).setItem(anyInt(), any());
        return made;
    }

    private InventoryView view(Inventory top) {
        InventoryView view = mock(InventoryView.class);
        when(view.getPlayer()).thenReturn(player);
        when(view.getTopInventory()).thenReturn(top);
        return view;
    }

    @Test
    void aJoinReplacesTheStaleBooksOfTheInventoryAndTheEnderChestAndNothingElse() {
        listener.onJoin(new PlayerJoinEvent(player, (net.kyori.adventure.text.Component) null));

        assertThat(written).containsOnlyKeys(inventory, enderChest);
        assertThat(written.get(inventory)).containsExactly(Map.entry(3, fresh));
        assertThat(written.get(enderChest)).containsExactly(Map.entry(26, fresh));
    }

    @Test
    void openingAChestReplacesItsStaleBooksAndThoseOfThePlayer() {
        listener.onOpen(new InventoryOpenEvent(view(chest)));

        assertThat(written.get(chest)).containsExactly(Map.entry(0, fresh));
        assertThat(written.get(inventory)).containsExactly(Map.entry(3, fresh));
    }

    @Test
    void openingAMenuThatIsNoContainerLeavesItsItemsAlone() {
        Inventory menu = inventory(Inventory.class, 27, Map.of(5, stale));

        listener.onOpen(new InventoryOpenEvent(view(menu)));

        assertThat(written).doesNotContainKey(menu).containsKey(inventory);
    }

    @Test
    void closingAnInventoryReplacesTheStaleBooksOfThePlayer() {
        listener.onClose(new InventoryCloseEvent(view(chest)));

        assertThat(written).containsOnlyKeys(inventory, enderChest);
    }

    @Test
    void aPlayerWithAnExchangeInFlightKeepsEveryItemAsItIs() {
        busy = true;

        listener.onJoin(new PlayerJoinEvent(player, (net.kyori.adventure.text.Component) null));
        listener.onOpen(new InventoryOpenEvent(view(chest)));
        listener.own(player);

        assertThat(written).isEmpty();
    }

    @Test
    void onStandbyNothingIsReplaced() {
        standby = true;

        listener.onJoin(new PlayerJoinEvent(player, (net.kyori.adventure.text.Component) null));
        listener.onOpen(new InventoryOpenEvent(view(chest)));

        assertThat(written).isEmpty();
        verify(inventory, never()).setItem(anyInt(), any());
    }

    @Test
    void aStaleBookPickedUpIsReplacedOnceItIsInTheInventory() {
        Item dropped = mock(Item.class);
        when(dropped.getItemStack()).thenReturn(stale);
        Item other = mock(Item.class);
        when(other.getItemStack()).thenReturn(sword);

        listener.onPickup(new EntityPickupItemEvent(player, other, 0));
        listener.onPickup(new EntityPickupItemEvent(mock(Zombie.class), dropped, 0));
        assertThat(later).isEmpty();
        listener.onPickup(new EntityPickupItemEvent(player, dropped, 0));

        assertThat(written).isEmpty();
        assertThat(later).hasSize(1);
        later.getFirst().run();
        assertThat(written.get(inventory)).containsExactly(Map.entry(3, fresh));
    }

    @Test
    void selectingAStaleBookReplacesIt() {
        listener.onHeld(new PlayerItemHeldEvent(player, 0, 4));
        assertThat(written).isEmpty();

        listener.onHeld(new PlayerItemHeldEvent(player, 0, 3));

        assertThat(written.get(inventory)).containsExactly(Map.entry(3, fresh));
    }
}
