package so.alaz.glintwork.engine;

import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import so.alaz.glintwork.definition.TriggerBinding;

/**
 * Decides whether an attempt under a projectile trigger may go on, from the {@code per} option of its binding and the
 * turns its projectile took. The pipeline asks after the conditions held and before the cooldown and the chance roll.
 */
final class Turns {

    /** The claim of an attempt that takes no turn. */
    static final Free FREE = new Free();

    /** What an attempt claimed. */
    sealed interface Claim permits Free, Taken, Refused {
    }

    /** The attempt takes no turn and may go on. */
    record Free() implements Claim {
    }

    /**
     * The attempt took a turn and may go on.
     *
     * @param store the turns of the projectile
     * @param turn the turn it took
     * @param per the option that asked for the turn, {@link Per#PROJECTILE} or {@link Per#SHOT}
     */
    record Taken(ProjectileTurns store, String turn, Per per) implements Claim {

        /** Checks that every component is set. */
        Taken {
            Objects.requireNonNull(store, "store");
            Objects.requireNonNull(turn, "turn");
            Objects.requireNonNull(per, "per");
        }

        /** The note of an activation whose turn was given back. */
        String note() {
            return per == Per.SHOT ? "The turn of the shot was given back."
                : "The turn of the projectile was given back.";
        }
    }

    /**
     * The attempt may not go on.
     *
     * @param detail why, for the explain command
     */
    record Refused(String detail) implements Claim {
    }

    /** How often the projectiles of one shot may start an enchantment, as the {@code per} option of a binding says. */
    enum Per {
        /** Every hit. */
        HIT,
        /** Once for each projectile. */
        PROJECTILE,
        /** Once, and only for the projectile the shot began with. */
        SHOT;

        /** The value as a definition file writes it. */
        String id() {
            return name().toLowerCase(Locale.ROOT);
        }

        /** The {@code per} of {@code binding}: its value under a projectile trigger, and {@link #HIT} otherwise. */
        static Per of(TriggerBinding binding) {
            Option<String> option = switch (binding.trigger()) {
                case BuiltInTriggers.PROJECTILE_LAUNCH -> BuiltInTriggers.PER_LAUNCH;
                case BuiltInTriggers.PROJECTILE_HIT -> BuiltInTriggers.PER_HIT;
                case BuiltInTriggers.PROJECTILE_FRIEND -> BuiltInTriggers.PER_FRIEND;
                default -> null;
            };
            return option == null ? HIT : valueOf(binding.options().get(option).toUpperCase(Locale.ROOT));
        }
    }

    private Turns() {
    }

    /**
     * The claim of an attempt of {@code binding}. An attempt with no shot or no turn store, one whose binding counts
     * every hit, and a launch counted per projectile take no turn. Under {@code per: shot} every projectile but the
     * one the shot began with is refused at once.
     *
     * @param activation the activation of the attempt, with the values of its trigger
     * @param binding the binding being attempted
     * @param key the binding, as the pipeline names it: {@code id#index#trigger}
     */
    static Claim claim(Activation activation, TriggerBinding binding, String key) {
        Per per = Per.of(binding);
        Optional<Shot> shot = activation.get(Keys.SHOT);
        Optional<ProjectileTurns> store = activation.get(Keys.TURNS);
        if (per == Per.HIT || shot.isEmpty() || store.isEmpty()
            || per == Per.PROJECTILE && BuiltInTriggers.PROJECTILE_LAUNCH.equals(activation.trigger())) {
            return FREE;
        }
        if (per == Per.SHOT && shot.get().extra()) {
            return new Refused("once per shot: only the projectile the shot began with may start it");
        }
        String turn = per.id() + ":" + key;
        if (!store.get().take(turn)) {
            return new Refused(per == Per.SHOT ? "once per shot: the projectile the shot began with had the turn"
                : "once per projectile: an earlier hit of this projectile had the turn");
        }
        return new Taken(store.get(), turn, per);
    }
}
