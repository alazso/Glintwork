package so.alaz.glintwork.engine.bukkit;

import java.util.UUID;
import org.bukkit.inventory.EquipmentSlot;
import org.jspecify.annotations.Nullable;

/**
 * Groups the projectiles one shooter launches with one hand in one tick into one shot, led by the first of them. The
 * server shoots every projectile of a volley, such as the three arrows of Multishot, in one call on one thread, the
 * aimed one first, so one instance serves one thread and remembers only the last projectile it saw.
 */
final class Volleys {

    private @Nullable UUID shooter;
    private int tick;
    private @Nullable EquipmentSlot hand;
    private @Nullable UUID shot;

    /**
     * The shot {@code projectile} belongs to: the shot of the projectile before it when that one came from the same
     * shooter, tick and hand, and a new shot led by {@code projectile} otherwise.
     *
     * @param tick the age of the shooter in ticks at the launch
     */
    Grouped next(UUID shooter, int tick, EquipmentSlot hand, UUID projectile) {
        UUID current = shot;
        if (current != null && shooter.equals(this.shooter) && tick == this.tick && hand == this.hand) {
            return new Grouped(current, true);
        }
        this.shooter = shooter;
        this.tick = tick;
        this.hand = hand;
        this.shot = projectile;
        return new Grouped(projectile, false);
    }

    /**
     * Where a projectile stands in its shot.
     *
     * @param shot the id of the shot: the id of the projectile it began with
     * @param extra whether an earlier projectile of the shot leads it
     */
    record Grouped(UUID shot, boolean extra) {
    }
}
