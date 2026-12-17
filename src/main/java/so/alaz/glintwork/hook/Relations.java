package so.alaz.glintwork.hook;

import org.bukkit.entity.LivingEntity;

/** How two entities stand to each other, as a team, party or claim plugin sees it. */
@FunctionalInterface
public interface Relations {

    /** Every pair is neutral. */
    Relations NEUTRAL = (actor, target) -> Relation.NEUTRAL;

    /** How one entity stands to another. Only {@link #FRIENDLY} stops an effect. */
    enum Relation {
        /** On the same side: an effect on the other stops. */
        FRIENDLY,
        /** Neither friend nor foe. */
        NEUTRAL,
        /** Enemies. */
        HOSTILE
    }

    /** How {@code actor} stands to {@code target}. Runs on the thread that owns both. */
    Relation between(LivingEntity actor, LivingEntity target);
}
