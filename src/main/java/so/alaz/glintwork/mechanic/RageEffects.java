package so.alaz.glintwork.mechanic;

import java.util.function.Predicate;
import org.bukkit.event.Event;
import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Host;

/** Registers the effect {@value Rage#ID}. */
public final class RageEffects {

    /**
     * What rage works with.
     *
     * @param host reads whether the calling thread owns the victim and how it stands to the holder
     * @param rages keeps the rage of each holder
     * @param view shows the rage of a holder after a hit built it
     * @param harm whether the event of a hit took health or absorption from the entity it struck
     */
    public record Context(Host host, RageStore rages, RageView view, Predicate<Event> harm) {
    }

    private RageEffects() {
    }

    /** Registers {@value Rage#ID} in {@code types}. */
    public static void register(EngineTypes types, Context context) {
        types.effects().register(new Rage(context.host(), context.rages(), context.view(), context.harm()));
    }
}
