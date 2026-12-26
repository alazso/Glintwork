package so.alaz.glintwork.mechanic;

import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.Names;

/** Registers the mining effects. */
public final class MiningEffects {

    private MiningEffects() {
    }

    /**
     * Registers {@code area_break}, {@code vein_break}, {@code tree_break} and {@code insta_break} in {@code types}.
     */
    public static void register(EngineTypes types, Names names, BlockEffect.Context context) {
        types.effects().register(AreaBreak.create(names, context));
        types.effects().register(VeinBreak.create(names, context));
        types.effects().register(TreeBreak.create(names, context));
        types.effects().register(InstaBreak.create(names, context));
    }
}
