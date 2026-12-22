package so.alaz.glintwork.mechanic;

import so.alaz.glintwork.engine.EngineTypes;

/** Registers the effect {@value Flight#ID}. */
public final class FlightEffects {

    private FlightEffects() {
    }

    /** Registers {@value Flight#ID}, whose flight {@code keeper} keeps, in {@code types}. */
    public static void register(EngineTypes types, FlightKeeper keeper) {
        types.effects().register(new Flight(keeper));
    }
}
