package so.alaz.glintwork.mechanic.bukkit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import com.destroystokyo.paper.entity.ai.MobGoals;
import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import com.destroystokyo.paper.event.entity.EntityTeleportEndGatewayEvent;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockState;
import org.bukkit.block.EndGateway;
import org.bukkit.block.data.BlockData;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.Bee;
import org.bukkit.entity.Boat;
import org.bukkit.entity.Drowned;
import org.bukkit.entity.Entity;
import org.bukkit.entity.FallingBlock;
import org.bukkit.entity.IronGolem;
import org.bukkit.entity.Item;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Minecart;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Player;
import org.bukkit.entity.Silverfish;
import org.bukkit.entity.Skeleton;
import org.bukkit.entity.Villager;
import org.bukkit.entity.Wolf;
import org.bukkit.entity.Zombie;
import org.bukkit.event.Cancellable;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.block.EntityBlockFormEvent;
import org.bukkit.event.entity.EntityBreakDoorEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDropItemEvent;
import org.bukkit.event.entity.EntityEnterBlockEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.entity.EntityTargetEvent.TargetReason;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.EntityTransformEvent.TransformReason;
import org.bukkit.event.player.PlayerInteractAtEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.world.GenericGameEvent;
import org.bukkit.inventory.EquipmentSlot;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.engine.Relations;
import so.alaz.glintwork.engine.bukkit.ProtectionProbe;
import so.alaz.glintwork.engine.bukkit.TriggerListener;
import so.alaz.glintwork.mechanic.Allies;
import so.alaz.glintwork.mechanic.AllyProfile;
import so.alaz.glintwork.mechanic.AllyRig;
import so.alaz.taffy.platform.Scheduler;

class BukkitAllyListenerTest {

    private final AllyRig rig = new AllyRig();
    private final BukkitAllyListener listener = new BukkitAllyListener(rig.allies, rig.guard, rig.stats, rig.host,
        new BukkitAllies(rig.host, rig.allies, rig.stats, mock(Scheduler.class), mock(Server.class),
            mock(MobGoals.class)));
    private final Player steve = rig.at(rig.player("Steve"), 50, 0);
    private final Player alex = rig.at(rig.player("Alex"), 0, 3);
    private final UUID owner = steve.getUniqueId();
    private final Mob golem = rig.at(rig.ally(steve, AllyProfile.IRON_GOLEM, "golem"), 0, 0);
    /** A world other than the one of the rig, held here because a location does not keep its world from collection. */
    private final World beyond = mock(World.class);

    /** A wild zombie, standing at the origin of the world. */
    private Zombie wild(String name) {
        return rig.at(AllyRig.mob(Zombie.class, name), 0, 0);
    }

    /** Whether the target event of {@code mob} picking {@code target} ends cancelled. */
    private boolean refused(Mob mob, @Nullable LivingEntity target) {
        EntityTargetLivingEntityEvent event = new EntityTargetLivingEntityEvent(mob, target,
            target == null ? TargetReason.FORGOT_TARGET : TargetReason.CLOSEST_ENTITY);
        listener.onTarget(event);
        return event.isCancelled();
    }

    /** A hit {@code damager} dealt to {@code victim}, which keeps whether it was cancelled. */
    private static EntityDamageByEntityEvent hit(Entity damager, Entity victim) {
        EntityDamageByEntityEvent event = mock(EntityDamageByEntityEvent.class);
        AtomicBoolean cancelled = new AtomicBoolean();
        when(event.getDamager()).thenReturn(damager);
        when(event.getEntity()).thenReturn(victim);
        when(event.isCancelled()).thenAnswer(read -> cancelled.get());
        doAnswer(set -> {
            cancelled.set(set.getArgument(0));
            return null;
        }).when(event).setCancelled(anyBoolean());
        return event;
    }

    /** Whether the guard of hits by allies cancels a hit {@code damager} dealt to {@code victim}. */
    private boolean stopped(Entity damager, Entity victim) {
        EntityDamageByEntityEvent event = hit(damager, victim);
        listener.onHit(event);
        return event.isCancelled();
    }

    /** A hit {@code damager} dealt to {@code victim} that stands. */
    private void stands(Entity damager, Entity victim) {
        listener.onHitOutcome(hit(damager, victim));
    }

    private boolean foe(LivingEntity entity) {
        return rig.allies.isFoe(owner, entity.getUniqueId());
    }

    @Test
    void theGuardsRunBeforeOtherPluginsAndTheFoesAreRecordedAfterThem() throws NoSuchMethodException {
        EventHandler target = BukkitAllyListener.class.getMethod("onTarget", EntityTargetLivingEntityEvent.class)
            .getAnnotation(EventHandler.class);
        EventHandler hit = BukkitAllyListener.class.getMethod("onHit", EntityDamageByEntityEvent.class)
            .getAnnotation(EventHandler.class);
        EventHandler outcome = BukkitAllyListener.class.getMethod("onHitOutcome", EntityDamageByEntityEvent.class)
            .getAnnotation(EventHandler.class);

        assertThat(target.priority()).isEqualTo(EventPriority.LOWEST);
        assertThat(target.ignoreCancelled()).isTrue();
        assertThat(hit.priority()).isEqualTo(EventPriority.LOW);
        assertThat(hit.ignoreCancelled()).isTrue();
        assertThat(outcome.priority()).isEqualTo(EventPriority.MONITOR);
        assertThat(outcome.ignoreCancelled()).isTrue();
    }

