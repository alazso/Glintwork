package so.alaz.glintwork.mechanic;

import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Names;

/** Registers the farming effects. */
public final class FarmEffects {

    private FarmEffects() {
    }

    /**
     * Registers {@code crop_break} in {@code types}.
     *
     * @param harvest what {@code crop_break} works with, counting its runs in {@link FarmStats#harvests()}
     */
    public static void register(EngineTypes types, Names names, BlockEffect.Context harvest) {
        types.effects().register(CropBreak.create(names, harvest));
    }
}
