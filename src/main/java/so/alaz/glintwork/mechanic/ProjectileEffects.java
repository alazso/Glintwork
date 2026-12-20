package so.alaz.glintwork.mechanic;

import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.ProjectileStats;
import so.alaz.glintwork.engine.Protection;

/** Registers the projectile effects that need the server beyond the host. */
public final class ProjectileEffects {

    /**
     * What the projectile effects work with.
     *
     * @param volleys reads a shot and launches the extra arrows of {@code multi_arrow}
     * @param protection places each web of {@code cobweb}
     * @param store reads the blocks around a spot and gives the cobweb placed
     * @param webs records each web placed and removes it
     * @param stats counts what the projectile effects did
     */
    public record Context(VolleyServer volleys, Protection protection, WebStore store, WebLedger webs,
                          ProjectileStats stats) {
    }

    private ProjectileEffects() {
    }

    /** Registers {@code multi_arrow} and {@code cobweb} in {@code types}. */
    public static void register(EngineTypes types, Context context) {
        types.effects().register(new MultiArrow(context.volleys(), context.stats()));
        types.effects().register(new StickyWeb(context.protection(), context.store(), context.webs(),
            context.stats()));
    }
}
