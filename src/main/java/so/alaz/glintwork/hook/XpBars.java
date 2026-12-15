package so.alaz.glintwork.hook;

import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Reads and writes the level and the bar of a player. Call it on the thread of the player. */
public interface XpBars {

    /** The level and the bar of {@code player}, or {@code null} when the player is offline. */
    @Nullable Bar read(UUID player);

    /**
     * Sets the level and the bar of {@code player}.
     *
     * @throws IllegalStateException when the player is offline
     */
    void write(UUID player, Bar bar);

    /**
     * The experience a player shows.
     *
     * @param level the level
     * @param progress how far the bar is filled, from 0 to 1
     */
    record Bar(int level, float progress) {
    }
}
