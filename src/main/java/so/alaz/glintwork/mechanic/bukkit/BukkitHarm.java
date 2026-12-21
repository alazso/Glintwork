package so.alaz.glintwork.mechanic.bukkit;

import org.bukkit.event.Event;
import org.bukkit.event.entity.EntityDamageEvent;

/** Reads whether damage hurt the entity it struck. */
public final class BukkitHarm {

    private BukkitHarm() {
    }

    /** Whether {@code event} took health or absorption from the entity it struck; true for an event of no damage. */
    public static boolean harmed(Event event) {
        return !(event instanceof EntityDamageEvent damage) || harmed(damage);
    }

    /**
     * Whether {@code event} takes health or absorption: its final damage, with what absorption takes added back, is
     * above zero. A hit a shield blocks or full resistance stops takes neither.
     */
    @SuppressWarnings("deprecation")
    public static boolean harmed(EntityDamageEvent event) {
        // The ABSORPTION modifier is negative: it is what absorption takes from the final damage.
        double absorbed = event.isApplicable(EntityDamageEvent.DamageModifier.ABSORPTION)
            ? -event.getDamage(EntityDamageEvent.DamageModifier.ABSORPTION) : 0;
        return event.getFinalDamage() + absorbed > 0;
    }
}