    @Test
    void aTargetTheGuardRefusesIsCancelled() {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");
        Zombie foe = wild("foe");
        rig.allies.foe(owner, foe.getUniqueId());
        rig.allies.foe(owner, alex.getUniqueId());

        assertThat(refused(zombie, steve)).isTrue();
        assertThat(refused(golem, zombie)).isTrue();
        assertThat(refused(zombie, golem)).isTrue();
        assertThat(refused(golem, AllyRig.mob(Villager.class, "villager"))).isTrue();
        assertThat(refused(golem, wild("bystander"))).isTrue();
        assertThat(rig.line("Ally targets refused")).isEqualTo("5");

        assertThat(refused(golem, foe)).isFalse();
        assertThat(refused(golem, alex)).isFalse();
        assertThat(refused(golem, null)).isFalse();
        assertThat(rig.line("Ally targets refused")).isEqualTo("5");

        rig.denied.put("Alex", "WorldGuard denies it here");
        assertThat(refused(golem, alex)).isTrue();
        rig.denied.clear();
        rig.relations = (actor, other) -> Relations.Relation.FRIENDLY;
        assertThat(refused(golem, alex)).isTrue();
        rig.relations = Relations.NONE;
        rig.elsewhere.add(steve);
        assertThat(refused(golem, foe)).isTrue();
        assertThat(rig.line("Ally targets refused")).isEqualTo("8");
        assertThat(rig.allies.known(golem.getUniqueId())).isTrue();
        verify(golem, never()).remove();
    }

    @Test
    void aTargetOfAMobThatIsNoAllyIsLeftAlone() {
        IronGolem village = AllyRig.mob(IronGolem.class, "village golem");

        assertThat(refused(village, steve)).isFalse();
        assertThat(refused(village, golem)).isFalse();
        assertThat(refused(wild("wild"), AllyRig.mob(Villager.class, "villager"))).isFalse();
        assertThat(rig.line("Ally targets refused")).isEqualTo("0");
        assertThat(rig.standings).isEmpty();
        assertThat(rig.asked).isEmpty();
    }

    @Test
    void aHitByAnAllyOnItsOwnerIsCancelled() {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");
        Zombie foe = wild("foe");
        rig.allies.foe(owner, foe.getUniqueId());

        assertThat(stopped(zombie, steve)).isTrue();
        assertThat(stopped(golem, zombie)).isTrue();
        assertThat(stopped(golem, AllyRig.mob(Villager.class, "villager"))).isTrue();
        assertThat(stopped(golem, mock(Boat.class))).isTrue();
        assertThat(rig.line("Ally hits stopped")).isEqualTo("4");

        assertThat(stopped(golem, foe)).isFalse();
        assertThat(stopped(foe, golem)).isFalse();
        assertThat(stopped(foe, steve)).isFalse();
        assertThat(stopped(steve, foe)).isFalse();
        assertThat(rig.line("Ally hits stopped")).isEqualTo("4");
        assertThat(rig.line("Ally targets refused")).isEqualTo("0");
    }

    /** Makes Alex a friend of Steve, as Alex sees it, and of no one else. */
    private void befriend() {
        rig.relations = (actor, other) -> actor == alex && other == steve ? Relations.Relation.FRIENDLY
            : Relations.Relation.NEUTRAL;
    }

    /** An arrow {@code shooter} shot, or one without a shooter. */
    private static Arrow arrow(@Nullable LivingEntity shooter) {
        Arrow arrow = mock(Arrow.class);
        when(arrow.getUniqueId()).thenReturn(UUID.randomUUID());
        when(arrow.getShooter()).thenReturn(shooter);
        return arrow;
    }

    @Test
    void theOwnersHitOnAnAllyIsCancelled() {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");
        EntityDamageByEntityEvent melee = hit(steve, golem);
        when(melee.getCause()).thenReturn(DamageCause.ENTITY_ATTACK);
        EntityDamageByEntityEvent sweep = hit(steve, zombie);
        when(sweep.getCause()).thenReturn(DamageCause.ENTITY_SWEEP_ATTACK);

        listener.onHit(melee);
        listener.onHit(sweep);

        assertThat(melee.isCancelled()).isTrue();
        assertThat(sweep.isCancelled()).isTrue();
        assertThat(rig.line("Hits on allies stopped")).isEqualTo("2");
        assertThat(rig.line("Ally hits stopped")).isEqualTo("0");
        assertThat(foe(steve)).isFalse();
        assertThat(rig.asked).isEmpty();
    }

    @Test
    void theOwnersArrowOnAnAllyIsCancelled() {
        assertThat(stopped(arrow(steve), golem)).isTrue();

        rig.elsewhere.add(steve);
        assertThat(stopped(arrow(steve), golem)).isTrue();
        assertThat(rig.line("Hits on allies stopped")).isEqualTo("2");
        verify(steve, never()).isOnline();
    }

    @Test
    void aFriendsHitOnAnAllyIsCancelled() {
        Mob bee = rig.ally(steve, AllyProfile.BEE, "bee");
        befriend();

        assertThat(stopped(alex, golem)).isTrue();
        assertThat(stopped(arrow(alex), golem)).isTrue();
        assertThat(stopped(alex, bee)).isTrue();
        assertThat(stopped(steve, bee)).isTrue();
        assertThat(rig.line("Hits on allies stopped")).isEqualTo("4");
        assertThat(rig.line("Ally hits stopped")).isEqualTo("0");
    }

