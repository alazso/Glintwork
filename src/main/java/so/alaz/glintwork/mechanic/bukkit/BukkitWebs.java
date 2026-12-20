package so.alaz.glintwork.mechanic.bukkit;

import com.destroystokyo.paper.event.block.BlockDestroyEvent;
import io.papermc.paper.event.block.BlockBreakBlockEvent;
import java.time.Duration;
import java.time.InstantSource;
import java.util.EnumMap;
import java.util.Map;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.BlockData;
import org.bukkit.block.data.Directional;
import org.bukkit.block.data.type.Snow;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.event.world.ChunkUnloadEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import so.alaz.glintwork.definition.ServerMaterials;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.item.ItemData;
import so.alaz.glintwork.mechanic.WebLedger;
import so.alaz.glintwork.mechanic.WebLedger.Replaced;
import so.alaz.glintwork.mechanic.WebLedger.Spot;
import so.alaz.glintwork.mechanic.WebStore;
import so.alaz.glintwork.mechanic.WebView;
import so.alaz.taffy.platform.Scheduler;

/**
 * The webs of Sticky-Shot on the server: their records in the persistent data of their chunks under
 * {@code glintwork:webs}, the tasks that remove them, and the listeners that put back the webs of a chunk that loads
 * and keep a recorded web from dropping string or a cobweb. A chunk is read or written only when it is loaded and
 * the calling thread owns it, and taken only with {@code getChunkAt(x, z, false)}, which neither loads nor generates
 * it. Blocks are changed only with {@code setBlockData}.
 */
public final class BukkitWebs implements WebStore, Listener {

    private static final NamespacedKey KEY = new NamespacedKey(ItemData.NAMESPACE, "webs");
    private static final Duration TICK = Duration.ofMillis(50);
    private static final long[] NONE = new long[0];

    private final Scheduler scheduler;
    private final Server server;
    private final WebLedger ledger;

    /**
     * @param scheduler runs the removals on the thread that owns each web
     * @param server gives the worlds and their loaded chunks
     * @param clock gives the time a record holds
     * @param stats counts the webs
     */
    public BukkitWebs(Scheduler scheduler, Server server, InstantSource clock, ProjectileStats stats) {
        this.scheduler = scheduler;
        this.server = server;
        this.ledger = new WebLedger(this, clock, stats);
    }

    /** The webs that wait to be removed. */
    public WebLedger ledger() {
        return ledger;
    }

    /**
     * Puts back the webs recorded in the chunks that are loaded, whose load this plugin did not see: directly on
     * Paper, and on Folia with one task per chunk on the thread that owns it. Callable from any thread.
     */
    public void sweep() {
        scheduler.global(() -> {
            for (World world : server.getWorlds()) {
                for (Chunk chunk : world.getLoadedChunks()) {
                    if (scheduler.mode() == Scheduler.Mode.FOLIA) {
                        int x = chunk.getX();
                        int z = chunk.getZ();
                        scheduler.region(new Location(world, x << 4, 0, z << 4), () -> swept(world, x, z));
                    } else {
                        load(chunk);
                    }
                }
            }
        });
    }

    /** Removes the webs of the loaded chunks the calling thread owns; the others go at the next load. */
    public void close() {
        ledger.close();
    }

    /** Puts back the webs the chunk records. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkLoad(ChunkLoadEvent event) {
        load(event.getChunk());
    }

    /** Lets go of the webs of the chunk in memory; its records stay for its next load. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onChunkUnload(ChunkUnloadEvent event) {
        Chunk chunk = event.getChunk();
        ledger.unloaded(chunk.getWorld().getUID(), chunk.getX(), chunk.getZ());
    }

    /** Forgets a recorded web whose spot took a block other than a cobweb, which means the web was gone. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onPlace(BlockPlaceEvent event) {
        Spot spot = Spot.of(event.getBlock());
        if (ledger.recorded(spot)) {
            ledger.placedOver(spot, ServerMaterials.id(event.getBlockReplacedState().getType()));
        }
    }

    /**
     * Takes the drops away from a recorded web a player breaks, before any other plugin sees them, also from a break
     * a plugin cancels later.
     */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onBreak(BlockBreakEvent event) {
        Block block = event.getBlock();
        if (ledger.dropped(Spot.of(block), ServerMaterials.id(block.getType()))) {
            event.setDropItems(false);
        }
    }

    /**
     * Counts the break of a recorded web by a player, once it stood. A subclass of {@link BlockBreakEvent}, which
     * plugins fire to test whether a player may break a block, is not counted.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBreakStood(BlockBreakEvent event) {
        if (event.getClass() != BlockBreakEvent.class) {
            return;
        }
        Block block = event.getBlock();
        ledger.broken(Spot.of(block), ServerMaterials.id(block.getType()));
    }

    /** Clears the items a recorded web would still drop. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDrop(BlockDropItemEvent event) {
        if (ledger.dropped(Spot.of(event.getBlock()), ServerMaterials.id(event.getBlockState().getType()))) {
            event.getItems().clear();
        }
    }

    /** Clears the drops of a recorded web a piston or a fluid destroys, and forgets it. */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDestroy(BlockBreakBlockEvent event) {
        Block block = event.getBlock();
        if (ledger.destroyed(Spot.of(block), ServerMaterials.id(block.getType()))) {
            event.getDrops().clear();
        }
    }

