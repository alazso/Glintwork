package so.alaz.glintwork.engine.bukkit;

import java.util.List;
import org.bukkit.entity.Projectile;
import org.bukkit.inventory.EquipmentSlot;
import so.alaz.glintwork.engine.Shot;
import so.alaz.glintwork.item.StoredEnchant;

/** Reaches the shot record of a projectile, for tests of other packages. */
public final class TestShots {

    private TestShots() {
    }

    /** Writes the record of {@code projectile} as its launch does. */
    public static void write(Projectile projectile, List<StoredEnchant> enchants, Shot shot, EquipmentSlot hand) {
        ShotData.write(projectile, enchants, shot, hand);
    }

    /** Whether the record of {@code projectile} marks it as an extra arrow an enchantment made. */
    public static boolean made(Projectile projectile) {
        return ShotData.made(projectile);
    }
}