    @Test
    void aStrangersHitOnAnAllyStands() {
        Mob theirs = rig.ally(alex, AllyProfile.ZOMBIE, "theirs");

        assertThat(stopped(alex, golem)).isFalse();
        assertThat(stopped(arrow(alex), golem)).isFalse();
        assertThat(stopped(wild("wild"), golem)).isFalse();
        assertThat(stopped(arrow(null), golem)).isFalse();
        assertThat(stopped(steve, theirs)).isFalse();
        assertThat(stopped(alex, steve)).isFalse();
        assertThat(rig.line("Hits on allies stopped")).isEqualTo("0");

        Arrow stray = arrow(steve);
        assertThat(stopped(stray, wild("bystander"))).isFalse();
        verify(stray, never()).getShooter();
    }

    @Test
    void anUnknownRelationDoesNotCancel() {
        rig.relations = (actor, other) -> Relations.Relation.UNKNOWN;
        assertThat(stopped(alex, golem)).isFalse();

        befriend();
        rig.elsewhere.add(steve);
        assertThat(stopped(alex, golem)).isFalse();
        assertThat(stopped(arrow(alex), golem)).isFalse();

        rig.elsewhere.clear();
        rig.elsewhere.add(alex);
        assertThat(stopped(arrow(alex), golem)).isFalse();
        assertThat(rig.line("Hits on allies stopped")).isEqualTo("0");
    }

    @Test
    void theOwnersTamedAnimalIsKeptOffAnAlly() {
        Wolf pet = AllyRig.mob(Wolf.class, "pet");
        when(pet.getOwnerUniqueId()).thenReturn(owner);
        Wolf theirs = AllyRig.mob(Wolf.class, "pet of Alex");
        when(theirs.getOwnerUniqueId()).thenReturn(AllyRig.id("Alex"));

        assertThat(refused(pet, golem)).isTrue();
        assertThat(stopped(pet, golem)).isTrue();
        assertThat(rig.line("Hits on allies stopped")).isEqualTo("1");

        assertThat(refused(pet, wild("wild"))).isFalse();
        assertThat(refused(pet, alex)).isFalse();
        assertThat(refused(pet, null)).isFalse();
        assertThat(refused(theirs, golem)).isFalse();
        assertThat(stopped(theirs, golem)).isFalse();
        assertThat(refused(AllyRig.mob(Wolf.class, "wild wolf"), golem)).isFalse();

        befriend();
        assertThat(refused(theirs, golem)).isTrue();
        assertThat(stopped(theirs, golem)).isTrue();
        assertThat(rig.line("Hits on allies stopped")).isEqualTo("2");
        assertThat(rig.line("Ally targets refused")).isEqualTo("0");
    }

    @Test
    void anAllyWhoseOwnerLeftIsRemovedWhenItPicksATargetOrHits() {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");
        Zombie foe = wild("foe");
        rig.allies.foe(owner, foe.getUniqueId());
        rig.online.remove(owner);

        assertThat(refused(golem, null)).isFalse();
        verify(golem, never()).remove();
        assertThat(refused(golem, foe)).isTrue();
        verify(golem).remove();
        assertThat(rig.allies.known(golem.getUniqueId())).isFalse();

        assertThat(stopped(zombie, foe)).isTrue();
        verify(zombie).remove();
        assertThat(rig.allies.size()).isZero();
        assertThat(rig.line("Allies removed")).contains("owner gone 2,");
    }

    @Test
    void theProbeOfTheProtectionCheckIsNoHit() {
        rig.ally(alex, AllyProfile.WOLF, "wolf");
        ProtectionProbe probe = mock(ProtectionProbe.class);
        when(probe.getDamager()).thenReturn(steve);
        when(probe.getEntity()).thenReturn(alex);
        ProtectionProbe own = mock(ProtectionProbe.class);
        when(own.getDamager()).thenReturn(golem);
        when(own.getEntity()).thenReturn(steve);
        ProtectionProbe spared = mock(ProtectionProbe.class);
        when(spared.getDamager()).thenReturn(steve);
        when(spared.getEntity()).thenReturn(golem);

        listener.onHitOutcome(probe);
        listener.onHit(own);
        listener.onHit(spared);

        assertThat(foe(alex)).isFalse();
        assertThat(rig.allies.isFoe(alex.getUniqueId(), owner)).isFalse();
        verify(own, never()).setCancelled(anyBoolean());
        verify(spared, never()).setCancelled(anyBoolean());
        assertThat(rig.line("Hits on allies stopped")).isEqualTo("0");
        verify(golem, never()).setTarget(any());
    }

    @Test
    void aHitMakesNoFoeWhileThereIsNoAlly() {
        rig.allies.drop(golem.getUniqueId(), Allies.Removal.KILLED);
        Zombie wild = wild("wild");
        EntityDamageByEntityEvent event = hit(wild, steve);

        listener.onHitOutcome(event);

        verify(event, never()).getDamager();
        verifyNoInteractions(wild);
    }

    @Test
    void aHitOnTheOwnerTurnsTheIdleAlliesOnTheAttacker() {
        Zombie wild = wild("wild");
        rig.at(steve, 0, 2);

        stands(wild, steve);

        assertThat(foe(wild)).isTrue();
        verify(golem).setTarget(wild);
    }

    @Test
    void anArrowMakesItsShooterTheFoe() {
        Skeleton skeleton = rig.at(AllyRig.mob(Skeleton.class, "skeleton"), 0, 12);
        Arrow arrow = mock(Arrow.class);
        when(arrow.getShooter()).thenReturn(skeleton);
        rig.at(steve, 0, 2);

        stands(arrow, steve);

        assertThat(foe(skeleton)).isTrue();
        verify(golem).setTarget(skeleton);
    }

