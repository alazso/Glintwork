package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.Test;
import so.alaz.glintwork.config.RelationSettings;
import so.alaz.glintwork.config.RelationSettings.Teams;
import so.alaz.glintwork.engine.Fakes;
import so.alaz.glintwork.engine.Relations.Relation;
import so.alaz.taffy.hooks.HookState;
import so.alaz.taffy.hooks.HookStatus;

class TeamRelationsTest {

    private final Player alex = Fakes.player("Alex");
    private final Player sam = Fakes.player("Sam");
    private final LivingEntity wolf = Fakes.living("wolf");
    private final MapBoard board = new MapBoard();
    private RelationSettings settings = RelationSettings.DEFAULTS;
    private final TeamRelations teams = new TeamRelations(board, () -> settings);

    private static final TeamBoard.Team RED = new TeamBoard.Team("red", false);
    private static final TeamBoard.Team BLUE = new TeamBoard.Team("blue", false);
    private static final TeamBoard.Team RANK = new TeamBoard.Team("rank", true);

    private void mode(Teams mode) {
        settings = new RelationSettings(mode);
    }

    @Test
    void underTheDefaultOnlyATeamWithFriendlyFireOffMakesFriends() {
        board.everywhere(alex, RED);
        board.everywhere(sam, RED);
        assertThat(teams.between(alex, sam)).isEqualTo(Relation.FRIENDLY);

        board.everywhere(alex, RANK);
        board.everywhere(sam, RANK);
        assertThat(teams.between(alex, sam)).isEqualTo(Relation.NEUTRAL);

        board.everywhere(alex, RED);
        board.everywhere(sam, BLUE);
        assertThat(teams.between(alex, sam)).isEqualTo(Relation.HOSTILE);

        board.everywhere(sam, RANK);
        assertThat(teams.between(alex, sam)).isEqualTo(Relation.NEUTRAL);

        board.teams.clear();
        board.everywhere(alex, RED);
        assertThat(teams.between(alex, sam)).isEqualTo(Relation.NEUTRAL);
        board.teams.clear();
        board.everywhere(sam, RED);
        assertThat(teams.between(alex, sam)).isEqualTo(Relation.NEUTRAL);
    }

    @Test
    void underAllEveryTeamCountsWhateverItsFriendlyFire() {
        mode(Teams.ALL);
        board.everywhere(alex, RANK);
        board.everywhere(sam, RANK);
        assertThat(teams.between(alex, sam)).isEqualTo(Relation.FRIENDLY);

        board.everywhere(sam, RED);
        assertThat(teams.between(alex, sam)).isEqualTo(Relation.HOSTILE);
        assertThat(teams.friendless(alex)).isNull();
    }

    @Test
    void offReadsNoTeamAndAChangeTakesEffectOnTheNextCall() {
        board.everywhere(alex, RED);
        board.everywhere(sam, RED);
        mode(Teams.OFF);

        assertThat(teams.between(alex, sam)).isEqualTo(Relation.NEUTRAL);
        assertThat(teams.friendless(alex)).isNull();
        assertThat(board.reads).isEmpty();
        assertThat(teams.status()).isEqualTo(new HookStatus(TeamRelations.NAME, HookState.SWITCHED_OFF, null,
            "No team is read, as relations.scoreboard-teams is off"));

        mode(Teams.FRIENDLY_FIRE_OFF);
        assertThat(teams.between(alex, sam)).isEqualTo(Relation.FRIENDLY);
    }

    @Test
    void theStatusNamesTheTeamsThatCount() {
        assertThat(teams.name()).isEqualTo("Scoreboard teams");
        assertThat(teams.status()).isEqualTo(new HookStatus(TeamRelations.NAME, HookState.ON, null,
            "Teams with friendly fire off make friends"));
        mode(Teams.ALL);
        assertThat(teams.status())
            .isEqualTo(new HookStatus(TeamRelations.NAME, HookState.ON, null, "Every team makes friends"));
    }

