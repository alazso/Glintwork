package so.alaz.glintwork.engine.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.drop.bukkit.BukkitDrops;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.DropBox;
import so.alaz.glintwork.engine.Held;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Pipeline;

class TriggerListenerTest {

    private static <T extends LivingEntity> T shooter(Class<T> type, boolean valid, boolean online) {
        return type.cast(Proxy.newProxyInstance(TriggerListenerTest.class.getClassLoader(), new Class<?>[] {type},
            (proxy, method, arguments) -> switch (method.getName()) {
                case "isValid" -> valid;
                case "isOnline" -> online;
                default -> throw new UnsupportedOperationException(method.getName());
            }));
    }

    @Test
    void aShooterThatDiedOrWasRemovedIsGone() {
        assertThat(TriggerListener.gone(shooter(LivingEntity.class, true, false))).isFalse();
        assertThat(TriggerListener.gone(shooter(LivingEntity.class, false, false))).isTrue();
    }

    @Test
    void aPlayerWhoLeftTheServerIsGone() {
        assertThat(TriggerListener.gone(shooter(Player.class, true, true))).isFalse();
        assertThat(TriggerListener.gone(shooter(Player.class, true, false))).isTrue();
        assertThat(TriggerListener.gone(shooter(Player.class, false, true))).isFalse();
    }

    private final Pipeline pipeline = mock(Pipeline.class);
    private final EquipmentReader equipment = mock(EquipmentReader.class);
    private final BukkitDrops drops = mock(BukkitDrops.class);
    private final Player player = mock(Player.class);
    private final BlockDropItemEvent event = mock(BlockDropItemEvent.class);
    private final TriggerListener listener = new TriggerListener(pipeline, equipment, () -> null, null,
        (digger, block) -> null, drops);

    private final AtomicInteger digs = new AtomicInteger();
    private final TriggerListener mined = new TriggerListener(pipeline, equipment, () -> null, null,
        (digger, block) -> {
            digs.incrementAndGet();
            return BlockFace.UP;
        }, drops);

    @Test
    @SuppressWarnings("unchecked")
    void aBlockDropFiresWithItsBoxThenAppliesIt() {
        List<Held> held = List.of(new Held(Slot.MAIN_HAND, List.of()));
        DropBox box = new DropBox("iron_ore", false, false, true, true);
        Block block = mock(Block.class);
        List<Item> items = new ArrayList<>();
        when(event.getPlayer()).thenReturn(player);
        when(event.getBlock()).thenReturn(block);
        when(event.getItems()).thenReturn(items);
        when(pipeline.wants(BuiltInTriggers.BLOCK_DROP)).thenReturn(true);
        when(equipment.held(player)).thenReturn(held);
        when(drops.box(event)).thenReturn(box);

        listener.onBlockDrop(event);

        ArgumentCaptor<Consumer<Activation>> seed = ArgumentCaptor.forClass(Consumer.class);
        InOrder order = inOrder(drops, pipeline);
        order.verify(drops).box(event);
        order.verify(pipeline).fire(eq(BuiltInTriggers.BLOCK_DROP), eq(player), eq(held), seed.capture());
        order.verify(drops).apply(event, box);

        Activation activation = mock(Activation.class, RETURNS_SELF);
        seed.getValue().accept(activation);
        verify(activation).set(Keys.EVENT, event);
        verify(activation).set(Keys.BLOCK, block);
        verify(activation).set(Keys.DROPS, items);
        verify(activation).set(Keys.BROKEN, "iron_ore");
        verify(activation).set(Keys.DROP_BOX, box);
    }

    @Test
    void aCancelledBreakUsesUpTheDigRecordAndFiresNothing() {
        BlockBreakEvent dug = new BlockBreakEvent(mock(Block.class), player);
        dug.setCancelled(true);
        when(pipeline.wants(BuiltInTriggers.BLOCK_MINED)).thenReturn(true);

        mined.onBlockMined(dug);
        assertThat(digs).hasValue(1);
        verify(pipeline, never()).fire(anyString(), any(), any(), any());

        dug.setCancelled(false);
        mined.onBlockMined(dug);
        assertThat(digs).hasValue(2);
        verify(pipeline).fire(eq(BuiltInTriggers.BLOCK_MINED), eq(player), any(), any());
    }

    @Test
    void blockMinedHearsCancelledBreaks() throws NoSuchMethodException {
        EventHandler handler = TriggerListener.class.getMethod("onBlockMined", BlockBreakEvent.class)
            .getAnnotation(EventHandler.class);
        assertThat(handler.ignoreCancelled()).isFalse();
        assertThat(handler.priority()).isEqualTo(EventPriority.MONITOR);
    }

    @Test
    void aFakeBreakEventKeepsTheDigRecord() {
        when(pipeline.wants(BuiltInTriggers.BLOCK_MINED)).thenReturn(true);

        mined.onBlockMined(new BlockBreakEvent(mock(Block.class), player) { });

        assertThat(digs).hasValue(0);
        verify(pipeline, never()).fire(anyString(), any(), any(), any());
    }

    @Test
    void aBlockDropWithNothingHeldOrNoListenerIsLeftAlone() {
        when(event.getPlayer()).thenReturn(player);
        listener.onBlockDrop(event);
        verifyNoInteractions(drops, equipment);

        when(pipeline.wants(BuiltInTriggers.BLOCK_DROP)).thenReturn(true);
        when(equipment.held(player)).thenReturn(List.of());
        listener.onBlockDrop(event);
        verifyNoInteractions(drops);
        verify(pipeline, never()).fire(anyString(), any(), any(), any());
    }
}
