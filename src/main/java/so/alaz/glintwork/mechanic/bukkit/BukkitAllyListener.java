package so.alaz.glintwork.mechanic.bukkit;

import com.destroystokyo.paper.event.entity.EntityRemoveFromWorldEvent;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Bee;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.EntityBlockFormEvent;
import org.bukkit.event.entity.EntityChangeBlockEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityDropItemEvent;
import org.bukkit.event.entity.EntityEnterBlockEvent;
import org.bukkit.event.entity.EntityInteractEvent;
import org.bukkit.event.entity.EntityMountEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.entity.EntityPortalEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
import org.bukkit.event.entity.EntityTeleportEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerGameModeChangeEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.world.EntitiesLoadEvent;
import org.bukkit.event.world.GenericGameEvent;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.bukkit.ProtectionProbe;
import so.alaz.glintwork.engine.bukkit.TriggerListener;
import so.alaz.glintwork.mechanic.Allies;
import so.alaz.glintwork.mechanic.AllyGuard;
import so.alaz.glintwork.mechanic.AllyStats;

/**
 * Keeps the allies a summon called on the foes of their owner. A target an ally picks and a hit an ally deals are
 * cancelled unless {@link AllyGuard} allows them, and an ally whose owner left the server is removed. A hit that
 * stands makes the foes {@link AllyGuard#struck} names, and the allies of that owner that have no target, that the
 * thread owns and that are within {@value #REACH} blocks of the entity hit take the foe as their target, when the
 * guard allows it. The server fires no target event for a target set this way.
 *
 * <p>A hit on an ally is cancelled when {@link AllyGuard#spares} has its attacker leave that ally alone, and so is
 * the target an entity picks when it is an ally the entity leaves alone. That keeps the tamed wolves of a player off
 * an ally an arrow of that player struck: the server makes the entity an arrow strikes the last entity its shooter
 * hurt, also when the hit is cancelled, and tamed wolves attack that entity.
 *
 * <p>The attacker of a hit is the living entity that dealt it, or the living shooter of the projectile that dealt it.
 * A shooter that another thread owns or that is gone makes no foe, and of a shooter another thread owns nothing is
 * read but its id and who owns it. The probe of the protection check is no hit. Each handler runs on the thread of
 * its event, which owns the entity that picks a target and the entity hit. The two that cancel return after two
 * lookups when neither entity is an ally, and the one that records foes returns at once while there is no ally.
 *
 * <p>An ally also leaves the world around it as it is. It changes no block, so a silverfish enters no stone and wakes
 * no infested block, a bee grows no crop and a zombie breaks no door. It presses no plate, trips no wire and tramples
 * no farmland and no turtle egg, enters no hive, turns into no other mob, picks up no item, rides nothing and carries
 * nothing, takes no portal and is teleported to no other world, and the right click of a player on it is cancelled.
 * Each of these handlers runs before the plugins that listen at a higher priority and reads no more of an entity
 * that is no ally than its id.
 *
 * <p>An ally that dies leaves nothing behind. Its death loses its drops and its XP, and once the death stands the
 * registry forgets the ally, counted as killed. The server keeps the dead mob in the world for about a second more
 * and still acts for it, so the listener keeps its id until the server takes it out of the world: where it lies it
 * presses no plate and trips no wire, a wither that killed it gets no wither rose, planted or dropped, a drop a
 * plugin added to its death after it was emptied is cancelled, and so are its game events, the one of its death
 * among them, which a sculk catalyst would answer by spreading sculk for the XP of the mob whatever its death
 * dropped.
 *
 * <p>The allies of a player go with that player: when the player leaves the server, dies, changes world or goes into
 * creative or spectator mode, {@link BukkitAllies} removes each of them at its next tick. An ally bee goes at the
 * tick after its sting stood. The registry forgets an ally the server takes out of the world another way, as when
 * its chunk unloads, and a mob that carries the mark of an ally among the entities the server reads from disk is
 * removed.
 */
public final class BukkitAllyListener implements Listener {

