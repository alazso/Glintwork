package so.alaz.glintwork.mechanic.bukkit;

import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.Arrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.SpectralArrow;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.Vector;
import so.alaz.glintwork.engine.bukkit.Extras;
import so.alaz.glintwork.engine.bukkit.TriggerListener;
import so.alaz.glintwork.mechanic.VolleyServer;

/**
 * The volleys of {@code multi_arrow} on a Paper or Folia server. Every method runs on the thread that owns the
 * shooter, where the extra arrows spawn.
 */
public final class BukkitVolleyServer implements VolleyServer {

    @Override
    public boolean gone(LivingEntity shooter) {
        return TriggerListener.gone(shooter);
    }

    @Override
    public Vector facing(LivingEntity shooter) {
        double yaw = Math.toRadians(shooter.getLocation().getYaw());
        return new Vector(-Math.sin(yaw), 0, Math.cos(yaw));
    }

    @Override
    public Weapon weapon(AbstractArrow arrow) {
        ItemStack weapon = arrow.getWeapon();
        return weapon == null ? Weapon.PLAIN : new Weapon(weapon.containsEnchantment(Enchantment.MULTISHOT),
            weapon.containsEnchantment(Enchantment.FLAME));
    }

    /**
     * {@inheritDoc} The pickup rule is set after the server set the owner, which resets it. The weapon decides
     * whether the extra arrow counts as shot from a crossbow, and the server reads Power and Punch from it at the hit.
     * The launch event of the extra arrow fires as it is added, after every value is set.
     */
    @Override
    public boolean launch(LivingEntity shooter, AbstractArrow arrow, Vector velocity, int fireTicks) {
        Class<? extends AbstractArrow> kind = arrow instanceof SpectralArrow ? SpectralArrow.class : Arrow.class;
        ItemStack weapon = arrow.getWeapon();
        AbstractArrow extra = shooter.launchProjectile(kind, velocity, made -> {
            made.setPickupStatus(AbstractArrow.PickupStatus.DISALLOWED);
            if (weapon != null) {
                made.setWeapon(weapon);
            }
            made.setItemStack(arrow.getItemStack());
            made.setCritical(arrow.isCritical());
            made.setDamage(arrow.getDamage());
            made.setPierceLevel(arrow.getPierceLevel());
            if (fireTicks > 0) {
                made.setFireTicks(fireTicks);
            }
            Extras.follow(arrow, made);
        });
        // isDead is true for a projectile whose launch event a plugin cancelled, which the server removed at once.
        return !extra.isDead();
    }
}
