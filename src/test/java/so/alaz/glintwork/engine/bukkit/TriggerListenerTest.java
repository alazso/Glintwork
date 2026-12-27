package so.alaz.glintwork.engine.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.RETURNS_SELF;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import java.util.function.Predicate;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.ArmorStand;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Boat;
import org.bukkit.entity.EnderCrystal;
import org.bukkit.entity.Entity;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Firework;
import org.bukkit.entity.FishHook;
import org.bukkit.entity.Item;
import org.bukkit.entity.ItemFrame;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mannequin;
import org.bukkit.entity.Painting;
import org.bukkit.entity.Pillager;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.Snowball;
import org.bukkit.entity.SpectralArrow;
import org.bukkit.entity.Trident;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.Action;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockDamageEvent;
import org.bukkit.event.block.BlockDropItemEvent;
import org.bukkit.event.block.BlockReceiveGameEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityShootBowEvent;
import org.bukkit.event.entity.EntityTargetEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.entity.ProjectileHitEvent;
import org.bukkit.event.entity.ProjectileLaunchEvent;
import org.bukkit.event.player.PlayerFishEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerToggleSneakEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.MockedStatic;
import so.alaz.glintwork.definition.EnchantmentDefinition;
import so.alaz.glintwork.definition.EnchantmentRegistry;
import so.alaz.glintwork.definition.ItemGroups;
import so.alaz.glintwork.definition.Slot;
import so.alaz.glintwork.definition.TestMaterials;
import so.alaz.glintwork.definition.TriggerBinding;
import so.alaz.glintwork.definition.TypeUse;
import so.alaz.glintwork.drop.DeathEffects;
import so.alaz.glintwork.drop.DeathStats;
import so.alaz.glintwork.drop.HeadTable;
import so.alaz.glintwork.drop.bukkit.BukkitDrops;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.Attempt;
import so.alaz.glintwork.engine.Budget;
import so.alaz.glintwork.engine.BuiltInConditions;
import so.alaz.glintwork.engine.BuiltInTargets;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.CatchBox;
import so.alaz.glintwork.engine.DamageBox;
import so.alaz.glintwork.engine.DropBox;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Execution;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Held;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.OpenEvents;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Pending;
import so.alaz.glintwork.engine.Pipeline;
import so.alaz.glintwork.engine.ProjectileLines;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.ProjectileTurns;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.engine.Scaled;
import so.alaz.glintwork.engine.Shot;
import so.alaz.glintwork.engine.Types;
import so.alaz.glintwork.item.ItemAccess;
import so.alaz.glintwork.item.ItemState;
import so.alaz.glintwork.item.ItemView;
import so.alaz.glintwork.item.StoredEnchant;
import so.alaz.glintwork.mechanic.BlockEffect;
import so.alaz.glintwork.mechanic.FakeVolleys;
import so.alaz.glintwork.mechanic.FakeWebs;
import so.alaz.glintwork.mechanic.FakeWorld;
import so.alaz.glintwork.mechanic.MiningEffects;
import so.alaz.glintwork.mechanic.MiningLimit;
import so.alaz.glintwork.mechanic.MiningStats;
import so.alaz.glintwork.mechanic.MultiArrow;
import so.alaz.glintwork.mechanic.Pos;
import so.alaz.glintwork.mechanic.ProjectileEffects;
import so.alaz.glintwork.mechanic.VolleyServer;
import so.alaz.taffy.config.ConfigReader;
import so.alaz.taffy.config.StrictYaml;
import so.alaz.taffy.platform.Scheduler;

class TriggerListenerTest {

    /** Extra arrows that strike every player, as no relation source is on. */
    private static final Extras NO_EXTRAS = new Extras(Relations.NONE, entity -> true, id -> null);

    /** No entity is an ally a summon called. */
    private static final Predicate<UUID> NO_ALLIES = id -> false;

    /** The value of the diagnostics line {@code label} of {@code stats}. */
    private static String counted(ProjectileStats stats, String label) {
        return ProjectileLines.value(stats, label);
    }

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

    /** A friend trace with no relation source, for the listeners whose tests reach no friend. */
    private static FriendTrace noFriends(Pipeline pipeline) {
        return new FriendTrace(pipeline, Relations.NONE, null, () -> null, new ProjectileStats());
    }

    private final Pipeline pipeline = mock(Pipeline.class);
    private final EquipmentReader equipment = mock(EquipmentReader.class);
    private final BukkitDrops drops = mock(BukkitDrops.class);
    private final Player player = mock(Player.class);
    private final BlockDropItemEvent event = mock(BlockDropItemEvent.class);
    private final TriggerListener listener = new TriggerListener(pipeline, equipment, () -> null, null,
        (digger, block) -> null, drops, NO_EXTRAS, new ProjectileStats(), noFriends(pipeline),
        new BukkitDeaths(), new DeathStats(), NO_ALLIES);

    private final AtomicInteger digs = new AtomicInteger();
    private final TriggerListener mined = new TriggerListener(pipeline, equipment, () -> null, null,
        (digger, block) -> {
            digs.incrementAndGet();
            return BlockFace.UP;
        }, drops, NO_EXTRAS, new ProjectileStats(), noFriends(pipeline), new BukkitDeaths(), new DeathStats(),
        NO_ALLIES);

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
    private final World world = mock(World.class);

    /** A melee hit of {@code damage} that melee_hit and damage_taken answer, held in {@link #pending}. */
    private void aHit(double damage) {
        when(struck.getBoundingBox()).thenReturn(new BoundingBox(0, 64, 0, 1, 66, 1));
        when(struck.getWorld()).thenReturn(world);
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

    /** A damage event of {@code cause} for 6 that {@code damager} deals to {@code entity}. */
    private static EntityDamageByEntityEvent damageBy(Entity damager, Entity entity,
                                                      EntityDamageEvent.DamageCause cause) {
        EntityDamageByEntityEvent damage = mock(EntityDamageByEntityEvent.class);
        when(damage.getEntity()).thenReturn(entity);
        when(damage.getDamager()).thenReturn(damager);
        when(damage.getCause()).thenReturn(cause);
        when(damage.getDamage()).thenReturn(6.0);
        when(damage.getFinalDamage()).thenReturn(6.0);
        return damage;
    }

    @Test
    void aSweepAThornsHitAndAnArrowStartNoMeleeHitAndAHitOnAnArmorStandDoes() {
        aHit(10);
        when(striker.isValid()).thenReturn(true);
        Arrow arrow = mock(Arrow.class);
        when(arrow.getShooter()).thenReturn(striker);
        List<EntityDamageByEntityEvent> others = List.of(
            damageBy(striker, struck, EntityDamageEvent.DamageCause.ENTITY_SWEEP_ATTACK),
            damageBy(struck, striker, EntityDamageEvent.DamageCause.THORNS),
            damageBy(arrow, struck, EntityDamageEvent.DamageCause.PROJECTILE));

        owningEveryEntity(() -> others.forEach(listener::onDamage));

        verify(pipeline, never()).fire(eq("melee_hit"), any(), any(), any(Pending.class), any());
        verify(pipeline, times(3)).fire(eq("damage_taken"), any(), any(), eq(pending), any());

        ArmorStand statue = mock(ArmorStand.class);
        when(statue.getBoundingBox()).thenReturn(new BoundingBox(0, 64, 0, 1, 66, 1));
        when(statue.getWorld()).thenReturn(world);
        listener.onDamage(damageBy(striker, statue, EntityDamageEvent.DamageCause.ENTITY_ATTACK));

        ArgumentCaptor<Consumer<Activation>> seed = seeds();
        verify(pipeline).fire(eq("melee_hit"), eq(striker), any(), eq(pending), seed.capture());
        Activation activation = new Activation("melee_hit", striker, "sample", 1, null);
        seed.getValue().accept(activation);
        assertThat(activation.get(Keys.VICTIM)).contains(statue);
    }

    @Test
    void aHitAClaimOrRegionCancelsBeforeHighFiresNothing() throws Exception {
        aHit(10);
        when(hit.isCancelled()).thenReturn(true);

        dispatch(listener, hit);

        verify(pipeline, never()).pending(anyString());
        verify(pipeline, never()).fire(anyString(), any(), any(), any(), any());
        verify(pipeline, never()).fire(anyString(), any(), any(), any());
        verifyNoInteractions(equipment);
        assertThat(listener.held()).isZero();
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

    private final Block field = mock(Block.class);
    private final ItemStack hoe = mock(ItemStack.class);
    private final ItemStack seeds = mock(ItemStack.class);
    private final Held hoeHeld = new Held(Slot.MAIN_HAND, List.of());

    /** A click of {@link #player} with {@code item} in {@code hand}. */
    private PlayerInteractEvent click(Action action, ItemStack item, Block block, EquipmentSlot hand) {
        return new PlayerInteractEvent(player, action, item, block, BlockFace.NORTH, hand);
    }

    /** A right click on {@link #field} with {@link #hoe} in the main hand, which block_use answers. */
    private PlayerInteractEvent aUse() {
        when(pipeline.wants(BuiltInTriggers.BLOCK_USE)).thenReturn(true);
        when(pipeline.pending("use")).thenReturn(pending);
        // A hoe counts only in the main hand.
        when(equipment.held(hoe, Slot.MAIN_HAND)).thenReturn(hoeHeld);
        return click(Action.RIGHT_CLICK_BLOCK, hoe, field, EquipmentSlot.HAND);
    }

    @Test
    @SuppressWarnings("unchecked")
    void aUseOnABlockRollsAtHighAndRunsItsEffectsAtMonitorWhenTheUseStands() {
        PlayerInteractEvent use = aUse();

        listener.onBlockUse(use);

        ArgumentCaptor<Consumer<Activation>> seed = ArgumentCaptor.forClass(Consumer.class);
        verify(pipeline).fire(eq(BuiltInTriggers.BLOCK_USE), eq(player), eq(List.of(hoeHeld)), eq(pending),
            seed.capture());
        verify(pending, never()).settle(anyBoolean());
        assertThat(listener.held()).isEqualTo(1);
        Activation activation = mock(Activation.class, RETURNS_SELF);
        seed.getValue().accept(activation);
        verify(activation).set(Keys.EVENT, use);
        verify(activation).set(Keys.BLOCK, field);
        verify(activation).set(Keys.FACE, BlockFace.NORTH);

        listener.onBlockUseOutcome(use);

        verify(pending).settle(false);
        assertThat(listener.held()).isZero();
        listener.onBlockUseOutcome(use);
        verify(pending).settle(anyBoolean());
    }

    @Test
    void onlyARightClickOnABlockWithTheEnchantedItemInItsHandIsAUse() {
        aUse();
        when(equipment.held(seeds, Slot.OFF_HAND)).thenReturn(null);

        List<PlayerInteractEvent> others = List.of(
            click(Action.RIGHT_CLICK_AIR, hoe, null, EquipmentSlot.HAND),
            click(Action.LEFT_CLICK_BLOCK, hoe, field, EquipmentSlot.HAND),
            click(Action.PHYSICAL, hoe, field, EquipmentSlot.HAND),
            click(Action.RIGHT_CLICK_BLOCK, hoe, null, EquipmentSlot.HAND),
            click(Action.RIGHT_CLICK_BLOCK, hoe, field, null),
            click(Action.RIGHT_CLICK_BLOCK, seeds, field, EquipmentSlot.OFF_HAND),
            click(Action.RIGHT_CLICK_BLOCK, hoe, field, EquipmentSlot.OFF_HAND));
        for (PlayerInteractEvent other : others) {
            listener.onBlockUse(other);
            listener.onBlockUseOutcome(other);
        }

        verify(pipeline, never()).pending(anyString());
        verify(pipeline, never()).fire(anyString(), any(), any(), any(), any());
        verify(pending, never()).settle(anyBoolean());
        assertThat(listener.held()).isZero();
    }

    @Test
    void aUseNoEnchantmentAnswersReadsNoEquipment() {
        PlayerInteractEvent use = aUse();
        when(pipeline.wants(BuiltInTriggers.BLOCK_USE)).thenReturn(false);

        listener.onBlockUse(use);

        verifyNoInteractions(equipment);
        verify(pipeline, never()).pending(anyString());
        verify(pipeline, never()).fire(anyString(), any(), any(), any(), any());
    }

    @Test
    void aUseDeniedBeforeHighFiresNothing() {
        PlayerInteractEvent block = aUse();
        block.setUseInteractedBlock(Event.Result.DENY);
        PlayerInteractEvent item = aUse();
        item.setUseItemInHand(Event.Result.DENY);
        PlayerInteractEvent cancelled = aUse();
        cancelled.setCancelled(true);

        for (PlayerInteractEvent denied : List.of(block, item, cancelled)) {
            listener.onBlockUse(denied);
            listener.onBlockUseOutcome(denied);
        }

        verify(pipeline, never()).pending(anyString());
        verify(pipeline, never()).fire(anyString(), any(), any(), any(), any());
        assertThat(listener.held()).isZero();
    }

    @Test
    void aUseAPluginDeniesAfterHighSettlesCancelledSoNoHeldEffectRuns() {
        Pending block = mock(Pending.class);
        Pending item = mock(Pending.class);
        Pending cancelled = mock(Pending.class);
        Pending allowedAgain = mock(Pending.class);
        aUse();
        when(pipeline.pending("use")).thenReturn(block, item, cancelled, allowedAgain);

        aUseThen(use -> use.setUseInteractedBlock(Event.Result.DENY));
        aUseThen(use -> use.setUseItemInHand(Event.Result.DENY));
        aUseThen(use -> use.setCancelled(true));
        aUseThen(use -> {
            use.setUseInteractedBlock(Event.Result.DENY);
            use.setUseInteractedBlock(Event.Result.ALLOW);
        });

        verify(block).settle(true);
        verify(item).settle(true);
        verify(cancelled).settle(true);
        verify(allowedAgain).settle(false);
        assertThat(listener.held()).isZero();
    }

    /** A use that block_use answers at HIGH, then {@code later} as a plugin after HIGH, then its MONITOR. */
    private void aUseThen(Consumer<PlayerInteractEvent> later) {
        PlayerInteractEvent use = click(Action.RIGHT_CLICK_BLOCK, hoe, field, EquipmentSlot.HAND);
        listener.onBlockUse(use);
        later.accept(use);
        listener.onBlockUseOutcome(use);
    }

    @Test
    void theSecondClickPaperFiresAfterTheHeldStackChangedRollsNothing() {
        PlayerInteractEvent use = aUse();
        listener.onBlockUse(use);
        listener.onBlockUseOutcome(use);
        PlayerInteractEvent again = click(Action.RIGHT_CLICK_BLOCK, hoe, field, EquipmentSlot.HAND);
        again.setUseInteractedBlock(Event.Result.DENY);

        listener.onBlockUse(again);
        listener.onBlockUseOutcome(again);

        verify(pipeline).pending("use");
        verify(pipeline).fire(eq(BuiltInTriggers.BLOCK_USE), any(), any(), any(), any());
        verify(pending).settle(false);
        verify(pending).settle(anyBoolean());
    }

    @Test
    void aUseKeepsWhatFiredUntilMonitorWhenTheTriggerThrows() {
        PlayerInteractEvent use = aUse();
        IllegalStateException failure = new IllegalStateException("effect");
        doAnswer(invocation -> {
            throw failure;
        }).when(pipeline).fire(eq(BuiltInTriggers.BLOCK_USE), eq(player), any(), eq(pending), any());

        assertThatThrownBy(() -> listener.onBlockUse(use)).isSameAs(failure);
        assertThat(listener.held()).isEqualTo(1);
        use.setUseItemInHand(Event.Result.DENY);
        listener.onBlockUseOutcome(use);

        verify(pending).settle(true);
        assertThat(listener.held()).isZero();
    }

    @Test
    void aUseNoEnchantmentAnsweredKeepsNothing() {
        PlayerInteractEvent use = aUse();
        when(pending.isEmpty()).thenReturn(true);

        listener.onBlockUse(use);
        listener.onBlockUseOutcome(use);

        assertThat(listener.held()).isZero();
        verify(pending, never()).settle(anyBoolean());
    }

    @Test
    void theUseIsSeenAtHighWhateverItsStateAndSettledAtMonitor() throws NoSuchMethodException {
        EventHandler rolled = TriggerListener.class.getMethod("onBlockUse", PlayerInteractEvent.class)
            .getAnnotation(EventHandler.class);
        assertThat(rolled.priority()).isEqualTo(EventPriority.HIGH);
        assertThat(rolled.ignoreCancelled()).isFalse();
        EventHandler settled = TriggerListener.class.getMethod("onBlockUseOutcome", PlayerInteractEvent.class)
            .getAnnotation(EventHandler.class);
        assertThat(settled.priority()).isEqualTo(EventPriority.MONITOR);
        assertThat(settled.ignoreCancelled()).isFalse();
    }

    @Test
    void aUseRunsItsEffectOnlyAtMonitorAndOnlyWhenNoPluginDeniedItAndADeniedUseGivesTheCooldownBack() {
        List<String> ran = new ArrayList<>();
        EngineTypes types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());
        types.effects().register(Types.effect("mark", "Records the face it ran for.", OptionSchema.NONE,
            (activation, options) -> ran.add(activation.get(Keys.FACE).orElseThrow().name())));
        TriggerBinding binding = new TriggerBinding(BuiltInTriggers.BLOCK_USE, Scaled.constant(100),
            Duration.ofMinutes(1), false, false, Options.NONE, List.of(), List.of(new TypeUse("mark", Options.NONE)));
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(new EnchantmentDefinition("greenthumb", true, 3,
            Set.of("hoe"), Set.of(), Set.of(), Set.of(), List.of(binding), List.of(), null)));
        Pipeline engine = new Pipeline(() -> registry, types, new Random(7), (actor, id) -> false,
            () -> new Budget(8, 4), (source, error) -> ran.add("error " + error), new ProjectileStats());
        when(equipment.held(hoe, Slot.MAIN_HAND))
            .thenReturn(new Held(Slot.MAIN_HAND, StoredEnchant.of(ItemState.EMPTY.with("greenthumb", 1), registry)));
        TriggerListener uses = new TriggerListener(engine, equipment, () -> registry, null, (digger, block) -> null,
            drops, NO_EXTRAS, new ProjectileStats(), noFriends(engine), new BukkitDeaths(), new DeathStats(),
            NO_ALLIES);
        Player steve = Fakes.player("steve");

        PlayerInteractEvent denied = new PlayerInteractEvent(steve, Action.RIGHT_CLICK_BLOCK, hoe, field,
            BlockFace.EAST, EquipmentSlot.HAND);
        uses.onBlockUse(denied);
        assertThat(ran).isEmpty();
        denied.setUseItemInHand(Event.Result.DENY);
        uses.onBlockUseOutcome(denied);
        assertThat(ran).isEmpty();

        PlayerInteractEvent use = new PlayerInteractEvent(steve, Action.RIGHT_CLICK_BLOCK, hoe, field,
            BlockFace.UP, EquipmentSlot.HAND);
        uses.onBlockUse(use);
        assertThat(ran).isEmpty();
        uses.onBlockUseOutcome(use);
        assertThat(ran).containsExactly("UP");

        PlayerInteractEvent again = new PlayerInteractEvent(steve, Action.RIGHT_CLICK_BLOCK, hoe, field,
            BlockFace.UP, EquipmentSlot.HAND);
        again.setUseInteractedBlock(Event.Result.DENY);
        uses.onBlockUse(again);
        uses.onBlockUseOutcome(again);

        assertThat(ran).containsExactly("UP");
        assertThat(engine.trace().of(steve.getUniqueId())).extracting(Attempt::outcome)
            .containsExactly(Attempt.Outcome.CANCELLED, Attempt.Outcome.FIRED);
        assertThat(uses.held()).isZero();
    }

    private final Block pane = mock(Block.class);
    private final ItemStack pickaxe = mock(ItemStack.class);
    private final Held pickaxeHeld = new Held(Slot.MAIN_HAND, List.of());

    /** A first hit of {@link #player} on {@link #pane} with {@link #pickaxe}, which block_damage answers. */
    private BlockDamageEvent aDig(boolean instant) {
        when(pipeline.wants(BuiltInTriggers.BLOCK_DAMAGE)).thenReturn(true);
        when(pipeline.pending("dig")).thenReturn(pending);
        when(equipment.held(pickaxe, Slot.MAIN_HAND)).thenReturn(pickaxeHeld);
        return new BlockDamageEvent(player, pane, BlockFace.UP, pickaxe, instant);
    }

    /**
     * Runs the handlers of {@code target} for {@code event} in the order of their priorities, skipping those that
     * ignore a cancelled event while it is cancelled, as the server runs them.
     */
    private static void dispatch(TriggerListener target, Event event) throws Exception {
        List<Method> handlers = Arrays.stream(TriggerListener.class.getMethods())
            .filter(method -> method.isAnnotationPresent(EventHandler.class) && method.getParameterCount() == 1
                && method.getParameterTypes()[0].isInstance(event))
            .sorted(Comparator.comparing(method -> method.getAnnotation(EventHandler.class).priority()))
            .toList();
        for (Method method : handlers) {
            EventHandler handler = method.getAnnotation(EventHandler.class);
            if (!(handler.ignoreCancelled() && event instanceof Cancellable cancellable
                && cancellable.isCancelled())) {
                method.invoke(target, event);
            }
        }
    }

    @Test
    @SuppressWarnings("unchecked")
    void aDigRollsAtHighAndRunsItsHeldEffectsAtMonitorWhenTheHitStands() {
        BlockDamageEvent dig = aDig(false);

        listener.onBlockDamage(dig);

        ArgumentCaptor<Consumer<Activation>> seed = ArgumentCaptor.forClass(Consumer.class);
        verify(pipeline).fire(eq(BuiltInTriggers.BLOCK_DAMAGE), eq(player), eq(List.of(pickaxeHeld)), eq(pending),
            seed.capture());
        verify(pending, never()).settle(anyBoolean());
        assertThat(listener.held()).isEqualTo(1);
        Activation activation = new Activation(BuiltInTriggers.BLOCK_DAMAGE, player, "glass_breaker", 1,
            Slot.MAIN_HAND);
        seed.getValue().accept(activation);
        assertThat(activation.get(Keys.EVENT)).contains(dig);
        assertThat(activation.get(Keys.BLOCK)).contains(pane);
        assertThat(activation.get(Keys.DIG)).get().satisfies(box -> {
            assertThat(box.instant()).isFalse();
            assertThat(box.asked()).isFalse();
        });
        assertThat(activation.get(Keys.FACE)).isEmpty();

        listener.onBlockDamageOutcome(dig);

        verify(pending).settle(false);
        assertThat(listener.held()).isZero();
        listener.onBlockDamageOutcome(dig);
        verify(pending).settle(anyBoolean());
    }

