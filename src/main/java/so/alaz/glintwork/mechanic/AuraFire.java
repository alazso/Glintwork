package so.alaz.glintwork.mechanic;

import java.time.Duration;
import org.bukkit.entity.LivingEntity;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInEffects;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Protection;

/**
 * The effect {@value #ID}: an {@link Aura} that sets on fire, through {@link Protection#burn}, which fires the
 * server's fire event. Each entity burns for the duration times its burning time, which Fire Protection lowers, as
 * any fire the server sets. An entity has what it gives when it has Fire Resistance, would burn for no time, or
 * already burns at least as long. Entity fire never spreads to blocks.
 */
public final class AuraFire extends Aura {

    /** The id definition files use. */
    public static final String ID = "aura_fire";

    private static final Option<Duration> DURATION = Option.required("duration",
        OptionTypes.duration(BuiltInEffects.LONGEST_FIRE),
        "How long the fire lasts, before the burning time of each entity, which Fire Protection lowers, applies.");
    private static final Option<Duration> DURATION_STEP = Option.optional("duration-per-level",
        OptionTypes.duration(BuiltInEffects.LONGEST_FIRE), Duration.ZERO,
        "What each level above the first adds to the duration.");

    private final Host host;
    private final Protection protection;

    /** @param context what auras work with */
    AuraFire(AuraEffects.Context context) {
        super(ID, "Sets the entities near the wearer that foes reaches on fire for a time, through the server's fire"
            + " event: by default the players in clear sight of the wearer who are not friends. Non-player"
            + " characters, players with " + BYPASS + ", those with Fire Resistance, those in water, rain or powder"
            + " snow, which put fire out, and those that already burn as long are left alone, and protection plugins"
            + " decide for every other one. Sets no block on fire. When it reaches no one, the cooldown is given back.",
            OptionSchema.of(DURATION, DURATION_STEP, RADIUS, FOES), context);
        this.host = context.host();
        this.protection = context.protection();
    }

    @Override
    Gift gift(Activation activation, Options options) {
        int ticks = BuiltInEffects.ticks(options.get(DURATION), options.get(DURATION_STEP), activation.level(),
            BuiltInEffects.LONGEST_FIRE);
        return new Gift() {
            @Override
            public boolean has(LivingEntity target) {
                int burn = host.burnTicks(target, ticks);
                return burn <= 0 || host.fireResistant(target) || host.wet(target)
                    || host.fireTicks(target) >= burn;
            }

            @Override
            public Protection.Decision give(LivingEntity actor, LivingEntity foe) {
                return protection.burn(actor, foe, host.burnTicks(foe, ticks));
            }
        };
    }

    @Override
    String covered(String who) {
        return who + " had Fire Resistance, enough Fire Protection to burn for no time, stood in water, rain or powder"
            + " snow, or already burned as long.";
    }
}
