package so.alaz.glintwork.hook;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import so.alaz.glintwork.hook.VanillaRules.Facts;
import so.alaz.glintwork.hook.VanillaRules.Team;

class VanillaRulesTest {

    private static Facts players(Boolean pvp, Team team) {
        return new Facts(false, false, "SURVIVAL", true, pvp, "spawn", team);
    }

    @Test
    void nothingAppliesToClearFacts() {
        assertThat(VanillaRules.denial(Facts.clear("world"))).isNull();
        assertThat(VanillaRules.denial(players(true, null))).isNull();
    }

    @ParameterizedTest
    @CsvSource(delimiter = '|', value = {
        "true | false | | the target is dead or gone",
        "false | true | | the target is invulnerable",
        "false | false | CREATIVE | the target is in creative mode",
        "false | false | SPECTATOR | the target is in spectator mode",
        "false | false | ADVENTURE | ",
    })
    void eachRuleOnTheTargetDeniesAlone(boolean gone, boolean invulnerable, String gameMode, String reason) {
        assertThat(VanillaRules.denial(new Facts(gone, invulnerable, gameMode, false, null, "world", null)))
            .isEqualTo(reason);
    }

    @Test
    void theFirstRuleThatAppliesGivesTheReason() {
        assertThat(VanillaRules.denial(new Facts(true, true, "CREATIVE", true, false, "spawn",
            new Team("red", false, true)))).isEqualTo("the target is dead or gone");
        assertThat(VanillaRules.denial(new Facts(false, true, "CREATIVE", true, false, "spawn", null)))
            .isEqualTo("the target is in creative mode");
        assertThat(VanillaRules.denial(new Facts(false, true, "SPECTATOR", false, null, "spawn", null)))
            .isEqualTo("the target is in spectator mode");
        assertThat(VanillaRules.denial(new Facts(false, true, "SURVIVAL", true, false, "spawn", null)))
            .isEqualTo("the target is invulnerable");
        assertThat(VanillaRules.denial(new Facts(false, false, null, true, false, "spawn",
            new Team("red", false, true)))).isEqualTo("PvP is off in the world spawn");
    }

    @Test
    void pvpOffStopsOnlyTwoPlayers() {
        assertThat(VanillaRules.denial(players(false, null))).isEqualTo("PvP is off in the world spawn");
        assertThat(VanillaRules.denial(new Facts(false, false, null, false, false, "spawn", null))).isNull();
        assertThat(VanillaRules.denial(players(null, null))).isNull();
    }

    @Test
    void aTeamStopsTwoPlayersOnItWithFriendlyFireOff() {
        assertThat(VanillaRules.denial(players(true, new Team("red", false, true))))
            .isEqualTo("both are on the team red, which has friendly fire off");
        assertThat(VanillaRules.denial(players(true, new Team("red", true, true)))).isNull();
        assertThat(VanillaRules.denial(players(true, new Team("red", false, false)))).isNull();
        assertThat(VanillaRules.denial(new Facts(false, false, null, false, true, "spawn",
            new Team("red", false, true)))).isNull();
    }
}