    @Test
    void aDigAPluginCancelsAfterHighSettlesCancelledSoNoHeldEffectRuns() {
        BlockDamageEvent dig = aDig(false);

        listener.onBlockDamage(dig);
        dig.setCancelled(true);
        listener.onBlockDamageOutcome(dig);

        verify(pending).settle(true);
        assertThat(listener.held()).isZero();
    }

    @Test
    void aDigAClaimOrRegionCancelsBeforeHighFiresNothingAndDoesNotBreakAtOnce() throws Exception {
        BlockDamageEvent dig = aDig(false);
        dig.setCancelled(true);

        dispatch(listener, dig);

        verify(pipeline, never()).pending(anyString());
        verify(pipeline, never()).fire(anyString(), any(), any(), any(), any());
        verifyNoInteractions(equipment);
        assertThat(dig.getInstaBreak()).isFalse();
        assertThat(listener.held()).isZero();
    }

    @Test
    void theDigIsSeenAtHighOnlyWhenNoPluginCancelledItAndSettledAtMonitorOnEveryState()
        throws NoSuchMethodException {
        EventHandler rolled = TriggerListener.class.getMethod("onBlockDamage", BlockDamageEvent.class)
            .getAnnotation(EventHandler.class);
        assertThat(rolled.priority()).isEqualTo(EventPriority.HIGH);
        assertThat(rolled.ignoreCancelled()).isTrue();
        EventHandler settled = TriggerListener.class.getMethod("onBlockDamageOutcome", BlockDamageEvent.class)
            .getAnnotation(EventHandler.class);
        assertThat(settled.priority()).isEqualTo(EventPriority.MONITOR);
        assertThat(settled.ignoreCancelled()).isFalse();
    }

    @Test
    void aDamageEventAPluginFiresAsASubclassStartsNothing() throws Exception {
        aDig(false);
        BlockDamageEvent probe = new BlockDamageEvent(player, pane, BlockFace.UP, pickaxe, false) { };

        dispatch(listener, probe);

        verify(pipeline, never()).pending(anyString());
        verify(pipeline, never()).fire(anyString(), any(), any(), any(), any());
        verifyNoInteractions(equipment);
        assertThat(probe.getInstaBreak()).isFalse();
    }

    @Test
    void aDigNoEnchantmentAnswersReadsNoEquipment() {
        BlockDamageEvent dig = aDig(false);
        when(pipeline.wants(BuiltInTriggers.BLOCK_DAMAGE)).thenReturn(false);

        listener.onBlockDamage(dig);

        verifyNoInteractions(equipment);
        verify(pipeline, never()).pending(anyString());
        verify(pipeline, never()).fire(anyString(), any(), any(), any(), any());
    }

    @Test
    void theDigTakesTheItemOfTheEventInTheMainHandAndNotWhatTheHandHoldsNow() {
        BlockDamageEvent dig = aDig(false);
        ItemStack plain = mock(ItemStack.class);
        BlockDamageEvent switched = new BlockDamageEvent(player, pane, BlockFace.UP, plain, false);
        when(equipment.held(plain, Slot.MAIN_HAND)).thenReturn(null);

        listener.onBlockDamage(dig);
        listener.onBlockDamage(switched);
        listener.onBlockDamageOutcome(switched);

        verify(equipment).held(pickaxe, Slot.MAIN_HAND);
        verify(equipment).held(plain, Slot.MAIN_HAND);
        verify(equipment, never()).held(player);
        verify(pipeline).pending("dig");
        verify(pipeline).fire(eq(BuiltInTriggers.BLOCK_DAMAGE), eq(player), eq(List.of(pickaxeHeld)), eq(pending),
            any());
        assertThat(listener.held()).isEqualTo(1);
    }

    @Test
    void theHitBreaksAtOnceOnlyWhenAnEffectAskedAndIsNeverSetBack() {
        AtomicBoolean ask = new AtomicBoolean(true);
        doAnswer(invocation -> {
            Consumer<Activation> seed = invocation.getArgument(4);
            Activation activation = new Activation(BuiltInTriggers.BLOCK_DAMAGE, player, "glass_breaker", 1,
                Slot.MAIN_HAND);
            seed.accept(activation);
            if (ask.get()) {
                activation.get(Keys.DIG).orElseThrow().breakNow();
            }
            return true;
        }).when(pipeline).fire(eq(BuiltInTriggers.BLOCK_DAMAGE), eq(player), any(), eq(pending), any());
        BlockDamageEvent asked = aDig(false);
        listener.onBlockDamage(asked);

        ask.set(false);
        BlockDamageEvent slow = aDig(false);
        listener.onBlockDamage(slow);
        BlockDamageEvent instant = aDig(true);
        listener.onBlockDamage(instant);

        assertThat(asked.getInstaBreak()).isTrue();
        assertThat(slow.getInstaBreak()).isFalse();
        assertThat(instant.getInstaBreak()).isTrue();
    }

    @Test
    void aDigKeepsWhatFiredUntilMonitorWhenTheTriggerThrows() {
        BlockDamageEvent dig = aDig(false);
        IllegalStateException failure = new IllegalStateException("effect");
        doAnswer(invocation -> {
            throw failure;
        }).when(pipeline).fire(eq(BuiltInTriggers.BLOCK_DAMAGE), eq(player), any(), eq(pending), any());

        assertThatThrownBy(() -> listener.onBlockDamage(dig)).isSameAs(failure);
        assertThat(listener.held()).isEqualTo(1);
        listener.onBlockDamageOutcome(dig);

        verify(pending).settle(false);
        assertThat(listener.held()).isZero();
        assertThat(dig.getInstaBreak()).isFalse();
    }

    @Test
    void aDigNoEnchantmentAnsweredKeepsNothing() {
        BlockDamageEvent dig = aDig(false);
        when(pending.isEmpty()).thenReturn(true);

        listener.onBlockDamage(dig);
        listener.onBlockDamageOutcome(dig);

        assertThat(listener.held()).isZero();
        verify(pending, never()).settle(anyBoolean());
    }

