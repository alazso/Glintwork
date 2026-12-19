package so.alaz.glintwork.engine.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doAnswer;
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
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.drop.bukkit.BukkitDrops;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.DamageBox;
import so.alaz.glintwork.engine.DropBox;
import so.alaz.glintwork.engine.Held;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.OpenEvents;
import so.alaz.glintwork.engine.Pending;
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

    private final List<Held> drill = List.of(new Held(Slot.MAIN_HAND, List.of()));
    private final DropBox dropBox = new DropBox("iron_ore", false, false, true, true);
    private final BukkitDrops.Shaped shaped = BukkitDrops.Shaped.untouched(dropBox);

    /** A drop of {@link #player} that block_drop answers, held in {@link #pending}. */
    private void aDrop() {
        when(event.getPlayer()).thenReturn(player);
        when(event.getBlock()).thenReturn(mock(Block.class));
        when(event.getItems()).thenReturn(new ArrayList<>());
        when(pipeline.wants(BuiltInTriggers.BLOCK_DROP)).thenReturn(true);
        when(pipeline.pending("drop")).thenReturn(pending);
        when(equipment.held(player)).thenReturn(drill);
        when(drops.box(event)).thenReturn(dropBox);
        when(drops.transform(event, dropBox)).thenReturn(shaped);
    }

    @Test
    @SuppressWarnings("unchecked")
    void aBlockDropShapesItsDropsAtHighestAndSettlesOnlyWhenItStands() {
        aDrop();

        listener.onBlockDrop(event);

        ArgumentCaptor<Consumer<Activation>> seed = ArgumentCaptor.forClass(Consumer.class);
        InOrder order = inOrder(drops, pipeline);
        order.verify(drops).box(event);
        order.verify(pipeline).fire(eq(BuiltInTriggers.BLOCK_DROP), eq(player), eq(drill), eq(pending),
            seed.capture());
        order.verify(drops).transform(event, dropBox);
        verify(drops, never()).settle(any(), any());
        verify(pending, never()).settle(anyBoolean());
        assertThat(listener.held()).isEqualTo(1);

        Activation activation = mock(Activation.class, RETURNS_SELF);
        seed.getValue().accept(activation);
        verify(activation).set(Keys.EVENT, event);
        verify(activation).set(Keys.BLOCK, event.getBlock());
        verify(activation).set(Keys.DROPS, event.getItems());
        verify(activation).set(Keys.BROKEN, "iron_ore");
        verify(activation).set(Keys.DROP_BOX, dropBox);

        listener.onBlockDropOutcome(event);

        InOrder settled = inOrder(drops, pending);
        settled.verify(drops).settle(event, shaped);
        settled.verify(pending).settle(false);
        assertThat(listener.held()).isZero();
        listener.onBlockDropOutcome(event);
        verify(pending).settle(anyBoolean());
    }

    @Test
    void aCancelledDropIsNeitherCountedNorPickedUp() {
        aDrop();

        listener.onBlockDrop(event);
        when(event.isCancelled()).thenReturn(true);
        listener.onBlockDropOutcome(event);

        verify(drops, never()).settle(any(), any());
        verify(pending).settle(true);
        assertThat(listener.held()).isZero();
    }

    @Test
    void theHeldEffectsOfADropAreSettledWhenCountingThePickupFails() {
        aDrop();
        doAnswer(invocation -> {
            throw new IllegalStateException("inventory");
        }).when(drops).settle(event, shaped);

        listener.onBlockDrop(event);

        assertThatThrownBy(() -> listener.onBlockDropOutcome(event)).hasMessage("inventory");
        verify(pending).settle(false);
    }

    @Test
    void aDropThatTransformsCannotShapeIsKeptUntouched() {
        aDrop();
        when(drops.transform(event, dropBox)).thenThrow(new IllegalStateException("recipes"));

        assertThatThrownBy(() -> listener.onBlockDrop(event)).hasMessage("recipes");
        listener.onBlockDropOutcome(event);

        ArgumentCaptor<BukkitDrops.Shaped> kept = ArgumentCaptor.forClass(BukkitDrops.Shaped.class);
        verify(drops).settle(eq(event), kept.capture());
        assertThat(kept.getValue()).isEqualTo(BukkitDrops.Shaped.untouched(dropBox));
        verify(pending).settle(false);
    }

    @Test
    void aDropNoEnchantmentAnswersKeepsNothing() {
        aDrop();
        when(pending.isEmpty()).thenReturn(true);

        listener.onBlockDrop(event);
        listener.onBlockDropOutcome(event);

        assertThat(listener.held()).isZero();
        verify(drops, never()).settle(any(), any());
        verify(pending, never()).settle(anyBoolean());
    }

    @Test
    void theDropOutcomeHearsCancelledDropsAtMonitor() throws NoSuchMethodException {
        EventHandler handler = TriggerListener.class.getMethod("onBlockDropOutcome", BlockDropItemEvent.class)
            .getAnnotation(EventHandler.class);
        assertThat(handler.ignoreCancelled()).isFalse();
        assertThat(handler.priority()).isEqualTo(EventPriority.MONITOR);
        EventHandler shaping = TriggerListener.class.getMethod("onBlockDrop", BlockDropItemEvent.class)
            .getAnnotation(EventHandler.class);
        assertThat(shaping.ignoreCancelled()).isTrue();
        assertThat(shaping.priority()).isEqualTo(EventPriority.HIGHEST);
    }

    @Test
    void aCancelledBreakUsesUpTheDigRecordAndFiresNothing() {
        BlockBreakEvent dug = new BlockBreakEvent(mock(Block.class), player);
        dug.setCancelled(true);
        when(pipeline.wants(BuiltInTriggers.BLOCK_MINED)).thenReturn(true);

        mined.onBlockBreakOutcome(dug);
        assertThat(digs).hasValue(1);
        verify(pipeline, never()).fire(anyString(), any(), any(), any());

        dug.setCancelled(false);
        mined.onBlockBreakOutcome(dug);
        assertThat(digs).hasValue(2);
        verify(pipeline).fire(eq(BuiltInTriggers.BLOCK_MINED), eq(player), any(), any());
    }

    @Test
    void theBreakOutcomeHearsCancelledBreaksAtMonitor() throws NoSuchMethodException {
        EventHandler handler = TriggerListener.class.getMethod("onBlockBreakOutcome", BlockBreakEvent.class)
            .getAnnotation(EventHandler.class);
        assertThat(handler.ignoreCancelled()).isFalse();
        assertThat(handler.priority()).isEqualTo(EventPriority.MONITOR);
    }

    @Test
    void aFakeBreakEventKeepsTheDigRecord() {
        when(pipeline.wants(BuiltInTriggers.BLOCK_MINED)).thenReturn(true);

        mined.onBlockBreakOutcome(new BlockBreakEvent(mock(Block.class), player) { });

        assertThat(digs).hasValue(0);
        verify(pipeline, never()).fire(anyString(), any(), any(), any());
    }

    private final List<Held> tool = List.of(new Held(Slot.MAIN_HAND, List.of()));

    /** A break by {@link #player} that block_break answers, held in {@link #pending}. */
    private BlockBreakEvent aBreak() {
        when(pipeline.wants(BuiltInTriggers.BLOCK_BREAK)).thenReturn(true);
        when(pipeline.pending("break")).thenReturn(pending);
        when(equipment.held(player)).thenReturn(tool);
        return new BlockBreakEvent(mock(Block.class), player);
    }

    @Test
    @SuppressWarnings("unchecked")
    void aBreakKeepsItsPendingUntilMonitorAndSettlesWithTheStateItEndedIn() {
        BlockBreakEvent broken = aBreak();

        listener.onBlockBreak(broken);

        ArgumentCaptor<Consumer<Activation>> seed = ArgumentCaptor.forClass(Consumer.class);
        verify(pipeline).fire(eq(BuiltInTriggers.BLOCK_BREAK), eq(player), eq(tool), eq(pending), seed.capture());
        verify(pending, never()).settle(anyBoolean());
        assertThat(listener.held()).isEqualTo(1);
        Activation activation = mock(Activation.class, RETURNS_SELF);
        seed.getValue().accept(activation);
        verify(activation).set(Keys.EVENT, broken);
        verify(activation).set(Keys.BLOCK, broken.getBlock());

        broken.setCancelled(true);
        listener.onBlockBreakOutcome(broken);

        verify(pending).settle(true);
        assertThat(listener.held()).isZero();
        listener.onBlockBreakOutcome(broken);
        verify(pending).settle(anyBoolean());

        BlockBreakEvent standing = aBreak();
        listener.onBlockBreak(standing);
        listener.onBlockBreakOutcome(standing);
        verify(pending).settle(false);
    }

    @Test
    void theHeldEffectsOfTheMinedBlockRunBeforeBlockMinedFires() {
        BlockBreakEvent dug = aBreak();
        when(pipeline.wants(BuiltInTriggers.BLOCK_MINED)).thenReturn(true);

        mined.onBlockBreak(dug);
        mined.onBlockBreakOutcome(dug);

        InOrder order = inOrder(pending, pipeline);
        order.verify(pending).settle(false);
        order.verify(pipeline).fire(eq(BuiltInTriggers.BLOCK_MINED), eq(player), any(), any());
    }

    @Test
    void aBreakKeepsWhatFiredUntilMonitorWhenTheTriggerThrows() {
        BlockBreakEvent broken = aBreak();
        IllegalStateException failure = new IllegalStateException("effect");
        doAnswer(invocation -> {
            throw failure;
        }).when(pipeline).fire(eq(BuiltInTriggers.BLOCK_BREAK), eq(player), eq(tool), eq(pending), any());

        Throwable thrown = null;
        try {
            listener.onBlockBreak(broken);
        } catch (IllegalStateException exception) {
            thrown = exception;
        }

        assertThat(thrown).isSameAs(failure);
        verify(pending, never()).settle(anyBoolean());
        assertThat(listener.held()).isEqualTo(1);

        broken.setCancelled(true);
        listener.onBlockBreakOutcome(broken);

        verify(pending).settle(true);
        assertThat(listener.held()).isZero();
    }

    @Test
    void aBreakNoEnchantmentAnswersKeepsNothing() {
        BlockBreakEvent broken = aBreak();
        when(pending.isEmpty()).thenReturn(true);

        listener.onBlockBreak(broken);
        listener.onBlockBreakOutcome(broken);
        assertThat(listener.held()).isZero();
        verify(pending, never()).settle(anyBoolean());

        when(pipeline.wants(BuiltInTriggers.BLOCK_BREAK)).thenReturn(false);
        listener.onBlockBreak(broken);
        verify(pipeline).pending("break");
    }

    @Test
    void aBreakEventAPluginFiresToTestABreakFiresNoTriggerAndHoldsNothing() {
        aBreak();
        when(pipeline.wants(BuiltInTriggers.BLOCK_MINED)).thenReturn(true);
        BlockBreakEvent test = new BlockBreakEvent(mock(Block.class), player) { };

        mined.onBlockBreak(test);
        assertThat(mined.held()).isZero();
        mined.onBlockBreakOutcome(test);

        assertThat(digs).hasValue(0);
        verify(pipeline, never()).pending(anyString());
        verify(pending, never()).settle(anyBoolean());
        verify(pipeline, never()).fire(anyString(), any(), any(), any());
        verify(pipeline, never()).fire(anyString(), any(), any(), any(), any());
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
        verify(pipeline, never()).fire(anyString(), any(), any(), any(), any());
        verify(pipeline, never()).pending(anyString());
    }

    private final EntityDamageByEntityEvent hit = mock(EntityDamageByEntityEvent.class);
    private final LivingEntity striker = mock(LivingEntity.class);
    private final LivingEntity struck = mock(LivingEntity.class);
    private final Pending pending = mock(Pending.class);

    /** A melee hit of {@code damage} that melee_hit and damage_taken answer, held in {@link #pending}. */
    private void aHit(double damage) {
        when(hit.getEntity()).thenReturn(struck);
        when(hit.getDamager()).thenReturn(striker);
        when(hit.getCause()).thenReturn(EntityDamageEvent.DamageCause.ENTITY_ATTACK);
        when(hit.getDamage()).thenReturn(damage);
        when(hit.getFinalDamage()).thenReturn(damage);
        when(pipeline.pending("hit")).thenReturn(pending);
        when(pipeline.wants("melee_hit")).thenReturn(true);
        when(pipeline.wants("damage_taken")).thenReturn(true);
    }

    /** The damage box the melee_hit seed puts on its activation. */
    @SuppressWarnings("unchecked")
    private DamageBox box() {
        ArgumentCaptor<Consumer<Activation>> seed = ArgumentCaptor.forClass(Consumer.class);
        verify(pipeline).fire(eq("melee_hit"), eq(striker), any(), eq(pending), seed.capture());
        Activation activation = new Activation("melee_hit", striker, "sample", 1, null);
        seed.getValue().accept(activation);
        return activation.get(Keys.DAMAGE).orElseThrow();
    }

    @Test
    void aHitKeepsItsPendingUntilMonitorAndSettlesWithTheStateItEndedIn() {
        aHit(10);

        listener.onDamage(hit);

        verify(pipeline).fire(eq("damage_taken"), eq(struck), any(), eq(pending), any());
        verify(pending, never()).settle(anyBoolean());
        verify(hit, never()).setDamage(anyDouble());
        verify(hit, never()).setCancelled(anyBoolean());
        DamageBox box = box();
        assertThat(box.settled()).isFalse();

        when(hit.isCancelled()).thenReturn(true);
        when(hit.getDamage()).thenReturn(7.0);
        listener.onDamageOutcome(hit);

        verify(pending).settle(true);
        assertThat(box.result()).isEqualTo(7);
        listener.onDamageOutcome(hit);
        verify(pending).settle(anyBoolean());
    }

    @Test
    void theOutcomeHandlerHearsCancelledHitsAtMonitor() throws NoSuchMethodException {
        EventHandler handler = TriggerListener.class.getMethod("onDamageOutcome", EntityDamageEvent.class)
            .getAnnotation(EventHandler.class);
        assertThat(handler.ignoreCancelled()).isFalse();
        assertThat(handler.priority()).isEqualTo(EventPriority.MONITOR);
    }

    @Test
    void aHitAnEnchantmentCancelledCarriesItsDamage() {
        aHit(10);
        doAnswer(invocation -> {
            Activation activation = new Activation("melee_hit", striker, "sample", 1, null);
            invocation.<Consumer<Activation>>getArgument(4).accept(activation);
            DamageBox box = activation.get(Keys.DAMAGE).orElseThrow();
            box.multiply(2);
            box.cancel();
            return null;
        }).when(pipeline).fire(eq("melee_hit"), any(), any(), any(Pending.class), any());

        listener.onDamage(hit);

        InOrder order = inOrder(hit);
        order.verify(hit).setDamage(20.0);
        order.verify(hit).setCancelled(true);

        when(hit.isCancelled()).thenReturn(false);
        when(hit.getDamage()).thenReturn(20.0);
        listener.onDamageOutcome(hit);

        assertThat(box().result()).isEqualTo(20);
        verify(pending).settle(false);
    }

    @Test
    @SuppressWarnings("deprecation")
    void hitPercentReadsWhatLandsAfterTheHurtTimeReduction() {
        aHit(7);
        when(hit.isApplicable(EntityDamageEvent.DamageModifier.INVULNERABILITY_REDUCTION)).thenReturn(true);
        when(hit.getDamage(EntityDamageEvent.DamageModifier.INVULNERABILITY_REDUCTION)).thenReturn(-6.0);

        listener.onDamage(hit);
        listener.onDamageOutcome(hit);

        assertThat(box().result()).isEqualTo(1);

        when(hit.isApplicable(EntityDamageEvent.DamageModifier.INVULNERABILITY_REDUCTION)).thenReturn(false);
        assertThat(TriggerListener.landed(hit)).isEqualTo(7);
        when(hit.getDamage()).thenReturn(-1.0);
        assertThat(TriggerListener.landed(hit)).isZero();
    }

    @Test
    void aDamageEventWithoutAnEntityDamagerIsNamedDamage() {
        EntityDamageEvent fall = mock(EntityDamageEvent.class);
        when(fall.getEntity()).thenReturn(struck);
        when(fall.getCause()).thenReturn(EntityDamageEvent.DamageCause.FALL);
        when(fall.getDamage()).thenReturn(4.0);
        when(fall.getFinalDamage()).thenReturn(4.0);
        when(pipeline.pending("damage")).thenReturn(pending);
        when(pipeline.wants("damage_taken")).thenReturn(true);

        listener.onDamage(fall);

        verify(pipeline).pending("damage");
        verify(pipeline).fire(eq("damage_taken"), eq(struck), any(), eq(pending), any());

        aHit(10);
        listener.onDamage(hit);
        verify(pipeline).pending("hit");
    }

    @Test
    void aHitNoEnchantmentAnsweredKeepsNothing() {
        aHit(10);
        when(pending.isEmpty()).thenReturn(true);

        listener.onDamage(hit);
        listener.onDamageOutcome(hit);

        assertThat(listener.held()).isZero();
        verify(pending, never()).settle(anyBoolean());
    }

    @Test
    void aHitKeepsWhatFiredUntilMonitorWhenALaterTriggerThrows() {
        aHit(10);
        IllegalStateException failure = new IllegalStateException("equipment");
        when(equipment.held(struck)).thenThrow(failure);

        Throwable thrown = null;
        try {
            listener.onDamage(hit);
        } catch (IllegalStateException exception) {
            thrown = exception;
        }

        assertThat(thrown).isSameAs(failure);
        verify(pipeline).fire(eq("melee_hit"), eq(striker), any(), eq(pending), any());
        verify(pending, never()).settle(anyBoolean());
        assertThat(listener.held()).isEqualTo(1);

        when(hit.isCancelled()).thenReturn(true);
        listener.onDamageOutcome(hit);

        verify(pending).settle(true);
        assertThat(listener.held()).isZero();
    }

    @Test
    void aProbeIsNeverKeptOrSettled() {
        ProtectionProbe probe = mock(ProtectionProbe.class);

        listener.onDamage(probe);
        listener.onDamageOutcome(probe);

        verifyNoInteractions(pipeline, probe);
    }

    @Test
    void theHeldCountIsReadThroughTheListener() {
        aHit(10);

        listener.onDamage(hit);
        assertThat(listener.held()).isEqualTo(1);
        listener.onDamageOutcome(hit);

        assertThat(listener.held()).isZero();
    }

    /** Another melee hit of {@link #striker} on {@link #struck} for 10, answered like the hit of {@link #aHit}. */
    private EntityDamageByEntityEvent anotherHit() {
        EntityDamageByEntityEvent another = mock(EntityDamageByEntityEvent.class);
        when(another.getEntity()).thenReturn(struck);
        when(another.getDamager()).thenReturn(striker);
        when(another.getCause()).thenReturn(EntityDamageEvent.DamageCause.ENTITY_ATTACK);
        when(another.getDamage()).thenReturn(10.0);
        when(another.getFinalDamage()).thenReturn(10.0);
        return another;
    }

    @Test
    void aHitWhoseMonitorNeverCameIsAbandonedWhenAnOlderHitSettles() {
        aHit(10);
        Pending lost = mock(Pending.class);
        when(pipeline.pending("hit")).thenReturn(pending, lost);
        EntityDamageByEntityEvent later = anotherHit();

        listener.onDamage(hit);
        listener.onDamage(later);
        assertThat(listener.held()).isEqualTo(2);
        listener.onDamageOutcome(hit);

        verify(lost).abandon();
        verify(pending).settle(false);
        verify(pending, never()).abandon();
        assertThat(listener.held()).isZero();
        listener.onDamageOutcome(later);
        verify(lost, never()).settle(anyBoolean());
    }

    @Test
    void theOldestHitIsAbandonedWhenTheThreadHoldsTheMostHits() {
        aHit(10);
        Pending later = mock(Pending.class);
        when(pipeline.pending("hit")).thenReturn(pending, later);

        listener.onDamage(hit);
        for (int kept = 0; kept < OpenEvents.MOST; kept++) {
            listener.onDamage(anotherHit());
        }

        verify(pending).abandon();
        verify(later, never()).abandon();
        assertThat(listener.held()).isEqualTo(OpenEvents.MOST);
        listener.onDamageOutcome(hit);
        verify(pending, never()).settle(anyBoolean());
    }
}