    /**
     * Takes the drops away from a recorded web the server destroys with its destroy event, as a wither, a command in
     * {@code destroy} mode and the making of the End platform do.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onServerDestroy(BlockDestroyEvent event) {
        Block block = event.getBlock();
        if (ledger.dropped(Spot.of(block), ServerMaterials.id(block.getType()))) {
            event.setWillDrop(false);
        }
    }

    /** Forgets a recorded web the server destroys, once the destroy stood, and counts it. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onServerDestroyStood(BlockDestroyEvent event) {
        Block block = event.getBlock();
        ledger.destroyed(Spot.of(block), ServerMaterials.id(block.getType()));
    }

    /** Keeps the recorded webs out of the blast of an entity. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onEntityBlast(EntityExplodeEvent event) {
        event.blockList().removeIf(block -> ledger.blasted(Spot.of(block), ServerMaterials.id(block.getType())));
    }

    /** Keeps the recorded webs out of the blast of a block. */
    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onBlockBlast(BlockExplodeEvent event) {
        event.blockList().removeIf(block -> ledger.blasted(Spot.of(block), ServerMaterials.id(block.getType())));
    }

    @Override
    public WebView view(Block spot) {
        World world = spot.getWorld();
        int x = spot.getX();
        int y = spot.getY();
        int z = spot.getZ();
        Map<BlockFace, WebView.Cell> around = new EnumMap<>(BlockFace.class);
        for (BlockFace face : WebView.FACES) {
            around.put(face, cell(world, x + face.getModX(), y + face.getModY(), z + face.getModZ()));
        }
        return new WebView(cell(world, x, y, z), around);
    }

    @Override
    public BlockData cobweb() {
        return Material.COBWEB.createBlockData();
    }

    @Override
    public ItemStack item() {
        return ItemStack.of(Material.COBWEB);
    }

    @Override
    public boolean ready(Spot spot) {
        World world = Bukkit.getWorld(spot.world());
        return world != null && readable(world, spot.chunkX(), spot.chunkZ());
    }

    @Override
    public String type(Spot spot) {
        return ServerMaterials.id(block(spot).getType());
    }

    @Override
    public long[] records(Spot spot) {
        long[] records = container(spot).get(KEY, PersistentDataType.LONG_ARRAY);
        return records == null ? NONE : records;
    }

    @Override
    public void records(Spot spot, long[] records) {
        PersistentDataContainer container = container(spot);
        if (records.length == 0) {
            container.remove(KEY);
        } else {
            container.set(KEY, PersistentDataType.LONG_ARRAY, records);
        }
    }

    @Override
    public boolean supports(Spot spot, Replaced replaced) {
        return data(replaced).isSupported(block(spot));
    }

    @Override
    public void set(Spot spot, Replaced replaced) {
        World world = world(spot);
        boolean updates = true;
        for (BlockFace face : WebView.SIDES) {
            updates &= readable(world, (spot.x() + face.getModX()) >> 4, (spot.z() + face.getModZ()) >> 4);
        }
        block(spot).setBlockData(data(replaced), updates);
    }

    @Override
    public void later(Spot spot, Duration delay, Runnable task) {
        World world = Bukkit.getWorld(spot.world());
        if (world == null) {
            task.run();
            return;
        }
        scheduler.delayedRegion(new Location(world, spot.x(), spot.y(), spot.z()), task,
            delay.compareTo(TICK) < 0 ? TICK : delay);
    }

    private void swept(World world, int x, int z) {
        if (readable(world, x, z)) {
            load(world.getChunkAt(x, z, false));
        }
    }

    private void load(Chunk chunk) {
        long[] records = chunk.getPersistentDataContainer().get(KEY, PersistentDataType.LONG_ARRAY);
        if (records != null && records.length > 0) {
            ledger.loaded(chunk.getWorld().getUID(), records);
        }
    }

    /** Whether the calling thread owns the chunk and it is loaded; ownership is asked first. */
    private static boolean readable(World world, int cx, int cz) {
        return Bukkit.isOwnedByCurrentRegion(world, cx, cz) && world.isChunkLoaded(cx, cz);
    }

    private static WebView.Cell cell(World world, int x, int y, int z) {
        if (y < world.getMinHeight() || y >= world.getMaxHeight()) {
            return WebView.Cell.of(ServerMaterials.id(Material.VOID_AIR));
        }
        if (!readable(world, x >> 4, z >> 4)) {
            return WebView.Cell.UNREAD;
        }
        BlockData data = world.getBlockAt(x, y, z).getBlockData();
        return new WebView.Cell(true, ServerMaterials.id(data.getMaterial()),
            data instanceof Snow snow ? snow.getLayers() : 0,
            data instanceof Directional directional ? directional.getFacing() : null);
    }

    private static BlockData data(Replaced replaced) {
        return switch (replaced) {
            case AIR -> Material.AIR.createBlockData();
            case CAVE_AIR -> Material.CAVE_AIR.createBlockData();
            case SHORT_GRASS -> Material.SHORT_GRASS.createBlockData();
            case FERN -> Material.FERN.createBlockData();
            case SHORT_DRY_GRASS -> Material.SHORT_DRY_GRASS.createBlockData();
            case SNOW -> Material.SNOW.createBlockData();
        };
    }

    private static World world(Spot spot) {
        World world = Bukkit.getWorld(spot.world());
        if (world == null) {
            throw new IllegalStateException("the world of a ready spot is gone");
        }
        return world;
    }

    private static Block block(Spot spot) {
        return world(spot).getBlockAt(spot.x(), spot.y(), spot.z());
    }

    private static PersistentDataContainer container(Spot spot) {
        World world = world(spot);
        int cx = spot.chunkX();
        int cz = spot.chunkZ();
        return world.getChunkAt(cx, cz, false).getPersistentDataContainer();
    }
}
