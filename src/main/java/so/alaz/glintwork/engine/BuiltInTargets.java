package so.alaz.glintwork.engine;

import org.bukkit.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

/** The target types that ship with the plugin, and how an effect or condition names one. */
public final class BuiltInTargets {

    private BuiltInTargets() {
    }

    /** Registers {@code self}, {@code victim} and {@code attacker}. */
    public static void register(TypeRegistry<Target> targets) {
        targets.register(Types.target("self", "The entity that wears, holds or shot the enchanted item.",
            Activation::actor));
        targets.register(Types.target("victim", "The entity that was hit, shot or killed.",
            activation -> activation.get(Keys.VICTIM).orElse(null),
            activation -> activation.get(Keys.VICTIM_TYPE).orElse(null)));
        targets.register(Types.target("attacker", "The entity that damaged the wearer.",
            activation -> activation.get(Keys.ATTACKER).orElse(null),
            activation -> activation.get(Keys.ATTACKER_TYPE).orElse(null)));
    }

    /** The {@code target} option of an effect or condition, which is {@code fallback} when a file leaves it out. */
    public static Option<String> option(TypeRegistry<Target> targets, String fallback) {
        return Option.optional("target", OptionTypes.choice("a target", targets::ids), fallback,
            "Who it acts on. Without it, " + fallback + ".");
    }

    /**
     * The entity {@code option} names for {@code activation}, or {@code null} with a note on the activation when
     * the trigger has none of that kind or the calling thread does not own it.
     *
     * @param host answers whether the calling thread owns the entity
     */
    public static @Nullable LivingEntity resolve(Host host, TypeRegistry<Target> targets, Option<String> option,
                                                 Activation activation, Options options) {
        String id = options.get(option);
        LivingEntity entity = targets.find(id).map(target -> target.resolve(activation)).orElse(null);
        if (entity == null) {
            activation.note("The trigger " + activation.trigger() + " has no " + id + ", so nothing happened to it.");
            return null;
        }
        if (!host.owned(entity)) {
            activation.note("The " + id + " is in a part of the world another thread runs, so nothing happened to"
                + " it.");
            return null;
        }
        return entity;
    }
}
