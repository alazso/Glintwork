package so.alaz.glintwork.mechanic;

import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Names;

/** Registers the farming effects. */
public final class FarmEffects {

    private FarmEffects() {
    }

    /**
     * Registers {@code crop_break}, {@code soil_till}, {@code seed_plant} and {@code crop_grow} in {@code types}.
     *
     * @param farm what {@code soil_till}, {@code seed_plant} and {@code crop_grow} work with
     * @param harvest what {@code crop_break} works with, counting its runs in {@link FarmStats#harvests()}
     */
    public static void register(EngineTypes types, Names names, FarmEffect.Context farm, BlockEffect.Context harvest) {
        types.effects().register(CropBreak.create(names, harvest));
        types.effects().register(SoilTill.create(names, farm));
        types.effects().register(SeedPlant.create(names, farm));
        types.effects().register(CropGrow.create(names, farm));
    }
}
