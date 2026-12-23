package so.alaz.glintwork.enchanter;

import java.util.OptionalLong;
import java.util.UUID;

/**
 * The waits between two claims of a kit: for a player and a kit, the time the wait ends, in milliseconds since
 * the epoch.
 *
 * <p>Every method may be called from any thread, answers from memory without waiting for the database, and
 * touches no Bukkit object. {@link #begin}, {@link #revert} and {@link #reset} change memory at once;
 * {@link #save} is what carries a pair to the database. A caller that changes a wait therefore calls
 * {@link #save} afterwards, and calls {@link #failed} when that call threw.
 */
public interface KitCooldowns {

    /**
     * A player and a kit.
     *
     * @param player the id of the player
     * @param kit the id of the kit
     */
    record Key(UUID player, String kit) {
    }

    /**
     * Whether a wait that begins now would be kept across a restart: the waits of the database are loaded and no
     * write has failed without a later write of the same pair going through. A write that is queued or running
     * does not make it false. While it is false, a call may start one more attempt to write the pairs whose last
     * write failed.
     *
     * @return whether a kit with a cooldown may be claimed
     */
    boolean ready();

    /**
     * The end of the wait of {@code player} for {@code kit}.
     *
     * @param player the id of the player
     * @param kit the id of the kit
     * @return the end in milliseconds since the epoch, or empty when there is no wait or it has ended
     */
    OptionalLong endsAt(UUID player, String kit);

    /**
     * Sets the wait of {@code player} for {@code kit} to end at {@code endsAt}, in memory only. Of several calls
     * for one pair at the same time, each returns the value the one before it set.
     *
     * @param player the id of the player
     * @param kit the id of the kit
     * @param endsAt the end in milliseconds since the epoch
     * @return the end that was held before, one that has ended included, or empty when none was held
     */
    OptionalLong begin(UUID player, String kit, long endsAt);

    /**
     * Puts back what {@link #begin} replaced, in memory only.
     *
     * @param player the id of the player
     * @param kit the id of the kit
     * @param earlier what {@link #begin} returned: an empty value removes the wait
     */
    void revert(UUID player, String kit, OptionalLong earlier);

    /**
     * Queues one write of the pair. The write reads memory when it runs, not when it is queued: a wait held then
     * is written, and no wait removes the row, so of several queued writes of one pair the database ends as
     * memory was when the last of them ran. A write that fails is not thrown here: it makes {@link #ready} false.
     *
     * @param player the id of the player
     * @param kit the id of the kit
     */
    void save(UUID player, String kit);

    /**
     * Records that the pair could not be handed to {@link #save}, which makes {@link #ready} false until a write
     * of the pair goes through. It never throws, whatever it is given.
     *
     * @param player the id of the player
     * @param kit the id of the kit
     */
    void failed(UUID player, String kit);

    /**
     * Removes the wait of {@code player} for {@code kit} from memory and queues the write of the pair. It lasts
     * only when {@link #ready} was true before the call: a store whose waits are not loaded yet holds no wait to
     * remove, and may put the stored one back once they are.
     *
     * @param player the id of the player
     * @param kit the id of the kit
     * @return whether a wait was running
     */
    boolean reset(UUID player, String kit);
}
