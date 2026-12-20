package so.alaz.glintwork.mechanic;

import so.alaz.glintwork.engine.EngineTypes;
import so.alaz.glintwork.engine.ProjectileStats;

/** Registers the projectile effects that need the server beyond the host. */
public final class ProjectileEffects {

    /**
     * What the projectile effects work with.
     *
     * @param volleys reads a shot and launches the extra arrows of {@code multi_arrow}
     * @param stats counts what the projectile effects did
     */
    public record Context(VolleyServer volleys, ProjectileStats stats) {
    }

    private ProjectileEffects() {
    }

    /** Registers {@code multi_arrow} in {@code types}. */
    public static void register(EngineTypes types, Context context) {
        types.effects().register(new MultiArrow(context.volleys(), context.stats()));
    }
}