    @Test
    void theFirstHitOfAGlassBreakerBreaksAPaneAtOnceAndLeavesStoneToDigAsUsual() throws Exception {
        EngineTypes types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());
        ItemGroups groups = ItemGroups.read(StrictYaml.parse("groups:\n  pickaxe: {materials: [diamond_pickaxe]}\n"
            + "block-groups:\n  glass: {materials: [glass, glass_pane]}\n", "groups.yml"), "groups.yml",
            new TestMaterials());
        FakeWorld world = new FakeWorld();
        world.set(new Pos(0, 64, 0), "glass_pane").set(new Pos(1, 64, 0), "stone");
        Protection protection = mock(Protection.class);
        Names names = new Names(List::of, List::of, List::of, List::of, List::of, groups::ids, groups::blockIds);
        MiningEffects.register(types, names, new BlockEffect.Context(protection, world, () -> groups,
            new MiningLimit(() -> 64, () -> 0L), new MiningStats()));
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.loadFromString("blocks: glass");
        Options blocks = types.effects().find("insta_break").orElseThrow().options()
            .read(new ConfigReader(yaml, "glass_breaker.yml", line -> { }), "");
        TriggerBinding binding = new TriggerBinding(BuiltInTriggers.BLOCK_DAMAGE, Scaled.constant(100),
            Duration.ZERO, false, false, Options.NONE, List.of(), List.of(new TypeUse("insta_break", blocks)));
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(new EnchantmentDefinition("glass_breaker",
            true, 1, Set.of("pickaxe"), Set.of(), Set.of(), Set.of(), List.of(binding), List.of(), null)));
        List<String> errors = new ArrayList<>();
        Pipeline engine = new Pipeline(() -> registry, types, new Random(7), (actor, id) -> false,
            () -> new Budget(8, 4), (source, error) -> errors.add(source + ": " + error), new ProjectileStats());
        when(equipment.held(pickaxe, Slot.MAIN_HAND)).thenReturn(new Held(Slot.MAIN_HAND,
            StoredEnchant.of(ItemState.EMPTY.with("glass_breaker", 1), registry)));
        TriggerListener digs = new TriggerListener(engine, equipment, () -> registry, null, (digger, block) -> null,
            drops, NO_EXTRAS, new ProjectileStats(), noFriends(engine), new BukkitDeaths(), new DeathStats(),
            NO_ALLIES);
        Player steve = Fakes.player("steve");
        BlockDamageEvent glass = new BlockDamageEvent(steve, FakeWorld.block(0, 64, 0), BlockFace.UP, pickaxe,
            false);
        BlockDamageEvent stone = new BlockDamageEvent(steve, FakeWorld.block(1, 64, 0), BlockFace.UP, pickaxe,
            false);

        dispatch(digs, glass);
        dispatch(digs, stone);

        assertThat(glass.getInstaBreak()).isTrue();
        assertThat(stone.getInstaBreak()).isFalse();
        assertThat(errors).isEmpty();
        assertThat(engine.trace().of(steve.getUniqueId())).extracting(Attempt::outcome)
            .containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.UNCHANGED);
        assertThat(world.type(new Pos(0, 64, 0))).isEqualTo("glass_pane");
        verifyNoInteractions(protection);
        assertThat(digs.held()).isZero();
    }

    private final List<Held> worn = List.of(new Held(Slot.CHEST, List.of()));

    /** {@code trigger} answers, holding its activations in {@link #pending} under the trace name {@code name}. */
    private void answering(String trigger, String name) {
        when(pipeline.wants(trigger)).thenReturn(true);
        when(pipeline.pending(name)).thenReturn(pending);
        when(equipment.held(player)).thenReturn(worn);
        when(player.getLocation()).thenAnswer(invocation -> at(0, 64, 0));
    }

    @Test
    @SuppressWarnings("unchecked")
    void aSneakRollsAtHighAndRunsItsEffectsAtMonitorOnlyWhenTheToggleStands() {
        answering("sneak", "sneak");
        PlayerToggleSneakEvent sneak = new PlayerToggleSneakEvent(player, true);

        listener.onSneak(sneak);

        ArgumentCaptor<Consumer<Activation>> seed = ArgumentCaptor.forClass(Consumer.class);
        verify(pipeline).fire(eq("sneak"), eq(player), eq(worn), eq(pending), seed.capture());
        verify(pending, never()).settle(anyBoolean());
        assertThat(listener.held()).isEqualTo(1);
        Activation activation = mock(Activation.class, RETURNS_SELF);
        seed.getValue().accept(activation);
        verify(activation).set(Keys.EVENT, sneak);
        verify(activation).set(Keys.ENTERED, true);
        listener.onSneakOutcome(sneak);
        verify(pending).settle(false);

        Pending cancelled = mock(Pending.class);
        when(pipeline.pending("sneak")).thenReturn(cancelled);
        PlayerToggleSneakEvent stopped = new PlayerToggleSneakEvent(player, false);
        listener.onSneak(stopped);
        stopped.setCancelled(true);
        listener.onSneakOutcome(stopped);

        verify(cancelled).settle(true);
        assertThat(listener.held()).isZero();
    }

    @Test
    void aSneakNoEnchantmentAnswersReadsNoEquipmentAndOneNoneAnsweredKeepsNothing() {
        PlayerToggleSneakEvent sneak = new PlayerToggleSneakEvent(player, true);
        listener.onSneak(sneak);
        verifyNoInteractions(equipment);
        verify(pipeline, never()).pending(anyString());

        answering("sneak", "sneak");
        when(pending.isEmpty()).thenReturn(true);
        listener.onSneak(sneak);
        listener.onSneakOutcome(sneak);

        assertThat(listener.held()).isZero();
        verify(pending, never()).settle(anyBoolean());
    }

    private final World overworld = mock(World.class);

    /** The middle of the floor of the block at {@code x}, {@code y}, {@code z}. */
    private Location at(int x, int y, int z) {
        return new Location(overworld, x + 0.5, y, z + 0.5);
    }

    @Test
    @SuppressWarnings("unchecked")
    void aMoveIntoAnotherBlockRollsAtHighAndRunsItsEffectsAtMonitorWhenItStands() {
        answering("move_block", "move");
        World world = mock(World.class);
        when(world.getBlockAt(any(Location.class))).thenReturn(field);
        Location to = new Location(world, 1.5, 64, 0.5);
        PlayerMoveEvent move = new PlayerMoveEvent(player, at(0, 64, 0), to);

        listener.onMove(move);

        ArgumentCaptor<Consumer<Activation>> seed = ArgumentCaptor.forClass(Consumer.class);
        verify(pipeline).fire(eq("move_block"), eq(player), eq(worn), eq(pending), seed.capture());
        Activation activation = mock(Activation.class, RETURNS_SELF);
        seed.getValue().accept(activation);
        verify(activation).set(Keys.EVENT, move);
        verify(activation).set(Keys.BLOCK, field);
        assertThat(listener.held()).isEqualTo(1);
        move.setTo(new Location(world, 1.9, 64.4, 0.1));
        listener.onMoveOutcome(move);

        verify(pending).settle(false);
        assertThat(listener.held()).isZero();
    }

    @Test
    void aMoveAPluginCancelsOrSendsElsewhereAfterHighSettlesCancelled() {
        answering("move_block", "move");
        Pending cancelled = mock(Pending.class);
        Pending back = mock(Pending.class);
        Pending elsewhere = mock(Pending.class);
        Pending otherWorld = mock(Pending.class);
        Pending teleported = mock(Pending.class);
        when(pipeline.pending("move")).thenReturn(cancelled, back, elsewhere, otherWorld, teleported);

        PlayerMoveEvent first = new PlayerMoveEvent(player, at(0, 64, 0), at(1, 64, 0));
        listener.onMove(first);
        first.setCancelled(true);
        listener.onMoveOutcome(first);
        PlayerMoveEvent second = new PlayerMoveEvent(player, at(0, 64, 0), at(1, 64, 0));
        listener.onMove(second);
        second.setTo(at(0, 64, 0));
        listener.onMoveOutcome(second);
        PlayerMoveEvent third = new PlayerMoveEvent(player, at(0, 64, 0), at(1, 64, 0));
        listener.onMove(third);
        third.setTo(at(1, 65, 0));
        listener.onMoveOutcome(third);

        PlayerMoveEvent fourth = new PlayerMoveEvent(player, at(0, 64, 0), at(1, 64, 0));
        listener.onMove(fourth);
        fourth.setTo(new Location(mock(World.class), 1.5, 64, 0.5));
        listener.onMoveOutcome(fourth);
        PlayerMoveEvent fifth = new PlayerMoveEvent(player, at(0, 64, 0), at(1, 64, 0));
        listener.onMove(fifth);
        when(player.getLocation()).thenAnswer(invocation -> at(0, 80, 0));
        listener.onMoveOutcome(fifth);

        verify(cancelled).settle(true);
        verify(back).settle(true);
        verify(elsewhere).settle(true);
        verify(otherWorld).settle(true);
        verify(teleported).settle(true);
        assertThat(listener.held()).isZero();
    }

    @Test
    void aMoveInsideOneBlockFiresNothing() {
        answering("move_block", "move");
        PlayerMoveEvent move = new PlayerMoveEvent(player, at(0, 64, 0), new Location(overworld, 0.9, 64.9, 0.1));

        listener.onMove(move);
        listener.onMoveOutcome(move);

        verify(pipeline, never()).pending(anyString());
        verify(pipeline, never()).fire(anyString(), any(), any(), any(), any());
        assertThat(listener.held()).isZero();
    }

    @Test
    @SuppressWarnings("unchecked")
    void aReelRollsAtHighAndRunsItsEffectsAtMonitorOnlyWhenItStands() {
        answering("fish", "reel");
        FishHook hook = mock(FishHook.class);
        LivingEntity caught = mock(LivingEntity.class);
        PlayerFishEvent reel = new PlayerFishEvent(player, caught, hook, PlayerFishEvent.State.CAUGHT_ENTITY);

        listener.onFish(reel);

        ArgumentCaptor<Consumer<Activation>> seed = ArgumentCaptor.forClass(Consumer.class);
        verify(pipeline).fire(eq("fish"), eq(player), eq(worn), eq(pending), seed.capture());
        Activation activation = mock(Activation.class, RETURNS_SELF);
        seed.getValue().accept(activation);
        verify(activation).set(Keys.EVENT, reel);
        verify(activation).set(Keys.VICTIM, caught);
        listener.onFishOutcome(reel);
        verify(pending).settle(false);

        Pending cancelled = mock(Pending.class);
        when(pipeline.pending("reel")).thenReturn(cancelled);
        PlayerFishEvent again = new PlayerFishEvent(player, null, hook, PlayerFishEvent.State.REEL_IN);
        listener.onFish(again);
        again.setCancelled(true);
        listener.onFishOutcome(again);

        verify(cancelled).settle(true);
        assertThat(listener.held()).isZero();
    }

    @Test
    void aCastABiteOrALureFiresNothing() {
        answering("fish", "reel");
        FishHook hook = mock(FishHook.class);

        for (PlayerFishEvent.State state : List.of(PlayerFishEvent.State.FISHING, PlayerFishEvent.State.BITE,
            PlayerFishEvent.State.LURED)) {
            PlayerFishEvent cast = new PlayerFishEvent(player, null, hook, state);
            listener.onFish(cast);
            listener.onFishOutcome(cast);
        }

        verify(pipeline, never()).pending(anyString());
        assertThat(listener.held()).isZero();
    }

    private final FishHook bobber = mock(FishHook.class);

    /** A stack of {@code amount} of {@code type} that holds no data, of which 64 make a full stack. */
    private static ItemStack stack(Material type, int amount) {
        ItemStack stack = mock(ItemStack.class);
        when(stack.getType()).thenReturn(type);
        when(stack.getAmount()).thenReturn(amount);
        when(stack.getMaxStackSize()).thenReturn(64);
        return stack;
    }

    /** An item entity that holds {@code stack}, in a world when {@code valid}, as a hooked drop is. */
    private static Item item(ItemStack stack, boolean valid) {
        Item item = mock(Item.class);
        when(item.isValid()).thenReturn(valid);
        when(item.getItemStack()).thenReturn(stack);
        return item;
    }

    /**
     * Makes fish run its seed on {@code activations} activations of each reel of {@link #player}, each of which asks
     * through the catch it carries that it come up as two when {@code ask} holds, and gives the activations seeded.
     */
    private List<Activation> reeling(int activations, boolean ask) {
        answering(BuiltInTriggers.FISH, "reel");
        List<Activation> seeded = new ArrayList<>();
        doAnswer(invocation -> {
            Consumer<Activation> seed = invocation.getArgument(4);
            for (int index = 0; index < activations; index++) {
                Activation activation = new Activation(BuiltInTriggers.FISH, player, "double_catch", 1,
                    Slot.MAIN_HAND);
                seed.accept(activation);
                seeded.add(activation);
                if (ask) {
                    activation.get(Keys.CATCH).ifPresent(CatchBox::ask);
                }
            }
            return true;
        }).when(pipeline).fire(eq(BuiltInTriggers.FISH), eq(player), any(), eq(pending), any());
        return seeded;
    }

    @Test
    void aCatchFromTheWaterCarriesItsItemAndComesUpAsTwoOnceHoweverManyEffectsAsk() {
        List<Activation> seeded = reeling(2, true);
        ItemStack cod = stack(Material.COD, 1);
        ItemStack two = stack(Material.COD, 2);
        when(cod.asQuantity(2)).thenReturn(two);
        Item caught = item(cod, false);
        PlayerFishEvent reel = new PlayerFishEvent(player, caught, bobber, PlayerFishEvent.State.CAUGHT_FISH);

        listener.onFish(reel);

        assertThat(seeded).hasSize(2).allSatisfy(activation -> {
            assertThat(activation.get(Keys.EVENT)).contains(reel);
            assertThat(activation.get(Keys.VICTIM)).isEmpty();
            assertThat(activation.get(Keys.CATCH)).get().satisfies(box -> {
                assertThat(box.type()).isEqualTo("cod");
                assertThat(box.amount()).isEqualTo(1);
                assertThat(box.plain()).isTrue();
                assertThat(box.full()).isFalse();
                assertThat(box.doubled()).isEqualTo(2);
            });
        });
        assertThat(seeded.getFirst().get(Keys.CATCH)).containsSame(seeded.getLast().get(Keys.CATCH).orElseThrow());
        verify(caught).setItemStack(two);
        verify(caught).setItemStack(any());
        verify(cod, never()).setAmount(anyInt());

        listener.onFishOutcome(reel);

        verify(pending).settle(false);
        verify(caught).setItemStack(any());
        assertThat(listener.held()).isZero();
    }

    @Test
    void aCatchNoEffectAsksForComesUpAsItWasAndAStackWithDataIsNotPlain() {
        List<Activation> seeded = reeling(1, false);
        ItemStack named = stack(Material.SALMON, 40);
        when(named.hasItemMeta()).thenReturn(true);
        Item caught = item(named, false);

        listener.onFish(new PlayerFishEvent(player, caught, bobber, PlayerFishEvent.State.CAUGHT_FISH));

        assertThat(seeded.getFirst().get(Keys.CATCH)).get().satisfies(box -> {
            assertThat(box.type()).isEqualTo("salmon");
            assertThat(box.plain()).isFalse();
            assertThat(box.doubled()).isEqualTo(64);
        });
        verify(caught, never()).setItemStack(any());
        verify(named, never()).asQuantity(anyInt());
    }

    @Test
    void aHookedItemOnTheGroundAnItemAlreadyInTheWorldAndAnEmptyCatchNeverComeUpAsTwo() {
        List<Activation> seeded = reeling(1, true);
        Item diamonds = item(stack(Material.DIAMOND, 5), true);
        Item fake = item(stack(Material.COD, 1), true);
        Item landed = item(stack(Material.COD, 1), false);
        ItemStack air = stack(Material.AIR, 0);
        when(air.isEmpty()).thenReturn(true);
        Item empty = item(air, false);

        listener.onFish(new PlayerFishEvent(player, diamonds, bobber, PlayerFishEvent.State.CAUGHT_ENTITY));
        listener.onFish(new PlayerFishEvent(player, fake, bobber, PlayerFishEvent.State.CAUGHT_FISH));
        listener.onFish(new PlayerFishEvent(player, landed, bobber, PlayerFishEvent.State.IN_GROUND));
        listener.onFish(new PlayerFishEvent(player, empty, bobber, PlayerFishEvent.State.CAUGHT_FISH));

        assertThat(seeded).hasSize(4).allSatisfy(activation -> {
            assertThat(activation.get(Keys.CATCH)).isEmpty();
            assertThat(activation.get(Keys.VICTIM)).isEmpty();
        });
        for (Item item : List.of(diamonds, fake, landed, empty)) {
            verify(item, never()).setItemStack(any());
        }
    }

    @Test
    void aCatchAPluginCancelsAfterHighSettlesCancelledAndOneCancelledBeforeHighIsNeverRead() throws Exception {
        reeling(1, true);
        ItemStack cod = stack(Material.COD, 1);
        ItemStack two = stack(Material.COD, 2);
        when(cod.asQuantity(2)).thenReturn(two);
        Item caught = item(cod, false);
        PlayerFishEvent reel = new PlayerFishEvent(player, caught, bobber, PlayerFishEvent.State.CAUGHT_FISH);

        listener.onFish(reel);
        reel.setCancelled(true);
        listener.onFishOutcome(reel);

        verify(pending).settle(true);
        verify(caught).setItemStack(two);

        Item blocked = item(stack(Material.COD, 1), false);
        PlayerFishEvent region = new PlayerFishEvent(player, blocked, bobber, PlayerFishEvent.State.CAUGHT_FISH);
        region.setCancelled(true);
        dispatch(listener, region);

        verifyNoInteractions(blocked);
        verify(pipeline).fire(eq(BuiltInTriggers.FISH), any(), any(), any(), any());
        assertThat(listener.held()).isZero();
    }

    @Test
    void theCatchIsGrownAtHighOnlySoAnItemAPluginSetsAfterwardsStays() {
        reeling(1, true);
        ItemStack cod = stack(Material.COD, 1);
        ItemStack two = stack(Material.COD, 2);
        when(cod.asQuantity(2)).thenReturn(two);
        Item caught = item(cod, false);
        PlayerFishEvent reel = new PlayerFishEvent(player, caught, bobber, PlayerFishEvent.State.CAUGHT_FISH);
        ItemStack replaced = stack(Material.TROPICAL_FISH, 1);

        listener.onFish(reel);
        caught.setItemStack(replaced);
        listener.onFishOutcome(reel);

        InOrder order = inOrder(caught);
        order.verify(caught).setItemStack(two);
        order.verify(caught).setItemStack(replaced);
        verify(caught, times(2)).setItemStack(any());
    }

    @Test
    void aReelNoEnchantmentAnswersReadsNotWhatItCaught() {
        answering(BuiltInTriggers.FISH, "reel");
        when(pipeline.wants(BuiltInTriggers.FISH)).thenReturn(false);
        PlayerFishEvent reel = spy(new PlayerFishEvent(player, item(stack(Material.COD, 1), false), bobber,
            PlayerFishEvent.State.CAUGHT_FISH));

        listener.onFish(reel);
        listener.onFishOutcome(reel);

        verify(reel, never()).getCaught();
        verify(pipeline, never()).pending(anyString());
        verify(pipeline, never()).fire(anyString(), any(), any(), any(), any());
    }

    /** A click of {@link #player} with {@link #hoe} in the main hand that interact answers. */
    private void interactAnswers() {
        when(pipeline.listens("interact")).thenReturn(true);
        when(pipeline.pending("click")).thenReturn(pending);
        when(equipment.held(hoe, Slot.MAIN_HAND)).thenReturn(hoeHeld);
    }

    @Test
    void aClickInTheAirIsNotCancelledThoughItArrivesWithTheUseOfABlockDenied() {
        interactAnswers();
        PlayerInteractEvent air = click(Action.RIGHT_CLICK_AIR, hoe, null, EquipmentSlot.HAND);
        assertThat(air.isCancelled()).isTrue();

        listener.onInteract(air);

        verify(pipeline).fire(eq("interact"), eq(player), eq(List.of(hoeHeld)), eq(pending), any());
        verify(pending, never()).settle(anyBoolean());
        assertThat(listener.held()).isEqualTo(1);
        listener.onInteractOutcome(air);
        verify(pending).settle(false);
        assertThat(listener.held()).isZero();
    }

    @Test
    void aClickWhoseUseOfTheItemAPluginDeniesAfterHighSettlesCancelled() {
        interactAnswers();
        Pending denied = mock(Pending.class);
        Pending blockOnly = mock(Pending.class);
        when(pipeline.pending("click")).thenReturn(denied, blockOnly);

        PlayerInteractEvent first = click(Action.RIGHT_CLICK_BLOCK, hoe, field, EquipmentSlot.HAND);
        listener.onInteract(first);
        first.setUseItemInHand(Event.Result.DENY);
        listener.onInteractOutcome(first);
        PlayerInteractEvent second = click(Action.RIGHT_CLICK_BLOCK, hoe, field, EquipmentSlot.HAND);
        listener.onInteract(second);
        second.setUseInteractedBlock(Event.Result.DENY);
        listener.onInteractOutcome(second);

        verify(denied).settle(true);
        verify(blockOnly).settle(false);
        assertThat(listener.held()).isZero();
    }

    @Test
    void interactAndBlockUseOnOneClickSettleApartEachByItsOwnRule() {
        Pending click = mock(Pending.class);
        Pending use = mock(Pending.class);
        aUse();
        interactAnswers();
        when(pipeline.pending("click")).thenReturn(click);
        when(pipeline.pending("use")).thenReturn(use);
        PlayerInteractEvent event = click(Action.RIGHT_CLICK_BLOCK, hoe, field, EquipmentSlot.HAND);

        listener.onBlockUse(event);
        listener.onInteract(event);
        event.setUseInteractedBlock(Event.Result.DENY);
        listener.onBlockUseOutcome(event);
        listener.onInteractOutcome(event);

        verify(use).settle(true);
        verify(click).settle(false);
        verify(use, never()).abandon();
        verify(click, never()).abandon();
        assertThat(listener.held()).isZero();
    }

    @Test
    void theFourHeldTriggersAreSeenAtHighAndSettledAtMonitorOnEveryState() throws NoSuchMethodException {
        Map<String, Class<?>> events = Map.of("Sneak", PlayerToggleSneakEvent.class, "Move", PlayerMoveEvent.class,
            "Fish", PlayerFishEvent.class, "Interact", PlayerInteractEvent.class);
        for (Map.Entry<String, Class<?>> entry : events.entrySet()) {
            EventHandler rolled = TriggerListener.class.getMethod("on" + entry.getKey(), entry.getValue())
                .getAnnotation(EventHandler.class);
            assertThat(rolled.priority()).as(entry.getKey()).isEqualTo(EventPriority.HIGH);
            assertThat(rolled.ignoreCancelled()).as(entry.getKey()).isEqualTo(!"Interact".equals(entry.getKey()));
            EventHandler settled = TriggerListener.class.getMethod("on" + entry.getKey() + "Outcome",
                entry.getValue()).getAnnotation(EventHandler.class);
            assertThat(settled.priority()).as(entry.getKey()).isEqualTo(EventPriority.MONITOR);
            assertThat(settled.ignoreCancelled()).as(entry.getKey()).isFalse();
        }
    }

    @Test
    void aSneakRunsItsEffectOnlyAtMonitorAndACancelledToggleGivesTheCooldownBack() {
        List<String> ran = new ArrayList<>();
        EngineTypes types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());
        types.effects().register(Types.effect("mark", "Records the sneak it ran for.", OptionSchema.NONE,
            (activation, options) -> ran.add(String.valueOf(activation.get(Keys.ENTERED).orElseThrow()))));
        TriggerBinding binding = new TriggerBinding("sneak", Scaled.constant(100), Duration.ofMinutes(1), false,
            false, Options.NONE, List.of(), List.of(new TypeUse("mark", Options.NONE)));
        EnchantmentRegistry registry = EnchantmentRegistry.of(List.of(new EnchantmentDefinition("ninja", true, 1,
            Set.of("chestplate"), Set.of(), Set.of(), Set.of(), List.of(binding), List.of(), null)));
        Pipeline engine = new Pipeline(() -> registry, types, new Random(7), (actor, id) -> false,
            () -> new Budget(8, 4), (source, error) -> ran.add("error " + error), new ProjectileStats());
        Player steve = Fakes.player("steve");
        when(equipment.held(steve)).thenReturn(List.of(new Held(Slot.CHEST,
            StoredEnchant.of(ItemState.EMPTY.with("ninja", 1), registry))));
        TriggerListener sneaks = new TriggerListener(engine, equipment, () -> registry, null,
            (digger, block) -> null, drops, NO_EXTRAS, new ProjectileStats(), noFriends(engine), new BukkitDeaths(),
            new DeathStats(), NO_ALLIES);

        PlayerToggleSneakEvent denied = new PlayerToggleSneakEvent(steve, true);
        sneaks.onSneak(denied);
        assertThat(ran).isEmpty();
        denied.setCancelled(true);
        sneaks.onSneakOutcome(denied);
        assertThat(ran).isEmpty();

        PlayerToggleSneakEvent sneak = new PlayerToggleSneakEvent(steve, true);
        sneaks.onSneak(sneak);
        assertThat(ran).isEmpty();
        sneaks.onSneakOutcome(sneak);
        assertThat(ran).containsExactly("true");

        assertThat(engine.trace().of(steve.getUniqueId())).extracting(Attempt::outcome)
            .containsExactly(Attempt.Outcome.CANCELLED, Attempt.Outcome.FIRED);
        assertThat(sneaks.held()).isZero();
    }

    @Test
    void aMeleeHitSeedsTheMiddleOfTheVictimAsItsPlace() {
        aHit(10);

        listener.onDamage(hit);

        Activation first = new Activation("melee_hit", striker, "sample", 1, null);
        Activation second = new Activation("melee_hit", striker, "sample", 1, null);
        ArgumentCaptor<Consumer<Activation>> seed = seeds();
        verify(pipeline).fire(eq("melee_hit"), eq(striker), any(), eq(pending), seed.capture());
        seed.getValue().accept(first);
        seed.getValue().accept(second);
        assertThat(first.get(Keys.PLACE)).contains(new Location(world, 0.5, 65, 0.5));
        assertThat(first.get(Keys.PLACE).orElseThrow()).isNotSameAs(second.get(Keys.PLACE).orElseThrow());
        assertThat(first.get(Keys.SHOT)).isEmpty();
    }

    @SuppressWarnings("unchecked")
    private static ArgumentCaptor<Consumer<Activation>> seeds() {
        return ArgumentCaptor.forClass(Consumer.class);
    }

    @SuppressWarnings("unchecked")
    private static ArgumentCaptor<Collection<Held>> helds() {
        return ArgumentCaptor.forClass(Collection.class);
    }

    private final EnchantmentRegistry bows = EnchantmentRegistry.of(List.of(new EnchantmentDefinition("venom", true, 5,
        Set.of("bow"), Set.of(), Set.of(), Set.of(), List.of(), List.of(), null)));
    private final List<StoredEnchant> venom = StoredEnchant.of(ItemState.EMPTY.with("venom", 3), bows);
    private final ProjectileStats shotStats = new ProjectileStats();
    private final TriggerListener shots = new TriggerListener(pipeline, equipment, () -> bows, null,
        (digger, block) -> null, drops, NO_EXTRAS, shotStats, noFriends(pipeline),
        new BukkitDeaths(), new DeathStats(), NO_ALLIES);
    private final Player archer = archer();
    private final ItemStack bow = launcher(Material.BOW);
    private final ItemStack crossbow = launcher(Material.CROSSBOW);

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    private static Player archer() {
        Player archer = mock(Player.class);
        when(archer.getUniqueId()).thenReturn(id("archer"));
        when(archer.getTicksLived()).thenReturn(400);
        when(archer.isOnline()).thenReturn(true);
        return archer;
    }

    private static ItemStack launcher(Material type) {
        ItemStack launcher = mock(ItemStack.class);
        when(launcher.getType()).thenReturn(type);
        return launcher;
    }

    /** A projectile of {@code type} with an id from {@code name}, an empty persistent data container and no shooter. */
    private static <T extends Projectile> T projectile(Class<T> type, String name) {
        T projectile = mock(type);
        when(projectile.getUniqueId()).thenReturn(id(name));
        when(projectile.getPersistentDataContainer()).thenReturn(new CopiedData());
        return projectile;
    }

    /** An arrow {@link #archer} shot from a bow with Venom III, which carries its record and is at 1.5 64.2 -3.5. */
    private Arrow aShotArrow(String name) {
        Arrow arrow = projectile(Arrow.class, name);
        when(arrow.getShooter()).thenReturn(archer);
        when(arrow.getLocation()).thenAnswer(call -> new Location(world, 1.5, 64.2, -3.5));
        ShotData.write(arrow, venom, new Shot(id(name), id(name), false, false, "minecraft:bow"), EquipmentSlot.HAND);
        return arrow;
    }

    private final Pending launchPending = mock(Pending.class);
    private final Pending landingPending = mock(Pending.class);

    /** Lets projectile_launch and projectile_hit answer, holding launches and landings in their own pendings. */
    private void listening() {
        when(pipeline.listens("projectile_launch")).thenReturn(true);
        when(pipeline.listens("projectile_hit")).thenReturn(true);
        when(pipeline.pending("launch")).thenReturn(launchPending);
        when(pipeline.pending("landing")).thenReturn(landingPending);
    }

    private static EntityShootBowEvent shoot(LivingEntity shooter, ItemStack launcher, Entity projectile,
                                             EquipmentSlot hand) {
        return new EntityShootBowEvent(shooter, launcher, null, projectile, hand, 1, true);
    }

    /** Runs {@code test} on a server where the calling thread owns every entity. */
    private static void owningEveryEntity(Runnable test) {
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(any(Entity.class))).thenReturn(true);
            test.run();
        }
    }

    @Test
    void theArrowsOfAMultishotVolleyAreOneShotLedByTheCentreArrow() {
        listening();
        when(equipment.shot(archer, crossbow)).thenReturn(venom);
        Arrow centre = projectile(Arrow.class, "centre");
        Arrow left = projectile(Arrow.class, "left");
        SpectralArrow right = projectile(SpectralArrow.class, "right");

        for (AbstractArrow arrow : List.of(centre, left, right)) {
            shots.onShoot(shoot(archer, crossbow, arrow, EquipmentSlot.HAND));
        }

        assertThat(ShotData.read(centre, bows).shot()).isEqualTo(new Shot(id("centre"), id("centre"), false, false,
            "minecraft:crossbow"));
        assertThat(ShotData.read(left, bows).shot()).isEqualTo(new Shot(id("centre"), id("left"), true, false,
            "minecraft:crossbow"));
        assertThat(ShotData.read(right, bows).shot()).isEqualTo(new Shot(id("centre"), id("right"), true, false,
            "minecraft:crossbow"));
        assertThat(ShotData.read(right, bows).hand()).isEqualTo(EquipmentSlot.HAND);
        assertThat(ShotData.read(right, bows).enchants()).extracting(StoredEnchant::id, StoredEnchant::level)
            .containsExactly(tuple("venom", 3));

        ArgumentCaptor<Collection<Held>> held = helds();
        ArgumentCaptor<Consumer<Activation>> seed = seeds();
        verify(pipeline, times(3)).fire(eq("projectile_launch"), eq(archer), held.capture(), eq(launchPending),
            seed.capture());
        assertThat(held.getAllValues()).allSatisfy(items -> assertThat(items)
            .containsExactly(new Held(Slot.MAIN_HAND, venom)));
        List<Shot> seeded = new ArrayList<>();
        for (Consumer<Activation> each : seed.getAllValues()) {
            Activation activation = new Activation("projectile_launch", archer, "venom", 3, Slot.MAIN_HAND);
            each.accept(activation);
            seeded.add(activation.get(Keys.SHOT).orElseThrow());
            assertThat(activation.get(Keys.EVENT)).containsInstanceOf(EntityShootBowEvent.class);
        }
        assertThat(seeded).extracting(Shot::id).containsOnly(id("centre"));
        assertThat(seeded).extracting(Shot::extra).containsExactly(false, true, true);
        assertThat(counted(shotStats, "Shots")).isEqualTo("1 shots, 3 projectiles: 3 arrows, 0 tridents; 2 extra: 2"
            + " from Multishot, 0 from MultiArrow");
    }

    @Test
    void aShotOfTheNextTickOrTheOtherHandIsANewShot() {
        listening();
        when(equipment.shot(archer, bow)).thenReturn(venom);
        Arrow first = projectile(Arrow.class, "first");
        Arrow offHand = projectile(Arrow.class, "off hand");
        Arrow later = projectile(Arrow.class, "later");

        shots.onShoot(shoot(archer, bow, first, EquipmentSlot.HAND));
        shots.onShoot(shoot(archer, bow, offHand, EquipmentSlot.OFF_HAND));
        when(archer.getTicksLived()).thenReturn(401);
        shots.onShoot(shoot(archer, bow, later, EquipmentSlot.OFF_HAND));

        assertThat(ShotData.read(offHand, bows).shot()).isEqualTo(new Shot(id("off hand"), id("off hand"), false,
            false, "minecraft:bow"));
        assertThat(ShotData.read(offHand, bows).hand()).isEqualTo(EquipmentSlot.OFF_HAND);
        assertThat(ShotData.read(later, bows).shot().id()).isEqualTo(id("later"));
        assertThat(ShotData.read(later, bows).shot().extra()).isFalse();
        ArgumentCaptor<Collection<Held>> held = helds();
        verify(pipeline, times(3)).fire(eq("projectile_launch"), eq(archer), held.capture(), eq(launchPending), any());
        assertThat(held.getAllValues()).extracting(items -> items.iterator().next().slot())
            .containsExactly(Slot.MAIN_HAND, Slot.OFF_HAND, Slot.OFF_HAND);
    }

    @Test
    void aFireworkACrossbowShootsIsNotCaptured() {
        listening();
        when(equipment.shot(archer, crossbow)).thenReturn(venom);
        Firework rocket = projectile(Firework.class, "rocket");

        shots.onShoot(shoot(archer, crossbow, rocket, EquipmentSlot.HAND));

        assertThat(((CopiedData) rocket.getPersistentDataContainer()).isEmpty()).isTrue();
        assertThat(counted(shotStats, "Not captured")).isEqualTo("1 firework rockets, 0 mob shots while engine.mobs"
            + " is off, 0 replaced or removed by a plugin, 0 launches cancelled");
        assertThat(counted(shotStats, "Shots")).startsWith("0 shots, 0 projectiles");
        verifyNoInteractions(equipment);
        verify(pipeline, never()).fire(anyString(), any(), any(), any());
        verify(pipeline, never()).fire(anyString(), any(), any(), any(), any());
    }

    @Test
    void onlyAThrownTridentIsCapturedAtItsLaunch() {
        listening();
        Snowball snowball = projectile(Snowball.class, "snowball");
        when(snowball.getShooter()).thenReturn(archer);
        Arrow dispensed = projectile(Arrow.class, "dispensed");

        shots.onLaunch(new ProjectileLaunchEvent(snowball));
        shots.onLaunch(new ProjectileLaunchEvent(dispensed));

        verifyNoInteractions(equipment);
        verify(pipeline, never()).fire(anyString(), any(), any(), any());
        verify(pipeline, never()).fire(anyString(), any(), any(), any(), any());
        assertThat(((CopiedData) dispensed.getPersistentDataContainer()).isEmpty()).isTrue();
    }

    @Test
    void anOffHandTridentRecordsTheOffHandAndIsAShotOfItsOwn() {
        listening();
        ItemStack thrown = launcher(Material.TRIDENT);
        Trident trident = projectile(Trident.class, "trident");
        when(trident.getShooter()).thenReturn(archer);
        when(trident.getItemStack()).thenReturn(thrown);
        when(archer.getActiveItemHand()).thenReturn(EquipmentSlot.OFF_HAND);
        when(equipment.shot(archer, thrown)).thenReturn(venom);
        Arrow before = projectile(Arrow.class, "before");
        when(equipment.shot(archer, bow)).thenReturn(venom);
        shots.onShoot(shoot(archer, bow, before, EquipmentSlot.OFF_HAND));

        shots.onLaunch(new ProjectileLaunchEvent(trident));

        ShotData.Captured read = ShotData.read(trident, bows);
        assertThat(read.shot()).isEqualTo(new Shot(id("trident"), id("trident"), false, false, "minecraft:trident"));
        assertThat(read.hand()).isEqualTo(EquipmentSlot.OFF_HAND);
        ArgumentCaptor<Collection<Held>> held = helds();
        ArgumentCaptor<Consumer<Activation>> seed = seeds();
        verify(pipeline, times(2)).fire(eq("projectile_launch"), eq(archer), held.capture(), eq(launchPending),
            seed.capture());
        assertThat(held.getValue()).containsExactly(new Held(Slot.OFF_HAND, venom));
        Activation activation = new Activation("projectile_launch", archer, "venom", 3, Slot.OFF_HAND);
        seed.getValue().accept(activation);
        assertThat(activation.get(Keys.PROJECTILE)).containsSame(trident);
        assertThat(activation.get(Keys.SHOT)).contains(read.shot());
        assertThat(counted(shotStats, "Shots")).isEqualTo("2 shots, 2 projectiles: 1 arrows, 1 tridents; 0 extra: 0"
            + " from Multishot, 0 from MultiArrow");
    }

    @Test
    void aMobShotIsCapturedOnlyWhileMobsUseEnchantments() {
        listening();
        ItemAccess items = mock(ItemAccess.class);
        when(items.view(bow)).thenReturn(new ItemView(ItemState.EMPTY.with("venom", 3), ItemView.Source.GLINTWORK,
            List.of()));
        ItemStack plain = launcher(Material.BOW);
        when(items.view(plain)).thenReturn(new ItemView(ItemState.EMPTY, ItemView.Source.NONE, List.of()));
        AtomicBoolean mobs = new AtomicBoolean();
        ProjectileStats stats = new ProjectileStats();
        TriggerListener reading = new TriggerListener(pipeline, new EquipmentReader(items, () -> bows, mobs::get),
            () -> bows, null, (digger, block) -> null, drops, NO_EXTRAS, stats, noFriends(pipeline),
            new BukkitDeaths(), new DeathStats(), NO_ALLIES);
        Skeleton skeleton = mock(Skeleton.class);
        when(skeleton.getUniqueId()).thenReturn(id("skeleton"));
        Arrow whileOff = projectile(Arrow.class, "while off");
        Arrow plainWhileOff = projectile(Arrow.class, "plain while off");
        Arrow whileOn = projectile(Arrow.class, "while on");
        Arrow players = projectile(Arrow.class, "player's");

        reading.onShoot(shoot(skeleton, bow, whileOff, EquipmentSlot.HAND));
        when(skeleton.getTicksLived()).thenReturn(1);
        reading.onShoot(shoot(skeleton, plain, plainWhileOff, EquipmentSlot.HAND));
        reading.onShoot(shoot(archer, bow, players, EquipmentSlot.HAND));

        assertThat(ShotData.has(whileOff)).isFalse();
        assertThat(ShotData.has(plainWhileOff)).isFalse();
        assertThat(ShotData.has(players)).isTrue();
        verify(pipeline, never()).fire(eq("projectile_launch"), eq(skeleton), any(), any(), any());
        verify(pipeline).fire(eq("projectile_launch"), eq(archer), any(), any(), any());
        assertThat(counted(stats, "Not captured")).isEqualTo("0 firework rockets, 1 mob shots while engine.mobs is"
            + " off, 0 replaced or removed by a plugin, 0 launches cancelled");

        mobs.set(true);
        when(skeleton.getTicksLived()).thenReturn(2);
        reading.onShoot(shoot(skeleton, bow, whileOn, EquipmentSlot.HAND));
        when(skeleton.getTicksLived()).thenReturn(3);
        reading.onShoot(shoot(skeleton, plain, plainWhileOff, EquipmentSlot.HAND));

        assertThat(ShotData.read(whileOn, bows).enchants()).extracting(StoredEnchant::id).containsExactly("venom");
        verify(pipeline).fire(eq("projectile_launch"), eq(skeleton), any(), any(), any());
        assertThat(counted(stats, "Not captured")).startsWith("0 firework rockets, 1 mob shots");
        assertThat(counted(stats, "Shots")).startsWith("2 shots, 2 projectiles: 2 arrows");
    }

    @Test
    void aMultishotVolleyOfAMobLeftUncapturedCountsAsOneMobShot() {
        listening();
        ItemAccess items = mock(ItemAccess.class);
        when(items.view(crossbow)).thenReturn(new ItemView(ItemState.EMPTY.with("venom", 3), ItemView.Source.GLINTWORK,
            List.of()));
        ProjectileStats stats = new ProjectileStats();
        TriggerListener reading = new TriggerListener(pipeline, new EquipmentReader(items, () -> bows, () -> false),
            () -> bows, null, (digger, block) -> null, drops, NO_EXTRAS, stats, noFriends(pipeline),
            new BukkitDeaths(), new DeathStats(), NO_ALLIES);
        Pillager pillager = mock(Pillager.class);
        when(pillager.getUniqueId()).thenReturn(id("pillager"));
        List<Arrow> volley = List.of(projectile(Arrow.class, "centre"), projectile(Arrow.class, "left"),
            projectile(Arrow.class, "right"));

        for (Arrow arrow : volley) {
            reading.onShoot(shoot(pillager, crossbow, arrow, EquipmentSlot.HAND));
        }
        assertThat(counted(stats, "Not captured")).isEqualTo("0 firework rockets, 1 mob shots while engine.mobs is"
            + " off, 0 replaced or removed by a plugin, 0 launches cancelled");

        when(pillager.getTicksLived()).thenReturn(40);
        reading.onShoot(shoot(pillager, crossbow, projectile(Arrow.class, "next"), EquipmentSlot.HAND));

        assertThat(volley).noneMatch(ShotData::has);
        verify(pipeline, never()).fire(eq("projectile_launch"), eq(pillager), any(), any(), any());
        assertThat(counted(stats, "Not captured")).startsWith("0 firework rockets, 2 mob shots");
        assertThat(counted(stats, "Shots")).startsWith("0 shots, 0 projectiles");
    }

    @Test
    void nothingIsCapturedWhileStandingByOrWhenNoShotOrHitTriggerListens() {
        when(equipment.shot(archer, bow)).thenReturn(venom);
        Arrow unheard = projectile(Arrow.class, "unheard");
        Arrow standing = projectile(Arrow.class, "standing by");

        shots.onShoot(shoot(archer, bow, unheard, EquipmentSlot.HAND));
        listening();
        when(pipeline.standingBy()).thenReturn(true);
        shots.onShoot(shoot(archer, bow, standing, EquipmentSlot.HAND));

        assertThat(ShotData.has(unheard)).isFalse();
        assertThat(ShotData.has(standing)).isFalse();
        verifyNoInteractions(equipment);
    }

    @Test
    void anArrowWithoutAShotTriggerStillCarriesTheBowForItsHits() {
        when(pipeline.listens("projectile_hit")).thenReturn(true);
        when(equipment.shot(archer, bow)).thenReturn(venom);
        Arrow arrow = projectile(Arrow.class, "arrow");

        shots.onShoot(shoot(archer, bow, arrow, EquipmentSlot.HAND));

        assertThat(ShotData.read(arrow, bows).enchants()).extracting(StoredEnchant::id).containsExactly("venom");
        verify(pipeline, never()).pending(anyString());
        assertThat(shots.held()).isZero();
    }

    @Test
    void aLauncherWithoutEnchantmentsWritesNothingAndFiresNothing() {
        listening();
        when(equipment.shot(archer, bow)).thenReturn(List.of());
        Arrow arrow = projectile(Arrow.class, "arrow");

        shots.onShoot(shoot(archer, bow, arrow, EquipmentSlot.HAND));

        assertThat(ShotData.has(arrow)).isFalse();
        verify(pipeline, never()).fire(anyString(), any(), any(), any());
        verify(pipeline, never()).fire(anyString(), any(), any(), any(), any());
    }

    /** A hit of {@code damager} on {@link #struck} for 6, answered by projectile_hit and damage_taken. */
    private EntityDamageByEntityEvent aShotHit(Entity damager) {
        EntityDamageByEntityEvent shot = mock(EntityDamageByEntityEvent.class);
        when(shot.getEntity()).thenReturn(struck);
        when(shot.getDamager()).thenReturn(damager);
        when(shot.getCause()).thenReturn(EntityDamageEvent.DamageCause.PROJECTILE);
        when(shot.getDamage()).thenReturn(6.0);
        when(shot.getFinalDamage()).thenReturn(6.0);
        when(pipeline.pending("hit")).thenReturn(pending);
        when(pipeline.wants("damage_taken")).thenReturn(true);
        listening();
        return shot;
    }

    @Test
    void anArrowHitStartsProjectileHitWithTheCapturedLevelsShotAndPlace() {
        Arrow arrow = aShotArrow("arrow");
        EntityDamageByEntityEvent shot = aShotHit(arrow);

        owningEveryEntity(() -> shots.onDamage(shot));

        ArgumentCaptor<Collection<Held>> held = helds();
        ArgumentCaptor<Consumer<Activation>> seed = seeds();
        verify(pipeline).fire(eq("projectile_hit"), eq(archer), held.capture(), eq(pending), seed.capture());
        assertThat(held.getValue()).containsExactly(new Held(null, venom));
        verify(equipment, never()).held(archer);
        Activation activation = new Activation("projectile_hit", archer, "venom", 3, null);
        seed.getValue().accept(activation);
        assertThat(activation.get(Keys.VICTIM)).containsSame(struck);
        assertThat(activation.get(Keys.PROJECTILE)).containsSame(arrow);
        assertThat(activation.get(Keys.SHOT)).contains(new Shot(id("arrow"), id("arrow"), false, false,
            "minecraft:bow"));
        assertThat(activation.get(Keys.PLACE)).contains(new Location(world, 1.5, 64.2, -3.5));
        assertThat(activation.get(Keys.FACE)).isEmpty();
        verify(pipeline).fire(eq("damage_taken"), eq(struck), any(), eq(pending), any());
    }

    @Test
    void aBowSwappedWhileTheArrowFliesChangesNothingForItsHit() {
        listening();
        when(equipment.shot(archer, bow)).thenReturn(venom);
        Arrow arrow = projectile(Arrow.class, "arrow");
        when(arrow.getShooter()).thenReturn(archer);
        when(arrow.getLocation()).thenAnswer(call -> new Location(world, 0, 64, 0));
        shots.onShoot(shoot(archer, bow, arrow, EquipmentSlot.HAND));
        when(equipment.shot(archer, bow)).thenReturn(List.of());
        when(equipment.held(archer)).thenReturn(List.of());
        EntityDamageByEntityEvent shot = aShotHit(arrow);

        owningEveryEntity(() -> shots.onDamage(shot));

        ArgumentCaptor<Collection<Held>> held = helds();
        verify(pipeline).fire(eq("projectile_hit"), eq(archer), held.capture(), eq(pending), any());
        assertThat(held.getValue()).containsExactly(new Held(null, venom));
    }

    @Test
    void aFireworkBlastStartsNoProjectileHitEvenWithARecordFromAnOlderBuild() {
        Firework rocket = projectile(Firework.class, "rocket");
        when(rocket.getShooter()).thenReturn(archer);
        ShotData.write(rocket, venom, new Shot(id("rocket"), id("rocket"), false, false, "minecraft:crossbow"),
            EquipmentSlot.HAND);
        EntityDamageByEntityEvent blast = aShotHit(rocket);
        when(blast.getCause()).thenReturn(EntityDamageEvent.DamageCause.ENTITY_EXPLOSION);

        owningEveryEntity(() -> shots.onDamage(blast));

        verify(pipeline, never()).fire(eq("projectile_hit"), any(), any(), any(), any());
        ArgumentCaptor<Consumer<Activation>> seed = seeds();
        verify(pipeline).fire(eq("damage_taken"), eq(struck), any(), eq(pending), seed.capture());
        Activation activation = new Activation("damage_taken", struck, "sample", 1, Slot.CHEST);
        seed.getValue().accept(activation);
        assertThat(activation.get(Keys.ATTACKER)).containsSame(archer);
    }

    /** A landing of {@code projectile} on a block, on its north face. */
    private ProjectileHitEvent landing(Projectile projectile) {
        return new ProjectileHitEvent(projectile, null, mock(Block.class), BlockFace.NORTH);
    }

    @Test
    void aStandingBlockLandingStartsProjectileHitAndMarksTheProjectileLanded() {
        listening();
        Arrow arrow = aShotArrow("arrow");
        ProjectileHitEvent landing = landing(arrow);

        owningEveryEntity(() -> shots.onProjectileHit(landing));
        assertThat(ShotData.read(arrow, bows).landed()).isFalse();
        verify(landingPending, never()).settle(anyBoolean());
        assertThat(shots.held()).isEqualTo(1);
        shots.onProjectileHitOutcome(landing);

        verify(landingPending).settle(false);
        assertThat(shots.held()).isZero();
        assertThat(ShotData.read(arrow, bows).landed()).isTrue();
        ArgumentCaptor<Collection<Held>> held = helds();
        ArgumentCaptor<Consumer<Activation>> seed = seeds();
        verify(pipeline).fire(eq("projectile_hit"), eq(archer), held.capture(), eq(landingPending), seed.capture());
        assertThat(held.getValue()).containsExactly(new Held(null, venom));
        Activation activation = new Activation("projectile_hit", archer, "venom", 3, null);
        seed.getValue().accept(activation);
        assertThat(activation.get(Keys.EVENT)).containsSame(landing);
        assertThat(activation.get(Keys.PROJECTILE)).containsSame(arrow);
        assertThat(activation.get(Keys.BLOCK)).containsSame(landing.getHitBlock());
        assertThat(activation.get(Keys.FACE)).contains(BlockFace.NORTH);
        assertThat(activation.get(Keys.PLACE)).contains(new Location(world, 1.5, 64.2, -3.5));
        assertThat(activation.get(Keys.SHOT).orElseThrow().id()).isEqualTo(id("arrow"));
        assertThat(activation.get(Keys.VICTIM)).isEmpty();
        assertThat(counted(shotStats, "Landings")).isEqualTo("1 first landings, 0 landings again that started"
            + " nothing");
    }

    @Test
    void anArrowKnockedOutOfItsBlockStartsNothingWhenItLandsAgain() {
        listening();
        Arrow arrow = aShotArrow("arrow");
        ProjectileHitEvent first = landing(arrow);
        owningEveryEntity(() -> shots.onProjectileHit(first));
        shots.onProjectileHitOutcome(first);

        ProjectileHitEvent again = new ProjectileHitEvent(arrow, null, mock(Block.class), BlockFace.UP);
        owningEveryEntity(() -> shots.onProjectileHit(again));
        shots.onProjectileHitOutcome(again);

        verify(pipeline).fire(eq("projectile_hit"), any(), any(), any(), any());
        verify(landingPending).settle(false);
        assertThat(ShotData.read(arrow, bows).landed()).isTrue();
        assertThat(counted(shotStats, "Landings")).isEqualTo("1 first landings, 1 landings again that started"
            + " nothing");
    }

    @Test
    void aLandingAgainIsCountedWhetherOrNotProjectileHitListens() {
        Arrow arrow = aShotArrow("arrow");
        ShotData.markLanded(arrow);
        Arrow plain = projectile(Arrow.class, "plain");
        when(plain.getShooter()).thenReturn(archer);

        owningEveryEntity(() -> {
            shots.onProjectileHit(landing(arrow));
            shots.onProjectileHit(landing(plain));
        });

        assertThat(counted(shotStats, "Landings")).isEqualTo("0 first landings, 1 landings again that started"
            + " nothing");
        verify(pipeline, never()).fire(anyString(), any(), any(), any(), any());
    }

    @Test
    void aLandingAPluginCancelledLeavesTheProjectileToLandAgain() {
        listening();
        Arrow arrow = aShotArrow("arrow");
        ProjectileHitEvent cancelled = landing(arrow);

        owningEveryEntity(() -> shots.onProjectileHit(cancelled));
        cancelled.setCancelled(true);
        shots.onProjectileHitOutcome(cancelled);
        assertThat(ShotData.read(arrow, bows).landed()).isFalse();

        ProjectileHitEvent standing = landing(arrow);
        owningEveryEntity(() -> shots.onProjectileHit(standing));
        shots.onProjectileHitOutcome(standing);
        assertThat(ShotData.read(arrow, bows).landed()).isTrue();
        owningEveryEntity(() -> shots.onProjectileHit(landing(arrow)));

        verify(pipeline, times(2)).fire(eq("projectile_hit"), any(), any(), any(), any());
        InOrder settled = inOrder(landingPending);
        settled.verify(landingPending).settle(true);
        settled.verify(landingPending).settle(false);
        assertThat(counted(shotStats, "Landings")).isEqualTo("1 first landings, 1 landings again that started"
            + " nothing");
    }

    @Test
    void aTridentThatStrikesAMobAndThenLandsStartsProjectileHitTwice() {
        Trident trident = projectile(Trident.class, "trident");
        when(trident.getShooter()).thenReturn(archer);
        when(trident.getLocation()).thenAnswer(call -> new Location(world, 0, 65, 0));
        ShotData.write(trident, venom, new Shot(id("trident"), id("trident"), false, false, "minecraft:trident"),
            EquipmentSlot.HAND);
        EntityDamageByEntityEvent strike = aShotHit(trident);
        ProjectileHitEvent struckMob = new ProjectileHitEvent(trident, struck, null, null);
        ProjectileHitEvent landing = landing(trident);

        owningEveryEntity(() -> {
            shots.onProjectileHit(struckMob);
            shots.onDamage(strike);
            shots.onProjectileHitOutcome(struckMob);
            shots.onProjectileHit(landing);
        });
        shots.onProjectileHitOutcome(landing);

        verify(pipeline).fire(eq("projectile_hit"), eq(archer), any(), eq(pending), any());
        verify(pipeline).fire(eq("projectile_hit"), eq(archer), any(), eq(landingPending), any());
        verify(landingPending).settle(false);
        assertThat(ShotData.read(trident, bows).landed()).isTrue();
    }

    @Test
    void aHitOnAnItemFrameAPaintingABoatOrAnEndCrystalStartsNothing() {
        listening();
        Arrow arrow = aShotArrow("arrow");
        List<Entity> builds = List.of(mock(ItemFrame.class), mock(Painting.class), mock(Boat.class),
            mock(EnderCrystal.class));

        owningEveryEntity(() -> {
            for (Entity build : builds) {
                EntityDamageByEntityEvent damage = mock(EntityDamageByEntityEvent.class);
                when(damage.getEntity()).thenReturn(build);
                when(damage.getDamager()).thenReturn(arrow);
                ProjectileHitEvent hitBuild = new ProjectileHitEvent(arrow, build, null, null);
                shots.onDamage(damage);
                shots.onProjectileHit(hitBuild);
                shots.onProjectileHitOutcome(hitBuild);
            }
        });

        verify(pipeline, never()).pending(anyString());
        verify(pipeline, never()).fire(anyString(), any(), any(), any());
        verify(pipeline, never()).fire(anyString(), any(), any(), any(), any());
        assertThat(ShotData.read(arrow, bows).landed()).isFalse();
    }

    @Test
    void aLandingOfAShooterAnotherThreadOwnsOrWhoLeftStartsNothing() {
        listening();
        Arrow arrow = aShotArrow("arrow");

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(any(Entity.class))).thenReturn(false);
            shots.onProjectileHit(landing(arrow));
        }
        when(archer.isOnline()).thenReturn(false);
        owningEveryEntity(() -> shots.onProjectileHit(landing(arrow)));

        verify(pipeline, never()).fire(anyString(), any(), any(), any());
        verify(pipeline, never()).fire(anyString(), any(), any(), any(), any());
        assertThat(shots.held()).isZero();
        assertThat(counted(shotStats, "Hits far from the shooter")).isEqualTo("1");
        assertThat(counted(shotStats, "Landings")).startsWith("0 first landings, 0 landings again");
    }

    @Test
    void aHitOfACapturedArrowWhoseShooterAnotherThreadOwnsStartsNoProjectileHitAndIsCounted() {
        Arrow arrow = aShotArrow("arrow");
        EntityDamageByEntityEvent far = aShotHit(arrow);
        Arrow plain = projectile(Arrow.class, "plain");
        when(plain.getShooter()).thenReturn(archer);
        EntityDamageByEntityEvent plainHit = aShotHit(plain);
        Snowball snowball = projectile(Snowball.class, "snowball");
        when(snowball.getShooter()).thenReturn(archer);
        EntityDamageByEntityEvent snowballHit = aShotHit(snowball);

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(any(Entity.class))).thenReturn(false);
            shots.onDamage(far);
            shots.onDamage(plainHit);
            shots.onDamage(snowballHit);
        }
        when(archer.isOnline()).thenReturn(false);
        owningEveryEntity(() -> shots.onDamage(aShotHit(arrow)));

        verify(pipeline, never()).fire(eq("projectile_hit"), any(), any(), any(), any());
        verify(pipeline, times(4)).fire(eq("damage_taken"), eq(struck), any(), eq(pending), any());
        assertThat(counted(shotStats, "Hits far from the shooter")).isEqualTo("1");
    }

    @Test
    void aPlainArrowIsNeverWrittenWhenItLands() {
        listening();
        Arrow plain = projectile(Arrow.class, "plain");
        when(plain.getShooter()).thenReturn(archer);
        ProjectileHitEvent landing = landing(plain);

        owningEveryEntity(() -> shots.onProjectileHit(landing));
        shots.onProjectileHitOutcome(landing);

        assertThat(((CopiedData) plain.getPersistentDataContainer()).isEmpty()).isTrue();
        verify(pipeline, never()).fire(anyString(), any(), any(), any());
        verify(pipeline, never()).fire(anyString(), any(), any(), any(), any());
    }

    @Test
    void theShotAndLandingHandlersRunAtTheirPriorities() throws NoSuchMethodException {
        for (String name : List.of("onShoot", "onLaunch", "onProjectileHit")) {
            EventHandler handler = TriggerListener.class.getMethod(name, projectileEvent(name))
                .getAnnotation(EventHandler.class);
            assertThat(handler.priority()).as(name).isEqualTo(EventPriority.HIGH);
            assertThat(handler.ignoreCancelled()).as(name).isTrue();
        }
        for (String name : List.of("onShootOutcome", "onLaunchOutcome", "onProjectileHitOutcome")) {
            EventHandler outcome = TriggerListener.class.getMethod(name, projectileEvent(name))
                .getAnnotation(EventHandler.class);
            assertThat(outcome.priority()).as(name).isEqualTo(EventPriority.MONITOR);
            assertThat(outcome.ignoreCancelled()).as(name).isFalse();
        }
    }

    private static Class<?> projectileEvent(String handler) {
        if (handler.startsWith("onShoot")) {
            return EntityShootBowEvent.class;
        }
        return handler.startsWith("onLaunch") ? ProjectileLaunchEvent.class : ProjectileHitEvent.class;
    }

    /** Sends {@code shot} and then {@code launch} through the handlers of {@code listener}, as Paper does. */
    private static void shotThrough(TriggerListener listener, EntityShootBowEvent shot, ProjectileLaunchEvent launch) {
        listener.onShoot(shot);
        listener.onShootOutcome(shot);
        listener.onLaunch(launch);
        listener.onLaunchOutcome(launch);
    }

    @Test
    void theLaunchesOfAMultishotVolleyEachSettleAtTheirOwnLaunchMonitor() {
        listening();
        Pending centreHeld = mock(Pending.class);
        Pending leftHeld = mock(Pending.class);
        Pending rightHeld = mock(Pending.class);
        when(pipeline.pending("launch")).thenReturn(centreHeld, leftHeld, rightHeld);
        when(equipment.shot(archer, crossbow)).thenReturn(venom);
        InOrder settled = inOrder(centreHeld, leftHeld, rightHeld);

        for (String name : List.of("centre", "left", "right")) {
            Arrow arrow = projectile(Arrow.class, name);
            EntityShootBowEvent shot = shoot(archer, crossbow, arrow, EquipmentSlot.HAND);
            ProjectileLaunchEvent launch = new ProjectileLaunchEvent(arrow);
            shots.onShoot(shot);
            shots.onShootOutcome(shot);
            assertThat(shots.held()).as(name).isEqualTo(1);
            shots.onLaunch(launch);
            launch.setCancelled(name.equals("right"));
            shots.onLaunchOutcome(launch);
        }

        settled.verify(centreHeld).settle(false);
        settled.verify(leftHeld).settle(false);
        settled.verify(rightHeld).settle(true);
        for (Pending each : List.of(centreHeld, leftHeld, rightHeld)) {
            verify(each, never()).abandon();
        }
        assertThat(shots.held()).isZero();
        assertThat(counted(shotStats, "Not captured")).endsWith("0 replaced or removed by a plugin, 1 launches"
            + " cancelled");
    }

    @Test
    void aLaunchNoEnchantmentAnsweredKeepsNothing() {
        listening();
        when(launchPending.isEmpty()).thenReturn(true);
        when(equipment.shot(archer, bow)).thenReturn(venom);
        Arrow arrow = projectile(Arrow.class, "arrow");
        EntityShootBowEvent shot = shoot(archer, bow, arrow, EquipmentSlot.HAND);

        shots.onShoot(shot);
        assertThat(shots.held()).isZero();
        shots.onShootOutcome(shot);
        shots.onLaunchOutcome(new ProjectileLaunchEvent(arrow));

        verify(pipeline).fire(eq("projectile_launch"), eq(archer), any(), eq(launchPending), any());
        verify(launchPending, never()).settle(anyBoolean());
        assertThat(ShotData.has(arrow)).isTrue();
    }

    /** What Venom of {@link #marked} ran its effect for: the trigger and the id of the projectile. */
    private final List<String> marks = new ArrayList<>();

    private static TriggerBinding marking(String trigger) {
        return new TriggerBinding(trigger, Scaled.constant(100), Duration.ofMinutes(1), false, false, Options.NONE,
            List.of(), List.of(new TypeUse("mark", Options.NONE)));
    }

    private static EngineTypes markTypes(List<String> marks) {
        EngineTypes types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());
        types.effects().register(Types.effect("mark", "Records the projectile it ran for.", OptionSchema.NONE,
            (activation, options) -> marks.add(activation.trigger() + " "
                + activation.get(Keys.PROJECTILE).orElseThrow().getUniqueId())));
        return types;
    }

    /** Venom, whose launches and landings each mark their projectile, with a minute of cooldown on each. */
    private final EnchantmentRegistry marked = EnchantmentRegistry.of(List.of(new EnchantmentDefinition("venom", true,
        5, Set.of("bow"), Set.of(), Set.of(), Set.of(), List.of(marking("projectile_launch"),
        marking(BuiltInTriggers.PROJECTILE_HIT)), List.of(), null)));
    private final Pipeline engine = new Pipeline(() -> marked, markTypes(marks), new Random(7),
        (actor, id) -> false, () -> new Budget(8, 4), (source, error) -> marks.add("error " + error),
        new ProjectileStats());
    private final ProjectileStats holdStats = new ProjectileStats();
    private final TriggerListener holding = new TriggerListener(engine, equipment, () -> marked, null,
        (digger, block) -> null, drops, NO_EXTRAS, holdStats, noFriends(engine), new BukkitDeaths(), new DeathStats(),
        NO_ALLIES);

    /** Puts Venom III of {@link #marked} on {@code launcher} of {@link #archer}. */
    private void markingVenomOn(ItemStack launcher) {
        when(equipment.shot(archer, launcher)).thenReturn(StoredEnchant.of(ItemState.EMPTY.with("venom", 3), marked));
    }

    private List<Attempt> attempts() {
        return engine.trace().of(archer.getUniqueId());
    }

    private static String mark(String trigger, String projectile) {
        return trigger + " " + id(projectile);
    }

    /** A trident {@link #archer} throws from the main hand, with Venom III of {@link #marked}. */
    private Trident aThrownTrident(String name) {
        ItemStack thrown = launcher(Material.TRIDENT);
        Trident trident = projectile(Trident.class, name);
        when(trident.getShooter()).thenReturn(archer);
        when(trident.getItemStack()).thenReturn(thrown);
        when(archer.getActiveItemHand()).thenReturn(EquipmentSlot.HAND);
        markingVenomOn(thrown);
        return trident;
    }

    @Test
    void aStandingLaunchRunsAtTheLaunchMonitorAndUsesItsCooldown() {
        markingVenomOn(bow);
        Arrow arrow = projectile(Arrow.class, "arrow");
        EntityShootBowEvent shot = shoot(archer, bow, arrow, EquipmentSlot.HAND);
        ProjectileLaunchEvent launch = new ProjectileLaunchEvent(arrow);

        holding.onShoot(shot);
        holding.onShootOutcome(shot);
        holding.onLaunch(launch);
        assertThat(marks).isEmpty();
        assertThat(attempts()).isEmpty();
        assertThat(holding.held()).isEqualTo(1);
        holding.onLaunchOutcome(launch);

        assertThat(marks).containsExactly(mark("projectile_launch", "arrow"));
        assertThat(holding.held()).isZero();

        Arrow next = projectile(Arrow.class, "next");
        when(archer.getTicksLived()).thenReturn(420);
        shotThrough(holding, shoot(archer, bow, next, EquipmentSlot.HAND), new ProjectileLaunchEvent(next));

        assertThat(marks).containsExactly(mark("projectile_launch", "arrow"));
        assertThat(attempts()).extracting(Attempt::outcome)
            .containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.COOLDOWN);
        assertThat(counted(holdStats, "Not captured")).endsWith("0 replaced or removed by a plugin, 0 launches"
            + " cancelled");
        assertThat(counted(holdStats, "Shots")).startsWith("2 shots, 2 projectiles: 2 arrows");
    }

    @Test
    void aShotCancelledAtTheShootEventRunsNothingAndGivesBackItsCooldown() {
        markingVenomOn(bow);
        Arrow arrow = projectile(Arrow.class, "arrow");
        EntityShootBowEvent shot = shoot(archer, bow, arrow, EquipmentSlot.HAND);

        holding.onShoot(shot);
        shot.setCancelled(true);
        holding.onShootOutcome(shot);

        assertThat(marks).isEmpty();
        assertThat(holding.held()).isZero();
        assertThat(attempts()).extracting(Attempt::outcome, Attempt::detail, Attempt::notes).containsExactly(
            tuple(Attempt.Outcome.CANCELLED, "the launch was cancelled", List.of("The cooldown was given back.")));

        Arrow next = projectile(Arrow.class, "next");
        when(archer.getTicksLived()).thenReturn(401);
        shotThrough(holding, shoot(archer, bow, next, EquipmentSlot.HAND), new ProjectileLaunchEvent(next));

        assertThat(marks).containsExactly(mark("projectile_launch", "next"));
        assertThat(counted(holdStats, "Not captured")).endsWith("0 replaced or removed by a plugin, 1 launches"
            + " cancelled");
    }

    @Test
    void aReplacedProjectileEndsCancelled() {
        markingVenomOn(bow);
        Arrow arrow = projectile(Arrow.class, "arrow");
        Snowball replacement = projectile(Snowball.class, "replacement");
        EntityShootBowEvent shot = shoot(archer, bow, arrow, EquipmentSlot.HAND);
        ProjectileLaunchEvent launch = new ProjectileLaunchEvent(replacement);

        holding.onShoot(shot);
        shot.setProjectile(replacement);
        holding.onShootOutcome(shot);
        assertThat(holding.held()).isZero();
        holding.onLaunch(launch);
        holding.onLaunchOutcome(launch);

        assertThat(marks).isEmpty();
        assertThat(attempts()).extracting(Attempt::outcome, Attempt::detail, Attempt::notes).containsExactly(
            tuple(Attempt.Outcome.CANCELLED, "the launch was cancelled", List.of("The cooldown was given back.")));
        assertThat(counted(holdStats, "Not captured")).endsWith("1 replaced or removed by a plugin, 0 launches"
            + " cancelled");
    }

    @Test
    void aRemovedProjectileEndsCancelledAtOnce() {
        markingVenomOn(bow);
        Arrow arrow = projectile(Arrow.class, "arrow");
        EntityShootBowEvent shot = shoot(archer, bow, arrow, EquipmentSlot.HAND);

        holding.onShoot(shot);
        when(arrow.isDead()).thenReturn(true);
        holding.onShootOutcome(shot);

        assertThat(holding.held()).isZero();
        assertThat(marks).isEmpty();
        assertThat(attempts()).extracting(Attempt::outcome, Attempt::detail, Attempt::notes).containsExactly(
            tuple(Attempt.Outcome.CANCELLED, "the launch was cancelled", List.of("The cooldown was given back.")));
        assertThat(counted(holdStats, "Not captured")).endsWith("1 replaced or removed by a plugin, 0 launches"
            + " cancelled");
    }

    @Test
    void aProjectileAPluginSpawnedAndPutInPlaceOfTheArrowBeforeHighEndsCancelledAtTheShootMonitor() {
        markingVenomOn(bow);
        Arrow arrow = projectile(Arrow.class, "arrow");
        Arrow spawned = projectile(Arrow.class, "spawned");
        EntityShootBowEvent shot = shoot(archer, bow, arrow, EquipmentSlot.HAND);
        ProjectileLaunchEvent spawning = new ProjectileLaunchEvent(spawned);

        holding.onLaunch(spawning);
        holding.onLaunchOutcome(spawning);
        when(spawned.isValid()).thenReturn(true);
        shot.setProjectile(spawned);
        holding.onShoot(shot);
        holding.onShootOutcome(shot);

        assertThat(holding.held()).isZero();
        assertThat(marks).isEmpty();
        assertThat(attempts()).extracting(Attempt::outcome, Attempt::detail, Attempt::notes).containsExactly(
            tuple(Attempt.Outcome.CANCELLED, "the launch was cancelled", List.of("The cooldown was given back.")));
        assertThat(counted(holdStats, "Not captured")).endsWith("1 replaced or removed by a plugin, 0 launches"
            + " cancelled");
        assertThat(ShotData.has(spawned)).isTrue();

        Arrow next = projectile(Arrow.class, "next");
        when(archer.getTicksLived()).thenReturn(401);
        shotThrough(holding, shoot(archer, bow, next, EquipmentSlot.HAND), new ProjectileLaunchEvent(next));

        assertThat(marks).containsExactly(mark("projectile_launch", "next"));
    }

    @Test
    void aProjectileAPluginRemovedDuringItsLaunchEventEndsCancelledForAnArrowAndForATrident() {
        markingVenomOn(bow);
        Arrow arrow = projectile(Arrow.class, "arrow");
        EntityShootBowEvent shot = shoot(archer, bow, arrow, EquipmentSlot.HAND);
        ProjectileLaunchEvent launch = new ProjectileLaunchEvent(arrow);
        Trident trident = aThrownTrident("trident");
        ProjectileLaunchEvent thrown = new ProjectileLaunchEvent(trident);

        holding.onShoot(shot);
        holding.onShootOutcome(shot);
        holding.onLaunch(launch);
        when(arrow.isDead()).thenReturn(true);
        holding.onLaunchOutcome(launch);
        holding.onLaunch(thrown);
        assertThat(holding.held()).isEqualTo(1);
        when(trident.isDead()).thenReturn(true);
        holding.onLaunchOutcome(thrown);

        assertThat(marks).isEmpty();
        assertThat(holding.held()).isZero();
        assertThat(attempts()).extracting(Attempt::outcome, Attempt::detail, Attempt::notes).containsExactly(
            tuple(Attempt.Outcome.CANCELLED, "the launch was cancelled", List.of("The cooldown was given back.")),
            tuple(Attempt.Outcome.CANCELLED, "the launch was cancelled", List.of("The cooldown was given back.")));
        assertThat(counted(holdStats, "Not captured")).endsWith("2 replaced or removed by a plugin, 0 launches"
            + " cancelled");

        Arrow next = projectile(Arrow.class, "next");
        when(archer.getTicksLived()).thenReturn(401);
        shotThrough(holding, shoot(archer, bow, next, EquipmentSlot.HAND), new ProjectileLaunchEvent(next));

        assertThat(marks).containsExactly(mark("projectile_launch", "next"));
    }

    @Test
    void aCancelledLaunchEndsCancelledForAnArrowAndForATrident() {
        markingVenomOn(bow);
        Arrow arrow = projectile(Arrow.class, "arrow");
        EntityShootBowEvent shot = shoot(archer, bow, arrow, EquipmentSlot.HAND);
        ProjectileLaunchEvent launch = new ProjectileLaunchEvent(arrow);
        Trident trident = aThrownTrident("trident");
        ProjectileLaunchEvent thrown = new ProjectileLaunchEvent(trident);

        holding.onShoot(shot);
        holding.onShootOutcome(shot);
        holding.onLaunch(launch);
        launch.setCancelled(true);
        holding.onLaunchOutcome(launch);
        holding.onLaunch(thrown);
        assertThat(holding.held()).isEqualTo(1);
        thrown.setCancelled(true);
        holding.onLaunchOutcome(thrown);

        assertThat(marks).isEmpty();
        assertThat(holding.held()).isZero();
        assertThat(attempts()).extracting(Attempt::outcome, Attempt::detail, Attempt::notes).containsExactly(
            tuple(Attempt.Outcome.CANCELLED, "the launch was cancelled", List.of("The cooldown was given back.")),
            tuple(Attempt.Outcome.CANCELLED, "the launch was cancelled", List.of("The cooldown was given back.")));
        assertThat(counted(holdStats, "Not captured")).endsWith("0 replaced or removed by a plugin, 2 launches"
            + " cancelled");
        assertThat(counted(holdStats, "Shots")).isEqualTo("2 shots, 2 projectiles: 1 arrows, 1 tridents; 0 extra: 0"
            + " from Multishot, 0 from MultiArrow");
    }

    @Test
    void aStandingTridentLaunchRollsAtItsLaunchAndRunsAtItsMonitor() {
        Trident trident = aThrownTrident("trident");
        ProjectileLaunchEvent thrown = new ProjectileLaunchEvent(trident);

        holding.onLaunch(thrown);
        assertThat(marks).isEmpty();
        assertThat(holding.held()).isEqualTo(1);
        holding.onLaunchOutcome(thrown);

        assertThat(marks).containsExactly(mark("projectile_launch", "trident"));
        assertThat(holding.held()).isZero();
        assertThat(attempts()).extracting(Attempt::outcome).containsExactly(Attempt.Outcome.FIRED);
    }

    @Test
    void aStandingBlockLandingRunsAndMarksLanded() {
        Arrow arrow = aShotArrow("arrow");
        ProjectileHitEvent landing = landing(arrow);

        owningEveryEntity(() -> holding.onProjectileHit(landing));
        assertThat(marks).isEmpty();
        assertThat(attempts()).isEmpty();
        assertThat(holding.held()).isEqualTo(1);
        holding.onProjectileHitOutcome(landing);

        assertThat(marks).containsExactly(mark("projectile_hit", "arrow"));
        assertThat(attempts()).extracting(Attempt::outcome).containsExactly(Attempt.Outcome.FIRED);
        assertThat(ShotData.read(arrow, marked).landed()).isTrue();
        assertThat(holding.held()).isZero();
    }

    @Test
    void aCancelledBlockLandingRunsNothingAndTheArrowActsOnceWhenItLandsAgain() {
        Arrow arrow = aShotArrow("arrow");
        ProjectileHitEvent cancelled = landing(arrow);

        owningEveryEntity(() -> holding.onProjectileHit(cancelled));
        cancelled.setCancelled(true);
        holding.onProjectileHitOutcome(cancelled);

        assertThat(marks).isEmpty();
        assertThat(holding.held()).isZero();
        assertThat(ShotData.read(arrow, marked).landed()).isFalse();
        assertThat(attempts()).extracting(Attempt::outcome, Attempt::detail, Attempt::notes).containsExactly(
            tuple(Attempt.Outcome.CANCELLED, "the landing was cancelled", List.of("The cooldown was given back.")));

        ProjectileHitEvent fallen = landing(arrow);
        owningEveryEntity(() -> holding.onProjectileHit(fallen));
        holding.onProjectileHitOutcome(fallen);
        owningEveryEntity(() -> holding.onProjectileHit(landing(arrow)));

        assertThat(marks).containsExactly(mark("projectile_hit", "arrow"));
        assertThat(attempts()).extracting(Attempt::outcome)
            .containsExactly(Attempt.Outcome.CANCELLED, Attempt.Outcome.FIRED);
        assertThat(holding.held()).isZero();
    }

    /** The options of a projectile trigger whose schema holds {@code option}, with per set to {@code per}. */
    private static Options per(Option<String> option, String per) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("per", per);
        return OptionSchema.of(option).read(new ConfigReader(yaml, line -> { }), "");
    }

    /** A binding of {@code trigger} that marks, with {@code options} and {@code cooldown}. */
    private static TriggerBinding noting(String trigger, Options options, Duration cooldown) {
        return new TriggerBinding(trigger, Scaled.constant(100), cooldown, false, false, options, List.of(),
            List.of(new TypeUse("note", Options.NONE)));
    }

    /** What the note effect ran for: the enchantment, the trigger and the id of the projectile. */
    private final List<String> notes = new ArrayList<>();

    private static String note(String enchantment, String trigger, String projectile) {
        return enchantment + " " + trigger + " " + id(projectile);
    }

    /**
     * Boom, which notes a launch and a hit once per shot with a minute of cooldown on its hit, and Venom, which notes
     * every hit.
     */
    private final EnchantmentRegistry perShot = EnchantmentRegistry.of(List.of(
        new EnchantmentDefinition("boom", true, 3, Set.of("bow"), Set.of(), Set.of(), Set.of(), List.of(
            noting(BuiltInTriggers.PROJECTILE_LAUNCH, per(BuiltInTriggers.PER_LAUNCH, "shot"), Duration.ZERO),
            noting(BuiltInTriggers.PROJECTILE_HIT, per(BuiltInTriggers.PER_HIT, "shot"), Duration.ofMinutes(1))),
            List.of(), null),
        new EnchantmentDefinition("venom", true, 5, Set.of("bow"), Set.of(), Set.of(), Set.of(), List.of(
            noting(BuiltInTriggers.PROJECTILE_HIT, Options.NONE, Duration.ZERO)), List.of(), null)));
    private final Pipeline onceEngine = new Pipeline(() -> perShot, noteTypes(notes), new Random(7),
        (actor, id) -> false, () -> new Budget(8, 4), (source, error) -> notes.add("error " + error),
        new ProjectileStats());
    private final TriggerListener once = new TriggerListener(onceEngine, equipment, () -> perShot, null,
        (digger, block) -> null, drops, NO_EXTRAS, new ProjectileStats(), noFriends(onceEngine),
        new BukkitDeaths(), new DeathStats(), NO_ALLIES);

    private static EngineTypes noteTypes(List<String> notes) {
        EngineTypes types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());
        types.effects().register(Types.effect("note", "Records what it ran for.", OptionSchema.NONE,
            (activation, options) -> notes.add(activation.enchantment() + " " + activation.trigger() + " "
                + activation.get(Keys.PROJECTILE).orElseThrow().getUniqueId())));
        return types;
    }

    /** Puts Boom I and Venom II of {@link #perShot} on {@code launcher} of {@link #archer}. */
    private void boomAndVenomOn(ItemStack launcher) {
        when(equipment.shot(archer, launcher)).thenReturn(StoredEnchant.of(ItemState.EMPTY.with("boom", 1)
            .with("venom", 2), perShot));
    }

    /** The turns {@code projectile} took, as its glintwork:turns list holds them. */
    private static Object turnsOf(Projectile projectile) {
        CopiedData info = (CopiedData) ((CopiedData) projectile.getPersistentDataContainer())
            .raw(new NamespacedKey("glintwork", "shot_info"));
        Object turns = info == null ? null : info.raw(new NamespacedKey("glintwork", "turns"));
        return turns == null ? List.of() : turns;
    }

    /** An arrow of {@link #archer} that the launch has not captured yet, at 2.5 64 0. */
    private Arrow aLoosedArrow(String name) {
        Arrow arrow = projectile(Arrow.class, name);
        when(arrow.getShooter()).thenReturn(archer);
        when(arrow.getLocation()).thenAnswer(call -> new Location(world, 2.5, 64, 0));
        return arrow;
    }

    /** A hit of {@code projectile} on {@link #struck} for 6, cancelled by a plugin when {@code cancelled}. */
    private static EntityDamageByEntityEvent aStrike(Projectile projectile, LivingEntity victim, boolean cancelled) {
        EntityDamageByEntityEvent strike = mock(EntityDamageByEntityEvent.class);
        when(strike.getEntity()).thenReturn(victim);
        when(strike.getDamager()).thenReturn(projectile);
        when(strike.getCause()).thenReturn(EntityDamageEvent.DamageCause.PROJECTILE);
        when(strike.getDamage()).thenReturn(6.0);
        when(strike.getFinalDamage()).thenReturn(6.0);
        when(strike.isCancelled()).thenReturn(cancelled);
        return strike;
    }

    private List<Attempt> onceAttempts(String enchantment) {
        return onceEngine.trace().of(archer.getUniqueId()).stream()
            .filter(attempt -> attempt.enchantment().equals(enchantment)).toList();
    }

    @Test
    void aMultishotVolleyWithPerShotLetsOnlyTheCentreArrowStartTheEnchantment() {
        boomAndVenomOn(crossbow);
        List<Arrow> volley = new ArrayList<>();
        for (String name : List.of("centre", "left", "right")) {
            Arrow arrow = aLoosedArrow(name);
            volley.add(arrow);
            shotThrough(once, shoot(archer, crossbow, arrow, EquipmentSlot.HAND), new ProjectileLaunchEvent(arrow));
        }
        Arrow centre = volley.get(0);

        assertThat(notes).containsExactly(note("boom", "projectile_launch", "centre"));
        assertThat(turnsOf(centre)).isEqualTo(List.of("shot:boom#0#projectile_launch"));
        assertThat(turnsOf(volley.get(1))).isEqualTo(List.of());

        notes.clear();
        LivingEntity zombie = mock(LivingEntity.class);
        owningEveryEntity(() -> {
            for (Arrow arrow : List.of(volley.get(1), volley.get(2), centre)) {
                EntityDamageByEntityEvent strike = aStrike(arrow, zombie, false);
                once.onDamage(strike);
                once.onDamageOutcome(strike);
            }
        });

        assertThat(notes).containsExactly(note("venom", "projectile_hit", "left"),
            note("venom", "projectile_hit", "right"), note("boom", "projectile_hit", "centre"),
            note("venom", "projectile_hit", "centre"));
        assertThat(onceAttempts("boom")).extracting(Attempt::trigger, Attempt::outcome, Attempt::detail)
            .containsExactly(
                tuple("projectile_launch", Attempt.Outcome.FIRED, ""),
                tuple("projectile_launch", Attempt.Outcome.ONCE,
                    "once per shot: only the projectile the shot began with may start it"),
                tuple("projectile_launch", Attempt.Outcome.ONCE,
                    "once per shot: only the projectile the shot began with may start it"),
                tuple("projectile_hit", Attempt.Outcome.ONCE,
                    "once per shot: only the projectile the shot began with may start it"),
                tuple("projectile_hit", Attempt.Outcome.ONCE,
                    "once per shot: only the projectile the shot began with may start it"),
                tuple("projectile_hit", Attempt.Outcome.FIRED, ""));
        assertThat(onceAttempts("venom")).extracting(Attempt::outcome).containsOnly(Attempt.Outcome.FIRED)
            .hasSize(3);
        assertThat(turnsOf(centre)).isEqualTo(List.of("shot:boom#0#projectile_launch", "shot:boom#0#projectile_hit"));
        assertThat(turnsOf(volley.get(2))).isEqualTo(List.of());
    }

    @Test
    void aCancelledLaunchGivesTheTurnOfTheShotBack() {
        boomAndVenomOn(bow);
        Arrow arrow = aLoosedArrow("arrow");
        EntityShootBowEvent shot = shoot(archer, bow, arrow, EquipmentSlot.HAND);
        ProjectileLaunchEvent launch = new ProjectileLaunchEvent(arrow);

        once.onShoot(shot);
        once.onShootOutcome(shot);
        once.onLaunch(launch);
        assertThat(turnsOf(arrow)).isEqualTo(List.of("shot:boom#0#projectile_launch"));
        launch.setCancelled(true);
        once.onLaunchOutcome(launch);

        assertThat(notes).isEmpty();
        assertThat(turnsOf(arrow)).isEqualTo(List.of());
        assertThat(onceAttempts("boom")).extracting(Attempt::outcome, Attempt::detail, Attempt::notes)
            .containsExactly(tuple(Attempt.Outcome.CANCELLED, "the launch was cancelled",
                List.of("The turn of the shot was given back.")));
    }

    @Test
    void aLaunchWhoseArrowAPluginRemovedGivesTheTurnOfTheShotBack() {
        boomAndVenomOn(bow);
        Arrow arrow = aLoosedArrow("arrow");
        EntityShootBowEvent shot = shoot(archer, bow, arrow, EquipmentSlot.HAND);
        ProjectileLaunchEvent launch = new ProjectileLaunchEvent(arrow);

        once.onShoot(shot);
        once.onShootOutcome(shot);
        once.onLaunch(launch);
        assertThat(turnsOf(arrow)).isEqualTo(List.of("shot:boom#0#projectile_launch"));
        when(arrow.isDead()).thenReturn(true);
        once.onLaunchOutcome(launch);

        assertThat(notes).isEmpty();
        assertThat(turnsOf(arrow)).isEqualTo(List.of());
        assertThat(onceAttempts("boom")).extracting(Attempt::outcome, Attempt::detail, Attempt::notes)
            .containsExactly(tuple(Attempt.Outcome.CANCELLED, "the launch was cancelled",
                List.of("The turn of the shot was given back.")));
    }

    @Test
    void aHitAPluginCancelledGivesTheTurnBackSoTheLandingRolls() {
        boomAndVenomOn(bow);
        Arrow arrow = aLoosedArrow("arrow");
        shotThrough(once, shoot(archer, bow, arrow, EquipmentSlot.HAND), new ProjectileLaunchEvent(arrow));
        notes.clear();
        EntityDamageByEntityEvent refused = aStrike(arrow, struck, true);
        ProjectileHitEvent landing = landing(arrow);

        owningEveryEntity(() -> {
            once.onDamage(refused);
            assertThat(turnsOf(arrow)).isEqualTo(List.of("shot:boom#0#projectile_launch",
                "shot:boom#0#projectile_hit"));
            once.onDamageOutcome(refused);
            assertThat(turnsOf(arrow)).isEqualTo(List.of("shot:boom#0#projectile_launch"));
            once.onProjectileHit(landing);
        });
        once.onProjectileHitOutcome(landing);

        assertThat(notes).containsExactly(note("boom", "projectile_hit", "arrow"),
            note("venom", "projectile_hit", "arrow"));
        assertThat(onceAttempts("boom")).extracting(Attempt::trigger, Attempt::outcome, Attempt::notes)
            .containsExactly(
                tuple("projectile_launch", Attempt.Outcome.FIRED, List.of()),
                tuple("projectile_hit", Attempt.Outcome.CANCELLED, List.of("The cooldown was given back.",
                    "The turn of the shot was given back.")),
                tuple("projectile_hit", Attempt.Outcome.FIRED, List.of()));
        assertThat(turnsOf(arrow)).isEqualTo(List.of("shot:boom#0#projectile_launch", "shot:boom#0#projectile_hit"));
    }

    @Test
    void aTridentThatStrikesAMobAndThenLandsActsOncePerShot() {
        ItemStack thrown = launcher(Material.TRIDENT);
        Trident trident = projectile(Trident.class, "trident");
        when(trident.getShooter()).thenReturn(archer);
        when(trident.getItemStack()).thenReturn(thrown);
        when(trident.getLocation()).thenAnswer(call -> new Location(world, 0, 65, 0));
        when(archer.getActiveItemHand()).thenReturn(EquipmentSlot.OFF_HAND);
        boomAndVenomOn(thrown);
        ProjectileLaunchEvent launch = new ProjectileLaunchEvent(trident);
        once.onLaunch(launch);
        once.onLaunchOutcome(launch);
        notes.clear();
        EntityDamageByEntityEvent strike = aStrike(trident, struck, false);
        ProjectileHitEvent landing = landing(trident);

        owningEveryEntity(() -> {
            once.onDamage(strike);
            once.onDamageOutcome(strike);
            once.onProjectileHit(landing);
        });
        once.onProjectileHitOutcome(landing);

        assertThat(notes).containsExactly(note("boom", "projectile_hit", "trident"),
            note("venom", "projectile_hit", "trident"), note("venom", "projectile_hit", "trident"));
        assertThat(onceAttempts("boom")).extracting(Attempt::trigger, Attempt::outcome, Attempt::detail)
            .containsExactly(
                tuple("projectile_launch", Attempt.Outcome.FIRED, ""),
                tuple("projectile_hit", Attempt.Outcome.FIRED, ""),
                tuple("projectile_hit", Attempt.Outcome.ONCE,
                    "once per shot: the projectile the shot began with had the turn"));
        assertThat(ShotData.read(trident, perShot).landed()).isTrue();
    }

    @Test
    void everyProjectileTriggerSeedsTheTurnsOfItsProjectile() {
        listening();
        when(equipment.shot(archer, bow)).thenReturn(venom);
        Arrow loosed = projectile(Arrow.class, "loosed");
        shots.onShoot(shoot(archer, bow, loosed, EquipmentSlot.HAND));
        Arrow arrow = aShotArrow("arrow");
        EntityDamageByEntityEvent strike = aShotHit(arrow);
        ProjectileHitEvent landing = landing(arrow);
        owningEveryEntity(() -> {
            shots.onDamage(strike);
            shots.onProjectileHit(landing);
        });

        ArgumentCaptor<Consumer<Activation>> seed = seeds();
        verify(pipeline, times(3)).fire(anyString(), eq(archer), any(), any(), seed.capture());
        List<String> taken = new ArrayList<>();
        for (Consumer<Activation> each : seed.getAllValues()) {
            Activation activation = new Activation("projectile_hit", archer, "venom", 3, null);
            each.accept(activation);
            ProjectileTurns turns = activation.get(Keys.TURNS).orElseThrow();
            assertThat(turns.take("shot:venom#0#" + taken.size())).isTrue();
            taken.add(activation.get(Keys.PROJECTILE).orElseThrow().getUniqueId().toString());
        }
        assertThat(taken).containsExactly(id("loosed").toString(), id("arrow").toString(), id("arrow").toString());
        assertThat(turnsOf(loosed)).isEqualTo(List.of("shot:venom#0#0"));
        assertThat(turnsOf(arrow)).isEqualTo(List.of("shot:venom#0#1", "shot:venom#0#2"));
    }

    /** An extra arrow an enchantment made beside an arrow {@link #archer} shot with Venom III, at 1.5 64.2 -3.5. */
    private Arrow aMadeExtra(String name) {
        Arrow extra = projectile(Arrow.class, name);
        when(extra.getShooter()).thenReturn(archer);
        when(extra.getLocation()).thenAnswer(call -> new Location(world, 1.5, 64.2, -3.5));
        Extras.follow(aShotArrow("lead of " + name), extra);
        return extra;
    }

    /** A zombie nobody keeps, which despawns when far away. */
    @SuppressWarnings("deprecation")
    private static Zombie aWildZombie(String name) {
        Zombie zombie = mock(Zombie.class);
        when(zombie.getUniqueId()).thenReturn(id(name));
        when(zombie.getRemoveWhenFarAway()).thenReturn(true);
        return zombie;
    }

    /** Sends {@code hit} through the hit handlers of {@code listener}, skipping those that ignore a cancelled hit. */
    private static void hitThrough(TriggerListener listener, ProjectileHitEvent hit) {
        listener.onExtraHit(hit);
        if (!hit.isCancelled()) {
            listener.onProjectileHit(hit);
        }
        listener.onProjectileHitOutcome(hit);
    }

    @Test
    void aMadeExtrasBlockHitIsCancelledAtLowestAndRemovedATickLater() {
        listening();
        Scheduler scheduler = mock(Scheduler.class);
        ProjectileStats stats = new ProjectileStats();
        TriggerListener extras = new TriggerListener(pipeline, equipment, () -> bows, scheduler,
            (digger, block) -> null, drops, NO_EXTRAS, stats, noFriends(pipeline),
            new BukkitDeaths(), new DeathStats(), NO_ALLIES);
        Arrow extra = aMadeExtra("extra");
        Arrow aimed = aShotArrow("aimed");
        ProjectileHitEvent stuck = landing(extra);
        ProjectileHitEvent landed = landing(aimed);

        owningEveryEntity(() -> {
            hitThrough(extras, stuck);
            hitThrough(extras, landed);
        });

        assertThat(stuck.isCancelled()).isTrue();
        assertThat(landed.isCancelled()).isFalse();
        ArgumentCaptor<Runnable> removal = ArgumentCaptor.forClass(Runnable.class);
        verify(scheduler).delayedEntity(eq(extra), removal.capture(), any(Runnable.class), eq(Duration.ofMillis(50)));
        verify(scheduler, never()).delayedEntity(eq(aimed), any(), any(), any());
        verify(extra).setLifetimeTicks(Short.MAX_VALUE - 1);
        verify(aimed, never()).setLifetimeTicks(anyInt());
        verify(extra, never()).remove();
        removal.getValue().run();
        verify(extra).remove();
        verify(pipeline).fire(eq("projectile_hit"), eq(archer), any(), eq(landingPending), any());
        verify(landingPending).settle(false);
        assertThat(ShotData.read(extra, bows).landed()).isFalse();
        assertThat(ShotData.read(aimed, bows).landed()).isTrue();
        assertThat(counted(stats, "Extra arrows")).isEqualTo("0 of 0 launched, 0 cancelled by a plugin, 0 refused"
            + " on a trident, 0 passed through an entity, 1 block hits cancelled, 1 removed after landing");
    }

    @Test
    void aMadeExtraIsRemovedAfterALandingAnotherPluginLetStand() {
        Scheduler scheduler = mock(Scheduler.class);
        TriggerListener extras = new TriggerListener(pipeline, equipment, () -> bows, scheduler,
            (digger, block) -> null, drops, NO_EXTRAS, new ProjectileStats(), noFriends(pipeline),
            new BukkitDeaths(), new DeathStats(), NO_ALLIES);
        Arrow extra = aMadeExtra("extra");
        ProjectileHitEvent stuck = landing(extra);

        extras.onExtraHit(stuck);
        stuck.setCancelled(false);
        extras.onProjectileHitOutcome(stuck);

        verify(scheduler).delayedEntity(eq(extra), any(), any(), eq(Duration.ofMillis(50)));
        assertThat(ShotData.read(extra, bows).landed()).isFalse();
    }

    @Test
    void aMadeExtraPassesThroughAVillagerAndStrikesAZombie() {
        ProjectileStats stats = new ProjectileStats();
        TriggerListener extras = new TriggerListener(pipeline, equipment, () -> bows, null,
            (digger, block) -> null, drops, NO_EXTRAS, stats, noFriends(pipeline),
            new BukkitDeaths(), new DeathStats(), NO_ALLIES);
        Arrow extra = aMadeExtra("extra");
        Villager villager = mock(Villager.class);
        when(villager.getUniqueId()).thenReturn(id("villager"));
        Zombie zombie = aWildZombie("zombie");
        ProjectileHitEvent throughVillager = new ProjectileHitEvent(extra, villager, null, null);
        ProjectileHitEvent intoZombie = new ProjectileHitEvent(extra, zombie, null, null);
        ProjectileHitEvent aimedAtVillager = new ProjectileHitEvent(aShotArrow("aimed"), villager, null, null);
        EntityDamageByEntityEvent strike = aShotHit(extra);
        when(strike.getEntity()).thenReturn(zombie);

        for (ProjectileHitEvent hit : List.of(throughVillager, intoZombie, aimedAtVillager)) {
            extras.onExtraHit(hit);
        }
        owningEveryEntity(() -> extras.onDamage(strike));

        assertThat(throughVillager.isCancelled()).isTrue();
        assertThat(intoZombie.isCancelled()).isFalse();
        assertThat(aimedAtVillager.isCancelled()).isFalse();
        ArgumentCaptor<Collection<Held>> held = helds();
        ArgumentCaptor<Consumer<Activation>> seed = seeds();
        verify(pipeline).fire(eq("projectile_hit"), eq(archer), held.capture(), eq(pending), seed.capture());
        assertThat(held.getValue()).containsExactly(new Held(null, venom));
        Activation activation = new Activation("projectile_hit", archer, "venom", 3, null);
        seed.getValue().accept(activation);
        assertThat(activation.get(Keys.SHOT)).contains(new Shot(id("lead of extra"), id("extra"), true, true,
            "minecraft:bow"));
        assertThat(activation.get(Keys.VICTIM)).containsSame(zombie);
        assertThat(counted(stats, "Extra arrows")).contains("1 passed through an entity, 0 block hits cancelled");
    }

    @Test
    void aMadeExtraThatHitsABlockLosesTheEnchantmentsOfItsWeapon() {
        Arrow stuck = aMadeExtra("stuck");
        ItemStack stuckBow = launcher(Material.BOW);
        when(stuck.getWeapon()).thenReturn(stuckBow);
        Arrow emptyHanded = aMadeExtra("empty-handed");
        ItemStack nothing = launcher(Material.AIR);
        when(nothing.isEmpty()).thenReturn(true);
        when(emptyHanded.getWeapon()).thenReturn(nothing);
        Arrow through = aMadeExtra("through");
        ItemStack throughBow = launcher(Material.BOW);
        when(through.getWeapon()).thenReturn(throughBow);
        Villager villager = mock(Villager.class);
        when(villager.getUniqueId()).thenReturn(id("villager"));
        Arrow striking = aMadeExtra("striking");
        ItemStack strikingBow = launcher(Material.BOW);
        when(striking.getWeapon()).thenReturn(strikingBow);
        Arrow aimed = aShotArrow("aimed");
        ItemStack aimedBow = launcher(Material.BOW);
        when(aimed.getWeapon()).thenReturn(aimedBow);

        shots.onExtraHit(landing(stuck));
        shots.onExtraHit(landing(emptyHanded));
        shots.onExtraHit(new ProjectileHitEvent(through, villager, null, null));
        shots.onExtraHit(new ProjectileHitEvent(striking, aWildZombie("zombie"), null, null));
        shots.onExtraHit(landing(aimed));

        InOrder disarmed = inOrder(stuckBow, stuck);
        disarmed.verify(stuckBow).removeEnchantments();
        disarmed.verify(stuck).setWeapon(stuckBow);
        for (ItemStack kept : List.of(nothing, throughBow, strikingBow, aimedBow)) {
            verify(kept, never()).removeEnchantments();
        }
        for (Arrow arrow : List.of(emptyHanded, through, striking, aimed)) {
            verify(arrow, never()).setWeapon(any());
        }
    }

    /**
     * Passes {@code event} to every handler of {@code listener} that takes it, as the server does: by priority, and
     * not to a handler that ignores cancelled events while the event is cancelled.
     */
    private static void post(TriggerListener listener, Event event) throws ReflectiveOperationException {
        for (EventPriority priority : EventPriority.values()) {
            for (java.lang.reflect.Method method : TriggerListener.class.getMethods()) {
                EventHandler handler = method.getAnnotation(EventHandler.class);
                if (handler != null && handler.priority() == priority && method.getParameterTypes()[0].isInstance(event)
                    && !(handler.ignoreCancelled() && event instanceof Cancellable cancellable
                        && cancellable.isCancelled())) {
                    method.invoke(listener, event);
                }
            }
        }
    }

    /** A vibration from {@code source} that reaches a sculk sensor. */
    private static BlockReceiveGameEvent vibration(Entity source) {
        BlockReceiveGameEvent vibration = mock(BlockReceiveGameEvent.class);
        when(vibration.getEntity()).thenReturn(source);
        return vibration;
    }

    @Test
    void aMadeExtraStuckInABlockMakesNoVibration() throws ReflectiveOperationException {
        Arrow stuck = aMadeExtra("stuck");
        when(stuck.isInBlock()).thenReturn(true);
        Arrow aimed = aShotArrow("aimed");
        when(aimed.isInBlock()).thenReturn(true);
        BlockReceiveGameEvent landed = vibration(stuck);
        List<BlockReceiveGameEvent> heard = List.of(vibration(aMadeExtra("striking")), vibration(aimed),
            vibration(aWildZombie("zombie")), mock(BlockReceiveGameEvent.class));

        post(shots, landed);
        for (BlockReceiveGameEvent vibration : heard) {
            post(shots, vibration);
        }

        verify(landed).setCancelled(true);
        for (BlockReceiveGameEvent vibration : heard) {
            verify(vibration, never()).setCancelled(anyBoolean());
        }
    }

    @Test
    void theVibrationHandlerRunsFirstAndLeavesCancelledVibrations() throws NoSuchMethodException {
        EventHandler handler = TriggerListener.class.getMethod("onExtraVibration", BlockReceiveGameEvent.class)
            .getAnnotation(EventHandler.class);

        assertThat(handler.priority()).isEqualTo(EventPriority.LOWEST);
        assertThat(handler.ignoreCancelled()).isTrue();
    }

    @Test
    void theExtraArrowHandlerRunsFirstAndSeesEveryHit() throws NoSuchMethodException {
        EventHandler handler = TriggerListener.class.getMethod("onExtraHit", ProjectileHitEvent.class)
            .getAnnotation(EventHandler.class);

        assertThat(handler.priority()).isEqualTo(EventPriority.LOWEST);
        assertThat(handler.ignoreCancelled()).isFalse();
    }

    private final FakeVolleys volleys = new FakeVolleys();
    /** What the MultiArrow of {@link #volleyed}, its pipeline and its listener counted. */
    private final ProjectileStats volleyStats = new ProjectileStats();

    /** The options of {@code multi_arrow} with {@code arrows} extra arrows. */
    private static Options arrows(EngineTypes types, int arrows) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("arrows", arrows);
        return types.effects().find(MultiArrow.ID).orElseThrow().options()
            .read(new ConfigReader(yaml, line -> { }), "");
    }

    private EngineTypes volleyTypes() {
        EngineTypes types = noteTypes(notes);
        FakeWebs webs = new FakeWebs();
        ProjectileEffects.register(types, new ProjectileEffects.Context(volleys, webs.placer(), webs,
            webs.ledger(volleyStats), volleyStats));
        return types;
    }

    private final EngineTypes volleyTypes = volleyTypes();

    /** MultiArrow with two extra arrows once per shot, Boom from {@link #perShot}, and Venom, which notes every hit. */
    private final EnchantmentRegistry volleyed = EnchantmentRegistry.of(List.of(
        new EnchantmentDefinition("multiarrow", true, 5, Set.of("bow"), Set.of(), Set.of(), Set.of(), List.of(
            new TriggerBinding(BuiltInTriggers.PROJECTILE_LAUNCH, Scaled.constant(100), Duration.ZERO, false, false,
                per(BuiltInTriggers.PER_LAUNCH, "shot"), List.of(),
                List.of(new TypeUse(MultiArrow.ID, arrows(volleyTypes, 2))))), List.of(), null),
        perShot.find("boom").orElseThrow(), perShot.find("venom").orElseThrow()));
    private final Pipeline volleyEngine = new Pipeline(() -> volleyed, volleyTypes, new Random(7),
        (actor, id) -> false, () -> new Budget(8, 4), (source, error) -> notes.add("error " + error), volleyStats);
    private final TriggerListener volleying = new TriggerListener(volleyEngine, equipment, () -> volleyed, null,
        (digger, block) -> null, drops, NO_EXTRAS, volleyStats, noFriends(volleyEngine),
        new BukkitDeaths(), new DeathStats(), NO_ALLIES);

    @Test
    void aMultishotCrossbowWithMultiArrowShootsTheExtrasOnceAndAPerShotHitActsOnce() {
        when(equipment.shot(archer, crossbow)).thenReturn(StoredEnchant.of(ItemState.EMPTY.with("multiarrow", 1)
            .with("boom", 1).with("venom", 2), volleyed));
        volleys.weapon = new VolleyServer.Weapon(true, false);
        List<Arrow> volley = new ArrayList<>();
        for (String name : List.of("centre", "left", "right")) {
            Arrow arrow = aLoosedArrow(name);
            when(arrow.getVelocity()).thenReturn(new Vector(0, 0, 3));
            volley.add(arrow);
            shotThrough(volleying, shoot(archer, crossbow, arrow, EquipmentSlot.HAND),
                new ProjectileLaunchEvent(arrow));
        }
        Arrow centre = volley.getFirst();

        assertThat(volleys.launches).hasSize(2).allSatisfy(launch -> assertThat(launch.arrow()).isSameAs(centre));
        assertThat(volleys.launches).extracting(launch -> (double) Math.round(Math.toDegrees(launch.velocity()
            .angle(new Vector(0, 0, 3))))).containsExactly(20.0, 20.0);
        assertThat(volleyEngine.trace().of(archer.getUniqueId())).filteredOn(attempt -> attempt.enchantment()
            .equals("multiarrow")).extracting(Attempt::outcome)
            .containsExactly(Attempt.Outcome.FIRED, Attempt.Outcome.ONCE, Attempt.Outcome.ONCE);
        List<AbstractArrow> extras = volleys.extras();
        assertThat(extras).allSatisfy(extra -> assertThat(ShotData.read(extra, volleyed).shot())
            .isEqualTo(new Shot(id("centre"), extra.getUniqueId(), true, true, "minecraft:crossbow")));

        notes.clear();
        Zombie zombie = aWildZombie("zombie");
        List<AbstractArrow> striking = new ArrayList<>(extras);
        striking.addAll(List.of(volley.get(1), volley.get(2), centre));
        owningEveryEntity(() -> {
            for (AbstractArrow arrow : striking) {
                ProjectileHitEvent hit = new ProjectileHitEvent(arrow, zombie, null, null);
                volleying.onExtraHit(hit);
                assertThat(hit.isCancelled()).isFalse();
                EntityDamageByEntityEvent strike = aStrike(arrow, zombie, false);
                volleying.onDamage(strike);
                volleying.onDamageOutcome(strike);
            }
        });

        assertThat(notes).filteredOn(note -> note.startsWith("boom ")).containsExactly(note("boom", "projectile_hit",
            "centre"));
        assertThat(notes).filteredOn(note -> note.startsWith("venom ")).hasSize(5);
        assertThat(volleyEngine.trace().of(archer.getUniqueId())).filteredOn(attempt -> attempt.enchantment()
            .equals("boom") && attempt.trigger().equals("projectile_hit")).extracting(Attempt::outcome)
            .containsExactly(Attempt.Outcome.ONCE, Attempt.Outcome.ONCE, Attempt.Outcome.ONCE,
                Attempt.Outcome.ONCE, Attempt.Outcome.FIRED);
        assertThat(counted(volleyStats, "Shots")).isEqualTo("1 shots, 5 projectiles: 5 arrows, 0 tridents; 4"
            + " extra: 2 from Multishot, 2 from MultiArrow");
        assertThat(counted(volleyStats, "Turns")).isEqualTo("3 taken, 8 refused as once, 0 given back");
        assertThat(counted(volleyStats, "Extra arrows")).startsWith("2 of 2 launched, 0 cancelled by a plugin");
    }

    /** Whom Doctor of {@link #doctors} ran its effect for, by name. */
    private final List<String> healed = new ArrayList<>();
    private final Set<String> doctorDenied = new HashSet<>();
    private EnchantmentRegistry doctors = doctorRegistry(true);
    private final Pipeline doctorEngine = new Pipeline(() -> doctors, healTypes(healed), new Random(7),
        (actor, enchantment) -> doctorDenied.contains(enchantment), () -> new Budget(8, 4),
        (source, error) -> healed.add("error " + error), new ProjectileStats());
    private final Scheduler friendScheduler = mock(Scheduler.class);
    private final AtomicLong friendClock = new AtomicLong();
    private final Set<UUID> archerFriends = new HashSet<>();
    private @Nullable String archerFriendless;
    private final ProjectileStats doctorStats = new ProjectileStats();
    private final FriendTrace doctorTrace = new FriendTrace(doctorEngine, new Relations() {
        @Override
        public Relation between(LivingEntity actor, LivingEntity other) {
            return archerFriends.contains(other.getUniqueId()) ? Relation.FRIENDLY : Relation.NEUTRAL;
        }

        @Override
        public @Nullable String friendless(LivingEntity actor) {
            return archerFriendless;
        }
    }, friendScheduler, () -> doctors, doctorStats, friendClock::get);
    private final TriggerListener doctorListener = new TriggerListener(doctorEngine, equipment, () -> doctors, null,
        (digger, block) -> null, drops, NO_EXTRAS, new ProjectileStats(), doctorTrace,
        new BukkitDeaths(), new DeathStats(), NO_ALLIES);

    private static EnchantmentRegistry doctorRegistry(boolean enabled) {
        return EnchantmentRegistry.of(List.of(new EnchantmentDefinition("doctor", enabled, 3,
            Set.of("bow"), Set.of(), Set.of(), Set.of(), List.of(new TriggerBinding(BuiltInTriggers.PROJECTILE_FRIEND,
                Scaled.constant(100), Duration.ZERO, false, false, Options.NONE, List.of(),
                List.of(new TypeUse("heal", Options.NONE)))), List.of(), null)));
    }

    private static EngineTypes healTypes(List<String> healed) {
        EngineTypes types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());
        types.effects().register(Types.effect("heal", "Records whom it healed.", OptionSchema.NONE,
            (activation, options) -> healed.add(activation.get(Keys.VICTIM).orElseThrow().getName())));
        return types;
    }

    /** A player whom {@link #archer} counts as a friend. */
    private Player friendOfArcher(String name) {
        Player friend = mock(Player.class);
        when(friend.getUniqueId()).thenReturn(id(name));
        when(friend.getName()).thenReturn(name);
        archerFriends.add(friend.getUniqueId());
        return friend;
    }

    /** An arrow {@link #archer} shot with Doctor III, the projectile {@code name} of the shot {@code shot}. */
    private Arrow aDoctorArrow(String name, String shot) {
        Arrow arrow = projectile(Arrow.class, name);
        when(arrow.getShooter()).thenReturn(archer);
        when(arrow.getLocation()).thenAnswer(call -> new Location(world, 1.5, 64.2, -3.5));
        ShotData.write(arrow, StoredEnchant.of(ItemState.EMPTY.with("doctor", 3), doctors),
            new Shot(id(shot), id(name), !shot.equals(name), false, "minecraft:bow"), EquipmentSlot.HAND);
        return arrow;
    }

    @Test
    void aDoctorShotOnAFriendCancelsTheDamageAndFiresOnce() {
        Player alex = friendOfArcher("Alex");
        EntityDamageByEntityEvent centre = aStrike(aDoctorArrow("centre", "centre"), alex, false);
        EntityDamageByEntityEvent side = aStrike(aDoctorArrow("side", "centre"), alex, false);

        owningEveryEntity(() -> {
            doctorListener.onFriendHit(centre);
            doctorListener.onFriendHit(side);
        });

        verify(centre).setCancelled(true);
        verify(side).setCancelled(true);
        assertThat(healed).containsExactly("Alex");
        assertThat(doctorEngine.trace().of(archer.getUniqueId())).singleElement().satisfies(attempt -> {
            assertThat(attempt.trigger()).isEqualTo(BuiltInTriggers.PROJECTILE_FRIEND);
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.FIRED);
        });
    }

    @Test
    void theShootersWolfIsKeptOffAFriendWhoseHitTheFriendHandlerCancelled() throws NoSuchMethodException {
        Player alex = friendOfArcher("Alex");
        EntityDamageByEntityEvent strike = aStrike(aDoctorArrow("arrow", "arrow"), alex, false);
        UUID tamer = archer.getUniqueId();
        Wolf wolf = mock(Wolf.class);
        when(wolf.getOwnerUniqueId()).thenReturn(tamer);
        EntityTargetLivingEntityEvent turned = new EntityTargetLivingEntityEvent(wolf, alex,
            EntityTargetEvent.TargetReason.OWNER_ATTACKED_TARGET);

        owningEveryEntity(() -> doctorListener.onFriendHit(strike));
        doctorListener.onPetTarget(turned);

        verify(strike).setCancelled(true);
        assertThat(turned.isCancelled()).isTrue();
        EventHandler handler = TriggerListener.class.getMethod("onPetTarget", EntityTargetLivingEntityEvent.class)
            .getAnnotation(EventHandler.class);
        assertThat(handler.priority()).isEqualTo(EventPriority.LOW);
        assertThat(handler.ignoreCancelled()).isTrue();
    }

    /** Whether the target event of the wolf {@link #archer} tamed, turning on {@code friend}, ends cancelled. */
    private boolean archersWolfKeptOff(Player friend) {
        UUID tamer = archer.getUniqueId();
        Wolf wolf = mock(Wolf.class);
        when(wolf.getOwnerUniqueId()).thenReturn(tamer);
        EntityTargetLivingEntityEvent turned = new EntityTargetLivingEntityEvent(wolf, friend,
            EntityTargetEvent.TargetReason.OWNER_ATTACKED_TARGET);
        doctorListener.onPetTarget(turned);
        return turned.isCancelled();
    }

    /** The damage event of a melee hit of {@link #archer} on a zombie, cancelled or not. */
    private EntityDamageByEntityEvent anArcherMeleeHit(boolean cancelled) {
        EntityDamageByEntityEvent melee = mock(EntityDamageByEntityEvent.class);
        when(melee.getDamager()).thenReturn(archer);
        when(melee.getEntity()).thenReturn(mock(Zombie.class));
        when(melee.getCause()).thenReturn(EntityDamageEvent.DamageCause.ENTITY_ATTACK);
        when(melee.isCancelled()).thenReturn(cancelled);
        return melee;
    }

    @Test
    void theShootersWolfMayTurnOnTheFriendAgainOnceAMeleeHitOfTheShooterStands() throws NoSuchMethodException {
        Player alex = friendOfArcher("Alex");

        owningEveryEntity(() -> doctorListener.onFriendHit(aStrike(aDoctorArrow("arrow", "arrow"), alex, false)));
        doctorListener.onDamageOutcome(anArcherMeleeHit(true));
        assertThat(archersWolfKeptOff(alex)).isTrue();
        doctorListener.onDamageOutcome(anArcherMeleeHit(false));

        assertThat(archersWolfKeptOff(alex)).isFalse();
        assertThat(TriggerListener.class.getMethod("onDamageOutcome", EntityDamageEvent.class)
            .getAnnotation(EventHandler.class).priority()).isEqualTo(EventPriority.MONITOR);
    }

    @Test
    void theShootersWolfMayTurnOnAFriendWhoDiedAndOnceTheShooterLeft() throws NoSuchMethodException {
        Player alex = friendOfArcher("Alex");
        PlayerDeathEvent death = mock(PlayerDeathEvent.class);
        when(death.getEntity()).thenReturn(alex);
        PlayerQuitEvent quit = mock(PlayerQuitEvent.class);
        when(quit.getPlayer()).thenReturn(archer);

        owningEveryEntity(() -> doctorListener.onFriendHit(aStrike(aDoctorArrow("first", "first"), alex, false)));
        doctorListener.onFriendDeath(death);
        boolean afterTheDeath = archersWolfKeptOff(alex);
        owningEveryEntity(() -> doctorListener.onFriendHit(aStrike(aDoctorArrow("second", "second"), alex, false)));
        boolean beforeTheQuit = archersWolfKeptOff(alex);
        doctorListener.onFriendQuit(quit);

        assertThat(afterTheDeath).isFalse();
        assertThat(beforeTheQuit).isTrue();
        assertThat(archersWolfKeptOff(alex)).isFalse();
        EventHandler onDeath = TriggerListener.class.getMethod("onFriendDeath", PlayerDeathEvent.class)
            .getAnnotation(EventHandler.class);
        assertThat(onDeath.priority()).isEqualTo(EventPriority.MONITOR);
        assertThat(onDeath.ignoreCancelled()).isTrue();
        assertThat(TriggerListener.class.getMethod("onFriendQuit", PlayerQuitEvent.class)
            .getAnnotation(EventHandler.class).priority()).isEqualTo(EventPriority.MONITOR);
    }

    @Test
    void aSwitchedOffOrDeniedDoctorLetsTheHitThrough() {
        Player alex = friendOfArcher("Alex");
        EntityDamageByEntityEvent denied = aStrike(aDoctorArrow("denied", "denied"), alex, false);
        EntityDamageByEntityEvent off = aStrike(aDoctorArrow("off", "off"), alex, false);

        owningEveryEntity(() -> {
            doctorDenied.add("doctor");
            doctorListener.onFriendHit(denied);
            doctorDenied.clear();
            doctors = doctorRegistry(false);
            doctorListener.onFriendHit(off);
        });

        verify(denied, never()).setCancelled(anyBoolean());
        verify(off, never()).setCancelled(anyBoolean());
        assertThat(healed).isEmpty();
    }

    @Test
    void aHitOnSomeoneWhoIsNoFriendIsLeftToTheDamageHandler() {
        Player stranger = mock(Player.class);
        when(stranger.getUniqueId()).thenReturn(id("stranger"));
        EntityDamageByEntityEvent strike = aStrike(aDoctorArrow("arrow", "arrow"), stranger, false);

        owningEveryEntity(() -> doctorListener.onFriendHit(strike));

        verify(strike, never()).setCancelled(anyBoolean());
        assertThat(healed).isEmpty();
    }

    @Test
    void aFriendlessShooterGetsOneConditionAttemptIn10Seconds() {
        archerFriendless = "the player is on no scoreboard team";

        owningEveryEntity(() -> {
            doctorListener.onLaunchOutcome(new ProjectileLaunchEvent(aDoctorArrow("first", "first")));
            friendClock.addAndGet(Duration.ofSeconds(9).toNanos());
            doctorListener.onLaunchOutcome(new ProjectileLaunchEvent(aDoctorArrow("second", "second")));
        });

        assertThat(doctorEngine.trace().of(archer.getUniqueId())).singleElement().satisfies(attempt -> {
            assertThat(attempt.trigger()).isEqualTo(BuiltInTriggers.PROJECTILE_FRIEND);
            assertThat(attempt.outcome()).isEqualTo(Attempt.Outcome.CONDITION);
            assertThat(attempt.detail()).isEqualTo("the player has no friends: the player is on no scoreboard team");
        });

        friendClock.addAndGet(Duration.ofSeconds(1).toNanos());
        owningEveryEntity(() -> doctorListener.onLaunchOutcome(new ProjectileLaunchEvent(aDoctorArrow("third",
            "third"))));

        assertThat(doctorEngine.trace().of(archer.getUniqueId())).hasSize(2);
        verifyNoInteractions(friendScheduler);
    }

    @Test
    void aStandingLaunchStartsTheFriendTraceWhichGoesOnThroughAPortalAndEndsWhenTheArrowIsRemoved() {
        when(world.getUID()).thenReturn(id("world"));
        World nether = mock(World.class);
        when(nether.getUID()).thenReturn(id("nether"));
        ScheduledTask task = mock(ScheduledTask.class);
        when(friendScheduler.repeatingEntity(any(Entity.class), any(Runnable.class), any(Runnable.class),
            any(Duration.class), any(Duration.class))).thenReturn(task);
        Arrow standing = aDoctorArrow("standing", "standing");
        when(standing.isValid()).thenReturn(true);
        ProjectileLaunchEvent refused = new ProjectileLaunchEvent(aDoctorArrow("cancelled", "cancelled"));
        refused.setCancelled(true);

        owningEveryEntity(() -> {
            doctorListener.onLaunchOutcome(new ProjectileLaunchEvent(standing));
            doctorListener.onLaunchOutcome(refused);
        });

        ArgumentCaptor<Runnable> step = ArgumentCaptor.forClass(Runnable.class);
        ArgumentCaptor<Runnable> retired = ArgumentCaptor.forClass(Runnable.class);
        verify(friendScheduler).repeatingEntity(eq(standing), step.capture(), retired.capture(),
            eq(Duration.ofMillis(50)), eq(Duration.ofMillis(50)));
        verify(friendScheduler, times(1)).repeatingEntity(any(Entity.class), any(Runnable.class),
            any(Runnable.class), any(Duration.class), any(Duration.class));
        assertThat(doctorTrace.tracing()).isOne();

        when(standing.getLocation()).thenReturn(new Location(nether, 1.5, 64.2, -3.5));
        doctorListener.onRemove(new EntityRemoveFromWorldEvent(standing, world));
        owningEveryEntity(step.getValue());

        verify(task, never()).cancel();
        assertThat(doctorTrace.tracing()).isOne();
        assertThat(doctorStats.lines()).anySatisfy(line -> assertThat(line.value())
            .contains(", 1 trace restarts after a jump"));

        retired.getValue().run();

        assertThat(doctorTrace.tracing()).isZero();
    }

    @Test
    void anArrowAPluginRemovedDuringItsLaunchEventStartsNoFriendTrace() {
        when(world.getUID()).thenReturn(id("world"));
        Arrow removed = aDoctorArrow("removed", "removed");
        when(removed.isDead()).thenReturn(true);

        owningEveryEntity(() -> doctorListener.onLaunchOutcome(new ProjectileLaunchEvent(removed)));

        verifyNoInteractions(friendScheduler);
        assertThat(doctorTrace.tracing()).isZero();
    }

    @Test
    void theFriendHandlerRunsAtLowBeforeTheDamageHandlerAndSeesAHitCancelledEarlier() throws NoSuchMethodException {
        EventHandler friend = TriggerListener.class.getMethod("onFriendHit", EntityDamageByEntityEvent.class)
            .getAnnotation(EventHandler.class);
        EventHandler damage = TriggerListener.class.getMethod("onDamage", EntityDamageEvent.class)
            .getAnnotation(EventHandler.class);

        assertThat(friend.priority()).isEqualTo(EventPriority.LOW);
        assertThat(friend.ignoreCancelled()).isFalse();
        assertThat(damage.priority().getSlot()).isGreaterThan(friend.priority().getSlot());
        assertThat(damage.ignoreCancelled()).isTrue();
    }

    @Test
    void aShotIsCapturedWhenOnlyProjectileFriendAnswers() {
        when(pipeline.listens(BuiltInTriggers.PROJECTILE_FRIEND)).thenReturn(true);
        when(equipment.shot(archer, bow)).thenReturn(venom);
        Arrow arrow = projectile(Arrow.class, "arrow");
        Arrow idle = projectile(Arrow.class, "idle");

        shots.onShoot(shoot(archer, bow, arrow, EquipmentSlot.HAND));
        when(pipeline.standingBy()).thenReturn(true);
        shots.onShoot(shoot(archer, bow, idle, EquipmentSlot.HAND));

        assertThat(ShotData.has(arrow)).isTrue();
        assertThat(ShotData.has(idle)).isFalse();
        verify(pipeline, never()).fire(anyString(), any(), any(), any(), any());
    }

    /** What Rush and Last of {@link #fallen} ran their effect for: the trigger, the actor, the victim, the attacker. */
    private final List<String> fell = new ArrayList<>();

    /** An enchantment that answers {@code trigger} with a minute of cooldown and the effect {@code tell}. */
    private static EnchantmentDefinition telling(String id, String trigger) {
        return telling(id, trigger, false);
    }

    /**
     * An enchantment that answers {@code trigger} with a minute of cooldown and the effect {@code tell}, also on an
     * event an enchantment caused when {@code onGenerated} says so.
     */
    private static EnchantmentDefinition telling(String id, String trigger, boolean onGenerated) {
        return new EnchantmentDefinition(id, true, 1, Set.of("sword"), Set.of(), Set.of(), Set.of(),
            List.of(new TriggerBinding(trigger, Scaled.constant(100), Duration.ofMinutes(1), onGenerated, false,
                Options.NONE, List.of(), List.of(new TypeUse("tell", Options.NONE)))), List.of(), null);
    }

    private static EngineTypes tellTypes(List<String> told) {
        EngineTypes types = EngineTypes.empty();
        BuiltInTriggers.register(types.triggers());
        types.effects().register(Types.effect("tell", "Records whom it ran for.", OptionSchema.NONE,
            (activation, options) -> told.add(activation.trigger() + " " + activation.actor().getName()
                + activation.get(Keys.VICTIM).map(victim -> " of " + victim.getName()).orElse("")
                + activation.get(Keys.ATTACKER).map(attacker -> " by " + attacker.getName()).orElse(""))));
        return types;
    }

    /** Rush, which answers kill, and Last, which answers death. */
    private final EnchantmentRegistry fallen = EnchantmentRegistry.of(List.of(telling("rush", BuiltInTriggers.KILL),
        telling("last", BuiltInTriggers.DEATH)));
    private final Pipeline deathEngine = new Pipeline(() -> fallen, tellTypes(fell), new Random(7),
        (actor, id) -> false, () -> new Budget(8, 4), (source, error) -> fell.add("error " + error),
        new ProjectileStats());
    private final Scheduler deathScheduler = mock(Scheduler.class);
    private final BukkitDeaths deathDrops = new BukkitDeaths(TriggerListenerTest::launcher);
    private final DeathStats deathStats = new DeathStats();
    private final TriggerListener dying = new TriggerListener(deathEngine, equipment, () -> fallen, deathScheduler,
        (digger, block) -> null, drops, NO_EXTRAS, new ProjectileStats(), noFriends(deathEngine),
        deathDrops, deathStats, NO_ALLIES);
    private final Player steve = named(Player.class, EntityType.PLAYER, "Steve");
    private final Player alex = named(Player.class, EntityType.PLAYER, "Alex");
    private final Zombie zombie = named(Zombie.class, EntityType.ZOMBIE, "zombie");

    private static <T extends LivingEntity> T named(Class<T> type, EntityType entityType, String name) {
        T entity = mock(type);
        when(entity.getType()).thenReturn(entityType);
        when(entity.getName()).thenReturn(name);
        when(entity.getUniqueId()).thenReturn(id(name));
        return entity;
    }

    /** The items of an entity that holds the enchantments {@code ids} of {@link #fallen} at level 1. */
    private List<Held> holding(String... ids) {
        ItemState state = ItemState.EMPTY;
        for (String id : ids) {
            state = state.with(id, 1);
        }
        return List.of(new Held(Slot.MAIN_HAND, StoredEnchant.of(state, fallen)));
    }

    /** A death of {@code dead}, whom {@code killer} killed when it is not {@code null}. */
    private static EntityDeathEvent death(LivingEntity dead, @Nullable Player killer) {
        when(dead.getKiller()).thenReturn(killer);
        return new EntityDeathEvent(dead, mock(DamageSource.class), new ArrayList<>());
    }

    /** Sends {@code death} through both death handlers, cancelled between them when {@code cancelled} says so. */
    private void diedThrough(EntityDeathEvent death, boolean cancelled) {
        diedThrough(dying, death, cancelled);
    }

    /**
     * Sends {@code death} through both death handlers of {@code listener}, cancelled between them when
     * {@code cancelled} says so.
     */
    private static void diedThrough(TriggerListener listener, EntityDeathEvent death, boolean cancelled) {
        listener.onDeath(death);
        death.setCancelled(cancelled);
        listener.onDeathOutcome(death);
    }

    private List<Attempt> trace(LivingEntity actor) {
        return deathEngine.trace().of(actor.getUniqueId());
    }

    @Test
    void aKillWaitsForTheDeathToStandAndRunsNothingWhenItIsCancelled() {
        when(equipment.held(steve)).thenReturn(holding("rush"));
        EntityDeathEvent revived = death(zombie, steve);
        EntityDeathEvent stood = death(zombie, steve);
        List<String> atHigh = new ArrayList<>();

        owningEveryEntity(() -> {
            dying.onDeath(revived);
            atHigh.addAll(fell);
            revived.setCancelled(true);
            dying.onDeathOutcome(revived);
            dying.onDeath(stood);
            atHigh.addAll(fell);
            dying.onDeathOutcome(stood);
        });

        assertThat(atHigh).isEmpty();
        assertThat(fell).containsExactly("kill Steve of zombie");
        assertThat(trace(steve)).extracting(Attempt::outcome, Attempt::detail, Attempt::notes).containsExactly(
            tuple(Attempt.Outcome.CANCELLED, "the death was cancelled", List.of("The cooldown was given back.")),
            tuple(Attempt.Outcome.FIRED, "", List.of()));
    }

    @Test
    void aDeathWaitsForTheDeathToStand() {
        when(equipment.held(alex)).thenReturn(holding("last"));
        EntityDeathEvent revived = death(alex, null);
        EntityDeathEvent stood = death(alex, null);

        dying.onDeath(revived);
        List<String> atHigh = new ArrayList<>(fell);
        revived.setCancelled(true);
        dying.onDeathOutcome(revived);
        List<String> afterTheCancel = new ArrayList<>(fell);
        dying.onDeath(stood);
        atHigh.addAll(fell);
        dying.onDeathOutcome(stood);

        assertThat(atHigh).isEmpty();
        assertThat(afterTheCancel).isEmpty();
        assertThat(fell).containsExactly("death Alex");
        assertThat(trace(alex)).extracting(Attempt::outcome, Attempt::notes).containsExactly(
            tuple(Attempt.Outcome.CANCELLED, List.of("The cooldown was given back.")),
            tuple(Attempt.Outcome.FIRED, List.of()));
    }

    @Test
    void aFarKillerGetsKillOnlyAfterTheDeathStands() {
        when(equipment.held(steve)).thenReturn(holding("rush"));
        when(steve.isValid()).thenReturn(true);
        EntityDeathEvent revived = death(zombie, steve);
        EntityDeathEvent stood = death(zombie, steve);

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(any(Entity.class))).thenReturn(false);
            diedThrough(revived, true);
            dying.onDeath(stood);
            verify(deathScheduler, never()).entity(any(), any(), any());
            dying.onDeathOutcome(stood);
        }

        ArgumentCaptor<Runnable> kill = ArgumentCaptor.forClass(Runnable.class);
        verify(deathScheduler).entity(eq(steve), kill.capture(), any());
        verify(equipment, never()).held(steve);
        assertThat(fell).isEmpty();
        assertThat(dying.held()).isZero();

        owningEveryEntity(() -> kill.getValue().run());

        assertThat(fell).containsExactly("kill Steve of zombie");
    }

    @Test
    void aFarKillerWhoDiedOrLeftBeforeItsKillRunsStartsNothing() {
        when(equipment.held(steve)).thenReturn(holding("rush"));
        EntityDeathEvent stood = death(zombie, steve);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(any(Entity.class))).thenReturn(false);
            diedThrough(stood, false);
        }
        ArgumentCaptor<Runnable> kill = ArgumentCaptor.forClass(Runnable.class);
        verify(deathScheduler).entity(eq(steve), kill.capture(), any());

        when(steve.isValid()).thenReturn(false);
        owningEveryEntity(() -> kill.getValue().run());
        when(steve.isValid()).thenReturn(true);
        when(steve.isDead()).thenReturn(true);
        owningEveryEntity(() -> kill.getValue().run());

        assertThat(fell).isEmpty();
        verify(equipment, never()).held(steve);
    }

    @Test
    void aDeathIsHeldUntilItsMonitorAndCountedInHeld() {
        when(equipment.held(steve)).thenReturn(holding("rush"));
        EntityDeathEvent death = death(zombie, steve);
        EntityDeathEvent unanswered = death(alex, null);
        AtomicLong between = new AtomicLong();

        owningEveryEntity(() -> {
            dying.onDeath(death);
            between.set(dying.held());
            dying.onDeathOutcome(death);
            dying.onDeathOutcome(death);
            dying.onDeath(unanswered);
        });

        assertThat(between).hasValue(1);
        assertThat(dying.held()).isZero();
        assertThat(fell).containsExactly("kill Steve of zombie");
    }

    @Test
    void theDeathOutcomeHandlerHearsCancelledDeathsAtMonitor() throws NoSuchMethodException {
        EventHandler fired = TriggerListener.class.getMethod("onDeath", EntityDeathEvent.class)
            .getAnnotation(EventHandler.class);
        assertThat(fired.priority()).isEqualTo(EventPriority.HIGH);
        assertThat(fired.ignoreCancelled()).isTrue();
        EventHandler settled = TriggerListener.class.getMethod("onDeathOutcome", EntityDeathEvent.class)
            .getAnnotation(EventHandler.class);
        assertThat(settled.priority()).isEqualTo(EventPriority.MONITOR);
        assertThat(settled.ignoreCancelled()).isFalse();
    }

    @Test
    void aStatueThatDiesStartsNeitherKillNorDeath() {
        ArmorStand stand = named(ArmorStand.class, EntityType.ARMOR_STAND, "stand");
        Mannequin mannequin = named(Mannequin.class, EntityType.MANNEQUIN, "mannequin");
        when(equipment.held(steve)).thenReturn(holding("rush"));
        when(equipment.held(stand)).thenReturn(holding("last"));
        when(equipment.held(mannequin)).thenReturn(holding("last"));

        owningEveryEntity(() -> {
            diedThrough(death(stand, steve), false);
            diedThrough(death(mannequin, steve), false);
        });

        assertThat(fell).isEmpty();
        assertThat(trace(steve)).isEmpty();
        assertThat(trace(stand)).isEmpty();
        assertThat(trace(mannequin)).isEmpty();
        verify(equipment, never()).held(any(LivingEntity.class));
        assertThat(dying.held()).isZero();
    }

    @Test
    void anEntityThatKillsItselfStartsNoKillAndIsNoAttackerOfItsDeath() {
        when(equipment.held(alex)).thenReturn(holding("rush", "last"));

        owningEveryEntity(() -> diedThrough(death(alex, alex), false));

        assertThat(fell).containsExactly("death Alex");
        assertThat(trace(alex)).extracting(Attempt::trigger).containsExactly(BuiltInTriggers.DEATH);
    }

    @Test
    void aDeadKillerStartsNoKill() {
        when(steve.isDead()).thenReturn(true);
        when(equipment.held(steve)).thenReturn(holding("rush"));
        when(equipment.held(alex)).thenReturn(holding("last"));

        owningEveryEntity(() -> {
            diedThrough(death(zombie, steve), false);
            diedThrough(death(alex, steve), false);
        });

        assertThat(fell).containsExactly("death Alex by Steve");
        assertThat(trace(steve)).isEmpty();
    }

    @Test
    void aStackerThatCancelsTheDeathAfterHighGetsNoKillEffects() {
        when(equipment.held(steve)).thenReturn(holding("rush"));
        when(equipment.held(zombie)).thenReturn(holding("last"));

        owningEveryEntity(() -> {
            for (int death = 0; death < 3; death++) {
                diedThrough(death(zombie, steve), true);
            }
        });

        assertThat(fell).isEmpty();
        assertThat(trace(steve)).hasSize(3).extracting(Attempt::outcome, Attempt::detail, Attempt::notes)
            .containsOnly(tuple(Attempt.Outcome.CANCELLED, "the death was cancelled",
                List.of("The cooldown was given back.")));
        assertThat(trace(zombie)).hasSize(3).extracting(Attempt::outcome).containsOnly(Attempt.Outcome.CANCELLED);
        assertThat(dying.held()).isZero();
    }

    @Test
    void aFarKillOfAGeneratedDeathIsGenerated() {
        List<String> told = new ArrayList<>();
        EnchantmentRegistry generated = EnchantmentRegistry.of(List.of(telling("rush", BuiltInTriggers.KILL),
            telling("keep", BuiltInTriggers.KILL, true)));
        Pipeline engine = new Pipeline(() -> generated, tellTypes(told), new Random(7), (actor, id) -> false,
            () -> new Budget(8, 4), (source, error) -> told.add("error " + error), new ProjectileStats());
        TriggerListener far = new TriggerListener(engine, equipment, () -> generated, deathScheduler,
            (digger, block) -> null, drops, NO_EXTRAS, new ProjectileStats(), noFriends(engine),
            new BukkitDeaths(), new DeathStats(), NO_ALLIES);
        when(equipment.held(steve)).thenReturn(List.of(new Held(Slot.MAIN_HAND,
            StoredEnchant.of(ItemState.EMPTY.with("rush", 1).with("keep", 1), generated))));
        when(steve.isValid()).thenReturn(true);
        EntityDeathEvent death = death(zombie, steve);

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(any(Entity.class))).thenReturn(false);
            Execution.run(new Execution.Frame("boom", 0, new Budget(8, 4)), () -> diedThrough(far, death, false));
        }
        ArgumentCaptor<Runnable> kill = ArgumentCaptor.forClass(Runnable.class);
        verify(deathScheduler).entity(eq(steve), kill.capture(), any());
        owningEveryEntity(() -> kill.getValue().run());

        assertThat(told).containsExactly("kill Steve of zombie");
        assertThat(engine.trace().of(steve.getUniqueId())).extracting(Attempt::enchantment, Attempt::outcome,
            Attempt::detail).containsExactlyInAnyOrder(
                tuple("rush", Attempt.Outcome.GENERATED, "the event was caused by boom and on-generated is not set"),
                tuple("keep", Attempt.Outcome.FIRED, ""));
        assertThat(Execution.generated()).isFalse();
    }

    /**
     * The types of {@link #tellTypes} with the built-in targets and conditions, over a host that owns no entity, so a
     * condition on the victim or attacker holds only through what the trigger carried.
     */
    private static EngineTypes carryingTypes(List<String> told) {
        EngineTypes types = tellTypes(told);
        BuiltInTargets.register(types.targets());
        BuiltInConditions.register(types, mock(Host.class), new Names(List::of, () -> List.of("player", "zombie"),
            List::of, List::of, List::of, List::of, List::of), Relations.NONE);
        return types;
    }

    /**
     * An enchantment that answers {@code trigger} with the effect {@code tell} when its {@code target} is one of the
     * entity types {@code entities}.
     */
    private static EnchantmentDefinition tellingOf(EngineTypes types, String id, String trigger, String target,
                                                   List<String> entities) {
        YamlConfiguration yaml = new YamlConfiguration();
        yaml.set("target", target);
        yaml.set("types", entities);
        Options condition = types.conditions().find("target_type").orElseThrow().options()
            .read(new ConfigReader(yaml, line -> { }), "");
        return new EnchantmentDefinition(id, true, 1, Set.of("sword"), Set.of(), Set.of(), Set.of(),
            List.of(new TriggerBinding(trigger, Scaled.constant(100), Duration.ZERO, false, false, Options.NONE,
                List.of(new TypeUse("target_type", condition)), List.of(new TypeUse("tell", Options.NONE)))),
            List.of(), null);
    }

    @Test
    void aFarKillCarriesTheVictimTypeSoTargetTypeHolds() {
        List<String> told = new ArrayList<>();
        EngineTypes types = carryingTypes(told);
        EnchantmentRegistry hunting = EnchantmentRegistry.of(List.of(
            tellingOf(types, "rush", BuiltInTriggers.KILL, "victim", List.of("zombie")),
            tellingOf(types, "chase", BuiltInTriggers.KILL, "victim", List.of("player"))));
        Pipeline engine = new Pipeline(() -> hunting, types, new Random(7), (actor, id) -> false,
            () -> new Budget(8, 4), (source, error) -> told.add("error " + error), new ProjectileStats());
        TriggerListener far = new TriggerListener(engine, equipment, () -> hunting, deathScheduler,
            (digger, block) -> null, drops, NO_EXTRAS, new ProjectileStats(), noFriends(engine),
            new BukkitDeaths(), new DeathStats(), NO_ALLIES);
        when(equipment.held(steve)).thenReturn(List.of(new Held(Slot.MAIN_HAND,
            StoredEnchant.of(ItemState.EMPTY.with("rush", 1).with("chase", 1), hunting))));
        when(steve.isValid()).thenReturn(true);

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(any(Entity.class))).thenReturn(false);
            diedThrough(far, death(zombie, steve), false);
        }
        ArgumentCaptor<Runnable> kill = ArgumentCaptor.forClass(Runnable.class);
        verify(deathScheduler).entity(eq(steve), kill.capture(), any());
        kill.getValue().run();

        assertThat(told).containsExactly("kill Steve of zombie");
        assertThat(engine.trace().of(steve.getUniqueId())).extracting(Attempt::enchantment, Attempt::outcome,
            Attempt::notes).containsExactlyInAnyOrder(tuple("rush", Attempt.Outcome.FIRED, List.of()),
                tuple("chase", Attempt.Outcome.CONDITION, List.of()));
    }

    @Test
    void aDeathByAFarKillerCarriesThePlayerAttackerTypeButNoAttacker() {
        List<String> told = new ArrayList<>();
        EngineTypes types = carryingTypes(told);
        EnchantmentRegistry avenging = EnchantmentRegistry.of(List.of(
            tellingOf(types, "last", BuiltInTriggers.DEATH, "attacker", List.of("player"))));
        Pipeline engine = new Pipeline(() -> avenging, types, new Random(7), (actor, id) -> false,
            () -> new Budget(8, 4), (source, error) -> told.add("error " + error), new ProjectileStats());
        TriggerListener deaths = new TriggerListener(engine, equipment, () -> avenging, deathScheduler,
            (digger, block) -> null, drops, NO_EXTRAS, new ProjectileStats(), noFriends(engine),
            new BukkitDeaths(), new DeathStats(), NO_ALLIES);
        when(equipment.held(alex)).thenReturn(List.of(new Held(Slot.CHEST,
            StoredEnchant.of(ItemState.EMPTY.with("last", 1), avenging))));

        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(any(Entity.class))).thenReturn(false);
            diedThrough(deaths, death(alex, steve), false);
            diedThrough(deaths, death(alex, null), false);
        }

        assertThat(told).containsExactly("death Alex");
        assertThat(engine.trace().of(alex.getUniqueId())).extracting(Attempt::outcome, Attempt::notes)
            .containsExactly(tuple(Attempt.Outcome.FIRED, List.of()), tuple(Attempt.Outcome.CONDITION,
                List.of("The trigger death has no attacker, so nothing happened to it.")));
    }

    /** The heads of the kill tests: a zombie drops its head. */
    private static final HeadTable ZOMBIE_HEADS = new HeadTable(Map.of("zombie",
        new HeadTable.Head("zombie_head", HeadTable.ALWAYS)));

    /** The types of {@link #tellTypes} with drop_head and kill_xp, which always hit their odds. */
    private static EngineTypes headTypes(List<String> told) {
        EngineTypes types = tellTypes(told);
        DeathEffects.register(types, () -> 0L, () -> ZOMBIE_HEADS);
        return types;
    }

    /** An enchantment that answers kill with the effect {@code effect} of {@code types}, set as {@code values} say. */
    private static EnchantmentDefinition onKill(EngineTypes types, String id, String effect,
                                                Map<String, Object> values) {
        YamlConfiguration yaml = new YamlConfiguration();
        values.forEach(yaml::set);
        Options options = types.effects().find(effect).orElseThrow().options()
            .read(new ConfigReader(yaml, line -> { }), "");
        return new EnchantmentDefinition(id, true, 1, Set.of("sword"), Set.of(), Set.of(), Set.of(),
            List.of(new TriggerBinding(BuiltInTriggers.KILL, Scaled.constant(100), Duration.ZERO, false, false,
                Options.NONE, List.of(), List.of(new TypeUse(effect, options)))), List.of(), null);
    }

    /** The value of the line {@code label} of {@link #deathStats}. */
    private String counted(String label) {
        return deathStats.lines().stream().filter(line -> line.label().equals(label)).findFirst().orElseThrow()
            .value();
    }

    /** What Behead and Wisdom wrote besides their notes: only errors. */
    private final List<String> beheaded = new ArrayList<>();
    private final EngineTypes headTypes = headTypes(beheaded);
    /** Behead, which drops a head on a kill, and Wisdom, which triples the XP of the death. */
    private final EnchantmentRegistry beheading = EnchantmentRegistry.of(List.of(
        onKill(headTypes, "behead", DeathEffects.HEAD, Map.of()),
        onKill(headTypes, "wisdom", DeathEffects.XP, Map.of("factor", 3))));
    private final Pipeline headEngine = new Pipeline(() -> beheading, headTypes, new Random(7), (actor, id) -> false,
        () -> new Budget(8, 4), (source, error) -> beheaded.add("error " + error), new ProjectileStats());
    private final TriggerListener heads = new TriggerListener(headEngine, equipment, () -> beheading, deathScheduler,
        (digger, block) -> null, drops, NO_EXTRAS, new ProjectileStats(), noFriends(headEngine), deathDrops,
        deathStats, NO_ALLIES);

    /** Gives Steve a sword with Behead and Wisdom. */
    private void beheader() {
        when(equipment.held(steve)).thenReturn(List.of(new Held(Slot.MAIN_HAND,
            StoredEnchant.of(ItemState.EMPTY.with("behead", 1).with("wisdom", 1), beheading))));
    }

    @Test
    void aHeadAddedAtHighIsInTheDropsAGraveCollectsLater() {
        beheader();
        EntityDeathEvent death = death(zombie, steve);
        death.setDroppedExp(5);
        List<Material> grave = new ArrayList<>();

        owningEveryEntity(() -> {
            heads.onDeath(death);
            death.getDrops().forEach(drop -> grave.add(drop.getType()));
            death.getDrops().clear();
            heads.onDeathOutcome(death);
        });

        assertThat(grave).containsExactly(Material.ZOMBIE_HEAD);
        assertThat(death.getDroppedExp()).isEqualTo(15);
        assertThat(beheaded).isEmpty();
        assertThat(counted("Heads added")).isEqualTo("1");
        assertThat(counted("Deaths given extra XP")).isEqualTo("1");
        assertThat(counted("Extra XP points")).isEqualTo("10");
        assertThat(counted("Deaths revived after a change")).isEqualTo("0");
        assertThat(headEngine.trace().of(steve.getUniqueId())).extracting(Attempt::enchantment, Attempt::outcome,
            Attempt::notes).containsExactlyInAnyOrder(
                tuple("behead", Attempt.Outcome.FIRED, List.of("Added a zombie_head to the drops.")),
                tuple("wisdom", Attempt.Outcome.FIRED, List.of("The death drops 15 XP instead of 5.")));
    }

    @Test
    void aDeathRevivedAfterHighCountsAsRevived() {
        beheader();
        EntityDeathEvent revived = death(zombie, steve);
        revived.setDroppedExp(5);
        EntityDeathEvent untouched = death(zombie, steve);
        untouched.getDrops().add(launcher(Material.ZOMBIE_HEAD));

        owningEveryEntity(() -> {
            diedThrough(heads, revived, true);
            diedThrough(heads, untouched, true);
        });

        assertThat(revived.getDrops()).extracting(ItemStack::getType).containsExactly(Material.ZOMBIE_HEAD);
        assertThat(untouched.getDrops()).hasSize(1);
        assertThat(counted("Deaths revived after a change")).isEqualTo("1");
        assertThat(counted("Heads added")).isEqualTo("0");
        assertThat(counted("Deaths given extra XP")).isEqualTo("0");
        assertThat(headEngine.trace().of(steve.getUniqueId())).extracting(Attempt::outcome)
            .containsOnly(Attempt.Outcome.CANCELLED);
        assertThat(heads.held()).isZero();
    }

    @Test
    void aFarKillWhoseKillerLeftCountsAsLost() {
        beheader();
        when(steve.isValid()).thenReturn(true);
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(any(Entity.class))).thenReturn(false);
            for (int death = 0; death < 3; death++) {
                diedThrough(heads, death(zombie, steve), false);
            }
        }
        ArgumentCaptor<Runnable> kill = ArgumentCaptor.forClass(Runnable.class);
        ArgumentCaptor<Runnable> retired = ArgumentCaptor.forClass(Runnable.class);
        verify(deathScheduler, times(3)).entity(eq(steve), kill.capture(), retired.capture());

        retired.getAllValues().get(0).run();
        owningEveryEntity(() -> kill.getAllValues().get(1).run());
        when(steve.isDead()).thenReturn(true);
        owningEveryEntity(() -> kill.getAllValues().get(2).run());

        assertThat(counted("Far kills lost")).isEqualTo("2");
        assertThat(counted("Kills handled after the death")).isEqualTo("1");
        assertThat(counted("Heads added")).isEqualTo("0");
        String far = "The kill was handled on the killer's thread after the death, so its drops and XP could not"
            + " change.";
        assertThat(headEngine.trace().of(steve.getUniqueId())).extracting(Attempt::enchantment, Attempt::notes)
            .containsExactlyInAnyOrder(tuple("behead", List.of(far)), tuple("wisdom", List.of(far)));
    }

    @Test
    void theDeathOfAnAllyStartsNoKill() {
        Zombie ally = named(Zombie.class, EntityType.ZOMBIE, "ally");
        TriggerListener sparing = new TriggerListener(headEngine, equipment, () -> beheading, deathScheduler,
            (digger, block) -> null, drops, NO_EXTRAS, new ProjectileStats(), noFriends(headEngine), deathDrops,
            deathStats, id("ally")::equals);
        beheader();
        when(steve.isValid()).thenReturn(true);
        EntityDeathEvent near = death(ally, steve);
        near.setDroppedExp(5);
        EntityDeathEvent revived = death(ally, steve);
        EntityDeathEvent far = death(ally, steve);
        EntityDeathEvent wild = death(zombie, steve);
        wild.setDroppedExp(5);

        owningEveryEntity(() -> {
            diedThrough(sparing, near, false);
            diedThrough(sparing, revived, true);
        });
        try (MockedStatic<Bukkit> bukkit = mockStatic(Bukkit.class)) {
            bukkit.when(() -> Bukkit.isOwnedByCurrentRegion(any(Entity.class))).thenReturn(false);
            diedThrough(sparing, far, false);
        }

        assertThat(near.getDrops()).isEmpty();
        assertThat(near.getDroppedExp()).isEqualTo(5);
        verify(equipment, never()).held(steve);
        verify(deathScheduler, never()).entity(any(), any(), any());
        assertThat(headEngine.trace().of(steve.getUniqueId())).isEmpty();
        assertThat(deathStats.lines()).allSatisfy(line -> assertThat(line.value()).as(line.label()).isEqualTo("0"));
        assertThat(sparing.held()).isZero();

        owningEveryEntity(() -> diedThrough(sparing, wild, false));

        assertThat(wild.getDrops()).extracting(ItemStack::getType).containsExactly(Material.ZOMBIE_HEAD);
        assertThat(wild.getDroppedExp()).isEqualTo(15);
        assertThat(counted("Heads added")).isEqualTo("1");
        assertThat(beheaded).isEmpty();
    }

    @Test
    void theDeathOfAnAllyStartsNoDeath() {
        Zombie ally = named(Zombie.class, EntityType.ZOMBIE, "ally");
        TriggerListener sparing = new TriggerListener(deathEngine, equipment, () -> fallen, deathScheduler,
            (digger, block) -> null, drops, NO_EXTRAS, new ProjectileStats(), noFriends(deathEngine), deathDrops,
            deathStats, id("ally")::equals);
        when(equipment.held(steve)).thenReturn(holding("rush"));
        when(equipment.held(ally)).thenReturn(holding("last"));
        when(equipment.held(zombie)).thenReturn(holding("last"));

        owningEveryEntity(() -> diedThrough(sparing, death(ally, steve), false));

        assertThat(fell).isEmpty();
        verify(equipment, never()).held(ally);
        assertThat(trace(ally)).isEmpty();
        assertThat(trace(steve)).isEmpty();
        assertThat(sparing.held()).isZero();

        owningEveryEntity(() -> diedThrough(sparing, death(zombie, steve), false));

        assertThat(fell).containsExactlyInAnyOrder("kill Steve of zombie", "death zombie by Steve");
    }

    @Test
    void thePluginTellsTheTriggersWhichEntitiesAreAllies() throws IOException {
        Path file = Path.of("src/main/java/so/alaz/glintwork/GlintworkPlugin.java");
        assertThat(file).isRegularFile();

        assertThat(Files.readString(file)).contains("new BukkitDeaths(), deathStats, allies::known);");
    }
}