    @Test
    void aShooterOnAnotherThreadRecordsNothing() {
        Skeleton skeleton = AllyRig.mob(Skeleton.class, "skeleton");
        rig.elsewhere.add(skeleton);
        Arrow arrow = mock(Arrow.class);
        when(arrow.getShooter()).thenReturn(skeleton);

        stands(arrow, steve);
        stands(arrow, golem);

        verifyNoInteractions(skeleton);
        assertThat(rig.allies.isFoe(owner, AllyRig.id("skeleton"))).isFalse();
        verify(golem, never()).setTarget(any());
    }

    @Test
    void aShooterThatIsGoneOrAProjectileWithoutOneRecordsNothing() {
        Skeleton dead = AllyRig.mob(Skeleton.class, "dead");
        when(dead.isValid()).thenReturn(false);
        Arrow arrow = mock(Arrow.class);
        when(arrow.getShooter()).thenReturn(dead);

        stands(arrow, steve);
        stands(mock(Arrow.class), steve);

        assertThat(foe(dead)).isFalse();
        verify(golem, never()).setTarget(any());
    }

    @Test
    void theOwnerIsNotRecordedAsAFoe() {
        Mob zombie = rig.at(rig.ally(steve, AllyProfile.ZOMBIE, "zombie"), 0, 1);
        Arrow arrow = mock(Arrow.class);
        when(arrow.getShooter()).thenReturn(steve);

        stands(steve, zombie);
        stands(steve, golem);
        stands(arrow, zombie);

        assertThat(foe(steve)).isFalse();
        assertThat(foe(zombie)).isFalse();
        assertThat(foe(golem)).isFalse();
        verify(golem, never()).setTarget(any());
        verify(zombie, never()).setTarget(any());
    }

    @Test
    void theRetargetIsMeasuredFromTheVictim() {
        Mob near = rig.at(rig.ally(steve, AllyProfile.WOLF, "near"), 10, 0);
        Mob far = rig.at(rig.ally(steve, AllyProfile.WOLF, "far"), 0, 20);
        Mob edge = rig.at(rig.ally(steve, AllyProfile.WOLF, "edge"), 0, -16);
        Mob otherWorld = rig.ally(steve, AllyProfile.WOLF, "other world");
        World nether = mock(World.class);
        when(otherWorld.getLocation()).thenAnswer(read -> new Location(nether, 0, 64, 0));
        Zombie wild = wild("wild");

        stands(wild, golem);

        assertThat(foe(wild)).isTrue();
        verify(golem).setTarget(wild);
        verify(near).setTarget(wild);
        verify(edge).setTarget(wild);
        verify(far, never()).setTarget(any());
        verify(otherWorld, never()).setTarget(any());
        verify(steve, never()).getLocation();
    }

    @Test
    void aHurtIdleAllyTakesItsAttacker() {
        Zombie wild = wild("wild");

        stands(wild, golem);

        verify(golem).setTarget(wild);
    }

    @Test
    void anAllyWithATargetOrOnAnotherThreadKeepsWhatItHas() {
        Zombie first = wild("first");
        Mob busy = rig.at(rig.ally(steve, AllyProfile.WOLF, "busy"), 1, 0);
        when(busy.getTarget()).thenReturn(first);
        Mob away = rig.at(rig.ally(steve, AllyProfile.WOLF, "away"), 2, 0);
        rig.elsewhere.add(away);
        Zombie wild = wild("wild");

        stands(wild, golem);

        verify(golem).setTarget(wild);
        verify(busy, never()).setTarget(any());
        verify(away, never()).setTarget(any());
        verify(away, never()).getTarget();
        verify(away, never()).getLocation();
    }

    @Test
    void aFoeTheGuardRefusesIsGivenToNoAllyAndProtectionIsAskedOnce() {
        Mob wolf = rig.at(rig.ally(steve, AllyProfile.WOLF, "wolf"), 1, 0);
        rig.at(steve, 0, 2);

        stands(alex, steve);

        assertThat(foe(alex)).isTrue();
        verify(golem).setTarget(alex);
        verify(wolf).setTarget(alex);
        assertThat(rig.asked).containsExactly("Steve Alex");

        Player friend = rig.at(rig.player("Friend"), 0, 4);
        rig.denied.put("Friend", "WorldGuard denies it here");
        rig.asked.clear();
        stands(friend, steve);

        assertThat(foe(friend)).isTrue();
        verify(golem, never()).setTarget(friend);
        verify(wolf, never()).setTarget(friend);
        assertThat(rig.asked).containsExactly("Steve Friend");
    }

    @Test
    void protectionIsNotAskedWhenNoAllyIsIdleAndNear() {
        Zombie first = wild("first");
        when(golem.getTarget()).thenReturn(first);
        rig.at(steve, 0, 2);

        stands(alex, steve);

        assertThat(foe(alex)).isTrue();
        assertThat(rig.asked).isEmpty();
    }

    @Test
    void anAnimalTheOwnerHitDrawsNoAlly() {
        Villager villager = rig.at(AllyRig.mob(Villager.class, "villager"), 0, 1);

        stands(steve, villager);
        stands(steve, mock(Boat.class));

        assertThat(foe(villager)).isFalse();
        verify(golem, never()).setTarget(any());
    }

    /** An entity of {@code type} that is no ally: a boat, an item, a mob of the wild. */
    private static <T extends Entity> T other(Class<T> type) {
        T entity = mock(type);
        when(entity.getUniqueId()).thenReturn(UUID.randomUUID());
        return entity;
    }

    /** A block of {@code material}. */
    private static Block block(Material material) {
        Block block = mock(Block.class);
        when(block.getType()).thenReturn(material);
        return block;
    }

    /** Whether {@code handler} leaves {@code event} cancelled. */
    private static <E extends Event & Cancellable> boolean cancels(Consumer<E> handler, E event) {
        handler.accept(event);
        return event.isCancelled();
    }

