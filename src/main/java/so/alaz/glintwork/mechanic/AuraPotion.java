package so.alaz.glintwork.mechanic;

import java.time.Duration;
import java.util.List;
import java.util.Set;
import org.bukkit.entity.LivingEntity;
import so.alaz.glintwork.engine.Activation;
import so.alaz.glintwork.engine.BuiltInEffects;
import so.alaz.glintwork.engine.Host;
import so.alaz.glintwork.engine.Names;
import so.alaz.glintwork.engine.Option;
import so.alaz.glintwork.engine.OptionSchema;
import so.alaz.glintwork.engine.OptionTypes;
import so.alaz.glintwork.engine.Options;
import so.alaz.glintwork.engine.Protection;
import so.alaz.glintwork.engine.Scaled;

/**
 * The effect {@value #ID}: an {@link Aura} that gives harmful potion effects for a time. An entity has what it gives
 * when it has each listed effect at the level given or higher with at least the duration left, or never takes it, as
 * the undead never take poison; it is given only the effects it does not have, and counts as changed when the server
 * took at least one of them.
 */
public final class AuraPotion extends Aura {

    /** The id definition files use. */
    public static final String ID = "aura_potion";

    /** The effects an aura never gives: helpful ones, instant ones, and the omens, which start raids and trials. */
    private static final Set<String> NEVER = Set.of("instant_damage", "instant_health", "bad_omen", "raid_omen",
        "trial_omen");
    private static final Option<Scaled> LEVEL = Option.optional("level", OptionTypes.scaled(1, 256),
        new Scaled(1, 1, 1, 256), "The level of the effects. Without it they have the level of the enchantment.");
    private static final Option<Duration> DURATION = Option.required("duration",
        OptionTypes.duration(BuiltInEffects.LONGEST_POTION), "How long the effects last.");
    private static final Option<Duration> DURATION_STEP = Option.optional("duration-per-level",
        OptionTypes.duration(BuiltInEffects.LONGEST_POTION), Duration.ZERO,
        "What each level above the first adds to the duration.");

    private final Option<List<String>> potions;
    private final Host host;
    private final Protection protection;

    private AuraPotion(Option<List<String>> potions, AuraEffects.Context context) {
        super(ID, "Gives the entities near the wearer that foes reaches harmful potion effects for a time: by default"
            + " the players in clear sight of the wearer who are not friends. Non-player characters, players with "
            + BYPASS + " and those that already have as much of the effects are left alone, and protection plugins"
            + " decide for every other one. When it reaches no one, the cooldown is given back.",
            OptionSchema.of(potions, LEVEL, DURATION, DURATION_STEP, RADIUS, FOES), context);
        this.potions = potions;
        this.host = context.host();
        this.protection = context.protection();
    }

    /**
     * The effect, with the potion effects of {@code names} that the host of {@code context} does not count as
     * beneficial, other than instant ones and the omens, for its option {@code potions}.
     */
    static AuraPotion create(Names names, AuraEffects.Context context) {
        Host host = context.host();
        return new AuraPotion(Option.required("potions", OptionTypes.choices("a harmful potion effect",
            () -> names.potions().get().stream().filter(type -> !NEVER.contains(type) && !host.beneficial(type))
                .toList()), "The harmful potion effects, such as slowness. Instant damage and the omens are not ones."),
            context);
    }

    @Override
    Gift gift(Activation activation, Options options) {
        List<String> listed = options.get(potions);
        int amplifier = (int) Math.round(options.get(LEVEL).at(activation.level())) - 1;
        int ticks = BuiltInEffects.ticks(options.get(DURATION), options.get(DURATION_STEP), activation.level(),
            BuiltInEffects.LONGEST_POTION);
        return new Gift() {
            @Override
            public boolean has(LivingEntity target) {
                return missing(target).isEmpty();
            }

            @Override
            public Protection.Decision give(LivingEntity actor, LivingEntity foe) {
                Protection.Decision decision = protection.aura(actor, foe);
                if (!decision.allowed()) {
                    return decision;
                }
                boolean took = false;
                for (String type : missing(foe)) {
                    took |= host.potion(foe, type, amplifier, ticks);
                }
                return took ? decision : Protection.Decision.noEffect(Protection.Action.APPLY_EFFECT,
                    "the server or a plugin refused it");
            }

            /** The listed effects {@code target} takes and has less of, at the level given or higher. */
            private List<String> missing(LivingEntity target) {
                return listed.stream().filter(type -> !host.ignores(target, type)
                    && host.potionLeft(target, type, amplifier) < ticks).toList();
            }
        };
    }

    @Override
    String covered(String who) {
        return who + " already had as much of what " + ID + " gives, or cannot take it.";
    }
}
