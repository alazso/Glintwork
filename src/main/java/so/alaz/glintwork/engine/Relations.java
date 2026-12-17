package so.alaz.glintwork.engine;

import org.bukkit.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

/**
 * How one entity stands to another, as scoreboard teams and relation hooks see it. Every method that reads an entity
 * runs on the thread that owns it; none throws.
 */
@FunctionalInterface
public interface Relations {

    /** The reason no one has a friend when no source is on. */
    String NO_SOURCE = "no relation source is on";

    /** No source: every pair is neutral and no one has a friend. */
    Relations NONE = new Relations() {
        @Override
        public Relation between(LivingEntity actor, LivingEntity other) {
            return Relation.NEUTRAL;
        }

        @Override
        public String friendless(LivingEntity actor) {
            return NO_SOURCE;
        }
    };

    /** How one entity stands to another. */
    enum Relation {
        /** On the same side: a harmful effect spares the other, and an ally effect reaches it. */
        FRIENDLY,
        /** Neither friend nor foe. */
        NEUTRAL,
        /** On opposing sides. */
        HOSTILE,
        /** A source failed and no source said friendly: a harmful effect stops, and no ally effect reaches it. */
        UNKNOWN
    }

    /** How {@code actor} stands to {@code other}. An entity is never its own friend. */
    Relation between(LivingEntity actor, LivingEntity other);

    /**
     * Why {@code actor} can have no friend at all right now, as a clause that fits after a colon, or {@code null}
     * when it may have one.
     */
    default @Nullable String friendless(LivingEntity actor) {
        return null;
    }
}
