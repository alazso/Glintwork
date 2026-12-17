package so.alaz.glintwork.hook.bukkit;

import java.util.ArrayDeque;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.engine.bukkit.ProtectionProbe;
import so.alaz.glintwork.hook.ProtectionServer;

/**
 * Captures the event of each damage the protection check deals, on the thread that deals it. A watch is armed
 * before the damage and disarmed after it; the event it captured at the lowest priority is read then, so a cancel
 * by any later listener counts. Watches nest, one for each damage in progress on the thread, and only the newest one
 * captures.
 */
public final class DamageWatch implements Listener {

    private static final class Watch {

        private final LivingEntity target;
        private final LivingEntity actor;
        private @Nullable EntityDamageByEntityEvent seen;

        private Watch(LivingEntity target, LivingEntity actor) {
            this.target = target;
            this.actor = actor;
        }
    }

    private final ThreadLocal<ArrayDeque<Watch>> watches = ThreadLocal.withInitial(ArrayDeque::new);

    /** Watches for the damage {@code actor} is about to deal to {@code target} on the calling thread. */
    void arm(LivingEntity target, LivingEntity actor) {
        watches.get().push(new Watch(target, actor));
    }

    /** Stops the newest watch of the calling thread and says what became of its damage. */
    ProtectionServer.Dealt disarm() {
        EntityDamageByEntityEvent seen = watches.get().pop().seen;
        if (seen == null) {
            return ProtectionServer.Dealt.REFUSED;
        }
        return seen.isCancelled() ? ProtectionServer.Dealt.CANCELLED : ProtectionServer.Dealt.DEALT;
    }

    /** Captures the first damage of the watched actor on the watched target. Cancelled events are read too. */
    @EventHandler(priority = EventPriority.LOWEST)
    public void onDamage(EntityDamageByEntityEvent event) {
        if (event instanceof ProtectionProbe) {
            return;
        }
        Watch watch = watches.get().peek();
        if (watch != null && watch.seen == null && event.getEntity().equals(watch.target)
            && event.getDamager().equals(watch.actor)) {
            watch.seen = event;
        }
    }
}
