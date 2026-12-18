package so.alaz.glintwork.drop;

import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.jspecify.annotations.Nullable;

/** The XP of one block break, read and changed through the server. Call it on the thread of the event. */
public interface BreakXp {

    /** Why a break gets no added XP. */
    enum Refusal {
        /** The event is not a block break. */
        NOT_A_BREAK,
        /** The player is in creative mode. */
        CREATIVE,
        /** The tool in the main hand cannot harvest the block. */
        WRONG_TOOL,
        /** The tool in the main hand has Silk Touch. */
        SILK_TOUCH
    }

    /** Why the break in {@code event} by {@code player} gets no added XP, or {@code null} when it may get some. */
    @Nullable Refusal refusal(Event event, Player player);

    /** Adds {@code amount} to the XP the break in {@code event} drops and gives what it dropped before. */
    int add(Event event, int amount);
}
