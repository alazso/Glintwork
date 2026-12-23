package so.alaz.glintwork.ce;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.block.Chest;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.InventoryView;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.item.ItemAccess;
import so.alaz.glintwork.item.ItemData;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.Presentation;
import so.alaz.taffy.platform.Scheduler;

/** A server of mocked players and inventories for the sweeps, with a scheduler that runs when told to. */
final class SweepFixture {

    final AtomicBoolean finalized = new AtomicBoolean(true);
    final AtomicBoolean standby = new AtomicBoolean();
    final Set<UUID> busy = new HashSet<>();
    final Set<Location> unowned = new HashSet<>();
    final List<Throwable> errors = new ArrayList<>();
    final CeAliases aliases = CeAliases.load();
    final CeItemFormat format = new CeItemFormat(aliases, () -> !finalized.get(), CeLore.of(aliases));
    final ItemData data = new ItemData(format);
    final ItemAccess access = new ItemAccess(data, new Quiet());
    final CeConversion conversion = new CeConversion(format, data, access, finalized::get,
        (source, error) -> errors.add(error));
    final Scheduler scheduler = mock(Scheduler.class);
    final Server server = mock(Server.class);
    final CeSweepStats stats = new CeSweepStats();
    final CeSweeps sweeps = new CeSweeps(scheduler, server, conversion, finalized::get, standby::get,
        busy::contains, stats);
    final List<Player> online = new ArrayList<>();
    final Map<ScheduledTask, Runnable> steps = new LinkedHashMap<>();
    final Map<Player, Runnable> retirements = new LinkedHashMap<>();
    final Map<Inventory, ItemStack[]> contents = new LinkedHashMap<>();
    final Map<Player, Inventory> tops = new LinkedHashMap<>();
    final Set<Player> active = new HashSet<>();
    @Nullable Runnable refill;
    boolean refuseTasks;

    SweepFixture() {
        access.standDown(standby::get);
        doReturn(online).when(server).getOnlinePlayers();
        when(server.isOwnedByCurrentRegion(any(Location.class)))
            .thenAnswer(call -> !unowned.contains(call.getArgument(0, Location.class)));
        when(server.isOwnedByCurrentRegion(any(Entity.class))).thenReturn(true);
        doAnswer(call -> {
            call.getArgument(1, Runnable.class).run();
            return null;
        }).when(scheduler).entity(any(Entity.class), any(Runnable.class));
        when(scheduler.repeatingEntity(any(Entity.class), any(Runnable.class), any(Runnable.class),
            any(Duration.class), any(Duration.class))).thenAnswer(call -> {
                if (refuseTasks) {
                    return null;
                }
                ScheduledTask task = mock(ScheduledTask.class);
                when(task.cancel()).thenAnswer(cancelled -> {
                    steps.remove(task);
                    return ScheduledTask.CancelledState.CANCELLED_BY_CALLER;
                });
                steps.put(task, call.getArgument(1, Runnable.class));
                retirements.put(call.getArgument(0, Player.class), call.getArgument(2, Runnable.class));
                return task;
            });
        when(scheduler.repeatingGlobal(any(Runnable.class), any(Duration.class), any(Duration.class)))
            .thenAnswer(call -> {
                refill = call.getArgument(0, Runnable.class);
                ScheduledTask task = mock(ScheduledTask.class);
                when(task.cancel()).thenAnswer(cancelled -> {
                    refill = null;
                    return ScheduledTask.CancelledState.CANCELLED_BY_CALLER;
                });
                return task;
            });
    }

    /** An online player with an empty inventory and ender chest and no menu open. */
    Player player(int number) {
        Player player = mock(Player.class);
        PlayerInventory inventory = inventory(PlayerInventory.class, 41, player);
        Inventory ender = inventory(Inventory.class, 27, player);
        Inventory crafting = inventory(CraftingInventory.class, 5, player);
        InventoryView view = mock(InventoryView.class);
        when(player.getUniqueId()).thenReturn(new UUID(0, number));
        when(player.getInventory()).thenReturn(inventory);
        when(player.getEnderChest()).thenReturn(ender);
        when(player.getOpenInventory()).thenReturn(view);
        when(view.getTopInventory()).thenAnswer(call -> tops.getOrDefault(player, crafting));
        when(player.hasActiveItem()).thenAnswer(call -> active.contains(player));
        online.add(player);
        return player;
    }

    /** A chest block with {@code size} empty slots. */
    Inventory chest(int size) {
        Inventory chest = inventory(Inventory.class, size, mock(Chest.class));
        when(chest.getLocation()).thenReturn(new Location(null, contents.size(), 64, 0));
        return chest;
    }

    /** An inventory whose items are held in an array. */
    <T extends Inventory> T inventory(Class<T> kind, int size, @Nullable InventoryHolder holder) {
        T inventory = mock(kind);
        ItemStack[] slots = new ItemStack[size];
        contents.put(inventory, slots);
        when(inventory.getSize()).thenReturn(size);
        when(inventory.getHolder(false)).thenReturn(holder);
        when(inventory.getItem(anyInt())).thenAnswer(call -> slots[call.getArgument(0, Integer.class)]);
        doAnswer(call -> {
            slots[call.getArgument(0, Integer.class)] = call.getArgument(1, ItemStack.class);
            return null;
        }).when(inventory).setItem(anyInt(), any());
        return inventory;
    }

    /** Makes {@code top} the menu {@code player} sees, or closes the menu with {@code null}. */
    void show(Player player, @Nullable Inventory top) {
        if (top == null) {
            tops.remove(player);
        } else {
            tops.put(player, top);
        }
    }

    /** Runs one tick: the refill of the server budget, then the sweep of each player. */
    void tick() {
        Runnable global = refill;
        if (global != null) {
            global.run();
        }
        new ArrayList<>(steps.values()).forEach(Runnable::run);
    }

    /** Runs ticks until no sweep is left, and gives their number. */
    int settle() {
        int ticks = 0;
        while (!steps.isEmpty() && ticks < 1000) {
            tick();
            ticks++;
        }
        return ticks;
    }

    /** A presentation that shows nothing. */
    static final class Quiet implements Presentation {

        @Override
        public void present(ItemStack item, ItemState state) {
        }

        @Override
        public boolean arrange(ItemStack item, ItemState state) {
            return false;
        }

        @Override
        public void recount(ItemStack item, ItemState state) {
        }

        @Override
        public boolean edited(ItemStack item) {
            return false;
        }
    }
}
