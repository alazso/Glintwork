package so.alaz.glintwork.mechanic;

import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.util.Vector;

/**
 * What {@code multi_arrow} reads of a shot and how it launches the extra arrows. Every method runs on the thread that
 * owns the shooter and the arrow.
 */
public interface VolleyServer {

    /**
     * What the weapon of an arrow carries that changes its extra arrows.
     *
     * @param multishot whether the weapon has Multishot, whose side arrows the extra arrows leave room for
     * @param flame whether the weapon has Flame, which sets the extra arrows on fire
     */
    record Weapon(boolean multishot, boolean flame) {

        /** A weapon with neither, or an arrow with no weapon. */
        public static final Weapon PLAIN = new Weapon(false, false);
    }

    /** Whether {@code shooter} left the server, died or was removed. */
    boolean gone(LivingEntity shooter);

    /** The direction {@code shooter} faces, level with the ground. */
    Vector facing(LivingEntity shooter);

    /** What the weapon that shot {@code arrow} carries, {@link Weapon#PLAIN} when the arrow names none. */
    Weapon weapon(AbstractArrow arrow);

    /**
     * Launches one extra arrow from {@code shooter} beside {@code arrow}, of its kind (a spectral arrow for a spectral
     * arrow, a plain arrow otherwise), with {@code velocity}. The extra arrow cannot be picked up and takes from
     * {@code arrow} its weapon, its item with any potion, whether it is critical, its damage, its pierce level and the
     * shot record, marked as an extra arrow an enchantment made. It burns for {@code fireTicks} when that is above 0.
     * Takes no arrow from the shooter.
     *
     * @return whether the extra arrow was launched; {@code false} when a plugin cancelled its launch
     */
    boolean launch(LivingEntity shooter, AbstractArrow arrow, Vector velocity, int fireTicks);
}