    @Test
    void theWorldGuardsRunBeforeThePluginsThatListenHigher() throws NoSuchMethodException {
        Map<String, Class<? extends Event>> guards = Map.of("onBlockChange", EntityChangeBlockEvent.class,
            "onInteract", EntityInteractEvent.class, "onEnterBlock", EntityEnterBlockEvent.class,
            "onTransform", EntityTransformEvent.class, "onPortal", EntityPortalEvent.class,
            "onMount", EntityMountEvent.class, "onTeleport", EntityTeleportEvent.class,
            "onPickup", EntityPickupItemEvent.class, "onRightClick", PlayerInteractEntityEvent.class);

        for (Map.Entry<String, Class<? extends Event>> guard : guards.entrySet()) {
            EventHandler handler = BukkitAllyListener.class.getMethod(guard.getKey(), guard.getValue())
                .getAnnotation(EventHandler.class);
            assertThat(handler.priority()).as(guard.getKey()).isEqualTo(EventPriority.LOW);
            assertThat(handler.ignoreCancelled()).as(guard.getKey()).isTrue();
        }
    }

    @Test
    void aSilverfishAllyEntersNoBlock() {
        Mob silverfish = rig.ally(steve, AllyProfile.SILVERFISH, "silverfish");
        Block wall = block(Material.STONE_BRICKS);
        Block nest = block(Material.INFESTED_DEEPSLATE);
        BlockData infested = mock(BlockData.class);
        BlockData air = mock(BlockData.class);

        assertThat(cancels(listener::onBlockChange, new EntityChangeBlockEvent(silverfish, wall, infested))).isTrue();
        assertThat(cancels(listener::onBlockChange, new EntityChangeBlockEvent(silverfish, nest, air))).isTrue();

        Silverfish wild = other(Silverfish.class);
        assertThat(cancels(listener::onBlockChange, new EntityChangeBlockEvent(wild, wall, infested))).isFalse();
        assertThat(cancels(listener::onBlockChange, new EntityChangeBlockEvent(wild, nest, air))).isFalse();
        assertThat(cancels(listener::onBlockChange, new EntityChangeBlockEvent(steve, wall, air))).isFalse();
        assertThat(cancels(listener::onBlockChange,
            new EntityChangeBlockEvent(other(FallingBlock.class), wall, air))).isFalse();
        verifyNoInteractions(wall, nest);
    }

    @Test
    void aBeeAllyGrowsNoCropAndAnAllyLeavesFarmlandAlone() {
        Mob bee = rig.ally(steve, AllyProfile.BEE, "bee");
        BlockData grown = mock(BlockData.class);
        BlockData dirt = mock(BlockData.class);

        assertThat(cancels(listener::onBlockChange,
            new EntityChangeBlockEvent(bee, block(Material.WHEAT), grown))).isTrue();
        assertThat(cancels(listener::onBlockChange,
            new EntityChangeBlockEvent(golem, block(Material.FARMLAND), dirt))).isTrue();
        assertThat(cancels(listener::onBlockChange,
            new EntityChangeBlockEvent(other(IronGolem.class), block(Material.FARMLAND), dirt))).isFalse();
    }

    @Test
    void aZombieAllyBreaksNoDoor() {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");
        Block door = block(Material.OAK_DOOR);
        BlockData air = mock(BlockData.class);
        EntityBreakDoorEvent broken = new EntityBreakDoorEvent(zombie, door, air);

        assertThat(cancels(listener::onBlockChange, broken)).isTrue();
        assertThat(cancels(listener::onBlockChange, new EntityBreakDoorEvent(wild("wild"), door, air))).isFalse();
        assertThat(broken.getHandlers()).isSameAs(EntityChangeBlockEvent.getHandlerList());
    }

    @Test
    void anAllyPressesNoPlate() {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");
        Zombie wild = wild("wild");

        for (Material touched : List.of(Material.STONE_PRESSURE_PLATE, Material.HEAVY_WEIGHTED_PRESSURE_PLATE,
            Material.TRIPWIRE, Material.FARMLAND, Material.TURTLE_EGG, Material.BIG_DRIPLEAF,
            Material.REDSTONE_ORE)) {
            Block block = block(touched);
            assertThat(cancels(listener::onInteract, new EntityInteractEvent(golem, block))).as("%s", touched)
                .isTrue();
            assertThat(cancels(listener::onInteract, new EntityInteractEvent(zombie, block))).as("%s", touched)
                .isTrue();
            assertThat(cancels(listener::onInteract, new EntityInteractEvent(wild, block))).as("%s", touched)
                .isFalse();
            verifyNoInteractions(block);
        }
    }

    @Test
    void aBeeAllyEntersNoHive() {
        Mob bee = rig.ally(steve, AllyProfile.BEE, "bee");

        for (Material home : List.of(Material.BEEHIVE, Material.BEE_NEST)) {
            Block hive = block(home);
            assertThat(cancels(listener::onEnterBlock, new EntityEnterBlockEvent(bee, hive))).isTrue();
            assertThat(cancels(listener::onEnterBlock, new EntityEnterBlockEvent(other(Bee.class), hive))).isFalse();
        }
    }

    @Test
    void aZombieAllyDoesNotDrown() {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");
        List<Entity> drowned = List.of(other(Drowned.class));

        assertThat(cancels(listener::onTransform,
            new EntityTransformEvent(zombie, drowned, TransformReason.DROWNED))).isTrue();
        assertThat(cancels(listener::onTransform,
            new EntityTransformEvent(wild("wild"), drowned, TransformReason.DROWNED))).isFalse();
    }