    @Test
    void bothTeamsAreReadOnTheScoreboardOfTheActor() {
        board.put(alex, alex, RED);
        board.put(alex, sam, RED);

        assertThat(teams.between(alex, sam)).isEqualTo(Relation.FRIENDLY);
        assertThat(board.reads).containsExactly("Alex>Alex", "Alex>Sam");
        assertThat(teams.between(sam, alex)).isEqualTo(Relation.NEUTRAL);
    }

    @Test
    void anEntityThatIsNotAPlayerIsAFriendOnTheTeamOfTheActor() {
        board.everywhere(alex, RED);
        board.everywhere(wolf, RED);

        assertThat(teams.between(alex, wolf)).isEqualTo(Relation.FRIENDLY);
        assertThat(teams.between(wolf, alex)).isEqualTo(Relation.FRIENDLY);
    }

    @Test
    void teamNamesCompareExactly() {
        mode(Teams.ALL);
        board.everywhere(alex, new TeamBoard.Team("Red", true));
        board.everywhere(sam, new TeamBoard.Team("red", true));

        assertThat(teams.between(alex, sam)).isEqualTo(Relation.HOSTILE);
    }

    @Test
    void aFailingBoardThrowsToTheProvider() {
        board.failure = new IllegalStateException("unregistered team");
        assertThatThrownBy(() -> teams.between(alex, sam)).isSameAs(board.failure);
        assertThatThrownBy(() -> teams.friendless(alex)).isSameAs(board.failure);
        board.failure = new UnsupportedOperationException("no scoreboards here");
        assertThatThrownBy(() -> teams.between(alex, sam)).isSameAs(board.failure);
    }

    @Test
    void friendlessSaysWhyThePlayerHasNoTeamThatCounts() {
        assertThat(teams.friendless(alex)).isEqualTo("the player is on no scoreboard team");
        board.own.add("Alex");
        assertThat(teams.friendless(alex)).isEqualTo("the player is on no team of their own scoreboard, which a"
            + " plugin set in place of the main scoreboard");
        board.everywhere(alex, RANK);
        assertThat(teams.friendless(alex)).isEqualTo("the team rank of the player has friendly fire on, and"
            + " relations.scoreboard-teams counts only teams with friendly fire off");
        board.everywhere(alex, RED);
        assertThat(teams.friendless(alex)).isNull();
    }

    @Test
    void friendlessNamesAMobAsAMob() {
        assertThat(teams.friendless(wolf)).isEqualTo("the mob is on no scoreboard team");
        board.everywhere(wolf, RANK);
        assertThat(teams.friendless(wolf)).isEqualTo("the team rank of the mob has friendly fire on, and"
            + " relations.scoreboard-teams counts only teams with friendly fire off");
    }

    /**
     * Teams on the main scoreboard, which every viewer sees unless a test put a team for that viewer, and the
     * viewers whose scoreboard a plugin set.
     */
    private static final class MapBoard implements TeamBoard {

        final Map<String, Team> teams = new HashMap<>();
        final Map<String, Team> seen = new HashMap<>();
        final Set<String> own = new HashSet<>();
        final List<String> reads = new ArrayList<>();
        @Nullable RuntimeException failure;

        /** Puts {@code entity} on {@code team} on the main scoreboard. */
        void everywhere(LivingEntity entity, Team team) {
            teams.put(entity.getName(), team);
        }

        /** Puts {@code entity} on {@code team} on the scoreboard of {@code viewer} only. */
        void put(LivingEntity viewer, LivingEntity entity, Team team) {
            seen.put(viewer.getName() + ">" + entity.getName(), team);
        }

        @Override
        public @Nullable Team team(LivingEntity viewer, LivingEntity entity) {
            if (failure != null) {
                throw failure;
            }
            reads.add(viewer.getName() + ">" + entity.getName());
            Team team = seen.get(viewer.getName() + ">" + entity.getName());
            return team != null ? team : teams.get(entity.getName());
        }

        @Override
        public boolean main(LivingEntity viewer) {
            return !own.contains(viewer.getName());
        }
    }
}
