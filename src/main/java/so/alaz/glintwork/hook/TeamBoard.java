package so.alaz.glintwork.hook;

import org.bukkit.entity.LivingEntity;
import org.jspecify.annotations.Nullable;

/** Reads scoreboard teams. Runs on the thread that owns the entities. */
public interface TeamBoard {

    /**
     * A team, as a viewer sees it.
     *
     * @param name the name of the team, compared exactly, as the scoreboard does
     * @param friendlyFire whether its members may hurt each other
     */
    record Team(String name, boolean friendlyFire) {
    }

    /**
     * The team of {@code entity} on the scoreboard the server reads for the friendly fire of {@code viewer}: the
     * viewer's own scoreboard for a player, the main scoreboard otherwise. {@code null} when it has none.
     */
    @Nullable Team team(LivingEntity viewer, LivingEntity entity);

    /** Whether the scoreboard read for {@code viewer} is the main scoreboard of the server. */
    boolean main(LivingEntity viewer);
}