    @Test
    void anAllyTakesNoPortal() {
        Location here = new Location(rig.world, 0, 64, 0);
        Location nether = new Location(beyond, 0, 64, 0);
        Location there = new Location(rig.world, 300, 64, 0);
        EntityPortalEvent taken = new EntityPortalEvent(golem, here, nether);

        assertThat(cancels(listener::onPortal, taken)).isTrue();
        assertThat(cancels(listener::onPortal, new EntityPortalEvent(golem, here, there))).isTrue();
        assertThat(cancels(listener::onPortal, new EntityPortalEvent(wild("wild"), here, nether))).isFalse();
        assertThat(taken.getHandlers()).isNotSameAs(EntityTeleportEvent.getHandlerList());
    }

    @Test
    void anAllyRidesNothing() {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");
        Boat boat = other(Boat.class);
        Minecart cart = other(Minecart.class);
        Zombie wild = wild("wild");

        assertThat(cancels(listener::onMount, new EntityMountEvent(zombie, boat))).isTrue();
        assertThat(cancels(listener::onMount, new EntityMountEvent(golem, cart))).isTrue();
        assertThat(cancels(listener::onMount, new EntityMountEvent(zombie, other(Skeleton.class)))).isTrue();
        assertThat(cancels(listener::onMount, new EntityMountEvent(wild, golem))).isTrue();
        assertThat(cancels(listener::onMount, new EntityMountEvent(alex, zombie))).isTrue();
        assertThat(cancels(listener::onMount, new EntityMountEvent(zombie, golem))).isTrue();

        assertThat(cancels(listener::onMount, new EntityMountEvent(wild, boat))).isFalse();
        assertThat(cancels(listener::onMount, new EntityMountEvent(steve, cart))).isFalse();
    }

    @Test
    void anAllyIsNotTeleportedToAnotherWorld() {
        Location here = new Location(rig.world, 0, 64, 0);
        Location nether = new Location(beyond, 0, 64, 0);
        Location there = new Location(rig.world, 300, 64, 0);
        Zombie wild = wild("wild");

        assertThat(cancels(listener::onTeleport, new EntityTeleportEvent(golem, here, nether))).isTrue();

        assertThat(cancels(listener::onTeleport, new EntityTeleportEvent(golem, here, there))).isFalse();
        assertThat(cancels(listener::onTeleport,
            new EntityTeleportEndGatewayEvent(golem, here, there, mock(EndGateway.class)))).isFalse();
        assertThat(cancels(listener::onTeleport, new EntityTeleportEvent(golem, here, null))).isFalse();
        assertThat(cancels(listener::onTeleport, new EntityTeleportEvent(wild, here, nether))).isFalse();
        assertThat(cancels(listener::onTeleport, new EntityTeleportEvent(steve, here, nether))).isFalse();
    }

    @Test
    void anAllyPicksUpNoItem() {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");
        Item sword = other(Item.class);

        assertThat(cancels(listener::onPickup, new EntityPickupItemEvent(zombie, sword, 0))).isTrue();
        assertThat(cancels(listener::onPickup, new EntityPickupItemEvent(wild("wild"), sword, 0))).isFalse();
    }

    @Test
    void aPlayerCannotTameOrLeashAnAlly() {
        Mob wolf = rig.ally(steve, AllyProfile.WOLF, "wolf");
        Wolf wild = other(Wolf.class);
        PlayerInteractAtEntityEvent at = new PlayerInteractAtEntityEvent(steve, wolf, new Vector(0, 1, 0));

        assertThat(cancels(listener::onRightClick, new PlayerInteractEntityEvent(alex, wolf))).isTrue();
        assertThat(cancels(listener::onRightClick, at)).isTrue();
        assertThat(cancels(listener::onRightClick,
            new PlayerInteractAtEntityEvent(alex, golem, new Vector(0, 2, 0), EquipmentSlot.OFF_HAND))).isTrue();
        assertThat(at.getHandlers()).isSameAs(PlayerInteractEntityEvent.getHandlerList());

        assertThat(cancels(listener::onRightClick, new PlayerInteractEntityEvent(steve, wild))).isFalse();
        assertThat(cancels(listener::onRightClick,
            new PlayerInteractAtEntityEvent(steve, wild, new Vector(0, 1, 0)))).isFalse();
        assertThat(cancels(listener::onRightClick, new PlayerInteractEntityEvent(steve, alex))).isFalse();
    }

    /** The death of {@code dead}, which would drop two items and {@code xp} XP. */
    private static EntityDeathEvent death(LivingEntity dead, int xp) {
        List<ItemStack> drops = new ArrayList<>(List.of(mock(ItemStack.class), mock(ItemStack.class)));
        return new EntityDeathEvent(dead, mock(DamageSource.class), drops, xp);
    }

    /**
     * Passes {@code event} to the handlers of the listener as the server does: in the order of their priorities, and
     * a cancelled event not to a handler that ignores cancelled events.
     */
    private void fire(Event event) {
        List<Method> handlers = Arrays.stream(BukkitAllyListener.class.getMethods())
            .filter(method -> method.isAnnotationPresent(EventHandler.class)
                && method.getParameterTypes()[0].isInstance(event))
            .sorted(Comparator.comparing(method -> method.getAnnotation(EventHandler.class).priority())).toList();
        for (Method handler : handlers) {
            if (event instanceof Cancellable cancellable && cancellable.isCancelled()
                && handler.getAnnotation(EventHandler.class).ignoreCancelled()) {
                continue;
            }
            try {
                handler.invoke(listener, event);
            } catch (IllegalAccessException | InvocationTargetException failed) {
                throw new AssertionError(failed);
            }
        }
    }

