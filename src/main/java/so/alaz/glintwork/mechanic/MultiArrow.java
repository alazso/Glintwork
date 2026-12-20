package so.alaz.glintwork.mechanic;

import java.util.Set;
import org.bukkit.entity.AbstractArrow;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Projectile;
import org.bukkit.entity.Trident;
import org.bukkit.util.Vector;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInTriggers;
import so.alaz.glintwork.engine.Effect;
import so.alaz.glintwork.engine.Keys;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.Scaled;

/**
 * The effect {@value #ID}: extra arrows beside the arrow of a shot, fanned out about the axis up from its flight, at
 * its speed. It acts only under {@code projectile_launch}, never on a launch an enchantment caused, and only for an
 * arrow or a spectral arrow. On a weapon with Multishot the fan starts beyond its side arrows. The extra arrows take
 * nothing from the budget of the activation and no arrow from the shooter; {@code arrows} caps them at
 * {@value #MOST}.
 */
public final class MultiArrow implements Effect {

    /** The id definition files use. */
    public static final String ID = "multi_arrow";
    /** The most extra arrows one run shoots. */
    static final int MOST = 16;
    /** The fire ticks Flame gives an arrow after its launch, 100 seconds. */
    static final int FLAME_TICKS = 2000;

    private static final Option<Scaled> ARROWS = Option.optional("arrows", OptionTypes.scaled(1, MOST),
        new Scaled(1, 1, 1, MOST), "How many extra arrows follow the arrow.");
    private static final Option<Double> SPREAD = Option.optional("spread", OptionTypes.decimal(0, 45), 10.0,
        "The angle in degrees between neighbouring arrows. When the weapon has Multishot, the fan starts beyond its"
            + " side arrows.");
    private static final OptionSchema SCHEMA = OptionSchema.of(ARROWS, SPREAD);

    private final VolleyServer volleys;
    private final ProjectileStats stats;

    /**
     * @param volleys reads the shot and launches the extra arrows
     * @param stats counts each run and the extra arrows it asked for
     */
    MultiArrow(VolleyServer volleys, ProjectileStats stats) {
        this.volleys = volleys;
        this.stats = stats;
    }

    @Override
    public String id() {
        return ID;
    }

    @Override
    public String description() {
        return "Shoots extra arrows beside the arrow, fanned out, at its speed. They carry its enchantments, take no"
            + " arrows, cannot be picked up, strike only foes and change no block. Only arrows, not tridents.";
    }

    @Override
    public OptionSchema options() {
        return SCHEMA;
    }

    @Override
    public Set<String> triggers() {
        return Set.of(BuiltInTriggers.PROJECTILE_LAUNCH);
    }

    @Override
    public boolean onGenerated() {
        return false;
    }

    @Override
    public void apply(Activation activation, Options options) {
        Projectile projectile = activation.get(Keys.PROJECTILE).orElse(null);
        if (projectile instanceof Trident) {
            stats.extraOnTrident();
            activation.note("Extra arrows follow only arrows, and the projectile is a trident.");
            return;
        }
        if (!(projectile instanceof AbstractArrow arrow)) {
            return;
        }
        LivingEntity shooter = activation.actor();
        if (volleys.gone(shooter)) {
            activation.note("The shooter is gone, so no extra arrow was shot.");
            return;
        }
        int count = (int) Math.round(options.get(ARROWS).at(activation.level()));
        VolleyServer.Weapon weapon = volleys.weapon(arrow);
        Vector velocity = arrow.getVelocity();
        Vector up = Fan.up(velocity, volleys.facing(shooter));
        int fire = weapon.flame() ? Math.max(arrow.getFireTicks(), FLAME_TICKS) : arrow.getFireTicks();
        int cancelled = 0;
        for (double angle : Fan.angles(count, options.get(SPREAD), weapon.multishot() ? Fan.MULTISHOT : 0)) {
            if (!volleys.launch(shooter, arrow, Fan.turn(velocity, up, angle), fire)) {
                cancelled++;
            }
        }
        stats.extras(count, cancelled);
        if (cancelled > 0) {
            activation.note(count == 1 ? "A plugin cancelled the launch of the extra arrow."
                : "A plugin cancelled the launch of " + cancelled + " of the " + count + " extra arrows.");
        }
    }
}
