package so.alaz.glintwork.ce;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.time.Duration;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.BooleanSupplier;
import java.util.function.Predicate;
import org.bukkit.Location;
import org.bukkit.Server;
import org.bukkit.block.Barrel;
import org.bukkit.block.Chest;
import org.bukkit.block.Dispenser;
import org.bukkit.block.DoubleChest;
import org.bukkit.block.Dropper;
import org.bukkit.block.Hopper;
import org.bukkit.block.ShulkerBox;
import org.bukkit.entity.ChestBoat;
import org.bukkit.entity.ChestedHorse;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.entity.minecart.HopperMinecart;
import org.bukkit.entity.minecart.StorageMinecart;
import org.bukkit.inventory.CraftingInventory;
import org.bukkit.inventory.DoubleChestInventory;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.InventoryHolder;
import org.bukkit.inventory.ItemStack;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.Scheduler;

/**
 * Converts the items of online players after the finalize, a bounded number each tick. Every item is touched
 * on the thread of its player: the inventory and the ender chest of the player, and a container while the
 * player has it open and the thread owns it. The sweep of a player waits while the player has an exchange in
 * flight or sees a menu that is no container, no crafting grid and not the player's ender chest. Items inside
 * a shulker box or a bundle that is itself an item are not looked at.
 */
public final class CeSweeps {

    /** The most items converted for one player in one tick. */
    public static final int CONVERSIONS_PER_TICK = 4;
    /** The most slots looked at for one player in one tick. */
    public static final int SLOTS_PER_TICK = 32;
    /** The most items converted on the whole server in one tick. */
    public static final int SERVER_CONVERSIONS_PER_TICK = 40;

    /** The slot of the off hand in the inventory of a player. */
    static final int OFF_HAND = 40;

    private static final Duration TICK = Duration.ofMillis(50);

    private final Scheduler scheduler;
    private final Server server;
    private final CeConversion conversion;
    private final BooleanSupplier finalized;
    private final BooleanSupplier standby;
    private final Predicate<UUID> busy;
    private final CeSweepStats stats;
    private final Map<UUID, Job> jobs = new ConcurrentHashMap<>();
    private final AtomicInteger budget = new AtomicInteger(SERVER_CONVERSIONS_PER_TICK);
    private volatile @Nullable ScheduledTask refill;
    private boolean started;

    /** The sweep of one player. Every field but {@code task} is used on the thread of the player only. */
    private static final class Job {

        private final SweepCursor cursor = new SweepCursor();
        private @Nullable Inventory container;
        private volatile @Nullable ScheduledTask task;
    }

    /**
     * @param scheduler runs the sweep of a player on the thread of that player
     * @param server gives the online players and says whether the thread owns a container
     * @param conversion converts one item
     * @param finalized whether the import is finalized, asked at each call
     * @param standby whether Glintwork stands by, asked at each call
     * @param busy whether a player has an exchange in flight, during which the sweep of that player waits
     * @param stats counts what the sweeps do
     */
    public CeSweeps(Scheduler scheduler, Server server, CeConversion conversion, BooleanSupplier finalized,
                    BooleanSupplier standby, Predicate<UUID> busy, CeSweepStats stats) {
        this.scheduler = scheduler;
        this.server = server;
        this.conversion = conversion;
        this.finalized = finalized;
        this.standby = standby;
        this.busy = busy;
        this.stats = stats;
    }

    /**
     * Starts the refill of the server budget, once each tick. A second call does nothing. Without a refill each
     * player has a budget of its own.
     */
    public synchronized void start() {
        if (started) {
            return;
        }
        started = true;
        refill = scheduler.repeatingGlobal(() -> budget.set(SERVER_CONVERSIONS_PER_TICK), TICK, TICK);
    }

    /** Sweeps every online player. Callable from any thread. */
    public void all() {
        for (Player player : server.getOnlinePlayers()) {
            scheduler.entity(player, () -> own(player));
        }
    }

    /** Looks at the inventory and the ender chest of {@code player}. Call it on the thread of the player. */
    public void own(Player player) {
        Job job = job(player);
        if (job != null) {
            job.cursor.own(player.getInventory().getSize(), player.getEnderChest().getSize());
            run(player, job);
        }
    }

    /**
     * Looks at the container {@code top} that {@code player} opened, when {@link #container} holds for it. Call
     * it on the thread of the player.
     */
    public void opened(Player player, Inventory top) {
        if (!container(top)) {
            return;
        }
        Job job = job(player);
        if (job != null) {
            job.container = top;
            job.cursor.container(top.getSize());
            run(player, job);
        }
    }

    /**
     * Stops looking at the container {@code player} had open, and looks at the inventory and the ender chest
     * of the player. Call it on the thread of the player.
     */
    public void closed(Player player) {
        Job job = jobs.get(player.getUniqueId());
        if (job != null) {
            job.container = null;
            job.cursor.dropContainer();
        }
        own(player);
    }

    /** Ends the sweep of a player who left. */
    public void left(Player player) {
        end(player.getUniqueId(), jobs.get(player.getUniqueId()));
    }

    /** Ends every sweep and the refill of the server budget. */
    public synchronized void close() {
        jobs.forEach(this::end);
        ScheduledTask task = refill;
        if (task != null) {
            task.cancel();
        }
        refill = null;
        started = false;
    }

    /** The number of players whose sweep runs. */
    public int running() {
        return jobs.size();
    }