    /** A game event whose source is {@code source}, which keeps whether it was cancelled. */
    private static GenericGameEvent gameEvent(@Nullable Entity source) {
        GenericGameEvent event = mock(GenericGameEvent.class);
        AtomicBoolean cancelled = new AtomicBoolean();
        when(event.getEntity()).thenReturn(source);
        when(event.isCancelled()).thenAnswer(read -> cancelled.get());
        doAnswer(set -> {
            cancelled.set(set.getArgument(0));
            return null;
        }).when(event).setCancelled(anyBoolean());
        return event;
    }

    /** Whether the listener cancels a game event whose source is {@code source}. */
    private boolean silenced(@Nullable Entity source) {
        GenericGameEvent event = gameEvent(source);
        listener.onGameEvent(event);
        return event.isCancelled();
    }

    /** The server takes {@code entity} out of the world. */
    private void leaves(Entity entity) {
        listener.onRemove(new EntityRemoveFromWorldEvent(entity, rig.world));
    }

    @Test
    void theDropsGoAfterThePluginsThatAddThemAndTheRecordOnceTheDeathStands() throws NoSuchMethodException {
        EventHandler drops = BukkitAllyListener.class.getMethod("onDeath", EntityDeathEvent.class)
            .getAnnotation(EventHandler.class);
        EventHandler outcome = BukkitAllyListener.class.getMethod("onDeathOutcome", EntityDeathEvent.class)
            .getAnnotation(EventHandler.class);
        EventHandler kill = TriggerListener.class.getMethod("onDeath", EntityDeathEvent.class)
            .getAnnotation(EventHandler.class);

        assertThat(drops.priority()).isEqualTo(EventPriority.HIGHEST);
        assertThat(drops.ignoreCancelled()).isFalse();
        assertThat(outcome.priority()).isEqualTo(EventPriority.MONITOR);
        assertThat(outcome.ignoreCancelled()).isTrue();
        assertThat(kill.priority().getSlot()).as("the kill trigger asks about the ally before its record goes")
            .isLessThan(outcome.priority().getSlot());
        for (Map.Entry<String, Class<? extends Event>> guard : Map.<String, Class<? extends Event>>of(
            "onItemDrop", EntityDropItemEvent.class, "onBlockForm", EntityBlockFormEvent.class,
            "onGameEvent", GenericGameEvent.class).entrySet()) {
            EventHandler handler = BukkitAllyListener.class.getMethod(guard.getKey(), guard.getValue())
                .getAnnotation(EventHandler.class);
            assertThat(handler.priority()).as(guard.getKey()).isEqualTo(EventPriority.LOW);
            assertThat(handler.ignoreCancelled()).as(guard.getKey()).isTrue();
        }
    }

    @Test
    void anAllyDropsNothingAndNoXp() {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");
        EntityDeathEvent died = death(zombie, 5);
        EntityDeathEvent wild = death(wild("wild"), 5);

        fire(died);
        fire(wild);

        assertThat(died.getDrops()).isEmpty();
        assertThat(died.getDroppedExp()).isZero();
        assertThat(died.isCancelled()).isFalse();
        assertThat(rig.allies.known(zombie.getUniqueId())).isFalse();
        assertThat(rig.allies.known(golem.getUniqueId())).isTrue();
        assertThat(rig.line("Allies removed")).contains("killed 1,");
        assertThat(wild.getDrops()).hasSize(2);
        assertThat(wild.getDroppedExp()).isEqualTo(5);
    }

    @Test
    void aCancelledDeathKeepsTheRecord() {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");
        EntityDeathEvent revived = death(zombie, 5);
        revived.setCancelled(true);

        fire(revived);

        assertThat(rig.allies.known(zombie.getUniqueId())).isTrue();
        assertThat(rig.allies.size()).isEqualTo(2);
        assertThat(rig.line("Allies removed")).contains("killed 0,");
        assertThat(revived.getDrops()).isEmpty();
        assertThat(revived.getDroppedExp()).isZero();
        assertThat(silenced(zombie)).isFalse();
        assertThat(cancels(listener::onInteract,
            new EntityInteractEvent(zombie, block(Material.STONE_PRESSURE_PLATE)))).isTrue();

        fire(death(zombie, 5));

        assertThat(rig.allies.known(zombie.getUniqueId())).isFalse();
        assertThat(rig.line("Allies removed")).contains("killed 1,");
    }

    @Test
    void aDeathAfterTheRecordWentIsCountedOnce() {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");
        rig.allies.drop(zombie.getUniqueId(), Allies.Removal.LIFETIME);

        fire(death(zombie, 5));

        assertThat(rig.line("Allies removed")).contains("lifetime 1,").contains("killed 0,");
        assertThat(silenced(zombie)).isFalse();
    }

    @Test
    void aWitherGetsNoRoseForAnAlly() {
        Mob wolf = rig.ally(steve, AllyProfile.WOLF, "wolf");
        Wolf wild = other(Wolf.class);
        Block soil = block(Material.AIR);
        BlockState rose = mock(BlockState.class);
        Item dropped = other(Item.class);
        fire(death(wolf, 2));
        fire(death(wild, 2));

        assertThat(cancels(listener::onBlockForm, new EntityBlockFormEvent(wolf, soil, rose))).isTrue();
        assertThat(cancels(listener::onItemDrop, new EntityDropItemEvent(wolf, dropped))).isTrue();
        assertThat(cancels(listener::onBlockForm, new EntityBlockFormEvent(golem, soil, rose))).isTrue();
        assertThat(cancels(listener::onItemDrop, new EntityDropItemEvent(golem, dropped))).isTrue();

        assertThat(cancels(listener::onBlockForm, new EntityBlockFormEvent(wild, soil, rose))).isFalse();
        assertThat(cancels(listener::onItemDrop, new EntityDropItemEvent(wild, dropped))).isFalse();
        assertThat(cancels(listener::onItemDrop, new EntityDropItemEvent(steve, dropped))).isFalse();

        leaves(wolf);
        assertThat(cancels(listener::onBlockForm, new EntityBlockFormEvent(wolf, soil, rose))).isFalse();
        assertThat(cancels(listener::onItemDrop, new EntityDropItemEvent(wolf, dropped))).isFalse();
    }

