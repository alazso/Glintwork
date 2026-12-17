package so.alaz.glintwork.engine.bukkit;

import com.google.common.base.Functions;
import java.util.EnumMap;
import java.util.Map;
import org.bukkit.damage.DamageSource;
import org.bukkit.entity.LivingEntity;
import org.bukkit.event.entity.EntityDamageByEntityEvent;

/**
 * A damage of 0 that Glintwork fires to ask protection plugins whether one entity may affect another. It is never
 * applied, and Glintwork's own listeners ignore it. It shares the handler list of {@code EntityDamageEvent}, so
 * every damage listener receives it.
 */
public final class ProtectionProbe extends EntityDamageByEntityEvent {

    /**
     * @param actor the entity that would affect the target, as the damager
     * @param target the entity that would be affected
     * @param source a damage source whose causing and direct entity are both {@code actor}
     */
    @SuppressWarnings({"deprecation", "UnstableApiUsage"})
    public ProtectionProbe(LivingEntity actor, LivingEntity target, DamageSource source) {
        super(actor, target, DamageCause.MAGIC, source, base(0.0), base(Functions.constant(-0.0)), false);
    }

    /** A map that holds {@code value} for the base modifier alone, which is what the event requires. */
    @SuppressWarnings("deprecation")
    private static <V> Map<DamageModifier, V> base(V value) {
        Map<DamageModifier, V> map = new EnumMap<>(DamageModifier.class);
        map.put(DamageModifier.BASE, value);
        return map;
    }
}
