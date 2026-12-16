package so.alaz.glintwork.hook;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import org.jspecify.annotations.Nullable;

/**
 * The inventory of one player and the item on the cursor. A slot is an index of the player's inventory, from 0
 * to 40, or {@link #CURSOR}. Every method is called on the thread of the player.
 *
 * @param <I> the type of an item stack
 */
public interface Slots<I> {

    /** The slot of the item on the cursor. */
    int CURSOR = -1;

    /** Whether the player is on the server. */
    boolean connected();

    /** The stack in {@code slot}, or {@code null} when it is empty. */
    @Nullable I get(int slot);

    /** Puts {@code item} in {@code slot}, or empties the slot for {@code null}. */
    void set(int slot, @Nullable I item);

    /** Whether {@code held} is the same item in the same amount as {@code expected}. */
    boolean same(@Nullable I held, I expected);

    /** How many items {@code item} is a stack of. */
    int amount(I item);

    /** A copy of {@code item} with {@code amount} fewer items, or {@code null} when none is left. */
    @Nullable I less(I item, int amount);

    /**
     * Whether {@code gives} fit the storage slots once {@code writes} are made. Changes nothing.
     *
     * @param writes the new content by slot, an empty value for a slot that is emptied
     */
    boolean fits(Map<Integer, Optional<I>> writes, List<I> gives);

    /**
     * Adds {@code gives} to the storage slots: each to the first stack of the same item that has room, then to the
     * first empty slot, until all of it is placed.
     *
     * @return what the add put in each storage slot it changed, by slot: a stack of the item in the amount added
     * @throws IllegalStateException when not all of them fit
     */
    Map<Integer, I> add(List<I> gives);

    /** A copy of every slot and of the cursor, for {@link #restore}. */
    Object mark();

    /** Writes every slot and the cursor back as {@code mark} holds them. */
    void restore(Object mark);

    /** {@code item} in a few words, for the log. */
    String describe(I item);
}
