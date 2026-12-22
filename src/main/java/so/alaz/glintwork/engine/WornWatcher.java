package so.alaz.glintwork.engine;

import java.util.SortedSet;
import org.bukkit.entity.Player;

/** Told what the worn and held items of a player run. Each method runs on the thread that owns the player. */
public interface WornWatcher {

    /** Watches nothing. */
    WornWatcher NONE = new WornWatcher() {
        @Override
        public void worn(Player player, SortedSet<String> running) {
        }

        @Override
        public void left(Player player) {
        }
    };

    /**
     * After each refresh of what {@code player} wears.
     *
     * @param running the ids of the enchantments the {@code interval} trigger runs for the player now, sorted; empty
     *     on standby
     */
    void worn(Player player, SortedSet<String> running);

    /** When Glintwork stops keeping what {@code player} wears: at quit, and at disable outside Folia. */
    void left(Player player);
}
