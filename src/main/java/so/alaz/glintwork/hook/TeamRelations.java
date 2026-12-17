package so.alaz.glintwork.hook;

import java.util.function.Supplier;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.config.RelationSettings;
import so.alaz.glintwork.config.RelationSettings.Teams;
import so.alaz.glintwork.engine.Relations;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;

/**
 * Scoreboard teams as a relation source. Two entities are friends when a counted team holds both, as the actor's
 * scoreboard has it; they are enemies when each is on a different counted team. Thread-safe.
 */
public final class TeamRelations implements RelationSource {

    /** The name of the source. */
    public static final String NAME = "Scoreboard teams";

    private final TeamBoard board;
    private final Supplier<RelationSettings> settings;

    /**
     * @param board reads the teams
     * @param settings the settings in effect, read on each call
     */
    public TeamRelations(TeamBoard board, Supplier<RelationSettings> settings) {
        this.board = board;
        this.settings = settings;
    }

    @Override
    public String name() {
        return NAME;
    }

    @Override
    public HookStatus status() {
        return switch (mode()) {
            case OFF -> new HookStatus(NAME, HookState.SWITCHED_OFF, null,
                "No team is read, as relations.scoreboard-teams is off");
            case FRIENDLY_FIRE_OFF -> new HookStatus(NAME, HookState.ON, null,
                "Teams with friendly fire off make friends");
            case ALL -> new HookStatus(NAME, HookState.ON, null, "Every team makes friends");
        };
    }

    @Override
    public Relations.Relation between(LivingEntity actor, LivingEntity other) {
        Teams mode = mode();
        if (mode == Teams.OFF) {
            return Relations.Relation.NEUTRAL;
        }
        TeamBoard.Team mine = board.team(actor, actor);
        if (mine == null || !counts(mode, mine)) {
            return Relations.Relation.NEUTRAL;
        }
        TeamBoard.Team theirs = board.team(actor, other);
        if (theirs == null) {
            return Relations.Relation.NEUTRAL;
        }
        if (mine.name().equals(theirs.name())) {
            return Relations.Relation.FRIENDLY;
        }
        return counts(mode, theirs) ? Relations.Relation.HOSTILE : Relations.Relation.NEUTRAL;
    }

    @Override
    public @Nullable String friendless(LivingEntity actor) {
        Teams mode = mode();
        if (mode == Teams.OFF) {
            return null;
        }
        TeamBoard.Team mine = board.team(actor, actor);
        String who = actor instanceof Player ? "the player" : "the mob";
        if (mine == null) {
            return board.main(actor) ? who + " is on no scoreboard team"
                : who + " is on no team of their own scoreboard, which a plugin set in place of the main scoreboard";
        }
        if (!counts(mode, mine)) {
            return "the team " + mine.name() + " of " + who + " has friendly fire on, and relations.scoreboard-teams"
                + " counts only teams with friendly fire off";
        }
        return null;
    }

    private Teams mode() {
        return settings.get().scoreboardTeams();
    }

    private static boolean counts(Teams mode, TeamBoard.Team team) {
        return mode == Teams.ALL || !team.friendlyFire();
    }
}
