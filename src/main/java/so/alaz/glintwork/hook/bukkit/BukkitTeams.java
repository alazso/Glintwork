package so.alaz.glintwork.hook.bukkit;

import java.util.Objects;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.scoreboard.Scoreboard;
import org.jspecify.annotations.Nullable;
import so.alaz.glintwork.hook.TeamBoard;

/** Reads scoreboard teams from the running server. */
public final class BukkitTeams implements TeamBoard {

    @Override
    public @Nullable Team team(LivingEntity viewer, LivingEntity entity) {
        Scoreboard board = viewer instanceof Player player ? player.getScoreboard() : mainBoard();
        org.bukkit.scoreboard.Team team = board.getEntityTeam(entity);
        return team == null ? null : new Team(team.getName(), team.allowFriendlyFire());
    }

    @Override
    public boolean main(LivingEntity viewer) {
        // getScoreboard returns the main scoreboard object itself when no plugin set another.
        return !(viewer instanceof Player player) || player.getScoreboard() == mainBoard();
    }

    private static Scoreboard mainBoard() {
        return Objects.requireNonNull(Bukkit.getScoreboardManager(), "scoreboard manager").getMainScoreboard();
    }
}
