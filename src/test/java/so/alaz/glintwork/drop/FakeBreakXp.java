package so.alaz.glintwork.drop;

import java.util.ArrayList;
import java.util.List;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.jspecify.annotations.Nullable;

/** A {@link BreakXp} that answers from its fields and writes down every XP it was asked to add. */
public final class FakeBreakXp implements BreakXp {

    /** The events XP was added to, in order. */
    public final List<Event> events = new ArrayList<>();
    /** The amounts added, in order. */
    public final List<Integer> amounts = new ArrayList<>();
    /** The answer of {@link #refusal}. */
    public @Nullable Refusal refusal;
    /** The XP every break drops before anything is added. */
    public int base;

    @Override
    public @Nullable Refusal refusal(Event event, Player player) {
        return refusal;
    }

    @Override
    public int add(Event event, int amount) {
        events.add(event);
        amounts.add(amount);
        return base;
    }
}
