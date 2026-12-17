package so.alaz.glintwork.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatIllegalArgumentException;
import static org.assertj.core.api.Assertions.assertThatNullPointerException;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import so.alaz.glintwork.config.RelationSettings.Teams;

class RelationSettingsTest {

    @ParameterizedTest
    @EnumSource(Teams.class)
    void eachTeamRuleIsFoundByItsId(Teams teams) {
        assertThat(Teams.of(teams.id())).isSameAs(teams);
    }

    @Test
    void theIdsAreTheValuesOfTheConfigFile() {
        assertThat(Teams.FRIENDLY_FIRE_OFF.id()).isEqualTo("friendly-fire-off");
        assertThat(Teams.ALL.id()).isEqualTo("all");
        assertThat(Teams.OFF.id()).isEqualTo("off");
        assertThatIllegalArgumentException().isThrownBy(() -> Teams.of("FRIENDLY_FIRE_OFF"))
            .withMessage("FRIENDLY_FIRE_OFF is not a team rule");
    }

    @Test
    void theRuleIsRequired() {
        assertThatNullPointerException().isThrownBy(() -> new RelationSettings(null)).withMessage("scoreboardTeams");
    }
}