    /** How far from the entity hit an ally without a target takes the foe the hit made, in blocks. */
    static final int REACH = 16;

    private final Allies allies;
    private final AllyGuard guard;
    private final AllyStats stats;
    private final Host host;
    private final BukkitAllies server;
    /** The allies whose death stood and that the server has not taken out of the world yet. */
    private final Set<UUID> fallen = ConcurrentHashMap.newKeySet();

    /**
     * @param allies the allies and their owners
     * @param guard decides the targets, the hits and the foes
     * @param stats counts the targets refused and the hits stopped, by allies and on allies
     * @param host tells which entities the calling thread owns
     * @param server removes the allies and the mobs that carry their mark without being one
     */
    public BukkitAllyListener(Allies allies, AllyGuard guard, AllyStats stats, Host host, BukkitAllies server) {
        this.allies = allies;
        this.guard = guard;
        this.stats = stats;
        this.host = host;
        this.server = server;
    }

    /**
     * Cancels a target an ally picked that the guard refuses, and a target that is an ally the guard has the entity
     * that picked it leave alone, which is not counted. An ally that forgets its target is left alone.
     */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        Entity hunter = event.getEntity();
        LivingEntity target = event.getTarget();
        UUID owner = allies.owner(hunter.getUniqueId());
        if (owner != null) {
            if (refused(hunter, owner, target)) {
                event.setCancelled(true);
                stats.refused();
            }
        } else if (target != null && hunter instanceof LivingEntity living && guard.spares(living, target)) {
            event.setCancelled(true);
        }
    }

    /**
     * Cancels a hit an ally dealt that the guard refuses, a hit of an ally on an entity that is not living, and a hit
     * on an ally by an attacker the guard has leave it alone.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (event instanceof ProtectionProbe) {
            return;
        }
        Entity damager = event.getDamager();
        UUID owner = allies.owner(damager.getUniqueId());
        if (owner != null) {
            if (!(event.getEntity() instanceof LivingEntity victim) || refused(damager, owner, victim)) {
                event.setCancelled(true);
                stats.stopped();
            }
        } else if (event.getEntity() instanceof LivingEntity victim && allies.known(victim.getUniqueId())) {
            LivingEntity attacker = source(damager);
            if (attacker != null && guard.spares(attacker, victim)) {
                event.setCancelled(true);
                stats.spared();
            }
        }
    }

    /**
     * Records the foes a hit that stands makes and turns the allies without a target on them, and has an ally bee
     * whose sting stood removed. MONITOR runs after every plugin that may cancel the hit.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHitOutcome(EntityDamageByEntityEvent event) {
        if (event instanceof ProtectionProbe || allies.size() == 0
            || !(event.getEntity() instanceof LivingEntity victim)) {
            return;
        }
        if (event.getDamager() instanceof Bee bee && allies.known(bee.getUniqueId())) {
            server.stung(bee);
        }
        LivingEntity attacker = attacker(event.getDamager());
        if (attacker == null) {
            return;
        }
        List<AllyGuard.Foe> made = guard.struck(attacker, victim);
        if (!made.isEmpty()) {
            Location place = victim.getLocation();
            made.forEach(foe -> turn(foe, place));
        }
    }

    /**
     * Keeps an ally from changing a block: a silverfish enters no stone and wakes no infested block, a bee grows no
     * crop, and farmland stays farmland. The event of a zombie that breaks a door is an event of this kind and has
     * no handler list of its own, so this handler receives it too.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBlockChange(EntityChangeBlockEvent event) {
        if (ally(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    /** Keeps an ally from working the block it touches: a pressure plate, a tripwire, farmland or a turtle egg. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onInteract(EntityInteractEvent event) {
        if (ally(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    /** Keeps an ally out of a block it would enter: a bee that entered a hive would leave it as a wild bee. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onEnterBlock(EntityEnterBlockEvent event) {
        if (ally(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    /** Keeps an ally from turning into another mob: the drowned a zombie turns into under water would be no ally. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onTransform(EntityTransformEvent event) {
        if (ally(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    /** Keeps an ally out of a portal. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPortal(EntityPortalEvent event) {
        if (ally(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    /**
     * Keeps an ally from riding anything and anything from riding an ally. A boat or a minecart picks up a mob it
     * touches, and a vehicle takes its riders with it through a portal.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onMount(EntityMountEvent event) {
        if (ally(event.getEntity()) || ally(event.getMount())) {
            event.setCancelled(true);
        }
    }

    /**
     * Cancels a teleport that would take an ally to another world, as a command, a plugin or a vehicle that goes
     * through a portal asks for. A teleport inside the world of the ally is left alone. The event of a portal has a
     * handler list of its own and does not come here.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onTeleport(EntityTeleportEvent event) {
        Entity entity = event.getEntity();
        Location to = event.getTo();
        if (to != null && ally(entity) && !entity.getWorld().equals(to.getWorld())) {
            event.setCancelled(true);
        }
    }

    /** Keeps an ally from picking up an item. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (ally(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    /**
     * Cancels the right click of a player on an ally, which would leash, name, feed, tame, breed, dress, repair or
     * ride it. The event that carries where the entity was clicked is an event of this kind and has no handler list
     * of its own, so this handler receives it too.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onRightClick(PlayerInteractEntityEvent event) {
        if (ally(event.getRightClicked())) {
            event.setCancelled(true);
        }
    }

    /**
     * Takes the drops and the XP from the death of an ally: its loot and whatever it wore or carried. HIGHEST runs
     * after the plugins that add drops at a lower priority. A death a plugin cancelled is emptied too, so that it
     * drops nothing when a later handler lets it stand.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onDeath(EntityDeathEvent event) {
        if (allies.known(event.getEntity().getUniqueId())) {
            event.getDrops().clear();
            event.setDroppedExp(0);
        }
    }

    /**
     * Forgets an ally whose death stood, counted as killed, and keeps its id for what the server still does for the
     * dead mob. MONITOR runs after every plugin that may cancel the death, and an ally a plugin brought back keeps
     * its record.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeathOutcome(EntityDeathEvent event) {
        UUID id = event.getEntity().getUniqueId();
        if (allies.drop(id, Allies.Removal.KILLED)) {
            fallen.add(id);
        }
    }

    /**
     * Cancels an item the server drops for an ally apart from the drops its death lists: the wither rose of a mob a
     * wither killed where none can be planted, and a drop a plugin added to the death after it was emptied.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onItemDrop(EntityDropItemEvent event) {
        if (ally(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    /** Cancels a block an ally forms, as the wither rose the server plants where a wither killed a mob. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onBlockForm(EntityBlockFormEvent event) {
        if (ally(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    /**
     * Cancels the game events of an ally that died, the one of its death among them, so that no sculk catalyst
     * spreads for it. The server fires this event for every game event, on any thread: the handler returns at once
     * while no ally lies dead and reads nothing of the source but its id.
     */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onGameEvent(GenericGameEvent event) {
        if (fallen.isEmpty()) {
            return;
        }
        Entity source = event.getEntity();
        if (source != null && fallen.contains(source.getUniqueId())) {
            event.setCancelled(true);
        }
    }

    /**
     * Forgets an ally the server takes out of the world, counted as gone another way unless the removal that did it
     * counted it before, and lets go of an ally that died. The server fires this event for every entity that leaves
     * a world: the handler returns at once while there is no ally and none lies dead, and reads nothing of the
     * entity but its id.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onRemove(EntityRemoveFromWorldEvent event) {
        if (allies.size() == 0 && fallen.isEmpty()) {
            return;
        }
        UUID id = event.getEntity().getUniqueId();
        allies.drop(id, Allies.Removal.OTHER);
        fallen.remove(id);
    }

    /** Removes the allies of a player who left the server. Runs on the thread that owns the player. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        server.dismiss(event.getPlayer().getUniqueId(), Allies.Removal.QUIT);
    }

    /**
     * Removes the allies of a player who died. MONITOR runs after every plugin that may cancel the death, and a
     * death that was cancelled removes none.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onOwnerDeath(PlayerDeathEvent event) {
        server.dismiss(event.getEntity().getUniqueId(), Allies.Removal.DEATH);
    }

    /** Removes the allies of a player who went to another world: an ally never leaves the world it was called in. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorldChange(PlayerChangedWorldEvent event) {
        server.dismiss(event.getPlayer().getUniqueId(), Allies.Removal.WORLD);
    }

    /**
     * Removes the allies of a player who goes into creative or spectator mode, once the change stands. A change to
     * survival or adventure mode removes none.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onGameMode(PlayerGameModeChangeEvent event) {
        GameMode mode = event.getNewGameMode();
        if (mode == GameMode.CREATIVE || mode == GameMode.SPECTATOR) {
            server.dismiss(event.getPlayer().getUniqueId(), Allies.Removal.GAME_MODE);
        }
    }

    /**
     * Has the mobs that carry the mark of an ally without being one removed from the entities the server read from
     * disk. An ally is never saved, so such a mob comes from a save of another plugin or of a server that crashed.
     * A mob that was just spawned does not come here.
     */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onLoad(EntitiesLoadEvent event) {
        server.loaded(event.getEntities());
    }

    /**
     * Whether {@code entity} is an ally, or one that died and that the server has not taken out of the world yet.
     * Reads nothing of it but its id.
     */
    private boolean ally(Entity entity) {
        UUID id = entity.getUniqueId();
        return allies.known(id) || fallen.contains(id);
    }

    /**
     * The living entity behind {@code damager}: itself, or its shooter when it is a projectile whose living shooter
     * this thread owns and that is still there. Of a shooter another thread owns, only who owns it is read.
     */
    private @Nullable LivingEntity attacker(Entity damager) {
        if (damager instanceof LivingEntity living) {
            return living;
        }
        return damager instanceof Projectile projectile && projectile.getShooter() instanceof LivingEntity shooter
            && host.owned(shooter) && !TriggerListener.gone(shooter) ? shooter : null;
    }

    /**
     * {@code damager} when it is living, or the living shooter of the projectile it is, whichever thread owns that
     * shooter. Reads nothing of a shooter.
     */
    private static @Nullable LivingEntity source(Entity damager) {
        if (damager instanceof LivingEntity living) {
            return living;
        }
        return damager instanceof Projectile projectile && projectile.getShooter() instanceof LivingEntity shooter
            ? shooter : null;
    }

    /**
     * Gives {@code foe} as a target to each ally of its owner that this thread owns, that has no target and that is
     * within {@link #REACH} blocks of {@code place}. The guard is asked once, and only when there is such an ally.
     */
    private void turn(AllyGuard.Foe foe, Location place) {
        boolean allowed = false;
        for (Allies.Ally ally : allies.of(foe.owner())) {
            if (!(ally.entity() instanceof Mob mob) || !host.owned(mob) || mob.getTarget() != null
                || !near(mob.getLocation(), place)) {
                continue;
            }
            if (!allowed && !guard.target(foe.owner(), foe.entity()).allowed()) {
                return;
            }
            allowed = true;
            mob.setTarget(foe.entity());
        }
    }

    /** Whether {@code at} is in the world of {@code place} and within {@link #REACH} blocks of it. */
    private static boolean near(Location at, Location place) {
        World world = at.getWorld();
        return world != null && world.equals(place.getWorld()) && at.distanceSquared(place) <= REACH * REACH;
    }

    /**
     * Whether the guard keeps {@code ally} off {@code other}. An ally whose owner left the server is removed, and
     * dropped first: the event of the removal would count it under another reason.
     */
    private boolean refused(Entity ally, UUID owner, @Nullable LivingEntity other) {
        AllyGuard.Verdict verdict = guard.target(owner, other);
        if (verdict.refusal() == AllyGuard.Refusal.OWNER_GONE) {
            allies.drop(ally.getUniqueId(), Allies.Removal.OWNER_GONE);
            ally.remove();
        }
        return !verdict.allowed();
    }
}
