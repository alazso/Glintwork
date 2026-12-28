package so.alaz.glintwork.engine;

import java.util.List;

/**
 * One enchantment answering one trigger, as the explain command shows it.
 *
 * @param millis the wall-clock time of the attempt
 * @param trigger the id of the trigger
 * @param enchantment the id of the enchantment
 * @param level the stored level
 * @param outcome how it ended
 * @param detail what decided the outcome, such as the condition that failed, or empty
 * @param notes what the effects reported, such as a budget that ran out
 */
public record Attempt(long millis, String trigger, String enchantment, int level, Outcome outcome, String detail,
                      List<String> notes) {

    /** Copies the notes. */
    public Attempt {
        notes = List.copyOf(notes);
    }

    /** How an attempt ended. */
    public enum Outcome {
        /** The effects ran, and at least one of them changed something. */
        FIRED,
        /**
         * The effects ran and every one of them reported that it changed nothing: a cooldown the attempt started was
         * given back.
         */
        UNCHANGED,
        /** The enchantment has no definition or is disabled. */
        INACTIVE,
        /** The event was caused by Glintwork and the trigger does not accept such events at this depth. */
        GENERATED,
        /** The actor has the deny permission of the enchantment. */
        DENIED,
        /** A condition did not hold. */
        CONDITION,
        /**
         * The attempt was refused because the enchantment acts once per projectile or per shot, as the {@code per}
         * option of its trigger says.
         */
        ONCE,
        /** The cooldown had not run out. */
        COOLDOWN,
        /** The chance roll failed. */
        CHANCE,
        /**
         * A plugin cancelled the activation before its effects ran, or the event was cancelled after the attempt
         * fired: the effects that act on the world did not run, and a cooldown the attempt started and a turn it took
         * were given back.
         */
        CANCELLED
    }
}
