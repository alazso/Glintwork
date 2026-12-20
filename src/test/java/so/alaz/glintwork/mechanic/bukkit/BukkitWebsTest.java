package so.alaz.glintwork.mechanic.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

import com.destroystokyo.paper.event.block.BlockDestroyEvent;
import io.papermc.paper.event.block.BlockBreakBlockEvent;
import java.lang.reflect.Method;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;
import org.bukkit.Bukkit;
import org.bukkit.Chunk;
import org.bukkit.ExplosionResult;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.data.BlockData;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Item;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockExplodeEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityExplodeEvent;
import org.bukkit.event.world.ChunkLoadEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.mechanic.WebLedger.Replaced;
import so.alaz.glintwork.mechanic.WebLedger.Spot;
import so.alaz.taffy.platform.Scheduler;

/** The listeners of the webs, given the events the server fires as it fires them, with another plugin among them. */
class BukkitWebsTest {

    private static final Duration FIVE = Duration.ofSeconds(5);
    private static final Consumer<Event> NOBODY = event -> { };
    private static final Consumer<Event> CANCELS = event -> ((Cancellable) event).setCancelled(true);

    private final UUID id = UUID.randomUUID();
    private final World world = mock(World.class);
    private final Chunk chunk = mock(Chunk.class);
    private final PersistentDataContainer data = mock(PersistentDataContainer.class);
    private final Player player = mock(Player.class);
    private final ProjectileStats stats = new ProjectileStats();
    private final Spot spot = new Spot(id, 5, 64, 5);
    private long[] records;
    private MockedStatic<Bukkit> bukkit;
    private BukkitWebs webs;

