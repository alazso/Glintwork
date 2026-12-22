package so.alaz.glintwork.mechanic.bukkit;

import java.util.List;
import java.util.UUID;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Mob;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityTargetLivingEntityEvent;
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
 * <p>The attacker of a hit is the living entity that dealt it, or the living shooter of the projectile that dealt it
 * when the thread owns that shooter and it is still there; a hit with another shooter makes no foe. The probe of the
 * protection check is no hit. Each handler runs on the thread of its event, which owns the ally that picks a target
 * and the entity hit. The two that cancel return after one lookup for an entity that is no ally, and the one that
 * records foes returns at once while there is no ally.
 */
public final class BukkitAllyListener implements Listener {

    /** How far from the entity hit an ally without a target takes the foe the hit made, in blocks. */
    static final int REACH = 16;

    private final Allies allies;
    private final AllyGuard guard;
    private final AllyStats stats;
    private final Host host;

    /**
     * @param allies the allies and their owners
     * @param guard decides the targets, the hits and the foes
     * @param stats counts the targets refused and the hits stopped
     * @param host tells which entities the calling thread owns
     */
    public BukkitAllyListener(Allies allies, AllyGuard guard, AllyStats stats, Host host) {
        this.allies = allies;
        this.guard = guard;
        this.stats = stats;
        this.host = host;
    }

    /** Cancels a target an ally picked that the guard refuses. An ally that forgets its target is left alone. */
    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onTarget(EntityTargetLivingEntityEvent event) {
        Entity ally = event.getEntity();
        UUID owner = allies.owner(ally.getUniqueId());
        if (owner != null && refused(ally, owner, event.getTarget())) {
            event.setCancelled(true);
            stats.refused();
        }
    }

    /** Cancels a hit an ally dealt that the guard refuses, and a hit of an ally on an entity that is not living. */
    @EventHandler(priority = EventPriority.LOW, ignoreCancelled = true)
    public void onHit(EntityDamageByEntityEvent event) {
        if (event instanceof ProtectionProbe) {
            return;
        }
        Entity ally = event.getDamager();
        UUID owner = allies.owner(ally.getUniqueId());
        if (owner != null && (!(event.getEntity() instanceof LivingEntity victim) || refused(ally, owner, victim))) {
            event.setCancelled(true);
            stats.stopped();
        }
    }

    /**
     * Records the foes a hit that stands makes and turns the allies without a target on them. MONITOR runs after
     * every plugin that may cancel the hit.
     */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onHitOutcome(EntityDamageByEntityEvent event) {
        if (event instanceof ProtectionProbe || allies.size() == 0
            || !(event.getEntity() instanceof LivingEntity victim)) {
            return;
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
