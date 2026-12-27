package so.alaz.glintwork.engine;

import java.time.Duration;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import so.alaz.taffy.platform.Durations;

/**
 * How the wearer moved between two checks of the {@code interval} trigger, as {@link MotionTracker} compares them.
 *
 * @param first whether no check came before it in the same world, as at the first check of a task or after a change
 *     of world
 * @param teleport whether the wearer moved more than {@link MotionTracker#TELEPORT} blocks
 * @param distance how far the wearer moved since the check before, in blocks; 0 for the first check
 * @param vehicle the type id of the entity the wearer rides, such as {@code minecart}, or {@code null}
 * @param steered whether the wearer pressed a movement key or jump, sprinted, glided or swam at the check, or turned
 *     the view since the check before
 * @param sinceTurn how long ago the wearer last turned the view
 */
public record MotionCheck(boolean first, boolean teleport, double distance, @Nullable String vehicle, boolean steered,
                          Duration sinceTurn) {

    /** Checks the time since the last turn. */
    public MotionCheck {
        Objects.requireNonNull(sinceTurn, "sinceTurn");
    }

    /**
     * Whether the wearer moved on their own: at least {@code blocks} and at most {@link MotionTracker#TELEPORT}, in
     * the same world as the check before, steering, riding nothing, and with a turn of the view within
     * {@code turnedWithin}.
     */
    public boolean moving(double blocks, Duration turnedWithin) {
        return why(blocks, turnedWithin) == null;
    }

    /**
     * Why the wearer did not count as moving, as {@code /glintwork explain} shows it: the first of the rules of
     * {@link #moving} that fails. {@code null} when the wearer moved.
     */
    public @Nullable String why(double blocks, Duration turnedWithin) {
        if (first) {
            return "This is the first check since the task started or the world changed.";
        }
        if (teleport) {
            return "The wearer moved more than " + OptionTypes.plain(MotionTracker.TELEPORT)
                + " blocks, which counts as a teleport.";
        }
        if (vehicle != null) {
            return "The wearer rides " + named(vehicle) + ", which does not count as moving.";
        }
        if (distance < blocks) {
            return "The wearer moved " + OptionTypes.plain(Math.floor(distance * 100) / 100)
                + " blocks since the last check, less than " + OptionTypes.plain(blocks) + ".";
        }
        if (!steered) {
            return "The wearer was carried without steering: no movement key, jump, sprint, glide, swim or turn of"
                + " the view.";
        }
        return unturned(turnedWithin);
    }

    /**
     * The note that the wearer has not turned the view within {@code turnedWithin}, as {@code /glintwork explain}
     * shows it, or {@code null} when they turned it within that time.
     */
    public @Nullable String unturned(Duration turnedWithin) {
        return sinceTurn.compareTo(turnedWithin) > 0
            ? "The wearer has not turned the view for more than " + Durations.format(turnedWithin) + "." : null;
    }

    /** The entity type {@code id}, such as {@code oak_boat}, as words with their article: an oak boat. */
    private static String named(String id) {
        String words = id.replace('_', ' ');
        return ("aeiou".indexOf(words.charAt(0)) >= 0 ? "an " : "a ") + words;
    }
}