    /**
     * Whether {@code top} is a container whose items are converted when a player opens it: the inventory of a
     * chest, double chest, barrel, shulker box, dispenser, dropper or hopper block, of a minecart or boat with a
     * chest, of a minecart with a hopper, or of a donkey, mule or llama. The menu of a plugin is none, since
     * no block or entity holds it.
     */
    public static boolean container(Inventory top) {
        InventoryHolder holder = top.getHolder(false);
        return holder instanceof Chest || holder instanceof DoubleChest || holder instanceof Barrel
            || holder instanceof ShulkerBox || holder instanceof Dispenser || holder instanceof Dropper
            || holder instanceof Hopper || holder instanceof StorageMinecart || holder instanceof HopperMinecart
            || holder instanceof ChestBoat || holder instanceof ChestedHorse;
    }

    /**
     * Looks at the next slots of {@code cursor}: at most {@link #SLOTS_PER_TICK} of them, and at most
     * {@link #CONVERSIONS_PER_TICK} of them with a pending item. A pending item takes one of {@code server};
     * with none left the slot is kept for the next call.
     *
     * @param skip whether a slot is passed over without a look at its item
     * @param pending whether the item of a slot is to be converted
     * @param convert converts the item of a slot and says whether it did
     * @param server the conversions left on the whole server in this tick
     */
    static void step(SweepCursor cursor, Predicate<SweepCursor.Slot> skip, Predicate<SweepCursor.Slot> pending,
                     Predicate<SweepCursor.Slot> convert, AtomicInteger server, CeSweepStats stats) {
        int slots = 0;
        int conversions = 0;
        while (slots < SLOTS_PER_TICK && conversions < CONVERSIONS_PER_TICK) {
            SweepCursor.Slot slot = cursor.peek();
            if (slot == null) {
                return;
            }
            if (!skip.test(slot) && pending.test(slot)) {
                if (server.getAndUpdate(left -> left > 0 ? left - 1 : 0) == 0) {
                    return;
                }
                if (convert.test(slot)) {
                    stats.converted();
                } else {
                    stats.left();
                }
                conversions++;
            }
            slots++;
            stats.slot();
            cursor.advance();
        }
    }

    /** The sweep of {@code player}, made when none runs, or {@code null} while nothing may be converted. */
    private @Nullable Job job(Player player) {
        if (!finalized.getAsBoolean() || standby.getAsBoolean()) {
            return null;
        }
        return jobs.computeIfAbsent(player.getUniqueId(), id -> new Job());
    }

    private void run(Player player, Job job) {
        if (job.task != null) {
            return;
        }
        UUID id = player.getUniqueId();
        ScheduledTask task = scheduler.repeatingEntity(player, () -> tick(player, job), () -> jobs.remove(id, job),
            TICK, TICK);
        if (task == null) {
            jobs.remove(id, job);
        } else {
            job.task = task;
        }
    }

    private void end(UUID id, @Nullable Job job) {
        if (job == null) {
            return;
        }
        jobs.remove(id, job);
        ScheduledTask task = job.task;
        if (task != null) {
            task.cancel();
        }
    }

    private void tick(Player player, Job job) {
        UUID id = player.getUniqueId();
        if (!finalized.getAsBoolean() || standby.getAsBoolean()) {
            end(id, job);
            return;
        }
        Inventory top = player.getOpenInventory().getTopInventory();
        Inventory open = job.container;
        if (open != null && !(open.equals(top) && owned(open))) {
            job.container = null;
            job.cursor.dropContainer();
        }
        if (busy.test(id) || !own(player, top) && !container(top)) {
            return;
        }
        step(job.cursor, slot -> slot.area() == SweepCursor.Area.INVENTORY && player.hasActiveItem()
                && (slot.index() == player.getInventory().getHeldItemSlot() || slot.index() == OFF_HAND),
            slot -> conversion.pending(inventory(player, job, slot).getItem(slot.index())),
            slot -> {
                Inventory inventory = inventory(player, job, slot);
                ItemStack item = inventory.getItem(slot.index());
                ItemStack converted = item == null ? null : conversion.convert(item);
                if (converted == null) {
                    return false;
                }
                inventory.setItem(slot.index(), converted);
                return true;
            }, refill == null ? new AtomicInteger(SERVER_CONVERSIONS_PER_TICK) : budget, stats);
        if (job.cursor.done()) {
            end(id, job);
        }
    }

    /**
     * Whether {@code top} is a crafting grid, which a player sees with no menu open and at a crafting table, or
     * the ender chest of {@code player}.
     */
    private static boolean own(Player player, Inventory top) {
        return top instanceof CraftingInventory || top.equals(player.getEnderChest());
    }

    private static Inventory inventory(Player player, Job job, SweepCursor.Slot slot) {
        return switch (slot.area()) {
            case INVENTORY -> player.getInventory();
            case ENDER_CHEST -> player.getEnderChest();
            case CONTAINER -> Objects.requireNonNull(job.container, "container");
        };
    }

    /** Whether the thread owns the block, both blocks or the entity that holds {@code container}. */
    private boolean owned(Inventory container) {
        if (container.getHolder(false) instanceof Entity entity) {
            return server.isOwnedByCurrentRegion(entity);
        }
        if (container instanceof DoubleChestInventory chest) {
            return owned(chest.getLeftSide().getLocation()) && owned(chest.getRightSide().getLocation());
        }
        return owned(container.getLocation());
    }

    private boolean owned(@Nullable Location location) {
        return location != null && server.isOwnedByCurrentRegion(location);
    }
}
