package so.alaz.glintwork.mechanic;

import java.util.Map;
import java.util.UUID;
import org.bukkit.entity.LivingEntity;

/** Shows the rage of a holder. Nothing it shows goes to chat. */
public interface RageView {

    /**
     * What a hit that raised a rage shows.
     *
     * @param display where it shows, such as {@code action_bar}
     * @param multiplier what the next hit of the holder is multiplied by
     * @param hits the hits that built the rage
     * @param most the most hits that build it
     */
    record Shown(String display, double multiplier, int hits, int most) {

        /** The tags of the line that shows it with their values: {@code multiplier}, {@code hits} and {@code most}. */
        public Map<String, String> tags() {
            return Map.of("multiplier", Rage.times(multiplier), "hits", Integer.toString(hits), "most",
                Integer.toString(most));
        }
    }

    /** Shows the rage of {@code holder} after a hit raised it. Runs on the thread that owns {@code holder}. */
    void shown(LivingEntity holder, Shown shown);

    /**
     * Shows that damage to {@code holder} ended its rage, which showed as {@code display}, and hides what showed it.
     * Runs on the thread that owns {@code holder}.
     */
    void lost(LivingEntity holder, String display);

    /**
     * Hides what shows the rage of {@code holder}, as when it dies or changes world. Runs on the thread that owns
     * {@code holder}.
     */
    void ended(LivingEntity holder);

    /** Drops what the view keeps of {@code holder}. Callable from any thread; reads no entity. */
    void forget(UUID holder);
}
