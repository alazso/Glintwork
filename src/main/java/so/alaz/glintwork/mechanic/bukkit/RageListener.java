package so.alaz.glintwork.mechanic.bukkit;

import org.bukkit.entity.Entity;
import org.bukkit.entity.LightningStrike;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.jetbrains.annotations.Nullable;
import so.alaz.glintwork.engine.bukkit.ProtectionProbe;
import so.alaz.glintwork.mechanic.RageStore;
import so.alaz.glintwork.mechanic.RageView;

/**
 * Ends the rage of a holder when damage that took its health or absorption ends it, as the {@code reset} of the rage
 * says, when the holder dies and when a player changes world. It hears only what stands: a cancelled damage or death
 * ends nothing. Damage an entity deals counts as dealt by another entity unless the holder caused it, so the holder's
 * own arrow, ender pearl, TNT, potion or Channeling lightning does not, while fall, fire and poison are dealt by no
 * entity. Each handler runs on the thread that owns the holder.
 */
public final class RageListener implements Listener {

    private final RageStore rages;
    private final RageView view;

    /**
     * @param rages keeps the rage of each holder
     * @param view hides the rage of a holder that ended, and shows that damage ended it
     */
    public RageListener(RageStore rages, RageView view) {
        this.rages = rages;
        this.view = view;
    }

    /** Ends the rage of the entity damaged when the damage took health or absorption and its rage ends on it. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event instanceof ProtectionProbe || !(event.getEntity() instanceof LivingEntity holder)
            || !rages.holds(holder.getUniqueId()) || !BukkitHarm.harmed(event)) {
            return;
        }
        boolean byEntity = event instanceof EntityDamageByEntityEvent by && !holder.equals(cause(by));
        RageStore.Stack ended = rages.hurt(holder.getUniqueId(), byEntity);
        if (ended != null) {
            view.lost(holder, ended.display());
        }
    }

    /**
     * The entity that caused {@code event}: the causing entity of its source or, when the source names none, the
     * shooter of the projectile or the entity that caused the lightning strike that dealt it.
     */
    private static @Nullable Entity cause(EntityDamageByEntityEvent event) {
        Entity causing = event.getDamageSource().getCausingEntity();
        if (causing != null) {
            return causing;
        }
        Entity damager = event.getDamager();
        if (damager instanceof Projectile projectile) {
            return projectile.getShooter() instanceof Entity shooter ? shooter : null;
        }
        return damager instanceof LightningStrike strike ? strike.getCausingEntity() : null;
    }

    /** Ends the rage of an entity that died. */
    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onDeath(EntityDeathEvent event) {
        end(event.getEntity());
    }

    /** Ends the rage of a player who changed world. */
    @EventHandler(priority = EventPriority.MONITOR)
    public void onWorld(PlayerChangedWorldEvent event) {
        end(event.getPlayer());
    }

    private void end(LivingEntity holder) {
        rages.end(holder.getUniqueId());
        view.ended(holder);
    }
}
