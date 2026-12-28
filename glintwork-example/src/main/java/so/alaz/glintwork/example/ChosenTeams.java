package so.alaz.glintwork.example;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.bukkit.entity.LivingEntity;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.api.relation.Relation;
import so.alaz.glintwork.api.relation.RelationSource;

/**
 * Teams the players choose with /disenchant team: two players on the same team are friends. It reads a map and
 * blocks nothing, and the map is safe across threads.
 */
final class ChosenTeams implements RelationSource {

    private final Map<UUID, String> teams = new ConcurrentHashMap<>();

    /** Puts {@code player} on {@code team}, or on no team when it is {@code null}. */
    void choose(UUID player, @Nullable String team) {
        if (team == null) {
            teams.remove(player);
        } else {
            teams.put(player, team);
        }
    }

    @Override
    public String name() {
        return "Chosen teams";
    }

    @Override
    public Relation relation(LivingEntity actor, LivingEntity other) {
        String team = teams.get(actor.getUniqueId());
        return team != null && team.equals(teams.get(other.getUniqueId())) ? Relation.FRIENDLY : Relation.NEUTRAL;
    }

    @Override
    public @Nullable String friendlessReason(LivingEntity actor) {
        return teams.containsKey(actor.getUniqueId()) ? null : actor.getName() + " chose no team";
    }
}