    @BeforeEach
    void setUp() {
        when(world.getUID()).thenReturn(id);
        when(world.isChunkLoaded(0, 0)).thenReturn(true);
        when(world.getChunkAt(0, 0, false)).thenReturn(chunk);
        when(chunk.getPersistentDataContainer()).thenReturn(data);
        when(data.get(any(NamespacedKey.class), eq(PersistentDataType.LONG_ARRAY))).thenAnswer(call -> records);
        doAnswer(call -> {
            records = call.getArgument(2);
            return null;
        }).when(data).set(any(NamespacedKey.class), eq(PersistentDataType.LONG_ARRAY), any());
        doAnswer(call -> {
            records = null;
            return null;
        }).when(data).remove(any(NamespacedKey.class));
        bukkit = mockStatic(Bukkit.class);
        bukkit.when(() -> Bukkit.getWorld(id)).thenReturn(world);
        bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(world, 0, 0)).thenReturn(true);
        webs = new BukkitWebs(mock(Scheduler.class), mock(Server.class), () -> Instant.ofEpochMilli(1_000_000), stats);
        webs.ledger().placed(spot, FIVE, Replaced.AIR);
    }

    @AfterEach
    void tearDown() {
        bukkit.close();
    }

    /** The block of {@code type} at {@code x}, 64, 5. */
    private Block block(int x, Material type) {
        Block block = mock(Block.class);
        when(block.getWorld()).thenReturn(world);
        when(block.getX()).thenReturn(x);
        when(block.getY()).thenReturn(64);
        when(block.getZ()).thenReturn(5);
        when(block.getType()).thenReturn(type);
        return block;
    }

    /** The destroy event the server fires for {@code block} before it destroys it with its drops. */
    private static BlockDestroyEvent destroy(Block block) {
        return new BlockDestroyEvent(block, mock(BlockData.class), mock(BlockData.class), 0, true);
    }

    /** A state of a block of {@code type}. */
    private static BlockState state(Material type) {
        BlockState state = mock(BlockState.class);
        when(state.getType()).thenReturn(type);
        return state;
    }

    /**
     * The drop event of one item that follows a break by the player of the block at {@code x}, 64, 5, which is air
     * now and was of {@code type} before.
     */
    private BlockDropItemEvent dropped(int x, Material type) {
        return new BlockDropItemEvent(block(x, Material.AIR), state(type), player,
            new ArrayList<>(List.of(mock(Item.class))));
    }

    /** The event of a piston or a fluid that destroys {@code block}, with one drop. */
    private static BlockBreakBlockEvent destroyedBy(Block block) {
        return new BlockBreakBlockEvent(block, mock(Block.class), new ArrayList<>(List.of(mock(ItemStack.class))));
    }

    /** A break a plugin fires to test whether a player may break a block. */
    private static final class TestBreak extends BlockBreakEvent {

        TestBreak(Block block, Player player) {
            super(block, player);
        }
    }

    /** A place of stone by the player at {@code x}, 64, 5 over a block of {@code replaced}. */
    private BlockPlaceEvent place(int x, Material replaced) {
        return new BlockPlaceEvent(block(x, Material.STONE), state(replaced), mock(Block.class),
            mock(ItemStack.class), player, true, EquipmentSlot.HAND);
    }

    /** Fires the blast of an entity and the blast of a block over {@code blocks}; gives what each still destroys. */
    private List<List<Block>> blasts(Block... blocks) throws ReflectiveOperationException {
        EntityExplodeEvent creeper = new EntityExplodeEvent(mock(Entity.class), new Location(world, 5, 64, 5),
            new ArrayList<>(List.of(blocks)), 1, ExplosionResult.DESTROY);
        BlockExplodeEvent bed = new BlockExplodeEvent(block(9, Material.AIR), state(Material.RED_BED),
            new ArrayList<>(List.of(blocks)), 1, ExplosionResult.DESTROY);
        post(creeper, NOBODY);
        post(bed, NOBODY);
        return List.of(creeper.blockList(), bed.blockList());
    }

    /**
     * Passes {@code event} to every handler of the webs that takes it, as the server does: by priority, and not to a
     * handler that ignores cancelled events while the event is cancelled. {@code plugin} handles it at normal
     * priority, as another plugin does.
     */
    private void post(Event event, Consumer<Event> plugin) throws ReflectiveOperationException {
        for (EventPriority priority : EventPriority.values()) {
            if (priority == EventPriority.NORMAL) {
                plugin.accept(event);
            }
            for (Method method : BukkitWebs.class.getMethods()) {
                EventHandler handler = method.getAnnotation(EventHandler.class);
                if (handler != null && handler.priority() == priority && method.getParameterTypes()[0].isInstance(event)
                    && !(handler.ignoreCancelled() && event instanceof Cancellable cancellable
                        && cancellable.isCancelled())) {
                    method.invoke(webs, event);
                }
            }
        }
    }

    /** The counts of the line on web drops stopped. */
    private String drops() {
        return stats.lines().stream().filter(line -> line.label().equals("Web drops stopped")).findFirst()
            .orElseThrow().value();
    }

    @Test
    void aRecordedWebAWitherOrACommandDestroysDropsNothingAndIsForgotten() throws ReflectiveOperationException {
        assertThat(records).hasSize(3);
        BlockDestroyEvent destroyed = destroy(block(5, Material.COBWEB));

        post(destroyed, NOBODY);

        assertThat(destroyed.willDrop()).isFalse();
        assertThat(destroyed.isCancelled()).isFalse();
        assertThat(webs.ledger().recorded(spot)).isFalse();
        assertThat(records).isNull();
        assertThat(drops()).matches("0 broken by a player, 1 broken by [a-z, ]+, 0 kept from a blast");
    }

    @Test
    void aDestroyAnotherPluginCancelsKeepsTheRecordAndCountsNothing() throws ReflectiveOperationException {
        BlockDestroyEvent kept = destroy(block(5, Material.COBWEB));

        post(kept, CANCELS);

        assertThat(kept.willDrop()).isFalse();
        assertThat(webs.ledger().recorded(spot)).isTrue();
        assertThat(records).hasSize(3);
        assertThat(drops()).matches("0 broken by a player, 0 broken by [a-z, ]+, 0 kept from a blast");
    }

    @Test
    void aDestroyOfAnyOtherBlockKeepsItsDrops() throws ReflectiveOperationException {
        BlockDestroyEvent cobweb = destroy(block(6, Material.COBWEB));
        BlockDestroyEvent stone = destroy(block(7, Material.STONE));

        post(cobweb, NOBODY);
        post(stone, NOBODY);

        assertThat(cobweb.willDrop()).isTrue();
        assertThat(stone.willDrop()).isTrue();
        assertThat(webs.ledger().recorded(spot)).isTrue();
        assertThat(drops()).startsWith("0 broken by a player, 0 ");
    }

    @Test
    void aBreakOfARecordedWebDropsNothingAndCountsOnlyOnceItStood() throws ReflectiveOperationException {
        BlockBreakEvent refused = new BlockBreakEvent(block(5, Material.COBWEB), player);
        BlockBreakEvent stood = new BlockBreakEvent(block(5, Material.COBWEB), player);
        BlockBreakEvent other = new BlockBreakEvent(block(6, Material.COBWEB), player);

        post(refused, CANCELS);
        assertThat(refused.isDropItems()).isFalse();
        assertThat(drops()).startsWith("0 broken by a player, ");

        post(stood, NOBODY);
        post(other, NOBODY);
        assertThat(stood.isDropItems()).isFalse();
        assertThat(other.isDropItems()).isTrue();
        assertThat(drops()).startsWith("1 broken by a player, 0 ");
        assertThat(webs.ledger().recorded(spot)).isTrue();
    }

    @Test
    void aBreakAPluginFiresToTestAPlayerDropsNothingAndCountsNothing() throws ReflectiveOperationException {
        BlockBreakEvent test = new TestBreak(block(5, Material.COBWEB), player);

        post(test, NOBODY);

        assertThat(test.isCancelled()).isFalse();
        assertThat(test.isDropItems()).isFalse();
        assertThat(drops()).startsWith("0 broken by a player, ");
        assertThat(webs.ledger().recorded(spot)).isTrue();
    }

    @Test
    void anotherPluginSeesABreakOfARecordedWebDropNothing() throws ReflectiveOperationException {
        BlockBreakEvent web = new BlockBreakEvent(block(5, Material.COBWEB), player);
        List<Boolean> seen = new ArrayList<>();

        post(web, event -> seen.add(((BlockBreakEvent) event).isDropItems()));

        assertThat(seen).containsExactly(false);
    }

    @Test
    void theItemsOfARecordedWebAreClearedBeforeAnotherPluginSeesThem() throws ReflectiveOperationException {
        BlockDropItemEvent web = dropped(5, Material.COBWEB);
        List<Integer> seen = new ArrayList<>();

        post(web, event -> seen.add(((BlockDropItemEvent) event).getItems().size()));

        assertThat(web.getItems()).isEmpty();
        assertThat(seen).containsExactly(0);
        assertThat(webs.ledger().recorded(spot)).isTrue();
    }

    @Test
    void theItemsOfAnUnrecordedCobwebOrOfAnotherBlockAtARecordedSpotStay() throws ReflectiveOperationException {
        BlockDropItemEvent cobweb = dropped(6, Material.COBWEB);
        BlockDropItemEvent stone = dropped(5, Material.STONE);

        post(cobweb, NOBODY);
        post(stone, NOBODY);

        assertThat(cobweb.getItems()).hasSize(1);
        assertThat(stone.getItems()).hasSize(1);
    }

    @Test
    void aRecordedWebAPistonOrAFluidDestroysDropsNothingAndIsForgotten() throws ReflectiveOperationException {
        BlockBreakBlockEvent cobweb = destroyedBy(block(6, Material.COBWEB));
        post(cobweb, NOBODY);
        assertThat(cobweb.getDrops()).hasSize(1);
        assertThat(webs.ledger().recorded(spot)).isTrue();

        BlockBreakBlockEvent web = destroyedBy(block(5, Material.COBWEB));
        post(web, NOBODY);
        assertThat(web.getDrops()).isEmpty();
        assertThat(webs.ledger().recorded(spot)).isFalse();
        assertThat(records).isNull();
    }

    @Test
    void anotherBlockAPistonOrAFluidDestroysAtARecordedSpotKeepsItsDrops() throws ReflectiveOperationException {
        BlockBreakBlockEvent stone = destroyedBy(block(5, Material.STONE));

        post(stone, NOBODY);

        assertThat(stone.getDrops()).hasSize(1);
        assertThat(webs.ledger().recorded(spot)).isFalse();
    }

    @Test
    void aBlastLeavesARecordedWebAndTakesEveryOtherBlock() throws ReflectiveOperationException {
        Block web = block(5, Material.COBWEB);
        Block cobweb = block(6, Material.COBWEB);
        Block stone = block(7, Material.STONE);

        List<List<Block>> left = blasts(web, cobweb, stone);

        assertThat(left).allSatisfy(blocks -> assertThat(blocks).containsExactly(cobweb, stone));
        assertThat(webs.ledger().recorded(spot)).isTrue();
    }

    @Test
    void aBlastTakesAnotherBlockAtARecordedSpot() throws ReflectiveOperationException {
        Block stone = block(5, Material.STONE);

        List<List<Block>> left = blasts(stone);

        assertThat(left).allSatisfy(blocks -> assertThat(blocks).containsExactly(stone));
    }

    @Test
    void aPlaceOverAnotherBlockThanACobwebForgetsTheRecordedWebOnceItStood() throws ReflectiveOperationException {
        post(place(5, Material.AIR), CANCELS);
        assertThat(webs.ledger().recorded(spot)).isTrue();

        post(place(5, Material.COBWEB), NOBODY);
        assertThat(webs.ledger().recorded(spot)).isTrue();
        assertThat(records).hasSize(3);

        post(place(5, Material.AIR), NOBODY);
        assertThat(webs.ledger().recorded(spot)).isFalse();
        assertThat(records).isNull();
    }

    @Test
    void aWebRecordedInAChunkThatLoadsDropsNothing() throws ReflectiveOperationException {
        webs = new BukkitWebs(mock(Scheduler.class), mock(Server.class), () -> Instant.ofEpochMilli(1_000_000), stats);
        when(chunk.getWorld()).thenReturn(world);
        assertThat(webs.ledger().recorded(spot)).isFalse();

        post(new ChunkLoadEvent(chunk, false), NOBODY);
        BlockBreakEvent web = new BlockBreakEvent(block(5, Material.COBWEB), player);
        post(web, NOBODY);

        assertThat(webs.ledger().recorded(spot)).isTrue();
        assertThat(web.isDropItems()).isFalse();
    }

    @Test
    void eachListenerRunsAtItsPriority() {
        Map<String, String> handlers = new TreeMap<>();
        for (Method method : BukkitWebs.class.getMethods()) {
            EventHandler handler = method.getAnnotation(EventHandler.class);
            if (handler != null) {
                String cancelled = handler.ignoreCancelled() ? ", ignoreCancelled" : "";
                handlers.put(method.getName(), handler.priority() + cancelled);
            }
        }

        assertThat(handlers).isEqualTo(Map.ofEntries(
            Map.entry("onChunkLoad", "MONITOR"),
            Map.entry("onChunkUnload", "MONITOR"),
            Map.entry("onPlace", "MONITOR, ignoreCancelled"),
            Map.entry("onBreak", "LOWEST"),
            Map.entry("onBreakStood", "MONITOR, ignoreCancelled"),
            Map.entry("onDrop", "LOWEST"),
            Map.entry("onDestroy", "HIGHEST"),
            Map.entry("onServerDestroy", "HIGHEST"),
            Map.entry("onServerDestroyStood", "MONITOR, ignoreCancelled"),
            Map.entry("onEntityBlast", "HIGHEST, ignoreCancelled"),
            Map.entry("onBlockBlast", "HIGHEST, ignoreCancelled")));
    }
}