    @Test
    void aDropAPluginAddsToTheDeathOfAnAllyAfterItWasEmptiedIsCancelled() {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");
        Zombie wild = wild("wild");
        EntityDeathEvent died = death(zombie, 5);
        fire(died);
        fire(death(wild, 5));
        died.getDrops().add(mock(ItemStack.class));

        assertThat(cancels(listener::onItemDrop, new EntityDropItemEvent(zombie, other(Item.class)))).isTrue();
        assertThat(cancels(listener::onItemDrop, new EntityDropItemEvent(wild, other(Item.class)))).isFalse();
    }

    @Test
    void aSculkCatalystGetsNothingForAnAlly() {
        Mob silverfish = rig.ally(steve, AllyProfile.SILVERFISH, "silverfish");
        Mob endermite = rig.ally(steve, AllyProfile.ENDERMITE, "endermite");
        Zombie wild = wild("wild");
        GenericGameEvent early = gameEvent(silverfish);
        listener.onGameEvent(early);
        verify(early, never()).getEntity();
        assertThat(early.isCancelled()).isFalse();

        fire(death(silverfish, 5));
        fire(death(wild, 5));

        assertThat(silenced(silverfish)).isTrue();
        assertThat(silenced(endermite)).isFalse();
        assertThat(silenced(golem)).isFalse();
        assertThat(silenced(wild)).isFalse();
        assertThat(silenced(steve)).isFalse();
        assertThat(silenced(null)).isFalse();

        leaves(wild);
        leaves(endermite);
        assertThat(silenced(silverfish)).isTrue();
        leaves(silverfish);
        assertThat(silenced(silverfish)).isFalse();
        GenericGameEvent late = gameEvent(silverfish);
        listener.onGameEvent(late);
        verify(late, never()).getEntity();
    }

    @Test
    void anAllyThatDiedPressesNoPlateWhereItLies() {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");
        Zombie wild = wild("wild");
        Block plate = block(Material.STONE_PRESSURE_PLATE);
        fire(death(zombie, 5));
        fire(death(wild, 5));

        assertThat(cancels(listener::onInteract, new EntityInteractEvent(zombie, plate))).isTrue();
        assertThat(cancels(listener::onInteract, new EntityInteractEvent(wild, plate))).isFalse();

        leaves(zombie);
        assertThat(cancels(listener::onInteract, new EntityInteractEvent(zombie, plate))).isFalse();
    }

    @Test
    void anAllyTheServerTakesOutOfTheWorldIsForgotten() throws NoSuchMethodException {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");
        EventHandler removed = BukkitAllyListener.class.getMethod("onRemove", EntityRemoveFromWorldEvent.class)
            .getAnnotation(EventHandler.class);

        leaves(wild("wild"));
        leaves(steve);
        assertThat(rig.allies.size()).isEqualTo(2);
        assertThat(rig.line("Allies removed")).endsWith("other 0");

        leaves(zombie);

        assertThat(rig.allies.known(zombie.getUniqueId())).isFalse();
        assertThat(rig.allies.known(golem.getUniqueId())).isTrue();
        assertThat(rig.line("Allies removed")).endsWith("other 1");
        assertThat(removed.priority()).isEqualTo(EventPriority.MONITOR);
        verify(zombie, never()).remove();
    }

    @Test
    void anAllyThatLeavesTheWorldAfterItsEndWasCountedIsNotCountedAgain() {
        Mob zombie = rig.ally(steve, AllyProfile.ZOMBIE, "zombie");
        Mob wolf = rig.ally(steve, AllyProfile.WOLF, "wolf");
        fire(death(zombie, 5));
        rig.allies.drop(wolf.getUniqueId(), Allies.Removal.QUIT);

        leaves(zombie);
        leaves(wolf);
        leaves(wolf);

        assertThat(rig.line("Allies removed")).contains("quit 1,").contains("killed 1,").endsWith("other 0");
        assertThat(silenced(zombie)).isFalse();
    }

    @Test
    void theLastAllyThatDiedIsLetGoOfWhenTheServerTakesItOutOfTheWorld() {
        fire(death(golem, 0));
        assertThat(rig.allies.size()).isZero();
        assertThat(silenced(golem)).isTrue();

        leaves(golem);

        assertThat(silenced(golem)).isFalse();
    }

    @Test
    void anEntityThatLeavesTheWorldWhileThereIsNoAllyIsNotRead() {
        Zombie wild = mock(Zombie.class);
        Zombie later = mock(Zombie.class);
        rig.allies.drop(golem.getUniqueId(), Allies.Removal.LIFETIME);

        leaves(wild);

        verifyNoInteractions(wild);

        rig.ally(steve, AllyProfile.WOLF, "wolf");
        when(later.getUniqueId()).thenReturn(UUID.randomUUID());
        leaves(later);

        verify(later).getUniqueId();
        verifyNoMoreInteractions(later);
    }
}
